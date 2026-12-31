package com.kvtube.android.data.auth

import android.util.Log
import com.kvtube.android.data.local.SettingsDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class YouTubeAccountProfile(
    val name: String = "",
    val handle: String = "",
    val avatar: String = ""
)

data class YouTubeAuthState(
    val loaded: Boolean = false,
    val signedIn: Boolean = false,
    val skipped: Boolean = false,
    val profile: YouTubeAccountProfile? = null,
    val expiresAt: Long = 0L,
    val hasRefreshToken: Boolean = false
)

data class DeviceLoginChallenge(
    val deviceCode: String,
    val userCode: String,
    val verificationUrl: String,
    val expiresIn: Int,
    val intervalSec: Int,
    val clientId: String,
    val clientSecret: String
)

sealed class DevicePollResult {
    data object Pending : DevicePollResult()
    data object SlowDown : DevicePollResult()
    data class Expired(val message: String) : DevicePollResult()
    data class SignedIn(val profile: YouTubeAccountProfile) : DevicePollResult()
}

@Singleton
class YouTubeAuthManager @Inject constructor(
    private val settingsDataStore: SettingsDataStore,
    private val json: Json
) {
    companion object {
        private const val TAG = "YouTubeAuth"
        private const val YTTV_URL = "https://www.youtube.com/tv"
        private const val DEVICE_CODE_URL = "https://www.youtube.com/o/oauth2/device/code"
        private const val TOKEN_URL = "https://www.youtube.com/o/oauth2/token"
        private const val REVOKE_URL = "https://www.youtube.com/o/oauth2/revoke"
        private const val ACCOUNT_MENU_URL = "https://www.youtube.com/youtubei/v1/account/account_menu?prettyPrint=false"
        private const val OAUTH_SCOPE = "http://gdata.youtube.com https://www.googleapis.com/auth/youtube-paid-content"
        private const val DEFAULT_VERIFY_URL = "https://www.google.com/device"
        private const val CLIENT_TTL_MS = 24L * 60 * 60 * 1000
        private const val REFRESH_BUFFER_MS = 120_000L
        private const val TV_UA = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version"
        private val TV_SCRIPT_REGEX = Regex("""<script\s+id="base-js"\s+src="([^"]+)"[^>]*></script>""")
        private val CLIENT_ID_REGEX = Regex("""clientId:"([^"]+)",[^"]*?:"([^"]+)"""")
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshMutex = Mutex()
    private val clientMutex = Mutex()

    @Volatile private var cachedClientId: String = ""
    @Volatile private var cachedClientSecret: String = ""
    @Volatile private var cachedClientTs: Long = 0L

    @Volatile private var cachedOAuth: SettingsDataStore.StoredOAuth? = null

    private val _authState = MutableStateFlow(YouTubeAuthState())
    val authState: StateFlow<YouTubeAuthState> = _authState.asStateFlow()

    init {
        scope.launch {
            loadFromStore()
        }
    }

    suspend fun ensureLoaded() {
        if (!_authState.value.loaded) {
            loadFromStore()
        }
    }

    private suspend fun loadFromStore() {
        val stored = runCatching { settingsDataStore.oauthFlow.first() }.getOrNull()
            ?: SettingsDataStore.StoredOAuth()
        cachedOAuth = stored
        val signedIn = stored.accessToken.isNotBlank() || stored.refreshToken.isNotBlank()
        _authState.value = YouTubeAuthState(
            loaded = true,
            signedIn = signedIn,
            skipped = stored.loginSkipped,
            profile = if (signedIn) {
                YouTubeAccountProfile(
                    name = stored.profileName.ifBlank { "YouTube Account" },
                    handle = stored.profileHandle,
                    avatar = stored.profileAvatar
                )
            } else null,
            expiresAt = stored.expiresAt,
            hasRefreshToken = stored.refreshToken.isNotBlank()
        )
    }

    suspend fun discoverOAuthClient(forceRefresh: Boolean = false): Pair<String, String> =
        clientMutex.withLock {
            withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                if (!forceRefresh && cachedClientId.isNotBlank() && cachedClientSecret.isNotBlank() &&
                    now - cachedClientTs < CLIENT_TTL_MS
                ) {
                    return@withContext cachedClientId to cachedClientSecret
                }

                var lastError: Exception? = null
                for (attempt in 0..1) {
                    try {
                        val tvReq = Request.Builder()
                            .url(YTTV_URL)
                            .header("User-Agent", TV_UA)
                            .header("Referer", YTTV_URL)
                            .header("Accept-Language", "en-US")
                            .build()
                        val html = http.newCall(tvReq).execute().use { resp ->
                            if (!resp.isSuccessful) throw IllegalStateException("YouTube TV page HTTP ${resp.code}")
                            resp.body?.string().orEmpty()
                        }
                        val scriptPath = TV_SCRIPT_REGEX.find(html)?.groupValues?.getOrNull(1)
                            ?: throw IllegalStateException("Could not locate YouTube TV script URL")
                        val scriptUrl = if (scriptPath.startsWith("http")) scriptPath else "https://www.youtube.com$scriptPath"
                        val jsReq = Request.Builder()
                            .url(scriptUrl)
                            .header("User-Agent", TV_UA)
                            .header("Referer", YTTV_URL)
                            .build()
                        val js = http.newCall(jsReq).execute().use { resp ->
                            if (!resp.isSuccessful) throw IllegalStateException("YouTube TV script HTTP ${resp.code}")
                            resp.body?.string().orEmpty()
                        }
                        val m = CLIENT_ID_REGEX.find(js)
                            ?: throw IllegalStateException("Could not extract OAuth client identity")
                        val cid = m.groupValues[1]
                        val secret = m.groupValues[2]
                        cachedClientId = cid
                        cachedClientSecret = secret
                        cachedClientTs = System.currentTimeMillis()
                        return@withContext cid to secret
                    } catch (e: Exception) {
                        lastError = e
                        Log.w(TAG, "OAuth client discovery attempt ${attempt + 1} failed: ${e.message}")
                    }
                }
                throw lastError ?: IllegalStateException("Could not obtain YouTube TV OAuth client identity")
            }
        }

    suspend fun startDeviceLogin(): DeviceLoginChallenge = withContext(Dispatchers.IO) {
        val (cid, secret) = discoverOAuthClient()
        val body = buildJsonObject {
            put("client_id", cid)
            put("scope", OAUTH_SCOPE)
            put("device_id", UUID.randomUUID().toString())
            put("device_model", "ytlr::")
        }.toString().toRequestBody(JSON_MEDIA)

        val req = Request.Builder()
            .url(DEVICE_CODE_URL)
            .post(body)
            .header("Content-Type", "application/json")
            .build()

        val text = http.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val err = runCatching {
                    json.parseToJsonElement(raw).jsonObject["error_description"]?.jsonPrimitive?.contentOrNull
                        ?: json.parseToJsonElement(raw).jsonObject["error"]?.jsonPrimitive?.contentOrNull
                }.getOrNull()
                throw IllegalStateException(err ?: "Google device code HTTP ${resp.code}")
            }
            raw
        }
        val obj = json.parseToJsonElement(text).jsonObject
        val deviceCode = obj["device_code"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if (deviceCode.isBlank()) throw IllegalStateException("YouTube did not return a device code")
        val userCode = obj["user_code"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val verifyUrl = obj["verification_url"]?.jsonPrimitive?.contentOrNull
            ?: obj["verification_uri"]?.jsonPrimitive?.contentOrNull
            ?: DEFAULT_VERIFY_URL
        val expiresIn = obj["expires_in"]?.jsonPrimitive?.longOrNull?.toInt() ?: 1800
        val interval = (obj["interval"]?.jsonPrimitive?.longOrNull?.toInt() ?: 5).coerceAtLeast(5)
        DeviceLoginChallenge(
            deviceCode = deviceCode,
            userCode = userCode,
            verificationUrl = verifyUrl,
            expiresIn = expiresIn,
            intervalSec = interval,
            clientId = cid,
            clientSecret = secret
        )
    }

    suspend fun pollDeviceLogin(challenge: DeviceLoginChallenge): DevicePollResult = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("client_id", challenge.clientId)
            put("client_secret", challenge.clientSecret)
            put("code", challenge.deviceCode)
            put("grant_type", "http://oauth.net/grant_type/device/1.0")
        }.toString().toRequestBody(JSON_MEDIA)

        val req = Request.Builder()
            .url(TOKEN_URL)
            .post(body)
            .header("Content-Type", "application/json")
            .build()

        val (ok, code, raw) = http.newCall(req).execute().use { resp ->
            Triple(resp.isSuccessful, resp.code, resp.body?.string().orEmpty())
        }
        val obj = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
        val accessToken = obj?.get("access_token")?.jsonPrimitive?.contentOrNull.orEmpty()
        if (!ok || accessToken.isBlank()) {
            val err = obj?.get("error")?.jsonPrimitive?.contentOrNull ?: "token_error"
            return@withContext when (err) {
                "authorization_pending" -> DevicePollResult.Pending
                "slow_down" -> DevicePollResult.SlowDown
                else -> DevicePollResult.Expired(
                    obj?.get("error_description")?.jsonPrimitive?.contentOrNull ?: "$err (HTTP $code)"
                )
            }
        }

        val refreshToken = obj?.get("refresh_token")?.jsonPrimitive?.contentOrNull.orEmpty()
        val expiresIn = obj?.get("expires_in")?.jsonPrimitive?.longOrNull ?: 3600L
        val expiresAt = System.currentTimeMillis() + expiresIn * 1000L
        val profile = fetchAccountProfile(accessToken)

        val stored = SettingsDataStore.StoredOAuth(
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAt = expiresAt,
            clientId = challenge.clientId,
            clientSecret = challenge.clientSecret,
            profileName = profile.name,
            profileHandle = profile.handle,
            profileAvatar = profile.avatar,
            loginSkipped = false
        )
        cachedOAuth = stored
        settingsDataStore.saveOAuth(
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAt = expiresAt,
            clientId = challenge.clientId,
            clientSecret = challenge.clientSecret,
            profileName = profile.name,
            profileHandle = profile.handle,
            profileAvatar = profile.avatar
        )
        _authState.value = YouTubeAuthState(
            loaded = true,
            signedIn = true,
            skipped = false,
            profile = profile,
            expiresAt = expiresAt,
            hasRefreshToken = refreshToken.isNotBlank()
        )
        DevicePollResult.SignedIn(profile)
    }

    suspend fun getValidAccessToken(): String? {
        ensureLoaded()
        val stored = cachedOAuth ?: return null
        if (stored.accessToken.isBlank() && stored.refreshToken.isBlank()) return null
        val now = System.currentTimeMillis()
        if (stored.accessToken.isNotBlank() && stored.expiresAt - now > REFRESH_BUFFER_MS) {
            return stored.accessToken
        }
        if (stored.refreshToken.isBlank()) {
            return stored.accessToken.takeIf { it.isNotBlank() && stored.expiresAt > now }
        }
        return refreshMutex.withLock {
            val latest = cachedOAuth ?: return@withLock null
            val t = System.currentTimeMillis()
            if (latest.accessToken.isNotBlank() && latest.expiresAt - t > REFRESH_BUFFER_MS) {
                return@withLock latest.accessToken
            }
            refreshAccessToken(latest)
        }
    }

    private suspend fun refreshAccessToken(stored: SettingsDataStore.StoredOAuth): String? = withContext(Dispatchers.IO) {
        try {
            val (cid, secret) = if (stored.clientId.isNotBlank() && stored.clientSecret.isNotBlank()) {
                stored.clientId to stored.clientSecret
            } else {
                discoverOAuthClient()
            }
            val body = buildJsonObject {
                put("client_id", cid)
                put("client_secret", secret)
                put("refresh_token", stored.refreshToken)
                put("grant_type", "refresh_token")
            }.toString().toRequestBody(JSON_MEDIA)

            val req = Request.Builder()
                .url(TOKEN_URL)
                .post(body)
                .header("Content-Type", "application/json")
                .build()

            val (ok, raw) = http.newCall(req).execute().use { resp ->
                resp.isSuccessful to resp.body?.string().orEmpty()
            }
            val obj = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
            val newAccess = obj?.get("access_token")?.jsonPrimitive?.contentOrNull.orEmpty()
            if (!ok || newAccess.isBlank()) {
                val err = obj?.get("error")?.jsonPrimitive?.contentOrNull.orEmpty()
                Log.w(TAG, "Token refresh failed: $err")
                if (err == "invalid_grant") {
                    signOut()
                }
                return@withContext null
            }
            val expiresIn = obj?.get("expires_in")?.jsonPrimitive?.longOrNull ?: 3600L
            val newExpiresAt = System.currentTimeMillis() + expiresIn * 1000L
            val updated = stored.copy(
                accessToken = newAccess,
                expiresAt = newExpiresAt,
                clientId = cid,
                clientSecret = secret
            )
            cachedOAuth = updated
            settingsDataStore.saveOAuth(
                accessToken = newAccess,
                refreshToken = stored.refreshToken,
                expiresAt = newExpiresAt,
                clientId = cid,
                clientSecret = secret,
                profileName = stored.profileName,
                profileHandle = stored.profileHandle,
                profileAvatar = stored.profileAvatar
            )
            _authState.value = _authState.value.copy(
                loaded = true,
                signedIn = true,
                expiresAt = newExpiresAt,
                hasRefreshToken = stored.refreshToken.isNotBlank()
            )
            newAccess
        } catch (e: Exception) {
            Log.w(TAG, "Token refresh exception: ${e.message}")
            stored.accessToken.takeIf { it.isNotBlank() && stored.expiresAt > System.currentTimeMillis() }
        }
    }

    private fun fetchAccountProfile(accessToken: String): YouTubeAccountProfile {
        return try {
            val payload = buildJsonObject {
                put("context", buildJsonObject {
                    put("client", buildJsonObject {
                        put("clientName", "TVHTML5")
                        put("clientVersion", "7.20260311.12.00")
                        put("hl", "en")
                        put("gl", "US")
                    })
                })
            }.toString().toRequestBody(JSON_MEDIA)
            val req = Request.Builder()
                .url(ACCOUNT_MENU_URL)
                .post(payload)
                .header("Authorization", "Bearer $accessToken")
                .header("X-Goog-AuthUser", "0")
                .header("X-YouTube-Client-Name", "7")
                .header("X-YouTube-Client-Version", "7.20260311.12.00")
                .header("User-Agent", TV_UA)
                .build()
            val raw = http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return YouTubeAccountProfile(name = "YouTube Account")
                resp.body?.string().orEmpty()
            }
            val root = json.parseToJsonElement(raw).jsonObject
            var name = ""
            var handle = ""
            var avatar = ""
            fun walk(el: kotlinx.serialization.json.JsonElement?) {
                when (el) {
                    is JsonObject -> {
                        val header = el["activeAccountHeaderRenderer"]?.jsonObject
                        if (header != null) {
                            name = readSimpleText(header["accountName"])
                            handle = readSimpleText(header["channelHandle"])
                            val thumbs = header["accountPhoto"]?.jsonObject?.get("thumbnails")?.jsonArray
                            avatar = thumbs?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
                            return
                        }
                        el.values.forEach { walk(it) }
                    }
                    is JsonArray -> el.forEach { walk(it) }
                    else -> Unit
                }
            }
            walk(root)
            YouTubeAccountProfile(
                name = name.ifBlank { "YouTube Account" },
                handle = handle,
                avatar = avatar
            )
        } catch (e: Exception) {
            Log.w(TAG, "fetchAccountProfile failed: ${e.message}")
            YouTubeAccountProfile(name = "YouTube Account")
        }
    }

    private fun readSimpleText(el: kotlinx.serialization.json.JsonElement?): String {
        val obj = el as? JsonObject ?: return (el as? JsonPrimitive)?.contentOrNull.orEmpty()
        obj["simpleText"]?.jsonPrimitive?.contentOrNull?.let { if (it.isNotBlank()) return it }
        val runs = obj["runs"] as? JsonArray ?: return ""
        return runs.mapNotNull { (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull }.joinToString("")
    }

    suspend fun skipLogin() {
        ensureLoaded()
        cachedOAuth = (cachedOAuth ?: SettingsDataStore.StoredOAuth()).copy(loginSkipped = true)
        settingsDataStore.setLoginSkipped(true)
        _authState.value = _authState.value.copy(loaded = true, skipped = true)
    }

    suspend fun signOut() {
        val token = cachedOAuth?.accessToken.orEmpty()
        if (token.isNotBlank()) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val req = Request.Builder()
                        .url("$REVOKE_URL?token=$token")
                        .post("".toRequestBody(null))
                        .build()
                    http.newCall(req).execute().close()
                }
            }
        }
        cachedOAuth = SettingsDataStore.StoredOAuth(loginSkipped = false)
        settingsDataStore.clearOAuth()
        _authState.value = YouTubeAuthState(
            loaded = true,
            signedIn = false,
            skipped = false,
            profile = null,
            expiresAt = 0L,
            hasRefreshToken = false
        )
    }
}

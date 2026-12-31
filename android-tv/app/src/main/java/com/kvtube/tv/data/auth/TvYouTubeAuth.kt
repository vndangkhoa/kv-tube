package com.kvtube.tv.data.auth

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.kvtube.tv.data.local.tvDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

data class TvAccountProfile(
    val name: String = "",
    val handle: String = "",
    val avatar: String = "",
)

data class TvAuthState(
    val loaded: Boolean = false,
    val signedIn: Boolean = false,
    val skipped: Boolean = false,
    val profile: TvAccountProfile? = null,
    val expiresAt: Long = 0L,
    val hasRefreshToken: Boolean = false,
)

data class TvDeviceChallenge(
    val deviceCode: String,
    val userCode: String,
    val verificationUrl: String,
    val expiresIn: Int,
    val intervalSec: Int,
    val clientId: String,
    val clientSecret: String,
)

sealed class TvPollResult {
    data object Pending : TvPollResult()
    data object SlowDown : TvPollResult()
    data class Expired(val message: String) : TvPollResult()
    data class SignedIn(val profile: TvAccountProfile) : TvPollResult()
}

object TvYouTubeAuth {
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

    private val KEY_ACCESS = stringPreferencesKey("yt_oauth_access")
    private val KEY_REFRESH = stringPreferencesKey("yt_oauth_refresh")
    private val KEY_EXPIRES = longPreferencesKey("yt_oauth_expires")
    private val KEY_CID = stringPreferencesKey("yt_oauth_client_id")
    private val KEY_CSEC = stringPreferencesKey("yt_oauth_client_secret")
    private val KEY_NAME = stringPreferencesKey("yt_oauth_profile_name")
    private val KEY_HANDLE = stringPreferencesKey("yt_oauth_profile_handle")
    private val KEY_AVATAR = stringPreferencesKey("yt_oauth_profile_avatar")
    private val KEY_SKIPPED = booleanPreferencesKey("yt_oauth_skipped")

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val refreshMutex = Mutex()
    private val clientMutex = Mutex()

    @Volatile private var appContext: Context? = null
    @Volatile private var accessToken: String = ""
    @Volatile private var refreshToken: String = ""
    @Volatile private var expiresAt: Long = 0L
    @Volatile private var storedCid: String = ""
    @Volatile private var storedSecret: String = ""
    @Volatile private var profileName: String = ""
    @Volatile private var profileHandle: String = ""
    @Volatile private var profileAvatar: String = ""
    @Volatile private var loginSkipped: Boolean = false

    @Volatile private var discCid: String = ""
    @Volatile private var discSecret: String = ""
    @Volatile private var discTs: Long = 0L

    private val _authState = MutableStateFlow(TvAuthState())
    val authState: StateFlow<TvAuthState> = _authState.asStateFlow()

    suspend fun bootstrap(context: Context) {
        appContext = context.applicationContext
        val prefs = runCatching { context.applicationContext.tvDataStore.data.first() }.getOrNull()
        accessToken = prefs?.get(KEY_ACCESS).orEmpty()
        refreshToken = prefs?.get(KEY_REFRESH).orEmpty()
        expiresAt = prefs?.get(KEY_EXPIRES) ?: 0L
        storedCid = prefs?.get(KEY_CID).orEmpty()
        storedSecret = prefs?.get(KEY_CSEC).orEmpty()
        profileName = prefs?.get(KEY_NAME).orEmpty()
        profileHandle = prefs?.get(KEY_HANDLE).orEmpty()
        profileAvatar = prefs?.get(KEY_AVATAR).orEmpty()
        loginSkipped = prefs?.get(KEY_SKIPPED) == true
        publishState()
    }

    private fun publishState() {
        val signedIn = accessToken.isNotBlank() || refreshToken.isNotBlank()
        _authState.value = TvAuthState(
            loaded = true,
            signedIn = signedIn,
            skipped = loginSkipped,
            profile = if (signedIn) TvAccountProfile(profileName.ifBlank { "YouTube Account" }, profileHandle, profileAvatar) else null,
            expiresAt = expiresAt,
            hasRefreshToken = refreshToken.isNotBlank(),
        )
    }

    private suspend fun discoverClient(): Pair<String, String> = clientMutex.withLock {
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            if (discCid.isNotBlank() && discSecret.isNotBlank() && now - discTs < CLIENT_TTL_MS) {
                return@withContext discCid to discSecret
            }
            var lastErr: Exception? = null
            for (attempt in 0..1) {
                try {
                    val tvReq = Request.Builder().url(YTTV_URL)
                        .header("User-Agent", TV_UA)
                        .header("Referer", YTTV_URL)
                        .header("Accept-Language", "en-US")
                        .build()
                    val html = http.newCall(tvReq).execute().use { r ->
                        if (!r.isSuccessful) throw IllegalStateException("YouTube TV HTTP ${r.code}")
                        r.body?.string().orEmpty()
                    }
                    val scriptPath = TV_SCRIPT_REGEX.find(html)?.groupValues?.getOrNull(1)
                        ?: throw IllegalStateException("Missing TV base-js script")
                    val scriptUrl = if (scriptPath.startsWith("http")) scriptPath else "https://www.youtube.com$scriptPath"
                    val jsReq = Request.Builder().url(scriptUrl)
                        .header("User-Agent", TV_UA)
                        .header("Referer", YTTV_URL)
                        .build()
                    val js = http.newCall(jsReq).execute().use { r ->
                        if (!r.isSuccessful) throw IllegalStateException("TV script HTTP ${r.code}")
                        r.body?.string().orEmpty()
                    }
                    val m = CLIENT_ID_REGEX.find(js) ?: throw IllegalStateException("Missing OAuth clientId")
                    discCid = m.groupValues[1]
                    discSecret = m.groupValues[2]
                    discTs = System.currentTimeMillis()
                    return@withContext discCid to discSecret
                } catch (e: Exception) {
                    lastErr = e
                }
            }
            throw lastErr ?: IllegalStateException("Could not discover YouTube TV OAuth client")
        }
    }

    suspend fun startDeviceLogin(): TvDeviceChallenge = withContext(Dispatchers.IO) {
        val (cid, secret) = discoverClient()
        val payload = JSONObject()
            .put("client_id", cid)
            .put("scope", OAUTH_SCOPE)
            .put("device_id", UUID.randomUUID().toString())
            .put("device_model", "ytlr::")
            .toString()
            .toRequestBody(JSON_MEDIA)

        val req = Request.Builder().url(DEVICE_CODE_URL).post(payload).build()
        val raw = http.newCall(req).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) {
                val j = runCatching { JSONObject(text) }.getOrNull()
                throw IllegalStateException(j?.optString("error_description")?.ifBlank { null } ?: "Device code HTTP ${r.code}")
            }
            text
        }
        val j = JSONObject(raw)
        val deviceCode = j.optString("device_code", "")
        if (deviceCode.isBlank()) throw IllegalStateException("No device_code returned")
        TvDeviceChallenge(
            deviceCode = deviceCode,
            userCode = j.optString("user_code", ""),
            verificationUrl = j.optString("verification_url").ifBlank { j.optString("verification_uri").ifBlank { DEFAULT_VERIFY_URL } },
            expiresIn = j.optInt("expires_in", 1800),
            intervalSec = j.optInt("interval", 5).coerceAtLeast(5),
            clientId = cid,
            clientSecret = secret,
        )
    }

    suspend fun pollDeviceLogin(challenge: TvDeviceChallenge): TvPollResult = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("client_id", challenge.clientId)
            .put("client_secret", challenge.clientSecret)
            .put("code", challenge.deviceCode)
            .put("grant_type", "http://oauth.net/grant_type/device/1.0")
            .toString()
            .toRequestBody(JSON_MEDIA)

        val req = Request.Builder().url(TOKEN_URL).post(payload).build()
        val (ok, code, raw) = http.newCall(req).execute().use { r -> Triple(r.isSuccessful, r.code, r.body?.string().orEmpty()) }
        val j = runCatching { JSONObject(raw) }.getOrNull()
        val tok = j?.optString("access_token", "").orEmpty()
        if (!ok || tok.isBlank()) {
            val err = j?.optString("error", "token_error") ?: "token_error"
            return@withContext when (err) {
                "authorization_pending" -> TvPollResult.Pending
                "slow_down" -> TvPollResult.SlowDown
                else -> TvPollResult.Expired(j?.optString("error_description")?.ifBlank { null } ?: "$err (HTTP $code)")
            }
        }
        val ref = j?.optString("refresh_token", "").orEmpty()
        val expIn = j?.optLong("expires_in", 3600L) ?: 3600L
        val expAt = System.currentTimeMillis() + expIn * 1000L
        val profile = fetchProfile(tok)

        accessToken = tok
        if (ref.isNotBlank()) refreshToken = ref
        expiresAt = expAt
        storedCid = challenge.clientId
        storedSecret = challenge.clientSecret
        profileName = profile.name
        profileHandle = profile.handle
        profileAvatar = profile.avatar
        loginSkipped = false

        persistOAuth()
        publishState()
        TvPollResult.SignedIn(profile)
    }

    suspend fun getValidAccessToken(): String? {
        if (accessToken.isBlank() && refreshToken.isBlank()) return null
        val now = System.currentTimeMillis()
        if (accessToken.isNotBlank() && expiresAt - now > REFRESH_BUFFER_MS) return accessToken
        if (refreshToken.isBlank()) return accessToken.takeIf { it.isNotBlank() && expiresAt > now }
        return refreshMutex.withLock {
            val t = System.currentTimeMillis()
            if (accessToken.isNotBlank() && expiresAt - t > REFRESH_BUFFER_MS) return@withLock accessToken
            refreshTokenNow()
        }
    }

    private suspend fun refreshTokenNow(): String? = withContext(Dispatchers.IO) {
        try {
            val (cid, secret) = if (storedCid.isNotBlank() && storedSecret.isNotBlank()) storedCid to storedSecret else discoverClient()
            val payload = JSONObject()
                .put("client_id", cid)
                .put("client_secret", secret)
                .put("refresh_token", refreshToken)
                .put("grant_type", "refresh_token")
                .toString()
                .toRequestBody(JSON_MEDIA)
            val req = Request.Builder().url(TOKEN_URL).post(payload).build()
            val (ok, raw) = http.newCall(req).execute().use { r -> r.isSuccessful to r.body?.string().orEmpty() }
            val j = runCatching { JSONObject(raw) }.getOrNull()
            val newTok = j?.optString("access_token", "").orEmpty()
            if (!ok || newTok.isBlank()) {
                if (j?.optString("error") == "invalid_grant") signOut()
                return@withContext null
            }
            accessToken = newTok
            expiresAt = System.currentTimeMillis() + (j?.optLong("expires_in", 3600L) ?: 3600L) * 1000L
            storedCid = cid
            storedSecret = secret
            persistOAuth()
            publishState()
            newTok
        } catch (_: Exception) {
            accessToken.takeIf { it.isNotBlank() && expiresAt > System.currentTimeMillis() }
        }
    }

    private fun fetchProfile(tok: String): TvAccountProfile {
        return try {
            val body = JSONObject().put(
                "context",
                JSONObject().put("client", JSONObject().put("clientName", "TVHTML5").put("clientVersion", "7.20260311.12.00").put("hl", "en").put("gl", "US"))
            ).toString().toRequestBody(JSON_MEDIA)
            val req = Request.Builder().url(ACCOUNT_MENU_URL).post(body)
                .header("Authorization", "Bearer $tok")
                .header("X-Goog-AuthUser", "0")
                .header("X-YouTube-Client-Name", "7")
                .header("X-YouTube-Client-Version", "7.20260311.12.00")
                .header("User-Agent", TV_UA)
                .build()
            val raw = http.newCall(req).execute().use { if (!it.isSuccessful) return TvAccountProfile("YouTube Account"); it.body?.string().orEmpty() }
            var name = ""
            var handle = ""
            var avatar = ""
            fun walk(obj: Any?) {
                when (obj) {
                    is JSONObject -> {
                        val h = obj.optJSONObject("activeAccountHeaderRenderer")
                        if (h != null) {
                            name = readJsonText(h.opt("accountName"))
                            handle = readJsonText(h.opt("channelHandle"))
                            val thumbs = h.optJSONObject("accountPhoto")?.optJSONArray("thumbnails")
                            if (thumbs != null && thumbs.length() > 0) {
                                avatar = thumbs.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
                            }
                            return
                        }
                        obj.keys().forEach { walk(obj.opt(it)) }
                    }
                    is JSONArray -> for (i in 0 until obj.length()) walk(obj.opt(i))
                }
            }
            walk(JSONObject(raw))
            TvAccountProfile(name.ifBlank { "YouTube Account" }, handle, avatar)
        } catch (_: Exception) {
            TvAccountProfile("YouTube Account")
        }
    }

    private fun readJsonText(v: Any?): String {
        val o = v as? JSONObject ?: return v as? String ?: ""
        o.optString("simpleText").takeIf { it.isNotBlank() }?.let { return it }
        val runs = o.optJSONArray("runs") ?: return ""
        return buildString {
            for (i in 0 until runs.length()) append(runs.optJSONObject(i)?.optString("text").orEmpty())
        }
    }

    private suspend fun persistOAuth() {
        appContext?.tvDataStore?.edit { p ->
            p[KEY_ACCESS] = accessToken
            if (refreshToken.isNotBlank()) p[KEY_REFRESH] = refreshToken
            p[KEY_EXPIRES] = expiresAt
            if (storedCid.isNotBlank()) p[KEY_CID] = storedCid
            if (storedSecret.isNotBlank()) p[KEY_CSEC] = storedSecret
            p[KEY_NAME] = profileName
            p[KEY_HANDLE] = profileHandle
            p[KEY_AVATAR] = profileAvatar
            p[KEY_SKIPPED] = false
        }
    }

    suspend fun skipLogin() {
        loginSkipped = true
        appContext?.tvDataStore?.edit { it[KEY_SKIPPED] = true }
        publishState()
    }

    suspend fun signOut() {
        val old = accessToken
        if (old.isNotBlank()) {
            withContext(Dispatchers.IO) {
                runCatching {
                    http.newCall(Request.Builder().url("$REVOKE_URL?token=$old").post("".toRequestBody(null)).build()).execute().close()
                }
            }
        }
        accessToken = ""
        refreshToken = ""
        expiresAt = 0L
        storedCid = ""
        storedSecret = ""
        profileName = ""
        profileHandle = ""
        profileAvatar = ""
        loginSkipped = false
        appContext?.tvDataStore?.edit { p ->
            p.remove(KEY_ACCESS); p.remove(KEY_REFRESH); p.remove(KEY_EXPIRES)
            p.remove(KEY_CID); p.remove(KEY_CSEC); p.remove(KEY_NAME)
            p.remove(KEY_HANDLE); p.remove(KEY_AVATAR); p.remove(KEY_SKIPPED)
        }
        publishState()
    }
}

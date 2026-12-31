package com.kvtube.android.data.api

import android.util.Log
import com.kvtube.android.data.auth.YouTubeAuthManager
import com.kvtube.android.data.model.ChannelInfo
import com.kvtube.android.data.model.Comment
import com.kvtube.android.data.model.CommentsPage
import com.kvtube.android.data.model.PlaybackFormat
import com.kvtube.android.data.model.PlaybackInfo
import com.kvtube.android.data.model.QualityTier
import com.kvtube.android.data.model.QualityTiers
import com.kvtube.android.data.model.Subscription
import com.kvtube.android.data.model.VideoData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NpRequest
import org.schabi.newpipe.extractor.downloader.Response as NpResponse
import org.schabi.newpipe.extractor.services.youtube.YoutubeJavaScriptPlayerManager
import org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamExtractor
import java.io.IOException
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

class LoginRequiredException(message: String) : Exception(message)

@Singleton
class YouTubeInnertubeClient @Inject constructor(
    private val authManager: YouTubeAuthManager,
    private val jsDecipherer: YouTubeJsDecipherer,
    private val json: Json,
    baseOkHttp: OkHttpClient
) {
    companion object {
        private const val TAG = "YtInnertube"
        private const val BASE = "https://www.youtube.com/youtubei/v1"
        private const val SUGGEST_URL = "https://suggestqueries-clients6.youtube.com/complete/search"
        private const val VISITOR_TTL_MS = 6L * 60 * 60 * 1000
        private const val STS_TTL_MS = 6L * 60 * 60 * 1000
        private const val VIDEO_CACHE_TTL_MS = 25 * 60 * 1000L
        private const val VIDEOS_TAB_PARAMS = "EgZ2aWRlb3PyBgQKAjoA"

        private const val TVHTML5_UA = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/25.lts.30.1034943-gold (unlike Gecko), Unknown_TV_Unknown_0/Unknown (Unknown, Unknown)"
        private const val TV_DOWNGRADED_UA = "Mozilla/5.0 (DirectFB; Linux x86_64) Cobalt/4.13031-qa (unlike Gecko) Starboard/1"
        private const val TV_BOOTSTRAP_UA = "Mozilla/5.0 (Linux armeabi-v7a; Android 7.1.2; Fire OS 6.0) Cobalt/22.lts.3.306369-gold (unlike Gecko) v8/8.8.278.8-jit gles Starboard/13, Amazon_ATV_mediatek8695_2019/NS6294 (Amazon, AFTMM, Wireless) com.amazon.firetv.youtube/22.3.r2.v66.0"
        private const val VISIONOS_UA = "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15"
        private const val ANDROID_VR_UA = "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
        private const val ANDROID_UA = "com.google.android.youtube/20.10.38 (Linux; U; Android 11) gzip"
        private const val IOS_UA = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
        private const val EXO_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        private const val WEB_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private val STS_REGEX = Regex("""signatureTimestamp:(\d+)""")
        private val JS_URL_REGEX = Regex(""""jsUrl":"([^"]+)"""")

        @Volatile private var newPipeReady = false

        fun isAntiBotReason(reason: String): Boolean {
            if (reason.isBlank()) return false
            return reason.contains("LOGIN_REQUIRED", ignoreCase = true) ||
                reason.contains("not a bot", ignoreCase = true) ||
                reason.contains("Sign in", ignoreCase = true) ||
                reason.contains("Đăng nhập", ignoreCase = true)
        }
    }

    private enum class ClientKind { TVHTML5, TV_DOWNGRADED, WEB, VISIONOS, ANDROID_VR, ANDROID, IOS }

    private val http: OkHttpClient = baseOkHttp.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val probeHttp: OkHttpClient by lazy {
        http.newBuilder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    @Volatile private var cachedVisitorData: String = ""
    @Volatile private var cachedVisitorTs: Long = 0L
    @Volatile private var cachedSts: Int = 0
    @Volatile private var cachedStsTs: Long = 0L

    private data class CachedBundle(val bundle: KVApi.VideoBundle, val ts: Long)
    private val bundleCache = LinkedHashMap<String, CachedBundle>(32, 0.75f, true)

    private fun ensureNewPipe() {
        if (newPipeReady) return
        synchronized(YouTubeInnertubeClient::class.java) {
            if (newPipeReady) return
            runCatching {
                NewPipe.init(object : Downloader() {
                    @Throws(IOException::class)
                    override fun execute(request: NpRequest): NpResponse {
                        val method = request.httpMethod()
                        val data = request.dataToSend()
                        val body = when {
                            data != null -> data.toRequestBody(null)
                            method == "POST" || method == "PUT" || method == "PATCH" -> ByteArray(0).toRequestBody(null)
                            else -> null
                        }
                        val req = Request.Builder()
                            .method(method, body)
                            .url(request.url())
                            .apply {
                                header("User-Agent", WEB_UA)
                                request.headers().forEach { (k, vals) ->
                                    removeHeader(k)
                                    vals.forEach { addHeader(k, it) }
                                }
                            }
                            .build()
                        return http.newCall(req).execute().use { resp ->
                            NpResponse(resp.code, resp.message, resp.headers.toMultimap(), resp.body?.string().orEmpty(), resp.request.url.toString())
                        }
                    }
                })
                newPipeReady = true
            }.onFailure { Log.w(TAG, "NewPipe init warning: ${it.message}") }
        }
    }

    private fun getVisitorData(forceRefresh: Boolean = false): String {
        val now = System.currentTimeMillis()
        if (!forceRefresh && cachedVisitorData.isNotBlank() && now - cachedVisitorTs < VISITOR_TTL_MS) {
            return cachedVisitorData
        }
        return runCatching {
            val body = buildJsonObject {
                putJsonObject("context") {
                    putJsonObject("client") {
                        put("clientName", "WEB")
                        put("clientVersion", "2.20261124.01.00")
                        put("hl", "en")
                    }
                }
            }.toString().toRequestBody(JSON_MEDIA)
            val req = Request.Builder()
                .url("$BASE/visitor_id?prettyPrint=false")
                .post(body)
                .header("User-Agent", WEB_UA)
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use ""
                val raw = resp.body?.string().orEmpty()
                val obj = json.parseToJsonElement(raw).jsonObject
                val vd = obj["responseContext"]?.jsonObject?.get("visitorData")?.jsonPrimitive?.contentOrNull.orEmpty()
                if (vd.isNotBlank()) {
                    cachedVisitorData = vd
                    cachedVisitorTs = now
                }
                vd
            }
        }.getOrDefault(cachedVisitorData)
    }

    private fun getSignatureTimestamp(videoId: String): Int {
        ensureNewPipe()
        val now = System.currentTimeMillis()
        if (cachedSts > 0 && now - cachedStsTs < STS_TTL_MS) return cachedSts
        val fromNp = runCatching { YoutubeJavaScriptPlayerManager.getSignatureTimestamp(videoId) }.getOrDefault(0)
        if (fromNp > 0) {
            cachedSts = fromNp
            cachedStsTs = now
            return fromNp
        }
        return runCatching {
            val tvReq = Request.Builder()
                .url("https://www.youtube.com/tv")
                .header("User-Agent", TV_BOOTSTRAP_UA)
                .header("Accept-Language", "en-US")
                .build()
            val html = http.newCall(tvReq).execute().use { it.body?.string().orEmpty() }
            val jsPath = JS_URL_REGEX.find(html)?.groupValues?.getOrNull(1) ?: return@runCatching 0
            val jsReq = Request.Builder()
                .url(if (jsPath.startsWith("http")) jsPath else "https://www.youtube.com$jsPath")
                .header("User-Agent", TV_BOOTSTRAP_UA)
                .build()
            val js = http.newCall(jsReq).execute().use { it.body?.string().orEmpty() }
            val sts = STS_REGEX.find(js)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            if (sts > 0) {
                cachedSts = sts
                cachedStsTs = now
            }
            sts
        }.getOrDefault(0)
    }

    private fun postInnertube(
        endpoint: String,
        extraPayload: Map<String, JsonElement>,
        clientKind: ClientKind,
        accessToken: String? = null,
        visitorData: String = "",
        region: String = "VN",
        hl: String = "en"
    ): JsonObject? {
        val cleanRegion = if (region.matches(Regex("^[A-Za-z]{2}$"))) region.uppercase() else "US"
        val cleanHl = if (hl.matches(Regex("^[a-zA-Z]{2}(-[a-zA-Z]{2})?$"))) hl else "en"

        val clientObj = buildJsonObject {
            when (clientKind) {
                ClientKind.TVHTML5 -> {
                    put("clientName", "TVHTML5")
                    put("clientVersion", "7.20260311.12.00")
                    put("clientScreen", "WATCH")
                    put("hl", cleanHl); put("gl", cleanRegion)
                }
                ClientKind.TV_DOWNGRADED -> {
                    put("clientName", "TVHTML5")
                    put("clientVersion", "5.20260707")
                    put("clientScreen", "WATCH")
                    put("userAgent", TV_DOWNGRADED_UA)
                    put("acceptLanguage", cleanHl)
                    put("acceptRegion", cleanRegion)
                    put("utcOffsetMinutes", "0")
                }
                ClientKind.WEB -> {
                    put("clientName", "WEB")
                    put("clientVersion", "2.20261124.01.00")
                    put("hl", cleanHl); put("gl", cleanRegion)
                }
                ClientKind.VISIONOS -> {
                    put("clientName", "VISIONOS")
                    put("clientVersion", "1.02")
                    put("deviceMake", "Apple")
                    put("deviceModel", "RealityDevice17,1")
                    put("osName", "visionOS")
                    put("osVersion", "26.5.23O471")
                    put("userAgent", VISIONOS_UA)
                    put("hl", cleanHl); put("gl", cleanRegion)
                }
                ClientKind.ANDROID_VR -> {
                    put("clientName", "ANDROID_VR")
                    put("clientVersion", "1.65.10")
                    put("deviceMake", "Oculus")
                    put("deviceModel", "Quest 3")
                    put("androidSdkVersion", 32)
                    put("osName", "Android")
                    put("osVersion", "12L")
                    put("hl", cleanHl); put("gl", cleanRegion)
                }
                ClientKind.ANDROID -> {
                    put("clientName", "ANDROID")
                    put("clientVersion", "20.10.38")
                    put("androidSdkVersion", 30)
                    put("osName", "Android")
                    put("osVersion", "11")
                    put("hl", cleanHl); put("gl", cleanRegion)
                }
                ClientKind.IOS -> {
                    put("clientName", "IOS")
                    put("clientVersion", "20.10.4")
                    put("deviceMake", "Apple")
                    put("deviceModel", "iPhone16,2")
                    put("osName", "iPhone")
                    put("osVersion", "18.3.2.22D82")
                    put("hl", cleanHl); put("gl", cleanRegion)
                }
            }
            if (visitorData.isNotBlank()) put("visitorData", visitorData)
        }

        val body = buildJsonObject {
            putJsonObject("context") {
                put("client", clientObj)
                putJsonObject("user") {
                    put("enableSafetyMode", false)
                    put("lockedSafetyMode", false)
                }
            }
            extraPayload.forEach { (k, v) -> put(k, v) }
        }.toString().toRequestBody(JSON_MEDIA)

        val rb = Request.Builder()
            .url("$BASE/$endpoint?prettyPrint=false")
            .post(body)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")

        when (clientKind) {
            ClientKind.TVHTML5 -> rb.header("User-Agent", TVHTML5_UA).header("X-YouTube-Client-Name", "7").header("X-YouTube-Client-Version", "7.20260311.12.00").header("Origin", "https://www.youtube.com").header("Referer", "https://www.youtube.com/tv")
            ClientKind.TV_DOWNGRADED -> rb.header("User-Agent", TV_DOWNGRADED_UA).header("X-YouTube-Client-Name", "7").header("X-YouTube-Client-Version", "5.20260707").header("Origin", "https://www.youtube.com").header("Referer", "https://www.youtube.com/tv")
            ClientKind.WEB -> rb.header("User-Agent", WEB_UA).header("X-YouTube-Client-Name", "1").header("X-YouTube-Client-Version", "2.20261124.01.00").header("Origin", "https://www.youtube.com").header("Referer", "https://www.youtube.com/")
            ClientKind.VISIONOS -> rb.header("User-Agent", VISIONOS_UA).header("X-YouTube-Client-Name", "101").header("X-YouTube-Client-Version", "1.02")
            ClientKind.ANDROID_VR -> rb.header("User-Agent", ANDROID_VR_UA).header("X-YouTube-Client-Name", "28").header("X-YouTube-Client-Version", "1.65.10")
            ClientKind.ANDROID -> rb.header("User-Agent", ANDROID_UA).header("X-YouTube-Client-Name", "3").header("X-YouTube-Client-Version", "20.10.38")
            ClientKind.IOS -> rb.header("User-Agent", IOS_UA).header("X-YouTube-Client-Name", "5").header("X-YouTube-Client-Version", "20.10.4")
        }
        if (visitorData.isNotBlank()) rb.header("X-Goog-Visitor-Id", visitorData)
        if (!accessToken.isNullOrBlank()) {
            rb.header("Authorization", "Bearer $accessToken")
            if (clientKind == ClientKind.TVHTML5 || clientKind == ClientKind.TV_DOWNGRADED) {
                rb.header("X-Goog-AuthUser", "0")
            }
        }
        return runCatching {
            http.newCall(rb.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val text = resp.body?.string().orEmpty()
                if (text.isBlank()) return@use null
                json.parseToJsonElement(text).jsonObject
            }
        }.getOrNull()
    }

    private fun decipherFormatUrl(videoId: String, fmt: JsonObject): String {
        val rawUrl = fmt["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if (rawUrl.isNotBlank()) {
            return runCatching {
                YoutubeJavaScriptPlayerManager.getUrlWithThrottlingParameterDeobfuscated(videoId, rawUrl)
            }.getOrDefault(rawUrl)
        }
        val cipher = fmt["signatureCipher"]?.jsonPrimitive?.contentOrNull
            ?: fmt["cipher"]?.jsonPrimitive?.contentOrNull
            ?: return ""
        val params = parseQuery(cipher)
        val baseUrl = params["url"].orEmpty()
        val s = params["s"].orEmpty()
        val sp = params["sp"].orEmpty().ifBlank { "sig" }
        if (baseUrl.isBlank() || s.isBlank()) return ""
        return runCatching {
            val sig = YoutubeJavaScriptPlayerManager.deobfuscateSignature(videoId, s)
            val sep = if (baseUrl.contains("?")) "&" else "?"
            val signed = "$baseUrl$sep$sp=${URLEncoder.encode(sig, "UTF-8")}"
            YoutubeJavaScriptPlayerManager.getUrlWithThrottlingParameterDeobfuscated(videoId, signed)
        }.getOrDefault("")
    }

    private fun parseQuery(q: String): Map<String, String> = buildMap {
        q.split("&").forEach { part ->
            val idx = part.indexOf('=')
            if (idx > 0) {
                val k = URLDecoder.decode(part.substring(0, idx), "UTF-8")
                val v = URLDecoder.decode(part.substring(idx + 1), "UTF-8")
                put(k, v)
            }
        }
    }

    suspend fun getVideoBundle(videoId: String, relatedLimit: Int = 15, region: String = "VN"): KVApi.VideoBundle =
        withContext(Dispatchers.IO) {
            val id = videoId.trim()
            val token = authManager.getValidAccessToken()
            val cacheKey = "$id|${if (token != null) "auth" else "anon"}|$region"
            synchronized(bundleCache) {
                val hit = bundleCache[cacheKey]
                if (hit != null && System.currentTimeMillis() - hit.ts < VIDEO_CACHE_TTL_MS) {
                    return@withContext hit.bundle
                }
            }

            ensureNewPipe()
            val vd = getVisitorData()
            val (nextJson, playerResult) = coroutineScope {
                val nextDef = async {
                    postInnertube(
                        "next",
                        mapOf("videoId" to JsonPrimitive(id)),
                        ClientKind.WEB,
                        null,
                        vd,
                        region
                    )
                }
                val playerDef = async {
                    resolvePlayerFormats(id, token, vd, region)
                }
                nextDef.await() to playerDef.await()
            }

            val nextMeta = extractNextMetadata(id, nextJson)
            val related = extractRelatedVideos(nextJson, id).take(relatedLimit)
            val (playerJson, playbackInfo, antiBotReason) = playerResult

            val details = playerJson?.get("videoDetails")?.jsonObject
            val title = details?.get("title")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: nextMeta.title
            val author = details?.get("author")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: nextMeta.author
            val channelId = details?.get("channelId")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: nextMeta.channelId
            val desc = details?.get("shortDescription")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: nextMeta.description
            val viewCount = details?.get("viewCount")?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                ?: nextMeta.viewCount
            val lengthSec = details?.get("lengthSeconds")?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                ?: nextMeta.durationSeconds

            if (playbackInfo.videoFormats.isEmpty() && antiBotReason != null) {
                throw LoginRequiredException(antiBotReason)
            }

            val video = VideoData(
                id = id,
                title = title,
                description = desc,
                duration = formatSeconds(lengthSec),
                durationSeconds = lengthSec,
                viewCount = viewCount,
                views = nextMeta.viewsText,
                published = nextMeta.publishedText,
                thumbnail = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                uploader = author,
                uploaderId = channelId,
                channelId = channelId,
                channelTitle = author,
                channelThumbnail = nextMeta.channelAvatar,
                isLive = details?.get("isLiveContent")?.jsonPrimitive?.booleanOrNull == true
            )

            val bundle = KVApi.VideoBundle(
                video = video,
                relatedVideos = related,
                playbackInfo = playbackInfo.copy(title = title.ifBlank { playbackInfo.title }, duration = lengthSec.toDouble())
            )
            if (playbackInfo.videoFormats.isNotEmpty()) {
                synchronized(bundleCache) {
                    bundleCache[cacheKey] = CachedBundle(bundle, System.currentTimeMillis())
                    if (bundleCache.size > 40) {
                        val first = bundleCache.keys.firstOrNull()
                        if (first != null) bundleCache.remove(first)
                    }
                }
            }
            bundle
        }

    private fun probeStreamPlayable(url: String, userAgent: String): Boolean {
        if (url.isBlank()) return false
        return try {
            val req = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", userAgent.ifBlank { EXO_UA })
                .header("Range", "bytes=0-0")
                .build()
            probeHttp.newCall(req).execute().use { resp ->
                when (resp.code) {
                    in 200..299, 302 -> true
                    403, 404, 410 -> {
                        Log.w(TAG, "Stream probe failed HTTP ${resp.code}")
                        false
                    }
                    else -> true
                }
            }
        } catch (e: Exception) {
            // Do not discard valid streams on transient probe timeouts/network blips.
            Log.w(TAG, "Stream probe transient error: ${e.message}")
            true
        }
    }

    private fun extractQueryParam(url: String, name: String): String {
        val qIdx = url.indexOf('?')
        if (qIdx < 0) return ""
        return url.substring(qIdx + 1)
            .split("&")
            .firstOrNull { it.startsWith("$name=") }
            ?.substringAfter("=")
            ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
            .orEmpty()
    }

    private fun replaceQueryParam(url: String, name: String, value: String): String {
        val encoded = URLEncoder.encode(value, "UTF-8")
        val regex = Regex("([?&])$name=[^&]*")
        return if (regex.containsMatchIn(url)) {
            url.replace(regex, "$1$name=$encoded")
        } else {
            val sep = if (url.contains("?")) "&" else "?"
            "$url$sep$name=$encoded"
        }
    }

    private fun codecScore(codecs: String): Int {
        val c = codecs.lowercase()
        return when {
            c.contains("avc1") || c.contains("h264") -> 3
            c.contains("vp9") || c.contains("vp09") -> 2
            c.contains("av01") || c.contains("av1") -> 1
            else -> 0
        }
    }

    private fun isDubbedAudio(f: JsonObject): Boolean {
        val at = f["audioTrack"]?.jsonObject ?: return false
        val name = "${at["displayName"]?.jsonPrimitive?.contentOrNull.orEmpty()} ${at["id"]?.jsonPrimitive?.contentOrNull.orEmpty()}".lowercase()
        return name.contains("dubbed") || name.contains("descriptive")
    }

    private suspend fun resolvePlayerFormats(
        videoId: String,
        accessToken: String?,
        visitorData: String,
        region: String
    ): Triple<JsonObject?, PlaybackInfo, String?> {
        val attempts = mutableListOf<Pair<ClientKind, Boolean>>()
        if (!accessToken.isNullOrBlank()) {
            attempts.add(ClientKind.TV_DOWNGRADED to true)
        }
        attempts.add(ClientKind.ANDROID to false)
        attempts.add(ClientKind.VISIONOS to false)
        attempts.add(ClientKind.IOS to false)
        attempts.add(ClientKind.TV_DOWNGRADED to false)

        var antiBotReason: String? = null
        var bestJson: JsonObject? = null
        var cachedPlayerSts: Int? = null

        for ((client, useAuth) in attempts) {
            val payload = mutableMapOf<String, JsonElement>(
                "videoId" to JsonPrimitive(videoId),
                "contentCheckOk" to JsonPrimitive(true),
                "racyCheckOk" to JsonPrimitive(true)
            )
            if (client == ClientKind.TV_DOWNGRADED) {
                val sts = cachedPlayerSts ?: run {
                    val fetched = jsDecipherer.getSignatureTimestamp().takeIf { it > 0 }
                        ?: getSignatureTimestamp(videoId)
                    cachedPlayerSts = fetched
                    fetched
                }
                if (sts > 0) {
                    payload["playbackContext"] = buildJsonObject {
                        putJsonObject("contentPlaybackContext") {
                            put("html5Preference", "HTML5_PREF_WANTS")
                            put("lactMilliseconds", 60000)
                            put("isInlinePlaybackNoAd", true)
                            put("signatureTimestamp", sts)
                        }
                        putJsonObject("devicePlaybackCapabilities") {
                            put("supportsVp9Encoding", true)
                            put("supportXhr", false)
                        }
                    }
                }
            }
            val resp = postInnertube("player", payload, client, if (useAuth) accessToken else null, visitorData, region)
                ?: continue
            val ps = resp["playabilityStatus"]?.jsonObject
            val status = ps?.get("status")?.jsonPrimitive?.contentOrNull.orEmpty()
            val reason = ps?.get("reason")?.jsonPrimitive?.contentOrNull.orEmpty()
            if (status != "OK") {
                if (status == "LOGIN_REQUIRED" || isAntiBotReason(reason)) {
                    antiBotReason = reason.ifBlank { "Sign in to confirm you're not a bot" }
                }
                if (bestJson == null && resp["videoDetails"] != null) bestJson = resp
                continue
            }
            val info = parseStreamingData(videoId, resp, client)
            if (info.videoFormats.isNotEmpty()) {
                val candidateUrl = QualityTiers.resolve(QualityTier.AUTO, info)?.first?.url
                    ?: info.videoFormats.first().url
                if (probeStreamPlayable(candidateUrl, info.userAgent)) {
                    Log.i(TAG, "Resolved $videoId via $client (auth=$useAuth, fmts=${info.videoFormats.size})")
                    return Triple(resp, info, null)
                }
                Log.w(TAG, "Client $client (auth=$useAuth) returned unplayable stream for $videoId, trying next")
            }
            bestJson = bestJson ?: resp
        }

        // Fallback: NewPipeExtractor direct stream extraction
        val npInfo = runCatching {
            val ex = ServiceList.YouTube.getStreamExtractor("https://www.youtube.com/watch?v=$videoId") as? YoutubeStreamExtractor
                ?: return@runCatching null
            ex.fetchPage()
            val formats = mutableListOf<PlaybackFormat>()
            ex.videoStreams.forEach { vs ->
                val url = vs.content.orEmpty()
                if (url.isNotBlank()) {
                    formats.add(
                        PlaybackFormat(
                            formatId = vs.itag.toString(),
                            height = vs.height,
                            width = vs.width,
                            vcodec = vs.format?.mimeType.orEmpty(),
                            ext = vs.format?.suffix ?: "mp4",
                            fps = vs.fps,
                            url = url,
                            hasAudio = !vs.isVideoOnly
                        )
                    )
                }
            }
            val audio = ex.audioStreams.maxByOrNull { it.averageBitrate }?.let { a ->
                PlaybackFormat(
                    formatId = a.itag.toString(),
                    acodec = a.format?.mimeType.orEmpty(),
                    ext = a.format?.suffix ?: "m4a",
                    bandwidth = a.averageBitrate * 1000,
                    url = a.content.orEmpty(),
                    hasAudio = true
                )
            }
            if (formats.isEmpty()) null else PlaybackInfo(title = ex.name.orEmpty(), duration = ex.length.toDouble(), videoFormats = formats, audioFormat = audio)
        }.onFailure { e ->
            val msg = e.message.orEmpty()
            if (isAntiBotReason(msg)) antiBotReason = msg
        }.getOrNull()

        if (npInfo != null && npInfo.videoFormats.isNotEmpty()) {
            return Triple(bestJson, npInfo, null)
        }
        return Triple(bestJson, PlaybackInfo(), antiBotReason)
    }

    private suspend fun parseStreamingData(videoId: String, root: JsonObject, clientKind: ClientKind): PlaybackInfo {
        val sd = root["streamingData"]?.jsonObject ?: return PlaybackInfo()
        data class RawEntry(
            val obj: JsonObject,
            val forceHasAudio: Boolean,
            val baseUrl: String,
            val s: String,
            val sp: String,
            val n: String,
            val needsCipher: Boolean,
            val needsDecipher: Boolean
        )

        val entries = mutableListOf<RawEntry>()
        fun collect(f: JsonObject, forceHasAudio: Boolean) {
            val rawUrl = f["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (rawUrl.isNotBlank()) {
                val hasN = rawUrl.contains("&n=") || rawUrl.contains("?n=")
                val nVal = if (hasN) extractQueryParam(rawUrl, "n") else ""
                entries.add(RawEntry(f, forceHasAudio, rawUrl, "", "sig", nVal, needsCipher = false, needsDecipher = nVal.isNotBlank()))
                return
            }
            val cipher = f["signatureCipher"]?.jsonPrimitive?.contentOrNull
                ?: f["cipher"]?.jsonPrimitive?.contentOrNull
                ?: return
            val params = parseQuery(cipher)
            val baseUrl = params["url"].orEmpty()
            val s = params["s"].orEmpty()
            val sp = params["sp"].orEmpty().ifBlank { "sig" }
            if (baseUrl.isBlank() || s.isBlank()) return
            val nVal = extractQueryParam(baseUrl, "n")
            entries.add(RawEntry(f, forceHasAudio, baseUrl, s, sp, nVal, needsCipher = true, needsDecipher = true))
        }

        sd["formats"]?.jsonArray?.forEach { (it as? JsonObject)?.let { f -> collect(f, true) } }
        sd["adaptiveFormats"]?.jsonArray?.forEach { (it as? JsonObject)?.let { f -> collect(f, false) } }

        val toDecipherIndices = entries.mapIndexedNotNull { idx, e -> if (e.needsDecipher) idx else null }
        val batchResults = if (toDecipherIndices.isNotEmpty()) {
            jsDecipherer.decipherBatch(
                toDecipherIndices.map { i ->
                    val e = entries[i]
                    CipherRequest(url = e.baseUrl, s = e.s, sp = e.sp, n = e.n)
                }
            )
        } else {
            emptyList()
        }
        val decipherMap = mutableMapOf<Int, CipherResult>()
        toDecipherIndices.forEachIndexed { pos, entryIdx ->
            batchResults.getOrNull(pos)?.let { decipherMap[entryIdx] = it }
        }

        val videoFormats = mutableListOf<PlaybackFormat>()
        val audioCandidates = mutableListOf<Pair<PlaybackFormat, Boolean>>() // format to isDubbed

        entries.forEachIndexed { idx, e ->
            val f = e.obj
            val finalUrl = if (!e.needsDecipher) {
                e.baseUrl
            } else {
                val res = decipherMap[idx]
                var u = e.baseUrl
                var ok = true
                if (e.needsCipher) {
                    val sig = res?.sig?.takeIf { it.isNotBlank() }
                        ?: runCatching { YoutubeJavaScriptPlayerManager.deobfuscateSignature(videoId, e.s) }.getOrDefault("")
                    if (sig.isBlank()) {
                        ok = false
                    } else {
                        u = replaceQueryParam(u, e.sp, sig)
                    }
                }
                if (ok && e.n.isNotBlank()) {
                    val nOut = res?.n?.takeIf { it.isNotBlank() }
                    u = if (nOut != null) {
                        replaceQueryParam(u, "n", nOut)
                    } else {
                        runCatching {
                            YoutubeJavaScriptPlayerManager.getUrlWithThrottlingParameterDeobfuscated(videoId, u)
                        }.getOrDefault(u)
                    }
                }
                if (ok) u else ""
            }
            if (finalUrl.isBlank()) return@forEachIndexed

            val mime = f["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val itag = f["itag"]?.jsonPrimitive?.intOrNull?.toString().orEmpty()
            val width = f["width"]?.jsonPrimitive?.intOrNull ?: 0
            val height = f["height"]?.jsonPrimitive?.intOrNull ?: 0
            val fps = f["fps"]?.jsonPrimitive?.intOrNull ?: 0
            val bitrate = f["bitrate"]?.jsonPrimitive?.intOrNull ?: 0
            val clen = f["contentLength"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
            val ext = mime.substringAfter("/").substringBefore(";").ifBlank { "mp4" }
            val codecs = mime.substringAfter("codecs=\"", "").substringBefore("\"")
            val isAudio = mime.startsWith("audio/") && !e.forceHasAudio

            val pf = PlaybackFormat(
                formatId = itag,
                height = height,
                width = width,
                vcodec = if (isAudio) "" else codecs,
                acodec = if (isAudio || e.forceHasAudio) codecs else "",
                ext = ext,
                bandwidth = bitrate,
                fps = fps,
                filesize = clen,
                url = finalUrl,
                hasAudio = e.forceHasAudio || isAudio
            )
            if (isAudio) {
                audioCandidates.add(pf to isDubbedAudio(f))
            } else {
                videoFormats.add(pf)
            }
        }

        val nonDubbed = audioCandidates.filter { !it.second }.map { it.first }
        val usableAudio = if (nonDubbed.isNotEmpty()) nonDubbed else audioCandidates.map { it.first }
        val bestAudio = usableAudio.maxByOrNull { pf ->
            // Prefer AAC (m4a / itag 140) for broadest Android ExoPlayer compatibility
            (if (pf.ext == "mp4" || pf.formatId == "140") 10_000_000L else 0L) + pf.bandwidth
        }

        val sortedVideos = videoFormats.sortedWith(
            compareByDescending<PlaybackFormat> { it.height }
                .thenByDescending { it.hasAudio }
                .thenByDescending { codecScore(it.vcodec) }
                .thenByDescending { it.bandwidth }
        )
        return PlaybackInfo(
            title = root["videoDetails"]?.jsonObject?.get("title")?.jsonPrimitive?.contentOrNull.orEmpty(),
            duration = root["videoDetails"]?.jsonObject?.get("lengthSeconds")?.jsonPrimitive?.contentOrNull?.toDoubleOrNull() ?: 0.0,
            videoFormats = sortedVideos,
            audioFormat = bestAudio,
            userAgent = if (clientKind == ClientKind.TV_DOWNGRADED) TV_DOWNGRADED_UA else ""
        )
    }

    suspend fun getHomeFeed(region: String = "VN", limit: Int = 30): List<VideoData> = withContext(Dispatchers.IO) {
        val token = authManager.getValidAccessToken()
        val vd = getVisitorData()
        val reg = if (region.equals("GLOBAL", true) || region.isBlank()) "US" else region.uppercase()
        val hl = if (reg == "VN") "vi" else "en"

        if (!token.isNullOrBlank()) {
            val authJson = postInnertube("browse", mapOf("browseId" to JsonPrimitive("FEwhat_to_watch")), ClientKind.TVHTML5, token, vd, reg, hl)
            val vids = extractVideosRecursive(authJson).take(limit)
            if (vids.isNotEmpty()) return@withContext vids
        }
        val trendJson = postInnertube("browse", mapOf("browseId" to JsonPrimitive("FEtrending")), ClientKind.WEB, null, vd, reg, hl)
        val trendVids = extractVideosRecursive(trendJson).take(limit)
        if (trendVids.isNotEmpty()) return@withContext trendVids

        val q = if (reg == "VN") "tin tuc am nhac viet nam moi nhat" else "trending videos"
        search(q, region = reg, limit = limit)
    }

    suspend fun search(query: String, region: String = "VN", limit: Int = 30, sortBy: String = "relevance"): List<VideoData> =
        withContext(Dispatchers.IO) {
            val reg = if (region.equals("GLOBAL", true) || region.isBlank()) "US" else region.uppercase()
            val hl = if (reg == "VN") "vi" else "en"
            val payload = mutableMapOf<String, JsonElement>("query" to JsonPrimitive(query))
            when (sortBy.lowercase()) {
                "upload_date", "date" -> payload["params"] = JsonPrimitive("CAI%3D")
                "view_count" -> payload["params"] = JsonPrimitive("CAM%3D")
                "rating" -> payload["params"] = JsonPrimitive("CAE%3D")
            }
            val res = postInnertube("search", payload, ClientKind.WEB, null, getVisitorData(), reg, hl)
            extractVideosRecursive(res).take(limit)
        }

    suspend fun getShortsFeed(region: String = "VN", limit: Int = 20): List<VideoData> = withContext(Dispatchers.IO) {
        val reg = if (region.equals("GLOBAL", true) || region.isBlank()) "US" else region.uppercase()
        val q = if (reg == "VN") "#shorts viet nam" else "#shorts"
        search(q, region = reg, limit = limit).map { it.copy(isShort = true) }
    }

    suspend fun getSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        runCatching {
            val url = "$SUGGEST_URL?client=youtube&ds=yt&q=${URLEncoder.encode(query, "UTF-8")}"
            val req = Request.Builder().url(url).header("User-Agent", WEB_UA).build()
            val raw = http.newCall(req).execute().use { it.body?.string().orEmpty() }
            val start = raw.indexOf('(')
            val end = raw.lastIndexOf(')')
            val jsonStr = if (start >= 0 && end > start) raw.substring(start + 1, end) else raw
            val arr = json.parseToJsonElement(jsonStr).jsonArray
            arr.getOrNull(1)?.jsonArray?.mapNotNull { it.jsonArray.getOrNull(0)?.jsonPrimitive?.contentOrNull }.orEmpty()
        }.getOrDefault(emptyList())
    }

    suspend fun getChannelWithVideos(channelId: String, limit: Int = 40): Pair<ChannelInfo?, List<VideoData>> =
        withContext(Dispatchers.IO) {
            val vd = getVisitorData()
            val (infoJson, vidsJson) = coroutineScope {
                val infoDef = async { postInnertube("browse", mapOf("browseId" to JsonPrimitive(channelId)), ClientKind.WEB, null, vd) }
                val vidsDef = async {
                    postInnertube(
                        "browse",
                        mapOf("browseId" to JsonPrimitive(channelId), "params" to JsonPrimitive(VIDEOS_TAB_PARAMS)),
                        ClientKind.WEB,
                        null,
                        vd
                    )
                }
                infoDef.await() to vidsDef.await()
            }
            val meta = infoJson?.get("metadata")?.jsonObject?.get("channelMetadataRenderer")?.jsonObject
            val info = meta?.let {
                val thumbs = it["avatar"]?.jsonObject?.get("thumbnails")?.jsonArray
                val avatar = thumbs?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
                ChannelInfo(
                    id = it["externalId"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { channelId },
                    title = it["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    description = it["description"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    avatar = avatar,
                    avatarUrl = avatar
                )
            }
            val videos = extractVideosRecursive(vidsJson ?: infoJson).take(limit)
            info to videos
        }

    suspend fun getSubscriptions(): List<Subscription> = withContext(Dispatchers.IO) {
        val token = authManager.getValidAccessToken() ?: return@withContext emptyList()
        val res = postInnertube("browse", mapOf("browseId" to JsonPrimitive("FEchannels")), ClientKind.TVHTML5, token, getVisitorData())
        val out = LinkedHashMap<String, Subscription>()
        fun walk(el: JsonElement?) {
            when (el) {
                is JsonObject -> {
                    val c = el["gridChannelRenderer"]?.jsonObject ?: el["channelRenderer"]?.jsonObject
                    if (c != null) {
                        val cid = c["channelId"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val title = readText(c["title"])
                        val avatar = c["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
                        if (cid.isNotBlank() && title.isNotBlank()) {
                            out.putIfAbsent(cid, Subscription(channelId = cid, channelName = title, channelAvatar = normalizeThumb(avatar)))
                        }
                    }
                    el.values.forEach { walk(it) }
                }
                is JsonArray -> el.forEach { walk(it) }
                else -> Unit
            }
        }
        walk(res)
        out.values.toList()
    }

    suspend fun getSubscriptionFeed(limit: Int = 40): List<VideoData> = withContext(Dispatchers.IO) {
        val token = authManager.getValidAccessToken() ?: return@withContext emptyList()
        val res = postInnertube("browse", mapOf("browseId" to JsonPrimitive("FEsubscriptions")), ClientKind.TVHTML5, token, getVisitorData())
        extractVideosRecursive(res).take(limit)
    }

    suspend fun getCommentsPage(videoId: String, continuation: String? = null): CommentsPage = withContext(Dispatchers.IO) {
        val payload = if (!continuation.isNullOrBlank()) {
            mapOf("continuation" to JsonPrimitive(continuation))
        } else {
            val next = postInnertube("next", mapOf("videoId" to JsonPrimitive(videoId)), ClientKind.WEB, null, getVisitorData())
            val tok = findCommentsContinuation(next) ?: return@withContext CommentsPage(emptyList(), null, null)
            mapOf("continuation" to JsonPrimitive(tok))
        }
        val res = postInnertube("next", payload, ClientKind.WEB, null, getVisitorData())
        val comments = mutableListOf<Comment>()
        val seenIds = HashSet<String>()
        var nextCont: String? = null
        fun walk(el: JsonElement?) {
            when (el) {
                is JsonObject -> {
                    val cep = el["commentEntityPayload"]?.jsonObject
                    if (cep != null) {
                        val props = cep["properties"]?.jsonObject
                        val auth = cep["author"]?.jsonObject
                        val tb = cep["toolbar"]?.jsonObject
                        val id = props?.get("commentId")?.jsonPrimitive?.contentOrNull.orEmpty()
                        val text = props?.get("content")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull.orEmpty()
                        if (text.isNotBlank() && (id.isBlank() || seenIds.add(id))) {
                            val author = auth?.get("displayName")?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "User" }
                            val authorId = auth?.get("channelId")?.jsonPrimitive?.contentOrNull.orEmpty()
                            val avatar = auth?.get("avatarThumbnailUrl")?.jsonPrimitive?.contentOrNull.orEmpty()
                            val time = props?.get("publishedTime")?.jsonPrimitive?.contentOrNull.orEmpty()
                            val likes = parseCount(
                                tb?.get("likeCountNotliked")?.jsonPrimitive?.contentOrNull
                                    ?: tb?.get("likeCountLiked")?.jsonPrimitive?.contentOrNull.orEmpty()
                            )
                            comments.add(
                                Comment(
                                    id = id,
                                    text = text,
                                    author = author,
                                    authorId = authorId,
                                    authorThumbnail = normalizeThumb(avatar),
                                    likes = likes,
                                    timestamp = time,
                                    published = time
                                )
                            )
                        }
                    }
                    val cr = el["commentRenderer"]?.jsonObject
                    if (cr != null) {
                        val id = cr["commentId"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val author = readText(cr["authorText"])
                        val text = readText(cr["contentText"])
                        val avatar = cr["authorThumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
                        val time = readText(cr["publishedTimeText"])
                        val authorId = cr["authorEndpoint"]?.jsonObject?.get("browseEndpoint")?.jsonObject?.get("browseId")?.jsonPrimitive?.contentOrNull.orEmpty()
                        val likes = parseCount(readText(cr["voteCount"]))
                        if (text.isNotBlank() && (id.isBlank() || seenIds.add(id))) {
                            comments.add(
                                Comment(
                                    id = id,
                                    text = text,
                                    author = author.ifBlank { "User" },
                                    authorId = authorId,
                                    authorThumbnail = normalizeThumb(avatar),
                                    likes = likes,
                                    timestamp = time,
                                    published = time
                                )
                            )
                        }
                    }
                    val cont = el["continuationCommand"]?.jsonObject?.get("token")?.jsonPrimitive?.contentOrNull
                    if (cont != null && nextCont == null) nextCont = cont
                    el.values.forEach { walk(it) }
                }
                is JsonArray -> el.forEach { walk(it) }
                else -> Unit
            }
        }
        walk(res)
        CommentsPage(comments = comments, continuation = nextCont, commentCount = comments.size)
    }

    private fun parseCount(raw: String): Int {
        val s = raw.replace("\u00a0", " ").trim()
        if (s.isBlank()) return 0
        val m = Regex("""([\d.,]+)\s*([KkMmBbNn])""").find(s)
        if (m != null) {
            var num = m.groupValues[1]
            if (num.contains(",") && !num.contains(".")) num = num.replace(",", ".")
            else num = num.replace(",", "")
            val base = num.toDoubleOrNull() ?: return 0
            val mult = when (m.groupValues[2].lowercase()) {
                "k", "n" -> 1_000.0
                "m" -> 1_000_000.0
                "b" -> 1_000_000_000.0
                else -> 1.0
            }
            return (base * mult).toInt()
        }
        return s.filter { it.isDigit() }.toIntOrNull() ?: 0
    }

    private fun findCommentsContinuation(root: JsonObject?): String? {
        var found: String? = null
        fun walk(el: JsonElement?) {
            if (found != null) return
            when (el) {
                is JsonObject -> {
                    val sec = el["itemSectionRenderer"]?.jsonObject
                    if (sec?.get("sectionIdentifier")?.jsonPrimitive?.contentOrNull == "comment-item-section") {
                        sec["contents"]?.jsonArray?.forEach { item ->
                            val tok = item.jsonObject["continuationItemRenderer"]?.jsonObject
                                ?.get("continuationEndpoint")?.jsonObject
                                ?.get("continuationCommand")?.jsonObject
                                ?.get("token")?.jsonPrimitive?.contentOrNull
                            if (!tok.isNullOrBlank()) found = tok
                        }
                    }
                    val ep = el["engagementPanelSectionListRenderer"]?.jsonObject
                    if (found == null && ep?.get("panelIdentifier")?.jsonPrimitive?.contentOrNull == "engagement-panel-comments-section") {
                        fun walkEp(n: JsonElement?) {
                            if (found != null) return
                            when (n) {
                                is JsonObject -> {
                                    val tok = n["continuationCommand"]?.jsonObject?.get("token")?.jsonPrimitive?.contentOrNull
                                    if (!tok.isNullOrBlank()) {
                                        found = tok
                                        return
                                    }
                                    n.values.forEach { walkEp(it) }
                                }
                                is JsonArray -> n.forEach { walkEp(it) }
                                else -> Unit
                            }
                        }
                        walkEp(ep)
                    }
                    el.values.forEach { walk(it) }
                }
                is JsonArray -> el.forEach { walk(it) }
                else -> Unit
            }
        }
        walk(root)
        return found
    }

    private data class NextMeta(
        val title: String = "",
        val author: String = "",
        val channelId: String = "",
        val channelAvatar: String = "",
        val description: String = "",
        val viewsText: String = "",
        val viewCount: Long = 0L,
        val publishedText: String = "",
        val durationSeconds: Long = 0L
    )

    private fun extractNextMetadata(videoId: String, root: JsonObject?): NextMeta {
        var title = ""
        var author = ""
        var channelId = ""
        var avatar = ""
        var viewsText = ""
        var published = ""
        var desc = ""
        fun walk(el: JsonElement?) {
            when (el) {
                is JsonObject -> {
                    val p = el["videoPrimaryInfoRenderer"]?.jsonObject
                    if (p != null) {
                        if (title.isBlank()) title = readText(p["title"])
                        if (viewsText.isBlank()) {
                            val vc = p["viewCount"]?.jsonObject?.get("videoViewCountRenderer")?.jsonObject
                            viewsText = readText(vc?.get("viewCount")).ifBlank { readText(vc?.get("shortViewCount")) }
                        }
                        if (published.isBlank()) published = readText(p["dateText"])
                    }
                    val s = el["videoSecondaryInfoRenderer"]?.jsonObject
                    if (s != null) {
                        val owner = s["owner"]?.jsonObject?.get("videoOwnerRenderer")?.jsonObject
                        if (owner != null) {
                            if (author.isBlank()) author = readText(owner["title"])
                            if (channelId.isBlank()) {
                                channelId = owner["navigationEndpoint"]?.jsonObject?.get("browseEndpoint")?.jsonObject?.get("browseId")?.jsonPrimitive?.contentOrNull.orEmpty()
                            }
                            if (avatar.isBlank()) {
                                avatar = owner["thumbnail"]?.jsonObject?.get("thumbnails")?.jsonArray?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
                            }
                        }
                        if (desc.isBlank()) desc = readText(s["attributedDescription"])
                    }
                    val m = el["videoMetadataRenderer"]?.jsonObject
                    if (m != null) {
                        if (title.isBlank()) title = readText(m["title"])
                        if (viewsText.isBlank()) viewsText = readText(m["viewCountText"])
                        if (published.isBlank()) published = readText(m["dateText"])
                    }
                    el.values.forEach { walk(it) }
                }
                is JsonArray -> el.forEach { walk(it) }
                else -> Unit
            }
        }
        walk(root)
        val viewDigits = viewsText.filter { it.isDigit() }.toLongOrNull() ?: 0L
        return NextMeta(
            title = title,
            author = author,
            channelId = channelId,
            channelAvatar = normalizeThumb(avatar),
            description = desc,
            viewsText = viewsText,
            viewCount = viewDigits,
            publishedText = published
        )
    }

    private fun extractRelatedVideos(root: JsonObject?, excludeId: String): List<VideoData> {
        return extractVideosRecursive(root).filter { it.id != excludeId }
    }

    private fun extractVideosRecursive(root: JsonElement?): List<VideoData> {
        if (root == null) return emptyList()
        val out = LinkedHashMap<String, VideoData>()
        fun addRenderer(r: JsonObject) {
            val vid = r["videoId"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (vid.isBlank() || vid.length != 11 || out.containsKey(vid)) return
            val title = readText(r["title"])
            if (title.isBlank()) return
            val author = readText(r["ownerText"]).ifBlank { readText(r["longBylineText"]) }.ifBlank { readText(r["shortBylineText"]) }
            val channelId = (r["ownerText"] as? JsonObject)?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("navigationEndpoint")?.jsonObject?.get("browseEndpoint")?.jsonObject?.get("browseId")?.jsonPrimitive?.contentOrNull
                ?: (r["longBylineText"] as? JsonObject)?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("navigationEndpoint")?.jsonObject?.get("browseEndpoint")?.jsonObject?.get("browseId")?.jsonPrimitive?.contentOrNull
                ?: ""
            val durText = readText(r["lengthText"])
            val durSec = parseDuration(durText)
            val viewsText = readText(r["shortViewCountText"]).ifBlank { readText(r["viewCountText"]) }
            val pubText = readText(r["publishedTimeText"])
            val thumb = "https://i.ytimg.com/vi/$vid/hqdefault.jpg"
            out[vid] = VideoData(
                id = vid,
                title = title,
                duration = durText,
                durationSeconds = durSec,
                views = viewsText,
                published = pubText,
                thumbnail = thumb,
                uploader = author,
                channelId = channelId,
                channelTitle = author
            )
        }
        fun cleanChannel(raw: String): String {
            val first = raw.trim().split(Regex("\\s*[•·]\\s*")).firstOrNull()?.trim().orEmpty()
            if (first.isBlank()) return ""
            if (Regex("""^\d[\d.,\s]*(k|m|b|n|tr|t|views?|lượt xem)""", RegexOption.IGNORE_CASE).containsMatchIn(first)) return ""
            return first
        }
        fun walk(el: JsonElement?) {
            when (el) {
                is JsonObject -> {
                    for (key in listOf("videoRenderer", "compactVideoRenderer", "gridVideoRenderer", "lockupViewModel", "tileRenderer")) {
                        val obj = el[key] as? JsonObject ?: continue
                        when (key) {
                            "lockupViewModel" -> {
                                val vid = obj["contentId"]?.jsonPrimitive?.contentOrNull.orEmpty()
                                val lm = obj["metadata"]?.jsonObject?.get("lockupMetadataViewModel")?.jsonObject
                                val title = readText(lm?.get("title"))
                                if (vid.length == 11 && title.isNotBlank() && !out.containsKey(vid)) {
                                    val rows = lm?.get("metadata")?.jsonObject?.get("contentMetadataViewModel")?.jsonObject?.get("metadataRows")?.jsonArray
                                    val author = cleanChannel(readText(rows?.getOrNull(0)?.jsonObject?.get("metadataParts")?.jsonArray?.getOrNull(0)?.jsonObject?.get("text")))
                                    val row1Parts = rows?.getOrNull(1)?.jsonObject?.get("metadataParts")?.jsonArray
                                    val viewsText = readText(row1Parts?.getOrNull(0)?.jsonObject?.get("text"))
                                    val pubText = readText(row1Parts?.getOrNull(1)?.jsonObject?.get("text"))
                                    val dav = lm?.get("image")?.jsonObject?.get("decoratedAvatarViewModel")?.jsonObject
                                    val cid = dav?.get("rendererContext")?.jsonObject?.get("commandContext")?.jsonObject
                                        ?.get("onTap")?.jsonObject?.get("innertubeCommand")?.jsonObject
                                        ?.get("browseEndpoint")?.jsonObject?.get("browseId")?.jsonPrimitive?.contentOrNull.orEmpty()
                                    val chThumb = dav?.get("avatar")?.jsonObject?.get("avatarViewModel")?.jsonObject
                                        ?.get("image")?.jsonObject?.get("sources")?.jsonArray?.lastOrNull()?.jsonObject
                                        ?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
                                    out[vid] = VideoData(
                                        id = vid,
                                        title = title,
                                        views = viewsText,
                                        published = pubText,
                                        thumbnail = "https://i.ytimg.com/vi/$vid/hqdefault.jpg",
                                        uploader = author,
                                        channelId = cid,
                                        channelTitle = author,
                                        channelThumbnail = normalizeThumb(chThumb)
                                    )
                                }
                            }
                            "tileRenderer" -> {
                                val meta = obj["metadata"]?.jsonObject?.get("tileMetadataRenderer")?.jsonObject
                                val vid = obj["contentId"]?.jsonPrimitive?.contentOrNull.orEmpty()
                                val title = readText(meta?.get("title"))
                                if (vid.length == 11 && title.isNotBlank() && !out.containsKey(vid)) {
                                    val lines = meta?.get("lines")?.jsonArray.orEmpty()
                                    val lineTexts = lines.mapNotNull { ln ->
                                        val items = ln.jsonObject["lineRenderer"]?.jsonObject?.get("items")?.jsonArray.orEmpty()
                                        items.mapNotNull { it.jsonObject["lineItemRenderer"]?.jsonObject?.get("text")?.let(::readText)?.takeIf(String::isNotBlank) }
                                            .joinToString(" • ")
                                            .takeIf(String::isNotBlank)
                                    }
                                    val parts0 = lineTexts.firstOrNull().orEmpty().split(Regex("\\s*[•·]\\s*")).map(String::trim).filter(String::isNotBlank)
                                    val author = cleanChannel(parts0.firstOrNull().orEmpty())
                                    val metaParts = (if (author.isNotBlank()) parts0.drop(1) else parts0) + lineTexts.drop(1)
                                    val viewsText = metaParts.firstOrNull { Regex("""(views?|lượt xem|\d+[kmbntr])""", RegexOption.IGNORE_CASE).containsMatchIn(it) }.orEmpty()
                                    val pubText = metaParts.firstOrNull { Regex("""(ago|trước|second|minute|hour|day|week|month|year|giây|phút|giờ|ngày|tuần|tháng|năm)""", RegexOption.IGNORE_CASE).containsMatchIn(it) }.orEmpty()
                                    val durText = readText(
                                        obj["header"]?.jsonObject?.get("tileHeaderRenderer")?.jsonObject
                                            ?.get("thumbnailOverlays")?.jsonArray?.firstOrNull()?.jsonObject
                                            ?.get("thumbnailOverlayTimeStatusRenderer")?.jsonObject?.get("text")
                                    )
                                    val cid = lines.firstOrNull()?.jsonObject?.get("lineRenderer")?.jsonObject
                                        ?.get("items")?.jsonArray?.firstOrNull()?.jsonObject
                                        ?.get("lineItemRenderer")?.jsonObject?.get("text")?.jsonObject
                                        ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                                        ?.get("navigationEndpoint")?.jsonObject?.get("browseEndpoint")?.jsonObject
                                        ?.get("browseId")?.jsonPrimitive?.contentOrNull.orEmpty()
                                    out[vid] = VideoData(
                                        id = vid,
                                        title = title,
                                        duration = durText,
                                        durationSeconds = parseDuration(durText),
                                        views = viewsText,
                                        published = pubText,
                                        thumbnail = "https://i.ytimg.com/vi/$vid/hqdefault.jpg",
                                        uploader = author,
                                        channelId = cid,
                                        channelTitle = author
                                    )
                                }
                            }
                            else -> addRenderer(obj)
                        }
                    }
                    el.values.forEach { walk(it) }
                }
                is JsonArray -> el.forEach { walk(it) }
                else -> Unit
            }
        }
        walk(root)
        return out.values.toList()
    }

    private fun readText(el: JsonElement?): String {
        val obj = el as? JsonObject ?: return (el as? JsonPrimitive)?.contentOrNull.orEmpty()
        obj["simpleText"]?.jsonPrimitive?.contentOrNull?.let { if (it.isNotBlank()) return it }
        obj["content"]?.jsonPrimitive?.contentOrNull?.let { if (it.isNotBlank()) return it }
        val runs = obj["runs"] as? JsonArray ?: return ""
        return runs.mapNotNull { (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull }.joinToString("")
    }

    private fun normalizeThumb(url: String): String = when {
        url.startsWith("//") -> "https:$url"
        else -> url
    }

    private fun parseDuration(text: String): Long {
        val parts = text.trim().split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            2 -> parts[0] * 60 + parts[1]
            1 -> parts[0]
            else -> 0L
        }
    }

    private fun formatSeconds(sec: Long): String {
        if (sec <= 0) return ""
        val h = sec / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
}

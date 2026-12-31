package com.kvtube.tv.data.api

import com.kvtube.tv.data.auth.TvYouTubeAuth
import com.kvtube.tv.data.model.InvidiousAdaptiveFormat
import com.kvtube.tv.data.model.InvidiousCaption
import com.kvtube.tv.data.model.InvidiousChannel
import com.kvtube.tv.data.model.InvidiousComment
import com.kvtube.tv.data.model.InvidiousFormatStream
import com.kvtube.tv.data.model.InvidiousPlaylist
import com.kvtube.tv.data.model.InvidiousThumbnail
import com.kvtube.tv.data.model.InvidiousVideo
import com.kvtube.tv.data.model.SearchResultItem
import com.kvtube.tv.data.model.TvVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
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

class TvLoginRequiredException(message: String) : Exception(message)

/**
 * Standalone YouTube InnerTube engine for Android TV (v2.0.0-tv).
 * Zero Invidious / Companion dependency. Uses OAuth 2.0 Device Login + NewPipeExtractor
 * JS signature/throttle deciphering + multi-client player cascade.
 */
object InnerTubeApi {
    private const val BASE = "https://www.youtube.com/youtubei/v1"
    private const val SUGGEST_URL = "https://suggestqueries-clients6.youtube.com/complete/search"
    private const val VISITOR_TTL_MS = 6L * 60 * 60 * 1000
    private const val STS_TTL_MS = 6L * 60 * 60 * 1000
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

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    @Volatile private var npReady = false
    @Volatile private var cachedVd = ""
    @Volatile private var cachedVdTs = 0L
    @Volatile private var cachedSts = 0
    @Volatile private var cachedStsTs = 0L

    private enum class ClientKind { TVHTML5, TV_DOWNGRADED, WEB, VISIONOS, ANDROID_VR, ANDROID, IOS }

    fun ensureNewPipe() {
        if (npReady) return
        synchronized(this) {
            if (npReady) return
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
                        val req = Request.Builder().method(method, body).url(request.url()).apply {
                            header("User-Agent", WEB_UA)
                            request.headers().forEach { (k, vals) ->
                                removeHeader(k)
                                vals.forEach { addHeader(k, it) }
                            }
                        }.build()
                        return client.newCall(req).execute().use { r ->
                            NpResponse(r.code, r.message, r.headers.toMultimap(), r.body?.string().orEmpty(), r.request.url.toString())
                        }
                    }
                })
                npReady = true
            }
        }
    }

    private fun isAntiBot(reason: String): Boolean =
        reason.contains("LOGIN_REQUIRED", true) ||
            reason.contains("not a bot", true) ||
            reason.contains("Sign in", true) ||
            reason.contains("Đăng nhập", true)

    private fun getVisitorData(): String {
        val now = System.currentTimeMillis()
        if (cachedVd.isNotBlank() && now - cachedVdTs < VISITOR_TTL_MS) return cachedVd
        return runCatching {
            val body = JSONObject().put("context", JSONObject().put("client", JSONObject().put("clientName", "WEB").put("clientVersion", "2.20261124.01.00").put("hl", "en"))).toString().toRequestBody(JSON_MEDIA)
            val req = Request.Builder().url("$BASE/visitor_id?prettyPrint=false").post(body).header("User-Agent", WEB_UA).build()
            client.newCall(req).execute().use { r ->
                val vd = JSONObject(r.body?.string().orEmpty()).optJSONObject("responseContext")?.optString("visitorData").orEmpty()
                if (vd.isNotBlank()) { cachedVd = vd; cachedVdTs = now }
                vd
            }
        }.getOrDefault(cachedVd)
    }

    private fun getSignatureTimestamp(videoId: String): Int {
        ensureNewPipe()
        val now = System.currentTimeMillis()
        if (cachedSts > 0 && now - cachedStsTs < STS_TTL_MS) return cachedSts
        val fromNp = runCatching { YoutubeJavaScriptPlayerManager.getSignatureTimestamp(videoId) }.getOrDefault(0)
        if (fromNp > 0) { cachedSts = fromNp; cachedStsTs = now; return fromNp }
        return runCatching {
            val html = client.newCall(Request.Builder().url("https://www.youtube.com/tv").header("User-Agent", TV_BOOTSTRAP_UA).build()).execute().use { it.body?.string().orEmpty() }
            val jsPath = JS_URL_REGEX.find(html)?.groupValues?.getOrNull(1) ?: return@runCatching 0
            val js = client.newCall(Request.Builder().url(if (jsPath.startsWith("http")) jsPath else "https://www.youtube.com$jsPath").header("User-Agent", TV_BOOTSTRAP_UA).build()).execute().use { it.body?.string().orEmpty() }
            val sts = STS_REGEX.find(js)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            if (sts > 0) { cachedSts = sts; cachedStsTs = now }
            sts
        }.getOrDefault(0)
    }

    private fun post(
        endpoint: String,
        payload: JSONObject,
        kind: ClientKind,
        accessToken: String? = null,
        vd: String = "",
        region: String = "VN",
        hl: String = "vi",
    ): JSONObject? {
        val reg = if (region.matches(Regex("^[A-Za-z]{2}$"))) region.uppercase() else "VN"
        val lang = if (hl.matches(Regex("^[a-zA-Z]{2}(-[a-zA-Z]{2})?$"))) hl else "en"
        val cObj = JSONObject().apply {
            when (kind) {
                ClientKind.TVHTML5 -> { put("clientName", "TVHTML5"); put("clientVersion", "7.20260311.12.00"); put("clientScreen", "WATCH"); put("hl", lang); put("gl", reg) }
                ClientKind.TV_DOWNGRADED -> { put("clientName", "TVHTML5"); put("clientVersion", "5.20260707"); put("clientScreen", "WATCH"); put("userAgent", TV_DOWNGRADED_UA); put("acceptLanguage", lang); put("acceptRegion", reg); put("utcOffsetMinutes", "0") }
                ClientKind.WEB -> { put("clientName", "WEB"); put("clientVersion", "2.20261124.01.00"); put("hl", lang); put("gl", reg) }
                ClientKind.VISIONOS -> { put("clientName", "VISIONOS"); put("clientVersion", "1.02"); put("deviceMake", "Apple"); put("deviceModel", "RealityDevice17,1"); put("osName", "visionOS"); put("osVersion", "26.5.23O471"); put("userAgent", VISIONOS_UA); put("hl", lang); put("gl", reg) }
                ClientKind.ANDROID_VR -> { put("clientName", "ANDROID_VR"); put("clientVersion", "1.65.10"); put("deviceMake", "Oculus"); put("deviceModel", "Quest 3"); put("androidSdkVersion", 32); put("osName", "Android"); put("osVersion", "12L"); put("hl", lang); put("gl", reg) }
                ClientKind.ANDROID -> { put("clientName", "ANDROID"); put("clientVersion", "20.10.38"); put("androidSdkVersion", 30); put("osName", "Android"); put("osVersion", "11"); put("hl", lang); put("gl", reg) }
                ClientKind.IOS -> { put("clientName", "IOS"); put("clientVersion", "20.10.4"); put("deviceMake", "Apple"); put("deviceModel", "iPhone16,2"); put("osName", "iPhone"); put("osVersion", "18.3.2.22D82"); put("hl", lang); put("gl", reg) }
            }
            if (vd.isNotBlank()) put("visitorData", vd)
        }
        payload.put("context", JSONObject().put("client", cObj).put("user", JSONObject().put("enableSafetyMode", false).put("lockedSafetyMode", false)))
        val rb = Request.Builder().url("$BASE/$endpoint?prettyPrint=false").post(payload.toString().toRequestBody(JSON_MEDIA))
        when (kind) {
            ClientKind.TVHTML5 -> rb.header("User-Agent", TVHTML5_UA).header("X-YouTube-Client-Name", "7").header("X-YouTube-Client-Version", "7.20260311.12.00").header("Origin", "https://www.youtube.com").header("Referer", "https://www.youtube.com/tv")
            ClientKind.TV_DOWNGRADED -> rb.header("User-Agent", TV_DOWNGRADED_UA).header("X-YouTube-Client-Name", "7").header("X-YouTube-Client-Version", "5.20260707").header("Origin", "https://www.youtube.com").header("Referer", "https://www.youtube.com/tv")
            ClientKind.WEB -> rb.header("User-Agent", WEB_UA).header("X-YouTube-Client-Name", "1").header("X-YouTube-Client-Version", "2.20261124.01.00").header("Origin", "https://www.youtube.com").header("Referer", "https://www.youtube.com/")
            ClientKind.VISIONOS -> rb.header("User-Agent", VISIONOS_UA).header("X-YouTube-Client-Name", "101").header("X-YouTube-Client-Version", "1.02")
            ClientKind.ANDROID_VR -> rb.header("User-Agent", ANDROID_VR_UA).header("X-YouTube-Client-Name", "28").header("X-YouTube-Client-Version", "1.65.10")
            ClientKind.ANDROID -> rb.header("User-Agent", ANDROID_UA).header("X-YouTube-Client-Name", "3").header("X-YouTube-Client-Version", "20.10.38")
            ClientKind.IOS -> rb.header("User-Agent", IOS_UA).header("X-YouTube-Client-Name", "5").header("X-YouTube-Client-Version", "20.10.4")
        }
        if (vd.isNotBlank()) rb.header("X-Goog-Visitor-Id", vd)
        if (!accessToken.isNullOrBlank()) {
            rb.header("Authorization", "Bearer $accessToken")
            if (kind == ClientKind.TVHTML5 || kind == ClientKind.TV_DOWNGRADED) rb.header("X-Goog-AuthUser", "0")
        }
        return runCatching {
            client.newCall(rb.build()).execute().use { r ->
                if (!r.isSuccessful) return@use null
                JSONObject(r.body?.string().orEmpty())
            }
        }.getOrNull()
    }

    private fun decipherUrl(videoId: String, f: JSONObject): String {
        val raw = f.optString("url", "")
        if (raw.isNotBlank()) {
            return runCatching { YoutubeJavaScriptPlayerManager.getUrlWithThrottlingParameterDeobfuscated(videoId, raw) }.getOrDefault(raw)
        }
        val cipher = f.optString("signatureCipher").ifBlank { f.optString("cipher") }
        if (cipher.isBlank()) return ""
        val map = mutableMapOf<String, String>()
        cipher.split("&").forEach { part ->
            val i = part.indexOf('=')
            if (i > 0) map[URLDecoder.decode(part.substring(0, i), "UTF-8")] = URLDecoder.decode(part.substring(i + 1), "UTF-8")
        }
        val base = map["url"].orEmpty()
        val s = map["s"].orEmpty()
        val sp = map["sp"].orEmpty().ifBlank { "sig" }
        if (base.isBlank() || s.isBlank()) return ""
        return runCatching {
            val sig = YoutubeJavaScriptPlayerManager.deobfuscateSignature(videoId, s)
            val sep = if (base.contains("?")) "&" else "?"
            val signed = "$base$sep$sp=${URLEncoder.encode(sig, "UTF-8")}"
            YoutubeJavaScriptPlayerManager.getUrlWithThrottlingParameterDeobfuscated(videoId, signed)
        }.getOrDefault("")
    }

    private fun probePlayable(url: String, userAgent: String = ""): Boolean {
        if (url.isBlank()) return false
        return try {
            val req = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", userAgent.ifBlank { EXO_UA })
                .header("Range", "bytes=0-0")
                .build()
            probeClient.newCall(req).execute().use { r ->
                when (r.code) {
                    in 200..299, 302 -> true
                    403, 404, 410 -> false
                    else -> true
                }
            }
        } catch (_: Exception) {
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

    suspend fun getVideo(videoId: String): InvidiousVideo = withContext(Dispatchers.IO) {
        val id = videoId.trim()
        require(id.isNotBlank()) { "Empty videoId" }
        ensureNewPipe()
        val token = TvYouTubeAuth.getValidAccessToken()
        val vd = getVisitorData()

        val (nextJson, resolvedTuple) = coroutineScope {
            val nextDef = async {
                post("next", JSONObject().put("videoId", id), ClientKind.WEB, null, vd)
            }
            val playerDef = async { resolvePlayableVideo(id, token, vd) }
            nextDef.await() to playerDef.await()
        }

        val (playerJson, clientKind, antiBot) = resolvedTuple
        val meta = extractNextMeta(nextJson)
        val related = extractVideos(nextJson).filter { it.videoId != id }.take(16)

        if (playerJson != null) {
            val parsed = parsePlayerJson(id, playerJson, clientKind, meta, related)
            if (parsed.formatStreams.isNotEmpty() || parsed.adaptiveFormats.isNotEmpty() || !parsed.hlsUrl.isNullOrBlank()) {
                return@withContext parsed
            }
        }
        if (antiBot != null) {
            throw TvLoginRequiredException(antiBot)
        }

        // NewPipeExtractor fallback
        val np = runCatching {
            val ex = ServiceList.YouTube.getStreamExtractor("https://www.youtube.com/watch?v=$id") as? YoutubeStreamExtractor
                ?: return@runCatching null
            ex.fetchPage()
            val muxed = ex.videoStreams.filter { !it.isVideoOnly && it.content.isNotBlank() }.map {
                InvidiousFormatStream(url = it.content, itag = it.itag.toString(), type = it.format?.mimeType.orEmpty(), qualityLabel = "${it.height}p", fps = it.fps, resolution = "${it.width}x${it.height}")
            }
            val adaptive = buildList {
                ex.videoStreams.filter { it.isVideoOnly && it.content.isNotBlank() }.forEach {
                    add(InvidiousAdaptiveFormat(url = it.content, itag = it.itag.toString(), type = it.format?.mimeType.orEmpty(), qualityLabel = "${it.height}p", resolution = "${it.width}x${it.height}", fps = it.fps))
                }
                ex.audioStreams.filter { it.content.isNotBlank() }.forEach {
                    add(InvidiousAdaptiveFormat(url = it.content, itag = it.itag.toString(), type = it.format?.mimeType.orEmpty(), bitrate = (it.averageBitrate * 1000).toString()))
                }
            }
            if (muxed.isEmpty() && adaptive.isEmpty()) null else InvidiousVideo(
                videoId = id, title = ex.name.orEmpty().ifBlank { meta.title },
                author = ex.uploaderName.orEmpty().ifBlank { meta.author },
                lengthSeconds = ex.length.toInt(),
                videoThumbnails = listOf(InvidiousThumbnail(url = "https://i.ytimg.com/vi/$id/hqdefault.jpg")),
                formatStreams = muxed, adaptiveFormats = adaptive, recommendedVideos = related,
            )
        }.onFailure { e -> if (isAntiBot(e.message.orEmpty())) throw TvLoginRequiredException(e.message.orEmpty()) }.getOrNull()

        np ?: throw TvLoginRequiredException("Sign in to confirm you're not a bot or retry.")
    }

    private suspend fun resolvePlayableVideo(id: String, token: String?, vd: String): Triple<JSONObject?, ClientKind, String?> {
        val attempts = buildList {
            if (!token.isNullOrBlank()) add(ClientKind.TV_DOWNGRADED to true)
            add(ClientKind.ANDROID to false)
            add(ClientKind.VISIONOS to false)
            add(ClientKind.IOS to false)
            add(ClientKind.TV_DOWNGRADED to false)
        }
        var antiBot: String? = null
        var cachedPlayerSts: Int? = null
        for ((kind, useAuth) in attempts) {
            val p = JSONObject().put("videoId", id).put("contentCheckOk", true).put("racyCheckOk", true)
            if (kind == ClientKind.TV_DOWNGRADED) {
                val sts = cachedPlayerSts ?: run {
                    val fetched = TvJsDecipherer.getSignatureTimestamp().takeIf { it > 0 }
                        ?: getSignatureTimestamp(id)
                    cachedPlayerSts = fetched
                    fetched
                }
                if (sts > 0) {
                    p.put("playbackContext", JSONObject().put("contentPlaybackContext", JSONObject().put("html5Preference", "HTML5_PREF_WANTS").put("lactMilliseconds", 60000).put("isInlinePlaybackNoAd", true).put("signatureTimestamp", sts)))
                }
            }
            val resp = post("player", p, kind, if (useAuth) token else null, vd) ?: continue
            val ps = resp.optJSONObject("playabilityStatus")
            val st = ps?.optString("status").orEmpty()
            val reason = ps?.optString("reason").orEmpty()
            if (st != "OK") {
                if (st == "LOGIN_REQUIRED" || isAntiBot(reason)) antiBot = reason.ifBlank { "Sign in to confirm you're not a bot" }
                continue
            }
            val parsed = parsePlayerJson(id, resp, kind, NextMeta(), emptyList())
            val probeUrl = parsed.formatStreams.firstOrNull()?.url
                ?: parsed.adaptiveFormats.firstOrNull { it.type.orEmpty().startsWith("video/") }?.url
                ?: parsed.hlsUrl
                ?: ""
            if (probeUrl.isNotBlank() && probePlayable(probeUrl, if (kind == ClientKind.TV_DOWNGRADED) TV_DOWNGRADED_UA else "")) {
                return Triple(resp, kind, null)
            }
        }
        return Triple(null, ClientKind.ANDROID, antiBot)
    }

    private suspend fun parsePlayerJson(
        id: String,
        root: JSONObject,
        clientKind: ClientKind,
        meta: NextMeta,
        related: List<InvidiousVideo>
    ): InvidiousVideo {
        val details = root.optJSONObject("videoDetails") ?: JSONObject()
        val sd = root.optJSONObject("streamingData") ?: JSONObject()

        data class RawFmt(
            val obj: JSONObject,
            val isMuxed: Boolean,
            val baseUrl: String,
            val s: String,
            val sp: String,
            val n: String,
            val needsCipher: Boolean,
            val needsDecipher: Boolean
        )

        val entries = mutableListOf<RawFmt>()
        fun collect(f: JSONObject, isMuxed: Boolean) {
            val raw = f.optString("url", "")
            if (raw.isNotBlank()) {
                val hasN = raw.contains("&n=") || raw.contains("?n=")
                val nVal = if (hasN) extractQueryParam(raw, "n") else ""
                entries.add(RawFmt(f, isMuxed, raw, "", "sig", nVal, needsCipher = false, needsDecipher = nVal.isNotBlank()))
                return
            }
            val cipher = f.optString("signatureCipher").ifBlank { f.optString("cipher") }
            if (cipher.isBlank()) return
            val map = mutableMapOf<String, String>()
            cipher.split("&").forEach { part ->
                val i = part.indexOf('=')
                if (i > 0) map[URLDecoder.decode(part.substring(0, i), "UTF-8")] = URLDecoder.decode(part.substring(i + 1), "UTF-8")
            }
            val base = map["url"].orEmpty()
            val s = map["s"].orEmpty()
            val sp = map["sp"].orEmpty().ifBlank { "sig" }
            if (base.isBlank() || s.isBlank()) return
            val nVal = extractQueryParam(base, "n")
            entries.add(RawFmt(f, isMuxed, base, s, sp, nVal, needsCipher = true, needsDecipher = true))
        }

        sd.optJSONArray("formats")?.let { arr -> for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { collect(it, true) } }
        sd.optJSONArray("adaptiveFormats")?.let { arr -> for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { collect(it, false) } }

        val toDecipherIndices = entries.mapIndexedNotNull { idx, e -> if (e.needsDecipher) idx else null }
        val batchResults = if (toDecipherIndices.isNotEmpty()) {
            TvJsDecipherer.decipherBatch(
                toDecipherIndices.map { i ->
                    val e = entries[i]
                    TvCipherRequest(url = e.baseUrl, s = e.s, sp = e.sp, n = e.n)
                }
            )
        } else {
            emptyList()
        }
        val decipherMap = mutableMapOf<Int, TvCipherResult>()
        toDecipherIndices.forEachIndexed { pos, entryIdx ->
            batchResults.getOrNull(pos)?.let { decipherMap[entryIdx] = it }
        }

        val muxed = mutableListOf<InvidiousFormatStream>()
        val adaptive = mutableListOf<InvidiousAdaptiveFormat>()

        entries.forEachIndexed { idx, e ->
            val f = e.obj
            val url = if (!e.needsDecipher) {
                e.baseUrl
            } else {
                val res = decipherMap[idx]
                var u = e.baseUrl
                var ok = true
                if (e.needsCipher) {
                    val sig = res?.sig?.takeIf { it.isNotBlank() }
                        ?: runCatching { YoutubeJavaScriptPlayerManager.deobfuscateSignature(id, e.s) }.getOrDefault("")
                    if (sig.isBlank()) ok = false else u = replaceQueryParam(u, e.sp, sig)
                }
                if (ok && e.n.isNotBlank()) {
                    val nOut = res?.n?.takeIf { it.isNotBlank() }
                    u = if (nOut != null) {
                        replaceQueryParam(u, "n", nOut)
                    } else {
                        runCatching { YoutubeJavaScriptPlayerManager.getUrlWithThrottlingParameterDeobfuscated(id, u) }.getOrDefault(u)
                    }
                }
                if (ok) u else ""
            }
            if (url.isBlank()) return@forEachIndexed
            val mime = f.optString("mimeType", "")
            val w = f.optInt("width", 0); val h = f.optInt("height", 0)
            if (e.isMuxed) {
                muxed.add(InvidiousFormatStream(
                    url = url, itag = f.optInt("itag").toString(), type = mime,
                    quality = f.optString("quality"), fps = f.optInt("fps").takeIf { it > 0 },
                    container = mime.substringAfter("/").substringBefore(";").ifBlank { null },
                    encoding = mime.substringAfter("codecs=\"", "").substringBefore("\"").ifBlank { null },
                    resolution = if (w > 0 && h > 0) "${w}x$h" else null,
                    qualityLabel = f.optString("qualityLabel").takeIf { it.isNotBlank() },
                ))
            } else {
                val at = f.optJSONObject("audioTrack")
                val trackId = at?.optString("id")?.takeIf { it.isNotBlank() }
                val trackName = at?.optString("displayName")?.takeIf { it.isNotBlank() }
                adaptive.add(InvidiousAdaptiveFormat(
                    url = url, itag = f.optInt("itag").toString(), type = mime,
                    qualityLabel = f.optString("qualityLabel").takeIf { it.isNotBlank() },
                    resolution = if (w > 0 && h > 0) "${w}x$h" else null,
                    container = mime.substringAfter("/").substringBefore(";").ifBlank { null },
                    encoding = mime.substringAfter("codecs=\"", "").substringBefore("\"").ifBlank { null },
                    bitrate = f.optString("bitrate").takeIf { it.isNotBlank() },
                    fps = f.optInt("fps").takeIf { it > 0 },
                    audioQuality = f.optString("audioQuality").takeIf { it.isNotBlank() },
                    audioSampleRate = f.optString("audioSampleRate").toIntOrNull(),
                    audioChannels = f.optInt("audioChannels").takeIf { it > 0 },
                    audioTrackId = trackId, audioTrackName = trackName,
                    audioLanguage = trackId?.substringBefore(".")?.takeIf { it.isNotBlank() },
                    isOriginalAudio = trackName?.contains("original", true) == true || trackId?.endsWith(".4") == true,
                ))
            }
        }
        val captions = mutableListOf<InvidiousCaption>()
        root.optJSONObject("captions")?.optJSONObject("playerCaptionsTracklistRenderer")?.optJSONArray("captionTracks")?.let { arr ->
            for (i in 0 until arr.length()) {
                val c = arr.optJSONObject(i) ?: continue
                val u = c.optString("baseUrl"); if (u.isBlank()) continue
                captions.add(InvidiousCaption(label = readText(c.opt("name")), languageCode = c.optString("languageCode"), url = u))
            }
        }
        return InvidiousVideo(
            videoId = id,
            title = details.optString("title").ifBlank { meta.title }.ifBlank { "Untitled" },
            author = details.optString("author").ifBlank { meta.author }.ifBlank { "Unknown" },
            authorId = details.optString("channelId").ifBlank { meta.channelId },
            authorThumbnails = if (meta.avatar.isNotBlank()) listOf(InvidiousThumbnail(url = meta.avatar)) else emptyList(),
            description = details.optString("shortDescription").ifBlank { meta.description },
            viewCount = details.optString("viewCount").toLongOrNull() ?: meta.viewCount,
            publishedText = meta.published,
            lengthSeconds = details.optString("lengthSeconds").toIntOrNull() ?: 0,
            liveNow = details.optBoolean("isLiveContent", false),
            videoThumbnails = listOf(InvidiousThumbnail(url = "https://i.ytimg.com/vi/$id/hqdefault.jpg")),
            hlsUrl = sd.optString("hlsManifestUrl").takeIf { it.isNotBlank() },
            formatStreams = muxed,
            adaptiveFormats = adaptive,
            captions = captions,
            recommendedVideos = related,
        )
    }

    suspend fun getHomeFeed(region: String = "VN"): List<InvidiousVideo> = withContext(Dispatchers.IO) {
        val token = TvYouTubeAuth.getValidAccessToken()
        val vd = getVisitorData()
        val reg = if (region.equals("GLOBAL", true) || region.isBlank()) "VN" else region.uppercase()
        val hl = if (reg == "VN") "vi" else "en"
        if (!token.isNullOrBlank()) {
            val j = post("browse", JSONObject().put("browseId", "FEwhat_to_watch"), ClientKind.TVHTML5, token, vd, reg, hl)
            val vids = extractVideos(j)
            if (vids.isNotEmpty()) return@withContext vids
        }
        val trend = extractVideos(post("browse", JSONObject().put("browseId", "FEtrending"), ClientKind.WEB, null, vd, reg, hl))
        if (trend.isNotEmpty()) return@withContext trend
        searchVideos(if (reg == "VN") "nhạc việt tin tức mới nhất" else "trending", reg)
    }

    suspend fun searchVideos(query: String, region: String = "VN", sortBy: String = "relevance"): List<InvidiousVideo> =
        withContext(Dispatchers.IO) {
            val p = JSONObject().put("query", query)
            when (sortBy.lowercase()) {
                "upload_date", "date" -> p.put("params", "CAI%3D")
                "view_count" -> p.put("params", "CAM%3D")
            }
            val reg = if (region.equals("GLOBAL", true) || region.isBlank()) "VN" else region.uppercase()
            val hl = if (reg == "VN") "vi" else "en"
            extractVideos(post("search", p, ClientKind.WEB, null, getVisitorData(), reg, hl))
        }

    suspend fun searchRaw(query: String, region: String = "VN", sortBy: String = "relevance"): List<SearchResultItem> =
        searchVideos(query, region, sortBy).map {
            SearchResultItem(
                type = "video", title = it.title, videoId = it.videoId, author = it.author,
                authorId = it.authorId, videoThumbnails = it.videoThumbnails,
                viewCount = it.viewCount, publishedText = it.publishedText, lengthSeconds = it.lengthSeconds,
            )
        }

    suspend fun suggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        runCatching {
            val url = "$SUGGEST_URL?client=youtube&ds=yt&q=${URLEncoder.encode(query, "UTF-8")}"
            val raw = client.newCall(Request.Builder().url(url).header("User-Agent", WEB_UA).build()).execute().use { it.body?.string().orEmpty() }
            val s = raw.indexOf('('); val e = raw.lastIndexOf(')')
            val arr = JSONArray(if (s >= 0 && e > s) raw.substring(s + 1, e) else raw).optJSONArray(1) ?: return@runCatching emptyList()
            buildList { for (i in 0 until arr.length()) arr.optJSONArray(i)?.optString(0)?.takeIf { it.isNotBlank() }?.let(::add) }
        }.getOrDefault(emptyList())
    }

    suspend fun getChannel(channelId: String): InvidiousChannel? = withContext(Dispatchers.IO) {
        val vd = getVisitorData()
        val (infoJ, vidsJ) = coroutineScope {
            val a = async { post("browse", JSONObject().put("browseId", channelId), ClientKind.WEB, null, vd) }
            val b = async { post("browse", JSONObject().put("browseId", channelId).put("params", VIDEOS_TAB_PARAMS), ClientKind.WEB, null, vd) }
            a.await() to b.await()
        }
        val meta = infoJ?.optJSONObject("metadata")?.optJSONObject("channelMetadataRenderer") ?: return@withContext null
        val thumbs = meta.optJSONObject("avatar")?.optJSONArray("thumbnails")
        val avatar = thumbs?.takeIf { it.length() > 0 }?.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
        InvidiousChannel(
            author = meta.optString("title"),
            authorId = meta.optString("externalId").ifBlank { channelId },
            authorThumbnails = if (avatar.isNotBlank()) listOf(InvidiousThumbnail(url = avatar)) else emptyList(),
            description = meta.optString("description"),
            latestVideos = extractVideos(vidsJ ?: infoJ),
        )
    }

    suspend fun getSubscriptions(): List<InvidiousChannel> = withContext(Dispatchers.IO) {
        val tok = TvYouTubeAuth.getValidAccessToken() ?: return@withContext emptyList()
        val res = post("browse", JSONObject().put("browseId", "FEchannels"), ClientKind.TVHTML5, tok, getVisitorData())
        val out = LinkedHashMap<String, InvidiousChannel>()
        fun walk(o: Any?) {
            when (o) {
                is JSONObject -> {
                    val c = o.optJSONObject("gridChannelRenderer") ?: o.optJSONObject("channelRenderer")
                    if (c != null) {
                        val cid = c.optString("channelId")
                        val name = readText(c.opt("title"))
                        val thumbs = c.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                        val av = thumbs?.takeIf { it.length() > 0 }?.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
                        if (cid.isNotBlank() && name.isNotBlank()) {
                            out.putIfAbsent(cid, InvidiousChannel(author = name, authorId = cid, authorThumbnails = if (av.isNotBlank()) listOf(InvidiousThumbnail(url = av)) else emptyList()))
                        }
                    }
                    o.keys().forEach { walk(o.opt(it)) }
                }
                is JSONArray -> for (i in 0 until o.length()) walk(o.opt(i))
            }
        }
        walk(res)
        out.values.toList()
    }

    suspend fun getSubscriptionFeed(): List<InvidiousVideo> = withContext(Dispatchers.IO) {
        val tok = TvYouTubeAuth.getValidAccessToken() ?: return@withContext emptyList()
        extractVideos(post("browse", JSONObject().put("browseId", "FEsubscriptions"), ClientKind.TVHTML5, tok, getVisitorData()))
    }

    private fun parseCount(raw: String): Int {
        val s = raw.replace("\u00a0", " ").trim()
        if (s.isBlank()) return 0
        val m = Regex("""([\d.,]+)\s*([KkMmBbNn])""").find(s)
        if (m != null) {
            var num = m.groupValues[1]
            num = if (num.contains(",") && !num.contains(".")) num.replace(",", ".") else num.replace(",", "")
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

    suspend fun getComments(videoId: String): List<InvidiousComment> = withContext(Dispatchers.IO) {
        val next = post("next", JSONObject().put("videoId", videoId), ClientKind.WEB, null, getVisitorData())
        var tok = ""
        fun find(o: Any?) {
            if (tok.isNotBlank()) return
            when (o) {
                is JSONObject -> {
                    val sec = o.optJSONObject("itemSectionRenderer")
                    if (sec?.optString("sectionIdentifier") == "comment-item-section") {
                        sec.optJSONArray("contents")?.let { arr ->
                            for (i in 0 until arr.length()) {
                                val t = arr.optJSONObject(i)?.optJSONObject("continuationItemRenderer")
                                    ?.optJSONObject("continuationEndpoint")?.optJSONObject("continuationCommand")?.optString("token").orEmpty()
                                if (t.isNotBlank()) tok = t
                            }
                        }
                    }
                    val ep = o.optJSONObject("engagementPanelSectionListRenderer")
                    if (tok.isBlank() && ep?.optString("panelIdentifier") == "engagement-panel-comments-section") {
                        fun findEp(n: Any?) {
                            if (tok.isNotBlank()) return
                            when (n) {
                                is JSONObject -> {
                                    val t = n.optJSONObject("continuationCommand")?.optString("token").orEmpty()
                                    if (t.isNotBlank()) { tok = t; return }
                                    n.keys().forEach { findEp(n.opt(it)) }
                                }
                                is JSONArray -> for (i in 0 until n.length()) findEp(n.opt(i))
                            }
                        }
                        findEp(ep)
                    }
                    o.keys().forEach { find(o.opt(it)) }
                }
                is JSONArray -> for (i in 0 until o.length()) find(o.opt(i))
            }
        }
        find(next)
        if (tok.isBlank()) return@withContext emptyList()
        val res = post("next", JSONObject().put("continuation", tok), ClientKind.WEB, null, getVisitorData())
        val list = mutableListOf<InvidiousComment>()
        val seenIds = HashSet<String>()
        fun walk(o: Any?) {
            when (o) {
                is JSONObject -> {
                    o.optJSONObject("commentEntityPayload")?.let { cep ->
                        val props = cep.optJSONObject("properties")
                        val auth = cep.optJSONObject("author")
                        val tb = cep.optJSONObject("toolbar")
                        val cid = props?.optString("commentId").orEmpty()
                        val text = props?.optJSONObject("content")?.optString("content").orEmpty()
                        if (text.isNotBlank() && (cid.isBlank() || seenIds.add(cid))) {
                            val av = auth?.optString("avatarThumbnailUrl").orEmpty().let { if (it.startsWith("//")) "https:$it" else it }
                            val likeText = tb?.optString("likeCountNotliked").orEmpty().ifBlank { tb?.optString("likeCountLiked").orEmpty() }
                            list.add(
                                InvidiousComment(
                                    author = auth?.optString("displayName").orEmpty().ifBlank { "User" },
                                    authorThumbnails = if (av.isNotBlank()) listOf(InvidiousThumbnail(url = av)) else emptyList(),
                                    authorId = auth?.optString("channelId").orEmpty(),
                                    content = text,
                                    publishedText = props?.optString("publishedTime").orEmpty(),
                                    likeCount = parseCount(likeText),
                                    commentId = cid,
                                    authorIsChannelOwner = auth?.optBoolean("isCreator", false) == true,
                                )
                            )
                        }
                    }
                    o.optJSONObject("commentRenderer")?.let { c ->
                        val cid = c.optString("commentId")
                        val text = readText(c.opt("contentText"))
                        if (text.isNotBlank() && (cid.isBlank() || seenIds.add(cid))) {
                            list.add(
                                InvidiousComment(
                                    author = readText(c.opt("authorText")).ifBlank { "User" },
                                    content = text,
                                    publishedText = readText(c.opt("publishedTimeText")),
                                    likeCount = parseCount(readText(c.opt("voteCount"))),
                                    commentId = cid,
                                    authorIsChannelOwner = c.optBoolean("authorIsChannelOwner", false),
                                )
                            )
                        }
                    }
                    o.keys().forEach { walk(o.opt(it)) }
                }
                is JSONArray -> for (i in 0 until o.length()) walk(o.opt(i))
            }
        }
        walk(res)
        list
    }

    private data class NextMeta(val title: String = "", val author: String = "", val channelId: String = "", val avatar: String = "", val description: String = "", val viewCount: Long? = null, val published: String = "")

    private fun extractNextMeta(root: JSONObject?): NextMeta {
        var title = ""; var author = ""; var cid = ""; var av = ""; var desc = ""; var pub = ""; var views = ""
        fun walk(o: Any?) {
            when (o) {
                is JSONObject -> {
                    o.optJSONObject("videoPrimaryInfoRenderer")?.let { p ->
                        if (title.isBlank()) title = readText(p.opt("title"))
                        if (views.isBlank()) views = readText(p.optJSONObject("viewCount")?.optJSONObject("videoViewCountRenderer")?.opt("viewCount"))
                        if (pub.isBlank()) pub = readText(p.opt("dateText"))
                    }
                    o.optJSONObject("videoSecondaryInfoRenderer")?.let { s ->
                        val owner = s.optJSONObject("owner")?.optJSONObject("videoOwnerRenderer")
                        if (owner != null) {
                            if (author.isBlank()) author = readText(owner.opt("title"))
                            if (cid.isBlank()) cid = owner.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()
                            if (av.isBlank()) owner.optJSONObject("thumbnail")?.optJSONArray("thumbnails")?.let { t -> if (t.length() > 0) av = t.optJSONObject(t.length() - 1)?.optString("url").orEmpty() }
                        }
                        if (desc.isBlank()) desc = readText(s.opt("attributedDescription"))
                    }
                    o.keys().forEach { walk(o.opt(it)) }
                }
                is JSONArray -> for (i in 0 until o.length()) walk(o.opt(i))
            }
        }
        walk(root)
        return NextMeta(title, author, cid, av, desc, views.filter { it.isDigit() }.toLongOrNull(), pub)
    }

    private fun extractVideos(root: Any?): List<InvidiousVideo> {
        val out = LinkedHashMap<String, InvidiousVideo>()
        fun cleanChannel(raw: String): String {
            val first = raw.trim().split(Regex("\\s*[•·]\\s*")).firstOrNull()?.trim().orEmpty()
            if (first.isBlank()) return ""
            if (Regex("""^\d[\d.,\s]*(k|m|b|n|tr|t|views?|lượt xem)""", RegexOption.IGNORE_CASE).containsMatchIn(first)) return ""
            return first
        }
        fun walk(o: Any?) {
            when (o) {
                is JSONObject -> {
                    o.optJSONObject("lockupViewModel")?.let { lmObj ->
                        val vid = lmObj.optString("contentId")
                        val lm = lmObj.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel")
                        val title = readText(lm?.opt("title"))
                        if (vid.length == 11 && title.isNotBlank() && !out.containsKey(vid)) {
                            val rows = lm?.optJSONObject("metadata")?.optJSONObject("contentMetadataViewModel")?.optJSONArray("metadataRows")
                            val author = cleanChannel(readText(rows?.optJSONObject(0)?.optJSONArray("metadataParts")?.optJSONObject(0)?.opt("text")))
                            val row1 = rows?.optJSONObject(1)?.optJSONArray("metadataParts")
                            val views = readText(row1?.optJSONObject(0)?.opt("text")).filter { it.isDigit() }.toLongOrNull()
                            val pub = readText(row1?.optJSONObject(1)?.opt("text"))
                            val cid = lm?.optJSONObject("image")?.optJSONObject("decoratedAvatarViewModel")
                                ?.optJSONObject("rendererContext")?.optJSONObject("commandContext")
                                ?.optJSONObject("onTap")?.optJSONObject("innertubeCommand")
                                ?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()
                            out[vid] = InvidiousVideo(
                                videoId = vid, title = title, author = author, authorId = cid,
                                viewCount = views, publishedText = pub,
                                videoThumbnails = listOf(InvidiousThumbnail(url = "https://i.ytimg.com/vi/$vid/hqdefault.jpg")),
                            )
                        }
                    }
                    o.optJSONObject("tileRenderer")?.let { tr ->
                        val vid = tr.optString("contentId")
                        val meta = tr.optJSONObject("metadata")?.optJSONObject("tileMetadataRenderer")
                        val title = readText(meta?.opt("title"))
                        if (vid.length == 11 && title.isNotBlank() && !out.containsKey(vid)) {
                            val lines = meta?.optJSONArray("lines")
                            val lineTexts = buildList {
                                if (lines != null) {
                                    for (i in 0 until lines.length()) {
                                        val items = lines.optJSONObject(i)?.optJSONObject("lineRenderer")?.optJSONArray("items") ?: continue
                                        val joined = buildList {
                                            for (j in 0 until items.length()) {
                                                readText(items.optJSONObject(j)?.optJSONObject("lineItemRenderer")?.opt("text"))
                                                    .takeIf { it.isNotBlank() }?.let(::add)
                                            }
                                        }.joinToString(" • ")
                                        if (joined.isNotBlank()) add(joined)
                                    }
                                }
                            }
                            val parts0 = lineTexts.firstOrNull().orEmpty().split(Regex("\\s*[•·]\\s*")).map(String::trim).filter(String::isNotBlank)
                            val author = cleanChannel(parts0.firstOrNull().orEmpty())
                            val metaParts = (if (author.isNotBlank()) parts0.drop(1) else parts0) + lineTexts.drop(1)
                            val views = metaParts.firstOrNull { Regex("""(views?|lượt xem|\d+[kmbntr])""", RegexOption.IGNORE_CASE).containsMatchIn(it) }?.filter { it.isDigit() }?.toLongOrNull()
                            val pub = metaParts.firstOrNull { Regex("""(ago|trước|second|minute|hour|day|week|month|year|giây|phút|giờ|ngày|tuần|tháng|năm)""", RegexOption.IGNORE_CASE).containsMatchIn(it) }.orEmpty()
                            val dur = parseDur(readText(tr.optJSONObject("header")?.optJSONObject("tileHeaderRenderer")?.optJSONArray("thumbnailOverlays")?.optJSONObject(0)?.optJSONObject("thumbnailOverlayTimeStatusRenderer")?.opt("text")))
                            out[vid] = InvidiousVideo(
                                videoId = vid, title = title, author = author, lengthSeconds = dur,
                                viewCount = views, publishedText = pub,
                                videoThumbnails = listOf(InvidiousThumbnail(url = "https://i.ytimg.com/vi/$vid/hqdefault.jpg")),
                            )
                        }
                    }
                    for (k in listOf("videoRenderer", "compactVideoRenderer", "gridVideoRenderer")) {
                        val r = o.optJSONObject(k) ?: continue
                        val vid = r.optString("videoId")
                        val title = readText(r.opt("title"))
                        if (vid.length == 11 && title.isNotBlank() && !out.containsKey(vid)) {
                            val author = readText(r.opt("ownerText")).ifBlank { readText(r.opt("longBylineText")) }.ifBlank { readText(r.opt("shortBylineText")) }
                            val cid = r.optJSONObject("ownerText")?.optJSONArray("runs")?.optJSONObject(0)
                                ?.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()
                                .ifBlank {
                                    r.optJSONObject("longBylineText")?.optJSONArray("runs")?.optJSONObject(0)
                                        ?.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()
                                }
                            val dur = parseDur(readText(r.opt("lengthText")))
                            val views = readText(r.opt("shortViewCountText")).ifBlank { readText(r.opt("viewCountText")) }.filter { it.isDigit() }.toLongOrNull()
                            val pub = readText(r.opt("publishedTimeText"))
                            out[vid] = InvidiousVideo(
                                videoId = vid, title = title, author = author, authorId = cid, lengthSeconds = dur,
                                viewCount = views, publishedText = pub,
                                videoThumbnails = listOf(InvidiousThumbnail(url = "https://i.ytimg.com/vi/$vid/hqdefault.jpg")),
                            )
                        }
                    }
                    o.keys().forEach { walk(o.opt(it)) }
                }
                is JSONArray -> for (i in 0 until o.length()) walk(o.opt(i))
            }
        }
        walk(root)
        return out.values.toList()
    }

    private fun readText(v: Any?): String {
        val o = v as? JSONObject ?: return v as? String ?: ""
        o.optString("simpleText").takeIf { it.isNotBlank() }?.let { return it }
        o.optString("content").takeIf { it.isNotBlank() }?.let { return it }
        val runs = o.optJSONArray("runs") ?: return ""
        return buildString { for (i in 0 until runs.length()) append(runs.optJSONObject(i)?.optString("text").orEmpty()) }
    }

    private fun parseDur(s: String): Int {
        val p = s.trim().split(":").mapNotNull { it.toIntOrNull() }
        return when (p.size) { 3 -> p[0] * 3600 + p[1] * 60 + p[2]; 2 -> p[0] * 60 + p[1]; 1 -> p[0]; else -> 0 }
    }
}

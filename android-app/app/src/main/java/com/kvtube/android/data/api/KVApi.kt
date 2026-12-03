package com.kvtube.android.data.api

import android.util.Log
import com.kvtube.android.data.model.ChannelInfo
import com.kvtube.android.data.model.Comment
import com.kvtube.android.data.model.CommentsPage
import com.kvtube.android.data.model.PlaybackFormat
import com.kvtube.android.data.model.PlaybackInfo
import com.kvtube.android.data.model.Subscription
import com.kvtube.android.data.model.VideoData
import com.kvtube.android.data.isZeroAgePlaceholder
import com.kvtube.android.data.sortedLatestFirst
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * Invidious-direct API client.
 *
 * The app talks to any Invidious instance (/api/v1) instead of the retired
 * Go backend. Default points at the production instance; users can override
 * it in Settings (self-hosters just paste their own instance URL).
 */
class KVApi(
    private val client: HttpClient,
    private val json: Json
) {
    companion object {
        private const val TAG = "KVApi"
        /** Set exclusively from user input (Settings). Empty = not configured. */
        private const val DEFAULT_BASE_URL = ""
        private val KNOWN_GATEWAY_HOSTS = setOf("u.khoavo.vndns.net")

        fun normalizeUrl(raw: String): String {
            var s = raw.trim().trimEnd('/')
            if (s.isBlank()) return ""
            if (!s.startsWith("http://") && !s.startsWith("https://")) {
                s = "https://$s"
            }
            // Only auto-upgrade http:// to https:// if not an explicit local/private network or custom port
            val isLocalOrLan = s.contains("192.168.") || s.contains("127.0.0.1") ||
                s.contains("localhost") || s.contains("10.") || s.contains("172.") ||
                s.contains(".local") || Regex(":\\d{2,5}").containsMatchIn(s)
            if (s.startsWith("http://") && !isLocalOrLan) {
                s = s.replaceFirst("http://", "https://")
            }
            return s
        }

        internal fun buildDirectShortStreamUrl(
            baseUrl: String,
            isGateway: Boolean,
            videoId: String
        ): String? {
            val cleanBase = baseUrl.trim().trimEnd('/')
            val cleanId = videoId.trim()
            if (cleanBase.isBlank() || cleanId.isBlank()) return null
            val encodedId = java.net.URLEncoder.encode(cleanId, "UTF-8")
            return if (isGateway) {
                "$cleanBase/api/invidious/latest_version?id=$encodedId&itag=18"
            } else {
                "$cleanBase/latest_version?id=$encodedId&itag=18&local=true"
            }
        }

        /**
         * Invidious accepts two credentials on the /auth/ endpoints:
         *  - `Authorization: Bearer <token>` where the token is a JSON payload
         *    (raw, or base64/base64url encoded) containing a session id;
         *  - a raw session id sent as `Cookie: SID=<sid>`.
         *
         * A Bearer header that the instance cannot decode makes it fail hard
         * with 403 even when a valid SID cookie is present too — so exactly
         * one of them may be sent. Tokens generated via Preferences → Tokens
         * are base64-encoded JSON; SID cookie values are opaque strings.
         */
        @OptIn(ExperimentalEncodingApi::class)
        internal fun usesBearerToken(rawToken: String): Boolean {
            val token = rawToken.trim().removeSurrounding("\"")
            if (token.startsWith("{")) return true

            val compact = token.replace("-", "+").replace("_", "/")
                .filterNot { it.isWhitespace() }
                .trimEnd('=')
            // 4 chars encode 3 bytes; re-pad so the decoder accepts unpadded input
            val padded = compact + "=".repeat((4 - compact.length % 4) % 4)
            if (padded.length < 16) return false
            return try {
                val decoded = Base64.decode(padded).toString(Charsets.UTF_8).trim()
                decoded.startsWith("{") && decoded.contains("\"session\"")
            } catch (e: Exception) {
                false
            }
        }
    }

    @Volatile
    private var baseUrl: String = DEFAULT_BASE_URL

    /** Invidious session token (SID cookie value or JSON token). Required for
     *  subscriptions; empty = anonymous mode. Set from the Settings screen. */
    @Volatile
    private var authToken: String = ""

    /** null = not probed yet; false = raw Invidious; true = KV-Tube web gateway
     *  (the Next.js frontend exposes Invidious under /api/invidious/api/v1). */
    @Volatile
    private var gatewayMode: Boolean? = null

    @Volatile
    var onGatewayResolved: ((String, Boolean) -> Unit)? = null

    fun setServerUrl(url: String, cachedGatewayMode: Boolean? = null) {
        val clean = normalizeUrl(url)
        if (cachedGatewayMode != null) {
            gatewayMode = cachedGatewayMode
        } else if (clean != baseUrl) {
            // Known KV-Tube gateway hosts skip the two sequential probe requests
            // (saves ~2 round trips before the very first API / manifest call).
            gatewayMode = if (isKnownGateway(clean)) true else null
        }
        baseUrl = clean
        com.kvtube.android.data.local.ThumbnailRouter.setServer(clean, gatewayMode == true)
        Log.d(TAG, "Server URL set to: ${if (baseUrl.isBlank()) "<not configured>" else baseUrl}")
    }

    private fun isKnownGateway(url: String): Boolean =
        runCatching { java.net.URI(url).host?.lowercase() }.getOrNull() in KNOWN_GATEWAY_HOSTS

    fun isGateway(): Boolean = gatewayMode == true

    /** Host of the KV-Tube gateway (null for raw Invidious) — lets the player
     *  rewrite `/companion/...` DASH segment URLs onto `/api/invidious`. */
    fun gatewayHost(): String? {
        if (gatewayMode != true || baseUrl.isBlank()) return null
        return runCatching { java.net.URI(baseUrl).host }.getOrNull()
    }

    /** Adaptive DASH manifest URL (every resolution + audio in one manifest,
     *  so the player can run bandwidth-based ABR), null if no server is set. */
    suspend fun dashManifestUrl(videoId: String): String? {
        if (baseUrl.isBlank() || videoId.isBlank()) return null
        resolveGateway()
        return if (gatewayMode == true) {
            "$baseUrl/api/invidious/api/manifest/dash/id/$videoId"
        } else {
            "$baseUrl/api/manifest/dash/id/$videoId?local=true"
        }
    }

    /** Zero-roundtrip progressive MP4 URL for Shorts so playback starts without `/api/v1/videos` waterfall. */
    suspend fun directShortStreamUrl(videoId: String): String? {
        if (baseUrl.isBlank() || videoId.isBlank()) return null
        resolveGateway()
        return buildDirectShortStreamUrl(baseUrl, gatewayMode == true, videoId)
    }

    fun setToken(token: String) {
        authToken = token.trim()
        Log.d(TAG, "Invidious token ${if (authToken.isBlank()) "cleared" else "set"}")
    }

    private fun applyAuth(b: io.ktor.client.request.HttpRequestBuilder) {
        if (authToken.isBlank()) return
        b.header("x-invidious-token", authToken)
        if (usesBearerToken(authToken)) {
            b.header("Authorization", "Bearer $authToken")
        } else {
            b.header("Cookie", "SID=$authToken")
        }
    }

    fun getServerUrl(): String = baseUrl

    data class ServerCheckResult(
        val ok: Boolean,
        val isGateway: Boolean = false,
        val version: String = "",
        val latencyMs: Long = 0L,
        val message: String = "",
        val troubleshootTip: String? = null
    )

    private fun diagnoseException(e: Throwable): Pair<String, String?> {
        val root = generateSequence(e) { it.cause }.lastOrNull() ?: e
        val msg = root.message.orEmpty()

        return when {
            root is java.net.UnknownHostException || e is java.net.UnknownHostException -> {
                "Cannot resolve hostname. Check domain spelling or internet connection." to
                    "If using Synology DDNS (*.myds.me), make sure DDNS is active in DSM Control Panel → External Access."
            }
            root is java.net.SocketTimeoutException || e is java.net.SocketTimeoutException ||
                root.javaClass.simpleName.contains("Timeout", ignoreCase = true) ||
                e.javaClass.simpleName.contains("Timeout", ignoreCase = true) -> {
                "Connection timed out." to
                    "If on home Wi-Fi, your router may block NAT loopback. Try mobile data (4G/5G) or use your local NAS IP (e.g. 192.168.1.x). If connecting remotely, check that port 443 is forwarded on your router."
            }
            root is java.net.ConnectException || e is java.net.ConnectException -> {
                "Connection refused." to
                    "The IP was reached, but no service is listening on this port. Check if the Docker container is running."
            }
            root is javax.net.ssl.SSLException || e is javax.net.ssl.SSLException ||
                root.javaClass.name.contains("ssl", ignoreCase = true) ||
                e.javaClass.name.contains("ssl", ignoreCase = true) -> {
                "SSL / TLS Certificate error." to
                    "In Synology DSM: Control Panel → Security → Certificate → Settings, make sure your domain is assigned to a valid Let's Encrypt certificate (not the default self-signed cert)."
            }
            msg.contains("Cleartext", ignoreCase = true) -> {
                "Unencrypted HTTP traffic blocked by Android." to
                    "Use HTTPS or ensure cleartext traffic is permitted for local IP addresses."
            }
            else -> {
                (e.message?.takeIf { it.isNotBlank() } ?: "Network connection failed (${e.javaClass.simpleName})") to
                    "Check that the server address is reachable and Docker is running on your NAS."
            }
        }
    }

    private fun extractInvidiousVersion(obj: JsonObject?): String {
        if (obj == null) return ""
        val top = obj.str("version")
        if (top.isNotBlank()) return top
        val sw = obj["software"] as? JsonObject
        val swVer = sw?.str("version") ?: ""
        if (swVer.isNotBlank()) return swVer
        return ""
    }

    suspend fun testServerConnection(testUrl: String): ServerCheckResult {
        val clean = normalizeUrl(testUrl)
        if (clean.isBlank()) {
            return ServerCheckResult(ok = false, message = "Enter a server address first")
        }
        val start = android.os.SystemClock.elapsedRealtime()

        var lastException: Throwable? = null
        var lastHttpError: String? = null
        var sawHtmlBody = false

        // 1. Try direct Invidious /api/v1/stats
        try {
            val resp = client.get("$clean/api/v1/stats")
            val latency = android.os.SystemClock.elapsedRealtime() - start
            if (resp.status.isSuccess()) {
                val body = resp.bodyAsText().trim()
                if (body.startsWith("<") || body.contains("<html", ignoreCase = true)) {
                    sawHtmlBody = true
                } else {
                    val obj = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
                    if (obj?.containsKey("version") == true || obj?.containsKey("software") == true) {
                        val ver = extractInvidiousVersion(obj).ifBlank { "detected" }
                        return ServerCheckResult(
                            ok = true,
                            isGateway = false,
                            version = ver,
                            latencyMs = latency,
                            message = "Direct Invidious v$ver (${latency}ms)"
                        )
                    }
                }
            } else {
                lastHttpError = "HTTP ${resp.status.value} ${resp.status.description}"
            }
        } catch (e: Exception) {
            lastException = e
        }

        // 2. Try KV-Tube Web Gateway /api/invidious/api/v1/stats
        try {
            val resp = client.get("$clean/api/invidious/api/v1/stats")
            val latency = android.os.SystemClock.elapsedRealtime() - start
            if (resp.status.isSuccess()) {
                val body = resp.bodyAsText().trim()
                if (body.startsWith("<") || body.contains("<html", ignoreCase = true)) {
                    sawHtmlBody = true
                } else {
                    val obj = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
                    if (obj?.containsKey("version") == true || obj?.containsKey("software") == true) {
                        val ver = extractInvidiousVersion(obj).ifBlank { "detected" }
                        return ServerCheckResult(
                            ok = true,
                            isGateway = true,
                            version = ver,
                            latencyMs = latency,
                            message = "KV-Tube Web Gateway (Invidious v$ver, ${latency}ms)"
                        )
                    }
                }
            } else {
                lastHttpError = "HTTP ${resp.status.value} ${resp.status.description}"
            }
        } catch (e: Exception) {
            if (lastException == null) lastException = e
        }

        // Neither succeeded — diagnose root cause
        if (lastException != null) {
            val (msg, tip) = diagnoseException(lastException)
            return ServerCheckResult(
                ok = false,
                message = msg,
                troubleshootTip = tip
            )
        }

        if (lastHttpError != null) {
            val tip = when {
                lastHttpError.contains("502") || lastHttpError.contains("504") ->
                    "In Synology DSM: Reverse Proxy is working, but the destination container (port 7601 or 3241) is stopped or restarting."
                lastHttpError.contains("403") ->
                    "The server or reverse proxy rejected the request. Check firewall or access permissions."
                lastHttpError.contains("404") ->
                    "The endpoint does not exist. Make sure this URL points to your Invidious instance or KV-Tube Web frontend."
                else -> "Server responded with an HTTP error."
            }
            return ServerCheckResult(
                ok = false,
                message = "Server Error: $lastHttpError",
                troubleshootTip = tip
            )
        }

        if (sawHtmlBody) {
            return ServerCheckResult(
                ok = false,
                message = "Received a web page (HTML) instead of JSON API.",
                troubleshootTip = "This address points to a website that doesn't forward Invidious API requests. Make sure reverse proxy paths are configured correctly."
            )
        }

        return ServerCheckResult(
            ok = false,
            message = "No Invidious API detected at this address.",
            troubleshootTip = "Verify that Invidious is running and that the URL includes the correct port (e.g. :7601 or :3241) or reverse proxy subdomain."
        )
    }

    /** Accepts absolute, protocol-relative and instance-relative URLs. */
    private fun absoluteUrl(raw: String): String = when {
        raw.isBlank() -> ""
        raw.startsWith("https://") || raw.startsWith("http://") -> raw
        raw.startsWith("//") -> "https:$raw"
        raw.startsWith("/") -> {
            if (gatewayMode == true) "$baseUrl/api/invidious$raw"
            else "$baseUrl$raw"
        }
        else -> "https://$raw"
    }

    // --- low-level helpers ---------------------------------------------------

    /** Probes once whether [baseUrl] is raw Invidious or the KV-Tube gateway.
     *  Detection is content-based: SPA fallbacks answer HTTP 200 for any path
     *  with an HTML body, so status codes alone cannot be trusted. */
    private suspend fun resolveGateway() {
        if (gatewayMode != null || baseUrl.isBlank()) return
        val detected = when {
            invidiousOk("/api/v1") -> false
            invidiousOk("/api/invidious/api/v1") -> true
            else -> false
        }
        gatewayMode = detected
        com.kvtube.android.data.local.ThumbnailRouter.setGatewayMode(detected)
        onGatewayResolved?.invoke(baseUrl, detected)
        Log.d(TAG, "Server mode: ${if (detected) "kv-tube gateway" else "raw invidious"}")
    }

    private suspend fun invidiousOk(prefix: String): Boolean {
        if (baseUrl.isBlank()) return false
        return try {
            val resp = client.get("$baseUrl$prefix/stats")
            if (!resp.status.isSuccess()) return false
            val body = resp.bodyAsText().trim()
            if (body.startsWith("<") || body.contains("<html", ignoreCase = true)) return false
            val o = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
            o?.containsKey("version") == true || o?.containsKey("software") == true
        } catch (e: Exception) {
            Log.d(TAG, "probe $prefix/stats: not invidious (${e.message})")
            false
        }
    }

    private suspend fun api(path: String): String {
        if (baseUrl.isBlank()) {
            throw IllegalStateException("Server URL is not configured")
        }
        resolveGateway()
        val p = if (path.startsWith("/")) path else "/$path"
        return if (gatewayMode == true) {
            "$baseUrl/api/invidious/api/v1$p"
        } else {
            "$baseUrl/api/v1$p"
        }
    }

    private suspend fun getBody(path: String, params: Map<String, String> = emptyMap(), auth: Boolean = false): String? {
        if (baseUrl.isBlank()) return null
        return try {
            val resp = client.get(api(path)) {
                params.forEach { (k, v) -> parameter(k, v) }
                if (auth) applyAuth(this)
            }
            if (!resp.status.isSuccess()) {
                Log.w(TAG, "GET $path -> HTTP ${resp.status.value}")
                null
            } else {
                resp.bodyAsText()
            }
        } catch (e: Exception) {
            Log.e(TAG, "GET $path error: ${e.message}")
            null
        }
    }

    private suspend fun getObject(path: String, params: Map<String, String> = emptyMap()): JsonObject? {
        val body = getBody(path, params) ?: return null
        return try {
            json.parseToJsonElement(body) as? JsonObject
        } catch (e: Exception) {
            Log.e(TAG, "GET $path parse error: ${e.message}")
            null
        }
    }

    /** GETs a JSON array response; also unwraps common wrapper keys. */
    private suspend fun getJsonArray(path: String, params: Map<String, String> = emptyMap(), auth: Boolean = false): List<JsonObject> {
        val body = getBody(path, params, auth) ?: return emptyList()
        return try {
            when (val el = json.parseToJsonElement(body)) {
                is JsonArray -> el.jsonArray.mapNotNull { it as? JsonObject }
                is JsonObject -> (
                    el["videos"] ?: el["comments"] ?: el["relatedVideos"]
                        ?: el["recommendedVideos"]
                    )?.jsonArray?.mapNotNull { it as? JsonObject } ?: emptyList()
                else -> emptyList()
            }
        } catch (e: Exception) {
            Log.e(TAG, "GET $path parse error: ${e.message}")
            emptyList()
        }
    }

    private fun JsonObject.str(vararg keys: String): String {
        for (k in keys) {
            val prim = this[k]?.jsonPrimitive ?: continue
            val content = prim.content
            if (content.isNotBlank()) return content
        }
        return ""
    }

    private fun JsonObject.num(vararg keys: String): Long {
        for (k in keys) {
            val prim = this[k]?.jsonPrimitive ?: continue
            prim.longOrNull?.let { return it }
            prim.content.toLongOrNull()?.let { return it }
        }
        return 0
    }

    private fun JsonObject.bool(key: String): Boolean =
        this[key]?.jsonPrimitive?.booleanOrNull ?: false

    private fun JsonObject.thumbList(key: String): String {
        val arr = this[key] as? JsonArray ?: return ""
        val best = arr.lastOrNull() as? JsonObject ?: return ""
        return absoluteUrl(best.str("url"))
    }

    private fun secondsToDuration(sec: Long): String {
        if (sec <= 0) return ""
        val h = sec / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    private fun JsonObject.toVideo(): VideoData {
        val id = str("videoId")
        val liveNow = bool("liveNow")
        val rawPubText = str("publishedText")
        val rawPubUnix = num("published").takeIf { it > 0L }
            ?: str("published").takeIf { it.isNotBlank() }?.let { raw ->
                runCatching { java.time.Instant.parse(raw).epochSecond }.getOrDefault(0L)
            }
            ?: 0L
        val bogusZeroAge = !liveNow && isZeroAgePlaceholder(rawPubText)
        val rawViewCount = num("viewCount")
        val fallbackViews = if (rawViewCount == 0L) {
            str("viewCountText").let { t ->
                if (t.isBlank() || t.contains("view", ignoreCase = true)) t else "$t views"
            }
        } else ""
        return VideoData(
            id = id,
            title = str("title"),
            description = str("description"),
            duration = secondsToDuration(num("lengthSeconds")),
            durationSeconds = num("lengthSeconds"),
            views = fallbackViews,
            viewCount = rawViewCount,
            published = if (bogusZeroAge) "" else rawPubText,
            publishedUnix = if (bogusZeroAge) 0L else rawPubUnix,
            uploadedAt = if (bogusZeroAge) "" else rawPubText,
            thumbnail = com.kvtube.android.data.local.ThumbnailRouter.video(id),
            uploader = str("author"),
            uploaderId = str("authorId"),
            channelId = str("authorId"),
            channelTitle = str("author"),
            channelThumbnail = thumbList("authorThumbnails"),
            isLive = liveNow
        )
    }

    private fun JsonObject.toChannel(): ChannelInfo = ChannelInfo(
        id = str("authorId"),
        title = str("author", "title"),
        subscriberCount = num("subCount"),
        avatar = thumbList("authorThumbnails"),
        avatarUrl = thumbList("authorThumbnails"),
        bannerUrl = thumbList("authorBanners"),
        description = str("description"),
        videoCount = num("videosCount").toInt()
    )

    // --- content feeds -------------------------------------------------------

    data class ShortsPage(
        val videos: List<VideoData>,
        val continuation: String? = null
    )

    suspend fun getShortsFeed(region: String = "GLOBAL", continuation: String? = null): ShortsPage? {
        if (baseUrl.isBlank()) return null
        resolveGateway()
        if (gatewayMode != true) return null
        return try {
            val resp = client.get("$baseUrl/api/shorts/feed") {
                if (region.isNotBlank()) parameter("region", region)
                if (!continuation.isNullOrBlank()) parameter("continuation", continuation)
            }
            if (!resp.status.isSuccess()) return null
            val root = json.parseToJsonElement(resp.bodyAsText()) as? JsonObject ?: return null
            val arr = root["shorts"] as? JsonArray ?: return null
            val nextToken = root.str("continuation").ifBlank { null }
            val items = arr.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val id = obj.str("id")
                if (id.isBlank()) return@mapNotNull null
                val uploader = obj.str("uploader")
                val chId = obj.str("channelId").ifBlank { uploader }
                val rawAvatar = obj.str("channelAvatar")
                val avatar = when {
                    rawAvatar.startsWith("/") -> "$baseUrl$rawAvatar"
                    rawAvatar.startsWith("http") -> rawAvatar
                    else -> ""
                }
                val len = obj.num("lengthSeconds").takeIf { it > 0L } ?: 30L
                VideoData(
                    id = id,
                    title = obj.str("title").ifBlank { "YouTube Short" },
                    duration = secondsToDuration(len),
                    durationSeconds = len,
                    viewCount = obj.num("view_count"),
                    thumbnail = com.kvtube.android.data.local.ThumbnailRouter.video(id),
                    uploader = uploader,
                    uploaderId = chId,
                    channelId = chId,
                    channelTitle = uploader,
                    channelThumbnail = avatar,
                    isShort = true
                )
            }
            ShortsPage(videos = items, continuation = nextToken)
        } catch (e: Exception) {
            Log.w(TAG, "getShortsFeed failed: ${e.message}")
            null
        }
    }

    suspend fun search(
        query: String,
        limit: Int = 20,
        region: String = "",
        page: Int = 1,
        sortBy: String? = null,
        date: String? = null,
        features: String? = null,
        duration: String? = null
    ): List<VideoData> {
        val params = buildMap {
            put("q", query)
            put("type", "video")
            put("page", page.coerceAtLeast(1).toString())
            if (region.isNotBlank() && region != "GLOBAL") put("region", region)
            if (!sortBy.isNullOrBlank()) put("sort_by", sortBy)
            if (!date.isNullOrBlank()) put("date", date)
            if (!features.isNullOrBlank()) put("features", features)
            if (!duration.isNullOrBlank()) put("duration", duration)
        }
        return getJsonArray("search", params)
            .filter { it.str("type").ifBlank { "video" } == "video" }
            .map { it.toVideo() }
            .filter { it.id.isNotBlank() && it.title.isNotBlank() }
            .distinctBy { it.id }
            .take(limit)
    }

    suspend fun getPopular(limit: Int = 40): List<VideoData> {
        return getJsonArray("popular")
            .map { it.toVideo() }
            .filter { it.id.isNotBlank() && it.title.isNotBlank() && (it.isLive || it.viewCount > 0L || it.durationSeconds > 0L) }
            .take(limit)
    }

    // Fetch exactly one page of [limit] videos. The [offset] maps to the
    // page index so each "load more" pulls a fresh batch instead of
    // re-fetching the whole growing list.
    suspend fun getHomeFeed(limit: Int = 30, offset: Int = 0, region: String = ""): List<VideoData> {
        val page = offset / maxOf(1, limit) + 1
        return getTrending(limit = limit, region = region, page = page)
    }

    suspend fun getTrending(limit: Int = 20, region: String = "", page: Int = 1): List<VideoData> {
        val trendingQuery = if (region.equals("VN", ignoreCase = true)) {
            "video thịnh hành việt nam"
        } else {
            "trending videos"
        }
        if (page <= 1) {
            val params = if (region.isNotBlank() && region != "GLOBAL") mapOf("region" to region) else emptyMap()
            val trending = sanitizeTrendingVideos(
                getJsonArray("trending", params).map { it.toVideo() }
            )
            val validDated = trending.filter { it.publishedUnix > 0L || it.published.isNotBlank() }
            if (validDated.size >= minOf(limit, 8)) {
                return (validDated + trending).distinctBy { it.id }.take(limit)
            }
            val searchTrending = search(
                query = trendingQuery,
                limit = limit,
                region = region,
                page = 1,
                sortBy = "upload_date",
                date = "month"
            )
            val merged = (validDated + searchTrending + trending).distinctBy { it.id }
            if (merged.size >= minOf(limit, 8)) {
                return merged.take(limit)
            }
            return (merged + getPopular(limit)).distinctBy { it.id }.take(limit)
        }

        // Invidious /trending ignores `page`, so paginate via regional trending search.
        val paged = search(
            query = trendingQuery,
            limit = limit,
            region = region,
            page = page,
            sortBy = "upload_date",
            date = "month"
        )
        if (paged.isNotEmpty()) return paged
        return search(
            query = trendingQuery,
            limit = limit,
            region = region,
            page = page
        )
    }

    suspend fun getVideoInfo(videoId: String): VideoData {
        val o = getObject("videos/$videoId")
            ?: return VideoData(id = videoId, title = "")
        return o.toVideo().copy(description = o.str("description"))
    }

    // --- playback ------------------------------------------------------------

    data class VideoBundle(
        val video: VideoData,
        val relatedVideos: List<VideoData>,
        val playbackInfo: PlaybackInfo
    )

    private fun hasStreams(obj: JsonObject?): Boolean {
        if (obj == null) return false
        val progressive = (obj["formatStreams"] as? JsonArray)?.isNotEmpty() == true
        val adaptive = (obj["adaptiveFormats"] as? JsonArray)?.isNotEmpty() == true
        return progressive || adaptive
    }

    private fun JsonObject.toPlaybackInfo(): PlaybackInfo {
        fun heightOf(vararg labels: String): Int {
            for (label in labels) {
                Regex("(\\d+)p").find(label)?.groupValues?.get(1)?.toIntOrNull()?.let { return it }
            }
            return 0
        }

        // With local=true Invidious may return RELATIVE proxy paths like
        // "/latest_version?id=...". Prefix them with the server base so the
        // player gets an absolute URL. If in gateway mode, route Invidious
        // streams through the Next.js /api/invidious proxy.
        fun JsonObject.absoluteStreamUrl(): String {
            val raw = str("url")
            if (raw.isBlank()) return ""
            if (gatewayMode == true) {
                if (raw.startsWith("/api/invidious")) return "$baseUrl$raw"
                if (raw.startsWith("/")) return "$baseUrl/api/invidious$raw"

                // For absolute URLs, if it's hosted by Invidious (not Google CDN), proxy through gateway
                val uri = runCatching { android.net.Uri.parse(raw) }.getOrNull()
                val host = uri?.host?.lowercase().orEmpty()
                val isGoogleCdn = host.contains("googlevideo.com") || host.contains("ytimg.com") || host.contains("youtube.com")
                val path = uri?.path.orEmpty()
                val query = uri?.query?.let { "?$it" }.orEmpty()
                if (!isGoogleCdn && (path.startsWith("/videoplayback") || path.startsWith("/latest_version") || path.startsWith("/api/"))) {
                    return "$baseUrl/api/invidious$path$query"
                }
            } else {
                if (raw.startsWith("/")) {
                    return if (baseUrl.isNotBlank()) "$baseUrl$raw" else raw
                }
            }
            return when {
                raw.startsWith("http://") || raw.startsWith("https://") -> raw
                raw.startsWith("//") -> "https:$raw"
                else -> raw
            }
        }

        fun JsonObject.format(hasAudio: Boolean): PlaybackFormat = PlaybackFormat(
            formatId = str("itag"),
            height = heightOf(str("qualityLabel"), str("resolution")),
            width = num("width").toInt(),
            vcodec = if (hasAudio) str("type").substringAfter("codecs=").trim('"', ' ', ';') else "",
            acodec = if (hasAudio) "mp4a" else "",
            ext = str("type").substringAfter('/').substringBefore(';'),
            bandwidth = num("bitrate").toInt(),
            filesize = num("filesize", "clen"),
            url = absoluteStreamUrl(),
            hasAudio = hasAudio
        )

        val videoOnly = (this["adaptiveFormats"] as? JsonArray ?: JsonArray(emptyList()))
            .mapNotNull { it as? JsonObject }
            .filter { f -> f.str("type").startsWith("video/") && f.str("url").isNotBlank() }
            .map { it.format(false) }
            .sortedByDescending { it.height }

        val progressive = (this["formatStreams"] as? JsonArray ?: JsonArray(emptyList()))
            .mapNotNull { it as? JsonObject }
            .filter { it.str("url").isNotBlank() }
            .map { it.format(true) }
            .sortedByDescending { it.height }

        val bestAudio = (this["adaptiveFormats"] as? JsonArray ?: JsonArray(emptyList()))
            .mapNotNull { it as? JsonObject }
            .filter { f -> f.str("type").startsWith("audio/") && f.str("url").isNotBlank() }
            .maxByOrNull { it.num("bitrate") }
            ?.let { f ->
                PlaybackFormat(
                    formatId = f.str("itag"),
                    height = 0,
                    bandwidth = f.num("bitrate").toInt(),
                    filesize = f.num("filesize", "clen"),
                    acodec = f.str("type").substringAfter("codecs=").trim('"', ' ', ';'),
                    ext = f.str("type").substringAfter('/').substringBefore(';'),
                    url = f.absoluteStreamUrl(),
                    hasAudio = true
                )
            }

        return PlaybackInfo(
            title = str("title"),
            duration = num("lengthSeconds").toDouble(),
            videoFormats = progressive + videoOnly,
            audioFormat = bestAudio
        )
    }

    /**
     * Fetches video metadata, related recommendations, and playback formats in
     * a single `/videos/{id}` round trip (avoiding duplicate watch-page fetches).
     */
    suspend fun getVideoBundle(videoId: String, relatedLimit: Int = 15): VideoBundle? {
        resolveGateway()
        var o = getObject("videos/$videoId?local=true")
        if (!hasStreams(o)) {
            Log.d(TAG, "getVideoBundle($videoId): local=true returned no formats, falling back to direct video info")
            val direct = getObject("videos/$videoId")
            if (direct != null) o = direct
        }
        val obj = o ?: return null
        val video = obj.toVideo().copy(description = obj.str("description"))
        val related = (obj["recommendedVideos"] as? JsonArray ?: JsonArray(emptyList()))
            .mapNotNull { it as? JsonObject }
            .map { it.toVideo() }
            .take(relatedLimit)
        return VideoBundle(
            video = video,
            relatedVideos = related,
            playbackInfo = obj.toPlaybackInfo()
        )
    }

    /**
     * Builds PlaybackInfo from the Invidious video payload:
     *  - progressive formatStreams become combined (has_audio=true) formats
     *  - adaptiveFormats video/mp4 entries become video-only formats
     *  - highest-bitrate audio/mp4 becomes audio_format
     */
    suspend fun getPlaybackInfo(videoId: String, audio: String = "opus"): PlaybackInfo {
        resolveGateway()
        // 1. Try local=true first (proxies video/audio bytes via Invidious)
        var o = getObject("videos/$videoId?local=true")

        if (!hasStreams(o)) {
            Log.d(TAG, "getPlaybackInfo($videoId): local=true returned no formats, falling back to direct video info")
            o = getObject("videos/$videoId")
        }

        return o?.toPlaybackInfo() ?: PlaybackInfo()
    }

    suspend fun getRelatedVideos(videoId: String, limit: Int = 15): List<VideoData> {
        val o = getObject("videos/$videoId") ?: return emptyList()
        return (o["recommendedVideos"] as? JsonArray ?: JsonArray(emptyList()))
            .mapNotNull { it as? JsonObject }
            .map { it.toVideo() }
            .take(limit)
    }

    suspend fun getCommentsPage(
        videoId: String,
        continuation: String? = null,
        sortBy: String = "top"
    ): CommentsPage {
        val params = buildMap {
            put("sort_by", sortBy)
            if (!continuation.isNullOrBlank()) {
                put("continuation", continuation)
            }
        }
        val obj = getObject("comments/$videoId", params) ?: return CommentsPage()
        val continuationToken = obj.str("continuation").takeIf { it.isNotBlank() }
        val commentCount = obj.num("commentCount").toInt().takeIf { it > 0 }

        val rawComments = (obj["comments"] as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()
        val comments = rawComments.map { c ->
            Comment(
                id = c.str("commentId"),
                text = c.str("contentHtml", "content", "commentText"),
                author = c.str("author"),
                authorId = c.str("authorId"),
                authorThumbnail = c.thumbList("authorThumbnails"),
                likes = c.num("likeCount").toInt(),
                published = c.str("publishedText"),
                timestamp = c.str("publishedText", "timestamp")
            )
        }
        return CommentsPage(
            comments = comments,
            continuation = continuationToken,
            commentCount = commentCount
        )
    }

    suspend fun getComments(videoId: String, limit: Int = 20): List<Comment> {
        val page = getCommentsPage(videoId)
        return page.comments.take(limit)
    }

    // --- channels --------------------------------------------------------------

    suspend fun getChannelInfo(channelId: String): ChannelInfo? =
        getObject("channels/$channelId")?.toChannel()

    suspend fun getChannelPage(channelId: String, limit: Int = 48): ChannelInfo? =
        getChannelInfo(channelId)

    suspend fun getChannelVideos(channelId: String, limit: Int = 48): List<VideoData> =
        getJsonArray(
            "channels/$channelId/videos",
            mapOf("sort_by" to "newest")
        ).map { it.toVideo() }.take(limit)

    suspend fun getChannelAvatars(ids: String): Map<String, ChannelInfo> {
        val wanted = ids.split(",").map { it.trim() }.filter { it.isNotBlank() }.take(20)
        val result = mutableMapOf<String, ChannelInfo>()
        for (id in wanted) {
            getChannelInfo(id)?.let { result[id] = it }
        }
        return result
    }

    // --- personal storage --------------------------------------------------------
    // History and likes are tracked locally (Room). Subscriptions use the
    // Invidious authenticated endpoints when a token is configured in Settings;
    // without one they answer gracefully in anonymous mode.

    suspend fun getHistory(limit: Int = 50): List<VideoData> = emptyList()

    suspend fun addToHistory(videoId: String, title: String, thumbnail: String, uploader: String): Boolean = true

    suspend fun getLiked(limit: Int = 50): List<VideoData> = emptyList()

    /**
     * Authenticated channel list: GET /auth/subscriptions.
     * When the app has no local token the request still goes out: a KV-Tube
     * gateway injects its server-side Invidious token, so subscriptions work
     * on your own instance without any manual setup.
     */
    suspend fun getSubscriptions(): List<Subscription> {
        return getJsonArray("auth/subscriptions", auth = true)
            .mapNotNull { o ->
                val id = o.str("authorId")
                if (id.isBlank()) null else Subscription(
                    channelId = id,
                    channelName = o.str("author"),
                    channelAvatar = o.thumbList("authorThumbnails")
                )
            }
    }

    /**
     * Authenticated subscription feed: GET /auth/feed?max_results=N.
     *
     * Invidious puts most fresh uploads under "notifications" instead of
     * "videos" (with many subscriptions nearly everything arrives as a
     * notification), so both lists are merged, deduped and sorted
     * newest-first — otherwise the feed looks almost empty.
     *
     * Returns null when the request itself failed (network problem, timeout,
     * or the instance rejected the credentials); an empty list means the
     * instance answered but the account has no feed items.
     */
    suspend fun getSubscriptionFeed(
        perChannel: Int = 5,
        channels: Int = 20,
        offset: Int = 0,
        page: Int = 1
    ): List<VideoData>? {
        val maxResults = (perChannel * channels).coerceIn(10, 100)
        val body = getBody(
            "auth/feed",
            mapOf("max_results" to maxResults.toString(), "page" to page.coerceAtLeast(1).toString()),
            auth = true
        ) ?: return null
        val element = try {
            json.parseToJsonElement(body)
        } catch (e: Exception) {
            Log.e(TAG, "GET auth/feed parse error: ${e.message}")
            return null
        }
        return parseSubscriptionFeed(element)
            .distinctBy { it.str("videoId") }
            .map { it.toVideo() }
            .sortedLatestFirst()
            .drop(offset)
    }

    /**
     * Remote subscribe: POST /auth/subscriptions/{channel_id} (204 on success).
     * Invidious reads the channel from the URL path — a JSON body on the
     * collection URL is rejected.
     */
    suspend fun subscribe(channelId: String, channelName: String, channelAvatar: String): Boolean {
        if (baseUrl.isBlank()) return false
        return try {
            client.post(api("auth/subscriptions/$channelId")) {
                applyAuth(this)
            }.status.isSuccess()
        } catch (e: Exception) {
            Log.e(TAG, "subscribe error: ${e.message}")
            false
        }
    }

    suspend fun unsubscribe(channelId: String): Boolean {
        if (baseUrl.isBlank()) return false
        return try {
            client.delete(api("auth/subscriptions/$channelId")) {
                applyAuth(this)
            }.status.isSuccess()
        } catch (e: Exception) {
            Log.e(TAG, "unsubscribe error: ${e.message}")
            false
        }
    }

    suspend fun isSubscribed(channelId: String): Boolean {
        if (baseUrl.isBlank()) return false
        return getJsonArray("auth/subscriptions", auth = true)
            .any { it.str("authorId") == channelId }
    }

    /** Outcome of an authenticated request against the instance. */
    enum class TokenCheck { VALID, REJECTED, NO_TOKEN, UNREACHABLE }

    /**
     * Cheap authenticated probe (GET /auth/preferences, ~1 KB) used only when
     * the subscriptions page came back empty, to tell an expired/invalid
     * token apart from a server that is simply unreachable.
     */
    suspend fun checkToken(): TokenCheck {
        if (baseUrl.isBlank()) return TokenCheck.UNREACHABLE
        if (authToken.isBlank()) return TokenCheck.NO_TOKEN
        return try {
            val resp = client.get(api("auth/preferences")) { applyAuth(this) }
            when {
                resp.status.isSuccess() -> TokenCheck.VALID
                resp.status.value == 401 || resp.status.value == 403 -> TokenCheck.REJECTED
                else -> TokenCheck.UNREACHABLE
            }
        } catch (e: Exception) {
            TokenCheck.UNREACHABLE
        }
    }

    suspend fun checkServerStatus(): Boolean {
        if (baseUrl.isBlank()) return false
        return try {
            resolveGateway()
            client.get(api("stats")).status.isSuccess()
        } catch (e: Exception) {
            false
        }
    }
}

internal fun sanitizeTrendingVideos(items: List<VideoData>): List<VideoData> {
    val usable = items.filter {
        it.id.isNotBlank() && it.title.isNotBlank() &&
            (it.isLive || it.viewCount > 0L || it.durationSeconds > 0L)
    }
    val duplicateEpochs = usable
        .filter { !it.isLive && it.publishedUnix > 0L }
        .groupingBy { it.publishedUnix }
        .eachCount()
        .filterValues { it >= 2 }
        .keys

    return usable.map { video ->
        val bogusZeroAge = !video.isLive && isZeroAgePlaceholder(video.published)
        val suspiciousUniform = !video.isLive &&
            video.publishedUnix in duplicateEpochs &&
            (video.viewCount == 0L || video.published.isBlank() || isZeroAgePlaceholder(video.published))
        if (bogusZeroAge || suspiciousUniform) {
            video.copy(published = "", publishedUnix = 0L, uploadedAt = "")
        } else {
            video
        }
    }
}

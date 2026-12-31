package com.kvtube.android.data.api

import com.kvtube.android.data.auth.YouTubeAuthManager
import com.kvtube.android.data.model.ChannelInfo
import com.kvtube.android.data.model.Comment
import com.kvtube.android.data.model.CommentsPage
import com.kvtube.android.data.model.PlaybackInfo
import com.kvtube.android.data.model.Subscription
import com.kvtube.android.data.model.VideoData
import com.kvtube.android.data.isZeroAgePlaceholder
import com.kvtube.android.data.sortedLatestFirst
import io.ktor.client.HttpClient
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * Standalone YouTube Innertube API facade (v2.0).
 *
 * Zero Invidious / Companion dependency: all calls delegate directly to
 * [YouTubeInnertubeClient] and [YouTubeAuthManager].
 */
class KVApi(
    private val client: HttpClient,
    private val json: Json,
    private val innertube: YouTubeInnertubeClient? = null,
    private val authManager: YouTubeAuthManager? = null
) {
    companion object {
        private const val DEFAULT_BASE_URL = ""

        fun normalizeUrl(raw: String): String {
            var s = raw.trim().trimEnd('/')
            if (s.isBlank()) return ""
            if (!s.startsWith("http://") && !s.startsWith("https://")) {
                s = "https://$s"
            }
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

        @OptIn(ExperimentalEncodingApi::class)
        internal fun usesBearerToken(rawToken: String): Boolean {
            val token = rawToken.trim().removeSurrounding("\"")
            if (token.startsWith("{")) return true
            val compact = token.replace("-", "+").replace("_", "/")
                .filterNot { it.isWhitespace() }
                .trimEnd('=')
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

    @Volatile private var baseUrl: String = DEFAULT_BASE_URL
    @Volatile private var authToken: String = ""
    @Volatile private var gatewayMode: Boolean? = false
    var onGatewayResolved: ((String, Boolean) -> Unit)? = null

    fun setServerUrl(url: String, cachedGatewayMode: Boolean? = null) {
        baseUrl = normalizeUrl(url)
        gatewayMode = cachedGatewayMode ?: false
    }

    fun isGateway(): Boolean = false
    fun gatewayHost(): String? = null
    suspend fun dashManifestUrl(videoId: String): String? = null
    suspend fun directShortStreamUrl(videoId: String): String? = null
    fun setToken(token: String) { authToken = token.trim() }
    fun getServerUrl(): String = baseUrl

    data class ServerCheckResult(
        val ok: Boolean,
        val isGateway: Boolean = false,
        val version: String = "",
        val latencyMs: Long = 0L,
        val message: String = "",
        val troubleshootTip: String? = null
    )

    suspend fun testServerConnection(testUrl: String): ServerCheckResult =
        ServerCheckResult(
            ok = true,
            isGateway = false,
            version = "standalone-innertube-2.0",
            latencyMs = 0L,
            message = "Standalone YouTube Innertube mode active"
        )

    data class ShortsPage(
        val videos: List<VideoData>,
        val continuation: String? = null
    )

    data class VideoBundle(
        val video: VideoData,
        val relatedVideos: List<VideoData>,
        val playbackInfo: PlaybackInfo
    )

    suspend fun getShortsFeed(region: String = "GLOBAL", continuation: String? = null): ShortsPage? {
        val yt = innertube ?: return null
        val vids = yt.getShortsFeed(region = region, limit = 20)
        return ShortsPage(videos = vids, continuation = null)
    }

    suspend fun search(
        query: String,
        limit: Int = 30,
        region: String = "",
        page: Int = 1,
        sortBy: String? = null,
        date: String? = null,
        features: String? = null,
        duration: String? = null
    ): List<VideoData> {
        val yt = innertube ?: return emptyList()
        return yt.search(query = query, region = region, limit = limit, sortBy = sortBy ?: "relevance")
    }

    suspend fun getPopular(limit: Int = 40): List<VideoData> {
        val yt = innertube ?: return emptyList()
        return yt.getHomeFeed(region = "VN", limit = limit)
    }

    suspend fun getHomeFeed(limit: Int = 30, offset: Int = 0, region: String = ""): List<VideoData> {
        val yt = innertube ?: return emptyList()
        return yt.getHomeFeed(region = region.ifBlank { "VN" }, limit = limit)
    }

    suspend fun getTrending(limit: Int = 20, region: String = "", page: Int = 1): List<VideoData> {
        val yt = innertube ?: return emptyList()
        return sanitizeTrendingVideos(yt.getHomeFeed(region = region.ifBlank { "VN" }, limit = limit))
    }

    suspend fun getVideoInfo(videoId: String): VideoData {
        val yt = innertube ?: return VideoData(id = videoId)
        return yt.getVideoBundle(videoId).video
    }

    suspend fun getVideoBundle(videoId: String, relatedLimit: Int = 15): VideoBundle? {
        val yt = innertube ?: return null
        return yt.getVideoBundle(videoId, relatedLimit = relatedLimit)
    }

    suspend fun getPlaybackInfo(videoId: String, audio: String = "opus"): PlaybackInfo {
        val yt = innertube ?: return PlaybackInfo()
        return yt.getVideoBundle(videoId).playbackInfo
    }

    suspend fun getRelatedVideos(videoId: String, limit: Int = 15): List<VideoData> {
        val yt = innertube ?: return emptyList()
        return yt.getVideoBundle(videoId, relatedLimit = limit).relatedVideos
    }

    suspend fun getCommentsPage(
        videoId: String,
        continuation: String? = null,
        sortBy: String = "top"
    ): CommentsPage {
        val yt = innertube ?: return CommentsPage(emptyList(), null, null)
        return yt.getCommentsPage(videoId, continuation)
    }

    suspend fun getComments(videoId: String, limit: Int = 20): List<Comment> {
        return getCommentsPage(videoId).comments.take(limit)
    }

    suspend fun getChannelInfo(channelId: String): ChannelInfo? {
        val yt = innertube ?: return null
        return yt.getChannelWithVideos(channelId, limit = 1).first
    }

    suspend fun getChannelPage(channelId: String, limit: Int = 48): ChannelInfo? =
        getChannelInfo(channelId)

    suspend fun getChannelVideos(channelId: String, limit: Int = 48): List<VideoData> {
        val yt = innertube ?: return emptyList()
        return yt.getChannelWithVideos(channelId, limit = limit).second
    }

    suspend fun getChannelAvatars(ids: String): Map<String, ChannelInfo> = emptyMap()

    suspend fun getHistory(limit: Int = 50): List<VideoData> = emptyList()
    suspend fun addToHistory(videoId: String, title: String, thumbnail: String, uploader: String): Boolean = true
    suspend fun getLiked(limit: Int = 50): List<VideoData> = emptyList()

    suspend fun getSubscriptions(): List<Subscription> {
        val yt = innertube ?: return emptyList()
        return yt.getSubscriptions()
    }

    suspend fun getSubscriptionFeed(
        perChannel: Int = 10,
        channels: Int = 30,
        page: Int = 1
    ): List<VideoData> {
        val yt = innertube ?: return emptyList()
        if (page > 1) return emptyList()
        return yt.getSubscriptionFeed(limit = (perChannel * channels).coerceAtMost(80)).sortedLatestFirst()
    }

    suspend fun subscribe(channelId: String, channelName: String, channelAvatar: String): Boolean = true
    suspend fun unsubscribe(channelId: String): Boolean = true
    suspend fun isSubscribed(channelId: String): Boolean = false

    enum class TokenCheck { VALID, REJECTED, NO_TOKEN, UNREACHABLE }

    suspend fun checkToken(): TokenCheck {
        val am = authManager ?: return TokenCheck.NO_TOKEN
        val token = am.getValidAccessToken()
        return if (!token.isNullOrBlank()) TokenCheck.VALID else TokenCheck.NO_TOKEN
    }

    suspend fun checkServerStatus(): Boolean = true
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

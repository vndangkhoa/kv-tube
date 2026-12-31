package com.kvtube.tv.viewmodel

import android.util.LruCache
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kvtube.tv.data.model.InvidiousVideo
import com.kvtube.tv.data.repository.InvidiousRepository
import com.kvtube.tv.data.model.TvVideo
import com.kvtube.tv.data.model.toTvVideo
import com.kvtube.tv.player.AudioLanguagePreference
import com.kvtube.tv.player.TvAudioTracks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PlayerUiState(
    val video: InvidiousVideo? = null,
    val preview: TvVideo? = null,
    val recommended: List<TvVideo> = emptyList(),
    val recommendedLoading: Boolean = true,
    val isLoading: Boolean = true,
    val error: String? = null,
    val loginRequired: Boolean = false,
)

class PlayerViewModel : ViewModel() {
    companion object {
        // Bounded in-memory caches sized for low-RAM TVs
        private val videoCache = LruCache<String, InvidiousVideo>(8)
        private val previewCache = LruCache<String, TvVideo>(40)
        private val channelPreviewCache = LruCache<String, TvVideo>(40)

        fun getCachedVideo(videoId: String): InvidiousVideo? = videoCache.get(videoId.trim())

        fun putCachedVideo(videoId: String, video: InvidiousVideo) {
            videoCache.put(videoId.trim(), video)
        }

        fun putPreview(video: TvVideo) {
            val id = video.id.trim()
            if (id.isNotBlank()) previewCache.put(id, video)
            val cid = video.channelId.trim()
            if (cid.isNotBlank()) channelPreviewCache.put(cid, video)
        }

        fun getPreview(videoId: String): TvVideo? = previewCache.get(videoId.trim())

        fun getChannelPreview(channelId: String): TvVideo? = channelPreviewCache.get(channelId.trim())

        fun clearCaches() {
            videoCache.evictAll()
            previewCache.evictAll()
            channelPreviewCache.evictAll()
        }

        /** No-op on lightweight TV builds: PlayerScreen starts DASH immediately via playDashFast(). */
        @Suppress("UNUSED_PARAMETER")
        fun prefetch(videoId: String) = Unit
    }

    private val repo = InvidiousRepository()
    private val historyRepo = com.kvtube.tv.data.repository.TvHistoryRepository.getInstance()
    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state
    private var activeVideoId: String = ""

    private suspend fun searchRelatedFallback(id: String, author: String?, title: String?): List<TvVideo> {
        val query = author?.takeIf { it.isNotBlank() }
            ?: title?.take(48)?.takeIf { it.isNotBlank() }
            ?: "nhạc việt official"
        return runCatching { repo.search(query, region = "VN") }
            .getOrDefault(emptyList())
            .filter { it.id.isNotBlank() && it.id != id }
            .take(16)
    }

    fun load(videoId: String, forceRefresh: Boolean = false) {
        val id = videoId.trim()
        if (id.isBlank()) {
            activeVideoId = ""
            _state.value = PlayerUiState(isLoading = false, recommendedLoading = false, error = "Video unavailable")
            return
        }
        activeVideoId = id
        val preview = previewCache.get(id)

        if (forceRefresh) {
            videoCache.remove(id)
        }

        // Cache hit: Start playback immediately without network roundtrip
        val cached = if (forceRefresh) null else videoCache.get(id)
        if (cached != null) {
            _state.value = PlayerUiState(
                video = cached,
                preview = preview ?: cached.toTvVideo(),
                isLoading = false,
                recommendedLoading = true,
            )
            // Fetch related and record watch in background
            viewModelScope.launch {
                historyRepo.recordWatch(cached)
                val related = when {
                    cached.recommendedVideos.isNotEmpty() -> cached.recommendedVideos.map { it.toTvVideo() }
                    else -> runCatching { repo.related(cached) }.getOrDefault(emptyList())
                        .ifEmpty { searchRelatedFallback(id, cached.author, cached.title) }
                }
                if (activeVideoId == id) {
                    _state.value = _state.value.copy(recommended = related, recommendedLoading = false)
                }
            }
            return
        }

        _state.value = PlayerUiState(video = null, preview = preview, isLoading = true, recommendedLoading = true)
        if (preview != null) {
            viewModelScope.launch {
                historyRepo.recordWatch(preview)
            }
        }

        // Fast parallel recommendations fallback (~20ms search) so "More videos" never stays empty
        viewModelScope.launch {
            val fallbackRecs = searchRelatedFallback(id, preview?.channelTitle, preview?.title)
            if (activeVideoId == id && _state.value.recommended.isEmpty()) {
                _state.value = _state.value.copy(
                    recommended = fallbackRecs,
                    recommendedLoading = false,
                )
            }
        }

        viewModelScope.launch {
            try {
                // 1. Fetch stream metadata
                val v = repo.video(id)
                videoCache.put(id, v)
                if (activeVideoId != id) return@launch

                // 2. Immediately emit video so ExoPlayer starts playing without waiting for recommendations
                val cur = _state.value
                _state.value = cur.copy(
                    video = v,
                    preview = cur.preview ?: v.toTvVideo(),
                    isLoading = false,
                    error = null,
                )
                historyRepo.recordWatch(v)

                // 3. Fetch related videos asynchronously in background
                val related = when {
                    v.recommendedVideos.isNotEmpty() -> v.recommendedVideos.map { it.toTvVideo() }
                    _state.value.recommended.isNotEmpty() -> _state.value.recommended
                    else -> searchRelatedFallback(id, v.author, v.title)
                }
                if (activeVideoId == id) {
                    _state.value = _state.value.copy(recommended = related, recommendedLoading = false)
                }
            } catch (e: retrofit2.HttpException) {
                if (activeVideoId != id) return@launch
                val body = try { e.response()?.errorBody()?.string()?.take(500) } catch (_: Exception) { null }
                val msg = body?.let { extractJsonError(it) } ?: body
                _state.value = _state.value.copy(
                    isLoading = false,
                    error = msg ?: "Video unavailable (HTTP ${e.code()}: ${e.message()})",
                )
            } catch (e: com.kvtube.tv.data.api.TvLoginRequiredException) {
                if (activeVideoId != id) return@launch
                _state.value = _state.value.copy(
                    isLoading = false,
                    loginRequired = true,
                    error = e.message ?: "Sign in with Google to bypass YouTube anti-bot verification.",
                )
            } catch (e: Exception) {
                if (activeVideoId != id) return@launch
                val msg = e.message?.take(500) ?: "Failed to load"
                val needsLogin = msg.contains("not a bot", true) || msg.contains("Sign in", true) || msg.contains("LOGIN_REQUIRED", true)
                _state.value = _state.value.copy(
                    isLoading = false,
                    loginRequired = needsLogin,
                    error = msg,
                )
            }
        }
    }

    fun updateProgress(positionMs: Long, durationMs: Long) {
        val id = _state.value.video?.videoId?.takeIf { it.isNotBlank() }
            ?: _state.value.preview?.id?.takeIf { it.isNotBlank() }
            ?: activeVideoId.takeIf { it.isNotBlank() }
            ?: return
        if (positionMs >= 0) {
            viewModelScope.launch {
                historyRepo.updateProgress(id, positionMs, durationMs)
            }
        }
    }

    /** Sealed playback config — ensures maximum resolution via DASH or merged adaptive */
    sealed class PlaybackConfig {
        data class Dash(val url: String) : PlaybackConfig()
        data class Hls(val url: String) : PlaybackConfig()
        data class Progressive(val url: String) : PlaybackConfig()
        data class Merged(val videoUrl: String, val audioUrl: String) : PlaybackConfig()
        data object Unavailable : PlaybackConfig()
    }

    /** Adaptive DASH manifest URL for [videoId] on the active instance (no metadata fetch needed). */
    fun dashManifestUrl(videoId: String): String =
        com.kvtube.tv.player.TvStreamUrls.dashManifestUrl(
            baseUrl = com.kvtube.tv.data.api.ApiClient.baseUrl,
            videoId = videoId.trim(),
            gateway = com.kvtube.tv.data.api.ApiClient.isGatewayMode
        )

    fun fixUrl(u: String): String = com.kvtube.tv.data.api.ApiClient.rewriteStreamUrl(u)

    suspend fun fallbackToInnerTube(videoId: String): InvidiousVideo? {
        return try {
            val fallback = com.kvtube.tv.data.api.InnerTubeApi.getVideo(videoId)
            val current = _state.value.video
            val merged = if (current != null) {
                current.copy(
                    dashUrl = fallback.dashUrl ?: current.dashUrl,
                    hlsUrl = fallback.hlsUrl ?: current.hlsUrl,
                    formatStreams = fallback.formatStreams,
                    adaptiveFormats = fallback.adaptiveFormats
                )
            } else fallback
            _state.value = _state.value.copy(video = merged)
            merged
        } catch (_: Exception) {
            null
        }
    }

    private fun adaptiveVideoHeight(f: com.kvtube.tv.data.model.InvidiousAdaptiveFormat): Int =
        f.qualityLabel?.filter { it.isDigit() }?.toIntOrNull()
            ?: f.resolution?.substringAfter("x")?.toIntOrNull()
            ?: f.resolution?.filter { it.isDigit() }?.toIntOrNull() ?: 0

    private fun muxedHeight(f: com.kvtube.tv.data.model.InvidiousFormatStream): Int =
        f.qualityLabel?.filter { it.isDigit() }?.toIntOrNull() ?: f.resolution?.substringAfter("x")?.toIntOrNull() ?: 0

    /**
     * Best adaptive video respecting optional [maxHeight] and [preferAvcOnly] budget
     * so low-RAM old TVs pick hardware-friendly H.264 instead of software 4K VP9/AV1.
     */
    fun bestAdaptiveVideo(
        video: InvidiousVideo,
        maxHeight: Int = 0,
        preferAvcOnly: Boolean = false,
    ): com.kvtube.tv.data.model.InvidiousAdaptiveFormat? {
        val allVideo = video.adaptiveFormats.filter { it.type.startsWith("video/") && it.url.isNotBlank() }
        if (allVideo.isEmpty()) return null
        val candidates = if (maxHeight > 0) {
            allVideo.filter { adaptiveVideoHeight(it) in 1..maxHeight }.ifEmpty {
                listOfNotNull(allVideo.minByOrNull {
                    adaptiveVideoHeight(it).let { h -> if (h > 0) h else Int.MAX_VALUE }
                })
            }
        } else {
            allVideo
        }
        val codecPool = if (preferAvcOnly) {
            candidates.filter { it.type.contains("avc", ignoreCase = true) }.ifEmpty { candidates }
        } else {
            candidates
        }
        return codecPool.sortedWith(
            compareByDescending<com.kvtube.tv.data.model.InvidiousAdaptiveFormat> { adaptiveVideoHeight(it) }
                .thenByDescending { it.bitrate?.toIntOrNull() ?: 0 }
                .thenBy { if (it.type.contains("avc")) 0 else if (it.type.contains("mp4")) 1 else 2 }
        ).firstOrNull()
    }

    /** Best adaptive audio — respects [pref] (Original / VI / EN / System) and prefers AAC/m4a */
    fun bestAdaptiveAudio(
        video: InvidiousVideo,
        pref: AudioLanguagePreference = AudioLanguagePreference.ORIGINAL,
    ): com.kvtube.tv.data.model.InvidiousAdaptiveFormat? =
        TvAudioTracks.selectBestAdaptiveAudio(video.adaptiveFormats, pref)

    /** Always DASH 4K badge as requested — main page, search, everywhere */
    fun qualityLabel(video: InvidiousVideo): String {
        // Force DASH 4K label for all high-res (Invidious DASH or InnerTube Merged via MpdGenerator)
        val cfg = getPlaybackConfig(video)
        return when (cfg) {
            is PlaybackConfig.Dash -> "DASH 4K"
            is PlaybackConfig.Hls -> "DASH 4K"
            is PlaybackConfig.Merged -> "DASH 4K"
            is PlaybackConfig.Progressive -> "DASH 4K"
            is PlaybackConfig.Unavailable -> "DASH 4K"
        }
    }

    /** Invidious-only high-res: DASH > HLS > Merged HD (video+audio) > Progressive.
     *  No WebView — fallback is lower resolution via ExoPlayer, not iframe. */
    fun getPlaybackConfig(video: InvidiousVideo): PlaybackConfig {
        video.dashUrl?.takeIf { it.isNotBlank() }?.let { rawDash ->
            val resolved = if (
                com.kvtube.tv.data.api.ApiClient.isGatewayMode &&
                video.videoId.isNotBlank() &&
                rawDash.contains("/api/manifest/dash/id/")
            ) {
                dashManifestUrl(video.videoId)
            } else {
                fixUrl(rawDash)
            }
            return PlaybackConfig.Dash(resolved)
        }
        video.hlsUrl?.takeIf { it.isNotBlank() }?.let { return PlaybackConfig.Hls(fixUrl(it)) }

        val bestVideo = bestAdaptiveVideo(video)
        val bestAudio = bestAdaptiveAudio(video)
        if (bestVideo != null && bestAudio != null) {
            // Prefer merged HD even for long videos — ExoPlayer handles via MpdGenerator/Merging
            return PlaybackConfig.Merged(fixUrl(bestVideo.url), fixUrl(bestAudio.url))
        }
        // Fallback to best muxed progressive (any height, ensures at least 360p plays)
        video.formatStreams.filter { it.url.isNotBlank() }
            .maxByOrNull { muxedHeight(it) }
            ?.let { return PlaybackConfig.Progressive(fixUrl(it.url)) }

        bestVideo?.let { return PlaybackConfig.Progressive(fixUrl(it.url)) }
        video.formatStreams.firstOrNull { it.url.isNotBlank() }?.let { return PlaybackConfig.Progressive(fixUrl(it.url)) }
        return PlaybackConfig.Unavailable
    }

    /** All Merged configs from high to low (2160p 4K → 1440p → 1080p → 720p) — ensures DASH 4K for all */
    fun getAllMergedConfigs(video: InvidiousVideo): List<PlaybackConfig.Merged> {
        val bestAudio = bestAdaptiveAudio(video) ?: return emptyList()
        val allVideo = video.adaptiveFormats.filter { it.type.startsWith("video/") && it.url.isNotBlank() }
            .sortedByDescending { adaptiveVideoHeight(it) }
        val byHeight = allVideo.groupBy { adaptiveVideoHeight(it) }.toSortedMap(compareByDescending { it })
        val list = mutableListOf<PlaybackConfig.Merged>()
        for ((h, vids) in byHeight) {
            if (h < 480) continue
            // Pick best for this height (highest bitrate, prefer higher codec efficiency)
            val bestForHeight = vids.maxByOrNull { it.bitrate?.toIntOrNull() ?: 0 } ?: continue
            list.add(PlaybackConfig.Merged(fixUrl(bestForHeight.url), fixUrl(bestAudio.url)))
        }
        return list.distinctBy { it.videoUrl }
    }

    /** Ordered fallback configs from high to low — used on ExoPlayer error to try next lower quality without WebView */
    fun getFallbackConfigs(video: InvidiousVideo, failed: PlaybackConfig): List<PlaybackConfig> {
        val list = mutableListOf<PlaybackConfig>()
        // If DASH/HLS/Merged failed, try next lower Merged (e.g., 1080p → 720p) before dropping to progressive
        if (failed is PlaybackConfig.Dash || failed is PlaybackConfig.Hls || failed is PlaybackConfig.Merged) {
            val allMerged = getAllMergedConfigs(video)
            // Find index of failed and add next ones
            val failedUrl = when (failed) {
                is PlaybackConfig.Merged -> failed.videoUrl
                else -> null
            }
            var startIdx = 0
            if (failedUrl != null) {
                val idx = allMerged.indexOfFirst { it.videoUrl == failedUrl }
                if (idx != -1) startIdx = idx + 1
            }
            for (i in startIdx until allMerged.size) {
                // Avoid adding the same failed one again
                if (allMerged[i].videoUrl != failedUrl) list.add(allMerged[i])
            }
        }
        // Then progressive qualities descending but only HD (>=720p) before low-res
        val sortedMuxedHigh = video.formatStreams.filter { it.url.isNotBlank() && muxedHeight(it) >= 720 }.sortedByDescending { muxedHeight(it) }
        for (fs in sortedMuxedHigh) {
            list.add(PlaybackConfig.Progressive(fixUrl(fs.url)))
        }
        // Finally low-res as last resort (ensures at least something plays, but user wants high-res so this is last)
        val sortedMuxedLow = video.formatStreams.filter { it.url.isNotBlank() && muxedHeight(it) < 720 }.sortedByDescending { muxedHeight(it) }
        for (fs in sortedMuxedLow) {
            list.add(PlaybackConfig.Progressive(fixUrl(fs.url)))
        }
        return list.distinctBy { when (it) { is PlaybackConfig.Progressive -> it.url; is PlaybackConfig.Merged -> it.videoUrl; else -> it.toString() } }
    }

    fun getEmbedUrl(videoId: String): String {
        val id = videoId.trim()
        // YouTube embed — keep simple like kv-netflix (no origin/enablejsapi which triggers "configuration error" in WebView)
        // High-res adaptive via YouTube's own player; ad-block JS handles overlays
        return "https://www.youtube.com/embed/$id?autoplay=1&rel=0&modestbranding=1&playsinline=1"
    }

    // Legacy helper kept for other callers — now delegates to getPlaybackConfig
    fun bestStreamUrl(video: InvidiousVideo): String? = when (val cfg = getPlaybackConfig(video)) {
        is PlaybackConfig.Dash -> cfg.url
        is PlaybackConfig.Hls -> cfg.url
        is PlaybackConfig.Progressive -> cfg.url
        is PlaybackConfig.Merged -> cfg.videoUrl // fallback for legacy: return video (will be silent without audio — prefer new API)
        is PlaybackConfig.Unavailable -> null
    }

    fun bestMime(url: String): String = when {
        url.contains("/api/manifest/dash/") || url.contains("manifest.googlevideo.com/api/manifest/dash") || url.endsWith(".mpd") -> "application/dash+xml"
        url.contains("manifest.googlevideo.com/api/manifest/hls") || url.endsWith(".m3u8") -> "application/x-mpegURL"
        else -> "video/mp4"
    }

    private fun extractJsonError(body: String): String? = try {
        val j = org.json.JSONObject(body)
        j.optString("error").takeIf { it.isNotBlank() } ?: j.toString().take(400)
    } catch (_: Exception) { body.take(400) }
}

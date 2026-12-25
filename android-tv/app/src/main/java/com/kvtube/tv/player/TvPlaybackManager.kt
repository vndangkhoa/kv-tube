package com.kvtube.tv.player

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import com.kvtube.tv.data.api.ApiClient
import com.kvtube.tv.data.api.MpdGenerator
import com.kvtube.tv.data.model.InvidiousAdaptiveFormat
import com.kvtube.tv.data.model.InvidiousVideo
import com.kvtube.tv.viewmodel.PlayerViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Pure playback budget calculator so old low-RAM TVs enforce strict memory/buffer caps
 * and hardware-friendly H.264/FPS limits without OOM or LMK kills during long videos.
 */
data class TvPlaybackBudget(
    val isLowRamTier: Boolean,
    val isVeryLowRamTier: Boolean,
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val bufferForPlaybackMs: Int,
    val bufferForPlaybackAfterRebufferMs: Int,
    val backBufferMs: Int,
    val targetBufferBytes: Int,
    val maxAutoHeight: Int,
    val maxAutoFps: Int,
    val preferH264Only: Boolean,
    val initialBitrateBps: Long,
    val maxPersistedBitrateBps: Long,
) {
    companion object {
        fun resolve(
            isLowRamDevice: Boolean,
            totalRamBytes: Long,
            memoryClassMb: Int,
            displayHeightPx: Int,
        ): TvPlaybackBudget {
            val isVeryLowRam = isLowRamDevice ||
                (totalRamBytes in 1L..1_300_000_000L) ||
                (memoryClassMb in 1..128)
            val isLowRam = isVeryLowRam ||
                (totalRamBytes in 1L..2_500_000_000L) ||
                (memoryClassMb in 1..192)
            val safeDisplayH = displayHeightPx.coerceAtLeast(720)
            return if (isLowRam) {
                val capH = minOf(safeDisplayH, if (isVeryLowRam) 720 else 1080)
                TvPlaybackBudget(
                    isLowRamTier = true,
                    isVeryLowRamTier = isVeryLowRam,
                    minBufferMs = 5_000,
                    maxBufferMs = 15_000,
                    bufferForPlaybackMs = 500,
                    bufferForPlaybackAfterRebufferMs = 1_500,
                    backBufferMs = 0,
                    targetBufferBytes = 14 * 1024 * 1024,
                    maxAutoHeight = capH,
                    maxAutoFps = 30,
                    preferH264Only = true,
                    initialBitrateBps = 2_500_000L,
                    maxPersistedBitrateBps = 12_000_000L,
                )
            } else {
                TvPlaybackBudget(
                    isLowRamTier = false,
                    isVeryLowRamTier = false,
                    minBufferMs = 8_000,
                    maxBufferMs = 24_000,
                    bufferForPlaybackMs = 300,
                    bufferForPlaybackAfterRebufferMs = 1_000,
                    backBufferMs = 4_000,
                    targetBufferBytes = 28 * 1024 * 1024,
                    maxAutoHeight = displayHeightPx.coerceAtLeast(1080),
                    maxAutoFps = 60,
                    preferH264Only = false,
                    initialBitrateBps = 4_000_000L,
                    maxPersistedBitrateBps = 120_000_000L,
                )
            }
        }

        fun fromContext(context: Context): TvPlaybackBudget {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            val totalRam = runCatching {
                am?.getMemoryInfo(memInfo)
                memInfo.totalMem
            }.getOrDefault(0L)
            val isLowRamDevice = runCatching { am?.isLowRamDevice ?: false }.getOrDefault(false)
            val memClass = runCatching { am?.memoryClass ?: 0 }.getOrDefault(0)
            val dm = context.resources.displayMetrics
            val shortSide = minOf(dm.widthPixels, dm.heightPixels)
            return resolve(
                isLowRamDevice = isLowRamDevice,
                totalRamBytes = totalRam,
                memoryClassMb = memClass,
                displayHeightPx = if (shortSide > 0) shortSide else dm.heightPixels,
            )
        }
    }
}

/**
 * Reusable, application-scoped ExoPlayer manager for Android TV.
 *
 * Keeps codecs and audio sinks warm across screen transitions, eliminating the
 * 300–600ms cold-init latency on low-spec TV SoCs.
 */
@OptIn(UnstableApi::class)
class TvPlaybackManager private constructor(context: Context) {

    companion object {
        @Volatile
        private var instance: TvPlaybackManager? = null

        fun getInstance(context: Context): TvPlaybackManager =
            instance ?: synchronized(this) {
                instance ?: TvPlaybackManager(context.applicationContext).also { instance = it }
            }

        fun onMemoryPressureIfInitialized(isBackground: Boolean) {
            val mgr = instance ?: return
            if (isBackground && !runCatching { mgr.player.isPlaying }.getOrDefault(false)) {
                mgr.reset()
            }
        }
    }

    val budget: TvPlaybackBudget = TvPlaybackBudget.fromContext(context.applicationContext)

    val okHttpFactory: OkHttpDataSource.Factory = OkHttpDataSource.Factory(ApiClient.mediaOkHttp)
        .setUserAgent("com.google.android.youtube/20.10.38 (Linux; U; Android 11) gzip")
        .setDefaultRequestProperties(
            mapOf(
                "Referer" to "https://www.youtube.com/",
                "Origin" to "https://www.youtube.com"
            )
        )

    /**
     * Resolves gateway-relative segment URLs (`/companion/...`) onto `/api/invidious`
     * directly over OkHttp (bypassing disk CacheDataSource so ephemeral YouTube
     * chunk retries never collide on subrange offsets).
     */
    private val gatewayAwareUpstream = ResolvingDataSource.Factory(okHttpFactory) { dataSpec ->
        val host = if (ApiClient.isGatewayMode) {
            runCatching { java.net.URI(ApiClient.baseUrl).host }.getOrNull()
        } else null
        val original = dataSpec.uri.toString()
        val rewritten = TvStreamUrls.rewriteGatewayUrl(original, host)
        if (rewritten == original) dataSpec else dataSpec.withUri(Uri.parse(rewritten))
    }

    val dataSourceFactory: DefaultDataSource.Factory =
        DefaultDataSource.Factory(context.applicationContext, gatewayAwareUpstream)

    // ---- adaptive bitrate (ABR) ---------------------------------------------

    private val prefs = context.applicationContext.getSharedPreferences("kv_tv_playback", Context.MODE_PRIVATE)
    private var lastBandwidthPersistAt = 0L

    /** Meter seeded with the last measured throughput so the first segments
     *  already fit the connection instead of crawling up from the lowest rung. */
    private val bandwidthMeter: DefaultBandwidthMeter = DefaultBandwidthMeter.Builder(context.applicationContext)
        .apply {
            val saved = prefs.getLong("bw_bps", 0L)
            val seeded = if (saved >= 500_000L) {
                saved.coerceAtMost(budget.maxPersistedBitrateBps)
            } else {
                budget.initialBitrateBps
            }
            setInitialBitrateEstimate(seeded)
        }
        .build()

    private val hardwareAv1: Boolean = if (budget.isLowRamTier) {
        false
    } else {
        runCatching {
            MediaCodecUtil.getDecoderInfos(MimeTypes.VIDEO_AV1, false, false).any { it.hardwareAccelerated }
        }.getOrDefault(false)
    }

    private val hardwareVp9: Boolean = if (budget.isLowRamTier) {
        false
    } else {
        runCatching {
            MediaCodecUtil.getDecoderInfos(MimeTypes.VIDEO_VP9, false, false).any { it.hardwareAccelerated }
        }.getOrDefault(false)
    }

    private val deviceMemoryBudgetBytes: Int = budget.targetBufferBytes

    private val _bandwidthMbps = MutableStateFlow(0f)
    val bandwidthMbps: StateFlow<Float> = _bandwidthMbps.asStateFlow()

    private val _activeHeight = MutableStateFlow(0)
    val activeHeight: StateFlow<Int> = _activeHeight.asStateFlow()

    private val _targetQualityHeight = MutableStateFlow(
        TvSmartBuffer.normalizeHeight(prefs.getInt("video_quality_height", 0))
    )
    val targetQualityHeight: StateFlow<Int> = _targetQualityHeight.asStateFlow()

    private val _audioPreference = MutableStateFlow(
        AudioLanguagePreference.fromKey(prefs.getString("audio_pref", AudioLanguagePreference.ORIGINAL.key))
    )
    val audioPreference: StateFlow<AudioLanguagePreference> = _audioPreference.asStateFlow()

    private val _audioTracks = MutableStateFlow<List<TvAudioTrackOption>>(emptyList())
    val audioTracks: StateFlow<List<TvAudioTrackOption>> = _audioTracks.asStateFlow()

    private val _activeAudioTrack = MutableStateFlow<TvAudioTrackOption?>(null)
    val activeAudioTrack: StateFlow<TvAudioTrackOption?> = _activeAudioTrack.asStateFlow()

    @Volatile private var manualAudioOverrideId: String? = null
    @Volatile private var autoAppliedTrackSignature: String? = null
    @Volatile private var wasReadyPlaying: Boolean = false
    @Volatile private var lastSeekAtMs: Long = 0L
    @Volatile private var smoothPlayingSinceMs: Long = 0L

    @Volatile var isFastDashActive: Boolean = false
        private set

    /** 0 = Auto (stable ABR over the whole ladder); otherwise the locked max height. */
    val maxHeightCap: Int get() = _targetQualityHeight.value

    private fun applyVideoQualityConstraints(height: Int) {
        val normalized = TvSmartBuffer.normalizeHeight(height)
        prefs.edit().putInt("video_quality_height", normalized).apply()
        _targetQualityHeight.value = normalized
        loadControl.setTargetHeight(normalized)

        val preferredMimes = if (budget.preferH264Only) {
            arrayOf(MimeTypes.VIDEO_H264)
        } else {
            TvSmartBuffer.preferredVideoMimeTypes(normalized, hardwareAv1, hardwareVp9)
        }
        val builder = trackSelector.buildUponParameters()
            .clearVideoSizeConstraints()
            .clearViewportSizeConstraints()
            .setAllowVideoMixedMimeTypeAdaptiveness(false)
            .setExceedVideoConstraintsIfNecessary(true)
            .setPreferredVideoMimeTypes(*preferredMimes)
        if (normalized > 0) {
            // Lock to the highest available track within the chosen resolution cap so it never ping-pongs.
            builder.setMaxVideoSize(Int.MAX_VALUE, normalized)
                .setMaxVideoFrameRate(budget.maxAutoFps)
                .setForceHighestSupportedBitrate(true)
        } else {
            builder.setMaxVideoSize(Int.MAX_VALUE, budget.maxAutoHeight)
                .setMaxVideoFrameRate(budget.maxAutoFps)
                .setForceHighestSupportedBitrate(false)
        }
        trackSelector.setParameters(builder)
    }

    /**
     * Applies a resolution cap (or 0 for Auto) by updating track-selection
     * constraints and smart buffer depth without tearing down the media source.
     */
    fun setMaxHeight(cap: Int) {
        applyVideoQualityConstraints(cap)
    }

    /** Temporarily steps video resolution down one tier after stall/codec errors without changing saved prefs. */
    fun stepDownForStall() {
        val active = _activeHeight.value.takeIf { it > 0 } ?: maxHeightCap.takeIf { it > 0 } ?: budget.maxAutoHeight
        val nextCap = when {
            active > 1080 -> 1080
            active > 720 -> 720
            active > 480 -> 480
            else -> 360
        }
        trackSelector.setParameters(
            trackSelector.buildUponParameters()
                .setMaxVideoSize(Int.MAX_VALUE, nextCap)
                .setMaxVideoFrameRate(30)
                .setForceHighestSupportedBitrate(false)
        )
    }

    private fun applyAudioTrackSelectorDefaults(pref: AudioLanguagePreference) {
        val builder = trackSelector.buildUponParameters()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
        when (pref) {
            AudioLanguagePreference.ORIGINAL -> {
                builder.setPreferredAudioLanguages()
                builder.setPreferredAudioRoleFlags(C.ROLE_FLAG_MAIN)
            }
            AudioLanguagePreference.VIETNAMESE -> {
                builder.setPreferredAudioLanguages("vi")
                builder.setPreferredAudioRoleFlags(C.ROLE_FLAG_MAIN)
            }
            AudioLanguagePreference.ENGLISH -> {
                builder.setPreferredAudioLanguages("en")
                builder.setPreferredAudioRoleFlags(0)
            }
            AudioLanguagePreference.DEVICE -> {
                builder.setPreferredAudioLanguages()
                builder.setPreferredAudioRoleFlags(0)
            }
        }
        trackSelector.setParameters(builder)
    }

    private fun clearAudioTrackStateForNewMedia() {
        manualAudioOverrideId = null
        autoAppliedTrackSignature = null
        _audioTracks.value = emptyList()
        _activeAudioTrack.value = null
        applyAudioTrackSelectorDefaults(_audioPreference.value)
    }

    fun prepareForNewVideo() {
        wasReadyPlaying = false
        smoothPlayingSinceMs = 0L
        loadControl.onNewVideo()
        clearAudioTrackStateForNewMedia()
    }

    fun onPlaybackTick(isPlaying: Boolean) {
        if (isPlaying) {
            val now = SystemClock.elapsedRealtime()
            if (smoothPlayingSinceMs == 0L) {
                smoothPlayingSinceMs = now
            } else if (now - smoothPlayingSinceMs >= 60_000L) {
                smoothPlayingSinceMs = now
                loadControl.decayRebuffer()
            }
        } else {
            smoothPlayingSinceMs = 0L
        }
    }

    fun selectAudioTrack(option: TvAudioTrackOption) {
        val currentTracks = runCatching { player.currentTracks }.getOrNull() ?: return
        val group = currentTracks.groups.getOrNull(option.groupIndex) ?: return
        if (group.type != C.TRACK_TYPE_AUDIO || option.trackIndex !in 0 until group.length) return

        manualAudioOverrideId = option.id
        trackSelector.setParameters(
            trackSelector.buildUponParameters()
                .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                .setOverrideForType(
                    TrackSelectionOverride(group.mediaTrackGroup, listOf(option.trackIndex))
                )
        )
        val updated = _audioTracks.value.map { it.copy(isSelected = it.id == option.id) }
        _audioTracks.value = updated
        _activeAudioTrack.value = updated.firstOrNull { it.isSelected } ?: option.copy(isSelected = true)
    }

    fun setAudioPreference(pref: AudioLanguagePreference) {
        prefs.edit().putString("audio_pref", pref.key).apply()
        _audioPreference.value = pref
        manualAudioOverrideId = null
        autoAppliedTrackSignature = null
        applyAudioTrackSelectorDefaults(pref)
        runCatching { player.currentTracks }.getOrNull()?.let { handleTracksChanged(it) }
    }

    private fun handleTracksChanged(tracks: Tracks) {
        val rawOptions = mutableListOf<TvAudioTrackOption>()
        for (groupIdx in tracks.groups.indices) {
            val group = tracks.groups[groupIdx]
            if (group.type != C.TRACK_TYPE_AUDIO) continue
            for (trackIdx in 0 until group.length) {
                if (!group.isTrackSupported(trackIdx)) continue
                val fmt = group.getTrackFormat(trackIdx)
                rawOptions.add(
                    TvAudioTracks.classifyTrack(
                        groupIndex = groupIdx,
                        trackIndex = trackIdx,
                        formatId = fmt.id,
                        language = fmt.language,
                        rawLabel = fmt.label,
                        roleFlags = fmt.roleFlags,
                        bitrate = fmt.bitrate,
                        isSelected = group.isTrackSelected(trackIdx),
                    )
                )
            }
        }

        val sortedOptions = TvAudioTracks.sortForDisplay(rawOptions)
        _audioTracks.value = sortedOptions
        _activeAudioTrack.value = sortedOptions.firstOrNull { it.isSelected } ?: sortedOptions.firstOrNull()

        if (manualAudioOverrideId == null && sortedOptions.size > 1) {
            val signature = sortedOptions.joinToString("|") {
                "${it.groupIndex}:${it.trackIndex}:${it.language}:${it.roleFlags}:${it.formatId}"
            }
            if (signature != autoAppliedTrackSignature) {
                autoAppliedTrackSignature = signature
                val desiredIdx = TvAudioTracks.pickPreferredIndex(
                    tracks = sortedOptions,
                    pref = _audioPreference.value,
                    deviceLanguage = Locale.getDefault().language,
                )
                val desired = sortedOptions.getOrNull(desiredIdx)
                if (desired != null && !desired.isSelected) {
                    val targetGroup = tracks.groups.getOrNull(desired.groupIndex)
                    if (targetGroup != null && targetGroup.type == C.TRACK_TYPE_AUDIO && desired.trackIndex in 0 until targetGroup.length) {
                        trackSelector.setParameters(
                            trackSelector.buildUponParameters()
                                .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                                .setOverrideForType(
                                    TrackSelectionOverride(targetGroup.mediaTrackGroup, listOf(desired.trackIndex))
                                )
                        )
                        Log.i(
                            "TvPlaybackManager",
                            "Auto-selected audio track: ${desired.displayName} (pref=${_audioPreference.value.key})"
                        )
                    }
                }
            }
        }
    }

    val trackSelector: DefaultTrackSelector = DefaultTrackSelector(
        context,
        AdaptiveTrackSelection.Factory(
            /* minDurationForQualityIncreaseMs = */ 18_000,
            /* maxDurationForQualityDecreaseMs = */ 8_000,
            /* minDurationToRetainAfterDiscardMs = */ 20_000,
            /* bandwidthFraction = */ 0.65f
        )
    )

    val loadControl: SmartResolutionLoadControl = SmartResolutionLoadControl(
        bandwidthMeter = bandwidthMeter,
        deviceMemoryBudgetBytes = deviceMemoryBudgetBytes,
        hardMaxBufferBytes = budget.targetBufferBytes,
        maxBufferCapMs = if (budget.isLowRamTier) budget.maxBufferMs else 30_000,
        backBufferCapMs = budget.backBufferMs,
        retainBackBuffer = !budget.isLowRamTier,
    )

    init {
        applyAudioTrackSelectorDefaults(_audioPreference.value)
        applyVideoQualityConstraints(_targetQualityHeight.value)
    }

    val player: ExoPlayer = ExoPlayer.Builder(
        context.applicationContext,
        DefaultRenderersFactory(context.applicationContext).setEnableDecoderFallback(true),
    )
        .setBandwidthMeter(bandwidthMeter)
        .setTrackSelector(trackSelector)
        .setLoadControl(loadControl)
        .setSeekForwardIncrementMs(10_000)
        .setSeekBackIncrementMs(10_000)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            /* handleAudioFocus = */ true
        )
        .build()
        .also { exo ->
            exo.addListener(object : Player.Listener {
                override fun onVideoSizeChanged(videoSize: VideoSize) {
                    if (videoSize.height > 0) _activeHeight.value = videoSize.height
                }

                override fun onTracksChanged(tracks: Tracks) {
                    handleTracksChanged(tracks)
                }

                override fun onPositionDiscontinuity(
                    oldPosition: Player.PositionInfo,
                    newPosition: Player.PositionInfo,
                    reason: Int,
                ) {
                    if (reason == Player.DISCONTINUITY_REASON_SEEK ||
                        reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT
                    ) {
                        lastSeekAtMs = SystemClock.elapsedRealtime()
                    }
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (isPlaying) {
                        wasReadyPlaying = true
                    } else {
                        smoothPlayingSinceMs = 0L
                    }
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    when (playbackState) {
                        Player.STATE_READY -> {
                            if (exo.playWhenReady) wasReadyPlaying = true
                        }
                        Player.STATE_BUFFERING -> {
                            smoothPlayingSinceMs = 0L
                            val sinceSeek = SystemClock.elapsedRealtime() - lastSeekAtMs
                            if (wasReadyPlaying && exo.playWhenReady && exo.currentPosition > 1_000L && sinceSeek > 2_000L) {
                                loadControl.recordRebuffer()
                            }
                            wasReadyPlaying = false
                        }
                        Player.STATE_IDLE, Player.STATE_ENDED -> {
                            wasReadyPlaying = false
                            smoothPlayingSinceMs = 0L
                        }
                    }
                }
            })
            exo.addAnalyticsListener(object : AnalyticsListener {
                override fun onBandwidthEstimate(
                    eventTime: AnalyticsListener.EventTime,
                    totalLoadTimeMs: Int,
                    totalBytesLoaded: Long,
                    bitrateEstimate: Long
                ) {
                    if (bitrateEstimate <= 0) return
                    _bandwidthMbps.value = bitrateEstimate / 1_000_000f
                    val now = SystemClock.elapsedRealtime()
                    val persistIntervalMs = if (budget.isLowRamTier) 10_000L else 4_000L
                    if (now - lastBandwidthPersistAt >= persistIntervalMs) {
                        lastBandwidthPersistAt = now
                        prefs.edit().putLong("bw_bps", bitrateEstimate.coerceAtMost(budget.maxPersistedBitrateBps)).apply()
                    }
                }
            })
        }

    /**
     * Starts adaptive DASH straight from the manifest at t=0 — no waiting for
     * the `/videos/{id}` metadata round-trip. Returns false if it can't start.
     */
    fun playDashFast(manifestUrl: String, startPositionMs: Long = 0L): Boolean {
        if (manifestUrl.isBlank()) return false
        return try {
            exoStopQuiet()
            prepareForNewVideo()
            val item = MediaItem.Builder()
                .setUri(manifestUrl)
                .setMimeType(MimeTypes.APPLICATION_MPD)
                .build()
            val source = DashMediaSource.Factory(dataSourceFactory).createMediaSource(item)
            _activeHeight.value = 0
            isFastDashActive = true
            if (startPositionMs > 0L) {
                player.setMediaSource(source, startPositionMs)
            } else {
                player.setMediaSource(source)
            }
            player.prepare()
            player.playWhenReady = true
            true
        } catch (_: Exception) {
            isFastDashActive = false
            false
        }
    }

    fun markFastDashEnded() { isFastDashActive = false }

    private fun exoStopQuiet() {
        try { player.stop(); player.clearMediaItems() } catch (_: Exception) {}
    }

    /**
     * Resets playback state without releasing underlying codecs or audio pipelines.
     * Call this when navigating back from PlayerScreen.
     */
    fun reset() {
        isFastDashActive = false
        _activeHeight.value = 0
        prepareForNewVideo()
        try {
            player.stop()
            player.clearMediaItems()
        } catch (_: Exception) {}
    }

    /**
     * Build an optimized MediaSource based on playback configuration.
     */
    fun buildMediaSource(
        context: Context,
        v: InvidiousVideo,
        cfg: PlayerViewModel.PlaybackConfig,
        bestV: InvidiousAdaptiveFormat?,
        bestA: InvidiousAdaptiveFormat?,
        bestMime: (String) -> String
    ): MediaSource? {
        return when (cfg) {
            is PlayerViewModel.PlaybackConfig.Dash -> {
                val item = MediaItem.fromUri(cfg.url)
                DashMediaSource.Factory(dataSourceFactory).createMediaSource(item)
            }
            is PlayerViewModel.PlaybackConfig.Hls -> {
                val item = MediaItem.fromUri(cfg.url)
                HlsMediaSource.Factory(dataSourceFactory).createMediaSource(item)
            }
            is PlayerViewModel.PlaybackConfig.Progressive -> {
                val mime = bestMime(cfg.url)
                val item = MediaItem.Builder().setUri(cfg.url).setMimeType(mime).build()
                ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(item)
            }
            is PlayerViewModel.PlaybackConfig.Merged -> {
                val mpdFile = if (bestV != null && bestA != null) {
                    val distinctAudios = TvAudioTracks.distinctAdaptiveAudios(v.adaptiveFormats)
                    MpdGenerator.generate(
                        context = context,
                        videoId = v.videoId,
                        video = bestV,
                        audio = bestA,
                        durationSeconds = v.lengthSeconds,
                        extraAudioFormats = distinctAudios,
                    )
                } else null
                if (mpdFile != null && mpdFile.exists() && mpdFile.length() > 100) {
                    DashMediaSource.Factory(dataSourceFactory)
                        .createMediaSource(MediaItem.fromUri(Uri.fromFile(mpdFile)))
                } else {
                    val videoMime = bestV?.type?.substringBefore(";") ?: "video/mp4"
                    val audioMime = bestA?.type?.substringBefore(";") ?: "audio/mp4"
                    val videoItem = MediaItem.Builder().setUri(cfg.videoUrl).setMimeType(videoMime).build()
                    val audioItem = MediaItem.Builder().setUri(cfg.audioUrl).setMimeType(audioMime).build()
                    val videoSource = ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(videoItem)
                    val audioSource = ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(audioItem)
                    MergingMediaSource(videoSource, audioSource)
                }
            }
            is PlayerViewModel.PlaybackConfig.Unavailable -> null
        }
    }

    /**
     * Call only on application shutdown or fatal memory condition.
     */
    fun release() {
        try {
            player.release()
            instance = null
        } catch (_: Exception) {}
    }
}

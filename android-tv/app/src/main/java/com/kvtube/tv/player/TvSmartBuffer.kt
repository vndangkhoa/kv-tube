package com.kvtube.tv.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.TrackGroupArray
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import androidx.media3.exoplayer.upstream.Allocator
import androidx.media3.exoplayer.upstream.BandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultAllocator

/**
 * Pure-Kotlin buffer sizing and resolution policy for Android TV playback.
 * Keeps Auto ABR stable and deepens buffers when a specific resolution is locked.
 */
object TvSmartBuffer {
    val SUPPORTED_HEIGHTS: List<Int> = listOf(0, 2160, 1440, 1080, 720, 480)
    const val MIN_MEMORY_BUDGET_BYTES: Int = 24 * 1024 * 1024

    private val NON_ZERO_HEIGHTS = listOf(480, 720, 1080, 1440, 2160)

    data class SmartBufferProfile(
        val minBufferMs: Int,
        val maxBufferMs: Int,
        val bufferForPlaybackMs: Int,
        val bufferForPlaybackAfterRebufferMs: Int,
        val backBufferMs: Int,
        val maxBufferBytes: Int,
    )

    fun normalizeHeight(rawHeight: Int): Int {
        if (rawHeight <= 0) return 0
        return NON_ZERO_HEIGHTS.minByOrNull { kotlin.math.abs(it - rawHeight) } ?: 1080
    }

    fun labelForHeight(height: Int): String = when (val h = normalizeHeight(height)) {
        0 -> "Auto"
        2160 -> "4K (2160p)"
        else -> "${h}p"
    }

    fun shortLabel(height: Int): String = when (val h = normalizeHeight(height)) {
        0 -> "Auto"
        2160 -> "4K"
        else -> "${h}p"
    }

    fun subtitleForHeight(height: Int): String {
        val h = normalizeHeight(height)
        val p = computeProfile(targetHeight = h)
        val window = "${p.minBufferMs / 1000}–${p.maxBufferMs / 1000}s"
        return if (h == 0) {
            "Stable adaptive quality • Smart buffer $window"
        } else {
            "Lock up to ${shortLabel(h)} • Smart buffer $window"
        }
    }

    fun estimatedBitrateBps(height: Int): Long = when {
        height >= 2160 -> 25_000_000L
        height >= 1440 -> 14_000_000L
        height >= 1080 -> 6_500_000L
        height >= 720 -> 3_000_000L
        height >= 480 -> 1_200_000L
        else -> 4_000_000L
    }

    fun preferredVideoMimeTypes(
        targetHeight: Int,
        hardwareAv1: Boolean,
        hardwareVp9: Boolean,
    ): Array<String> {
        val list = mutableListOf<String>()
        if (targetHeight == 0 || targetHeight > 1080) {
            if (hardwareAv1) list.add(MimeTypes.VIDEO_AV1)
            if (hardwareVp9) list.add(MimeTypes.VIDEO_VP9)
            list.add(MimeTypes.VIDEO_H264)
        } else {
            list.add(MimeTypes.VIDEO_H264)
            if (hardwareVp9) list.add(MimeTypes.VIDEO_VP9)
            if (hardwareAv1) list.add(MimeTypes.VIDEO_AV1)
        }
        return list.toTypedArray()
    }

    fun qualityBadgeText(targetHeight: Int, activeHeight: Int): String {
        val cap = normalizeHeight(targetHeight)
        if (cap == 0) {
            return if (activeHeight > 0) "Auto • ${activeHeight}p" else "Auto"
        }
        if (activeHeight > 0) {
            return if (activeHeight == cap) {
                "${shortLabel(activeHeight)} • Locked"
            } else {
                "${shortLabel(activeHeight)} (max ${shortLabel(cap)})"
            }
        }
        return "${shortLabel(cap)} • Locked"
    }

    fun computeProfile(
        targetHeight: Int,
        activeVideoHeight: Int = 0,
        activeVideoBitrateBps: Long = 0L,
        bandwidthBps: Long = 0L,
        rebufferCount: Int = 0,
        deviceMemoryBudgetBytes: Int = 128 * 1024 * 1024,
    ): SmartBufferProfile {
        val normalized = normalizeHeight(targetHeight)
        var minMs: Int
        val maxMs: Int
        var startMs: Int
        var rebufMs: Int
        val backMs: Int
        val baseBytes: Int

        when (normalized) {
            480 -> {
                minMs = 25_000; maxMs = 60_000; startMs = 1_000; rebufMs = 2_500; backMs = 20_000
                baseBytes = 32 * 1024 * 1024
            }
            720 -> {
                minMs = 30_000; maxMs = 70_000; startMs = 1_500; rebufMs = 3_500; backMs = 20_000
                baseBytes = 48 * 1024 * 1024
            }
            1080 -> {
                minMs = 35_000; maxMs = 80_000; startMs = 2_000; rebufMs = 5_000; backMs = 20_000
                baseBytes = 80 * 1024 * 1024
            }
            1440 -> {
                minMs = 35_000; maxMs = 75_000; startMs = 2_500; rebufMs = 6_000; backMs = 15_000
                baseBytes = 110 * 1024 * 1024
            }
            2160 -> {
                minMs = 30_000; maxMs = 65_000; startMs = 3_000; rebufMs = 7_000; backMs = 10_000
                baseBytes = 140 * 1024 * 1024
            }
            else -> {
                minMs = 25_000; maxMs = 55_000; startMs = 1_500; rebufMs = 3_500; backMs = 20_000
                baseBytes = when {
                    activeVideoHeight >= 2160 -> 128 * 1024 * 1024
                    activeVideoHeight >= 1440 -> 100 * 1024 * 1024
                    else -> 64 * 1024 * 1024
                }
            }
        }

        if (bandwidthBps > 0L) {
            val effectiveHeight = if (normalized > 0) normalized else activeVideoHeight
            val requiredBps = if (activeVideoBitrateBps > 0L) activeVideoBitrateBps else estimatedBitrateBps(effectiveHeight)
            if (requiredBps > 0L) {
                val ratio = bandwidthBps.toDouble() / requiredBps.toDouble()
                if (ratio < 1.15) {
                    minMs = (minMs + 15_000).coerceAtMost(maxMs)
                    startMs = (startMs * 1.8).toInt().coerceAtMost(6_000)
                    rebufMs = (rebufMs * 1.6).toInt().coerceAtMost(10_000)
                } else if (ratio < 2.0) {
                    minMs = (minMs + 8_000).coerceAtMost(maxMs)
                    startMs = (startMs * 1.35).toInt().coerceAtMost(4_500)
                    rebufMs = (rebufMs * 1.3).toInt().coerceAtMost(8_500)
                }
            }
        }

        if (rebufferCount > 0) {
            val count = rebufferCount.coerceAtMost(4)
            rebufMs = (rebufMs + count * 1_500).coerceAtMost(12_000)
            minMs = (minMs + count * 5_000).coerceAtMost(maxMs)
        }

        val safeBudget = deviceMemoryBudgetBytes.coerceAtLeast(MIN_MEMORY_BUDGET_BYTES)
        val clampedBytes = baseBytes.coerceAtMost(safeBudget)
        val clampedStart = startMs.coerceIn(500, minMs)
        val clampedRebuf = rebufMs.coerceIn(clampedStart, minMs)

        return SmartBufferProfile(
            minBufferMs = minMs,
            maxBufferMs = maxMs,
            bufferForPlaybackMs = clampedStart,
            bufferForPlaybackAfterRebufferMs = clampedRebuf,
            backBufferMs = backMs,
            maxBufferBytes = clampedBytes,
        )
    }
}

/**
 * Dynamic ExoPlayer [LoadControl] that scales buffer depth and allocation budget
 * based on the locked resolution, live bandwidth headroom, and recent rebuffers.
 */
@OptIn(UnstableApi::class)
class SmartResolutionLoadControl(
    private val bandwidthMeter: BandwidthMeter,
    private val deviceMemoryBudgetBytes: Int,
    private val hardMaxBufferBytes: Int = deviceMemoryBudgetBytes,
    private val maxBufferCapMs: Int = Int.MAX_VALUE,
    private val backBufferCapMs: Int = Int.MAX_VALUE,
    private val retainBackBuffer: Boolean = true,
) : LoadControl {

    private val allocator = DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE)

    @Volatile private var targetHeight: Int = 0
    @Volatile private var activeVideoHeight: Int = 0
    @Volatile private var activeVideoBitrateBps: Long = 0L
    @Volatile private var rebufferCount: Int = 0
    @Volatile private var isLoading: Boolean = false

    fun setTargetHeight(height: Int) {
        targetHeight = TvSmartBuffer.normalizeHeight(height)
        allocator.setTargetBufferSize(currentProfile().maxBufferBytes)
    }

    fun onNewVideo() {
        rebufferCount = 0
        activeVideoHeight = 0
        activeVideoBitrateBps = 0L
        isLoading = false
        allocator.setTargetBufferSize(currentProfile().maxBufferBytes)
    }

    fun recordRebuffer() {
        rebufferCount = (rebufferCount + 1).coerceAtMost(4)
        allocator.setTargetBufferSize(currentProfile().maxBufferBytes)
    }

    fun decayRebuffer() {
        if (rebufferCount > 0) {
            rebufferCount--
        }
    }

    fun currentProfile(): TvSmartBuffer.SmartBufferProfile {
        val bw = runCatching { bandwidthMeter.bitrateEstimate }.getOrDefault(0L)
        val p = TvSmartBuffer.computeProfile(
            targetHeight = targetHeight,
            activeVideoHeight = activeVideoHeight,
            activeVideoBitrateBps = activeVideoBitrateBps,
            bandwidthBps = bw,
            rebufferCount = rebufferCount,
            deviceMemoryBudgetBytes = deviceMemoryBudgetBytes,
        )
        val maxMs = minOf(p.maxBufferMs, maxBufferCapMs)
        val minMs = minOf(p.minBufferMs, maxMs)
        val startMs = minOf(p.bufferForPlaybackMs, minMs)
        val rebufMs = minOf(p.bufferForPlaybackAfterRebufferMs, minMs)
        val backMs = minOf(p.backBufferMs, backBufferCapMs)
        val maxBytes = minOf(p.maxBufferBytes, hardMaxBufferBytes)
        return p.copy(
            minBufferMs = minMs,
            maxBufferMs = maxMs,
            bufferForPlaybackMs = startMs,
            bufferForPlaybackAfterRebufferMs = rebufMs,
            backBufferMs = backMs,
            maxBufferBytes = maxBytes,
        )
    }

    override fun onPrepared(playerId: PlayerId) {
        isLoading = false
        rebufferCount = 0
        activeVideoHeight = 0
        activeVideoBitrateBps = 0L
        allocator.reset()
        allocator.setTargetBufferSize(currentProfile().maxBufferBytes)
    }

    override fun onTracksSelected(
        parameters: LoadControl.Parameters,
        trackGroups: TrackGroupArray,
        trackSelections: Array<out ExoTrackSelection?>,
    ) {
        var foundHeight = 0
        var foundBitrate = 0L
        for (selection in trackSelections) {
            val fmt = selection?.selectedFormat ?: continue
            if (fmt.sampleMimeType?.startsWith("video/") == true) {
                if (fmt.height > 0) foundHeight = fmt.height
                if (fmt.bitrate > 0) foundBitrate = fmt.bitrate.toLong()
                break
            }
        }
        if (foundHeight > 0) activeVideoHeight = foundHeight
        if (foundBitrate > 0L) activeVideoBitrateBps = foundBitrate
        allocator.setTargetBufferSize(currentProfile().maxBufferBytes)
    }

    override fun onStopped(playerId: PlayerId) {
        isLoading = false
        allocator.reset()
    }

    override fun onReleased(playerId: PlayerId) {
        isLoading = false
        allocator.reset()
    }

    override fun getAllocator(): Allocator = allocator

    override fun getBackBufferDurationUs(playerId: PlayerId): Long =
        Util.msToUs(currentProfile().backBufferMs.toLong())

    override fun retainBackBufferFromKeyframe(playerId: PlayerId): Boolean = retainBackBuffer

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean {
        val profile = currentProfile()
        val targetBytesReached = allocator.totalBytesAllocated >= profile.maxBufferBytes
        val maxBufferUs = Util.msToUs(profile.maxBufferMs.toLong())
        var minBufferUs = Util.msToUs(profile.minBufferMs.toLong())
        if (parameters.playbackSpeed > 1f) {
            minBufferUs = Util.getMediaDurationForPlayoutDuration(minBufferUs, parameters.playbackSpeed)
                .coerceAtMost(maxBufferUs)
        }
        minBufferUs = minBufferUs.coerceAtLeast(500_000L)

        val minStartUs = Util.msToUs(
            (if (parameters.rebuffering) profile.bufferForPlaybackAfterRebufferMs else profile.bufferForPlaybackMs).toLong()
        )

        if (parameters.bufferedDurationUs < minBufferUs) {
            isLoading = !targetBytesReached || parameters.bufferedDurationUs < minStartUs
        } else if (parameters.bufferedDurationUs >= maxBufferUs || targetBytesReached) {
            isLoading = false
        }
        return isLoading
    }

    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean {
        val profile = currentProfile()
        val bufferedPlayoutUs = Util.getPlayoutDurationForMediaDuration(
            parameters.bufferedDurationUs,
            parameters.playbackSpeed,
        )
        var minBufferUs = Util.msToUs(
            (if (parameters.rebuffering) profile.bufferForPlaybackAfterRebufferMs else profile.bufferForPlaybackMs).toLong()
        )
        if (parameters.targetLiveOffsetUs != C.TIME_UNSET) {
            minBufferUs = minOf(parameters.targetLiveOffsetUs / 2L, minBufferUs)
        }
        return minBufferUs <= 0L ||
            bufferedPlayoutUs >= minBufferUs ||
            allocator.totalBytesAllocated >= profile.maxBufferBytes
    }
}

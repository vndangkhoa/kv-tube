package com.kvtube.tv

import androidx.media3.common.MimeTypes
import com.kvtube.tv.player.TvSmartBuffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TvSmartBufferTest {

    @Test
    fun normalizeAndLabelsMapSupportedResolutions() {
        assertEquals(0, TvSmartBuffer.normalizeHeight(0))
        assertEquals(0, TvSmartBuffer.normalizeHeight(-100))
        assertEquals(480, TvSmartBuffer.normalizeHeight(360))
        assertEquals(720, TvSmartBuffer.normalizeHeight(720))
        assertEquals(1080, TvSmartBuffer.normalizeHeight(1080))
        assertEquals(1440, TvSmartBuffer.normalizeHeight(1440))
        assertEquals(2160, TvSmartBuffer.normalizeHeight(2160))

        assertEquals("Auto", TvSmartBuffer.labelForHeight(0))
        assertEquals("4K (2160p)", TvSmartBuffer.labelForHeight(2160))
        assertEquals("1080p", TvSmartBuffer.labelForHeight(1080))
        assertEquals("4K", TvSmartBuffer.shortLabel(2160))

        assertEquals("Auto • 1080p", TvSmartBuffer.qualityBadgeText(0, 1080))
        assertEquals("1080p • Locked", TvSmartBuffer.qualityBadgeText(1080, 1080))
        assertEquals("720p (max 1080p)", TvSmartBuffer.qualityBadgeText(1080, 720))
        assertEquals("4K • Locked", TvSmartBuffer.qualityBadgeText(2160, 0))
    }

    @Test
    fun lockedHigherResolutionsReceiveDeeperSmartBufferAndMemoryTargets() {
        val p480 = TvSmartBuffer.computeProfile(targetHeight = 480, bandwidthBps = 20_000_000L)
        val p1080 = TvSmartBuffer.computeProfile(targetHeight = 1080, bandwidthBps = 50_000_000L)
        val p4k = TvSmartBuffer.computeProfile(targetHeight = 2160, bandwidthBps = 100_000_000L)

        assertTrue(p1080.minBufferMs > p480.minBufferMs)
        assertTrue(p1080.maxBufferMs > p480.maxBufferMs)
        assertTrue(p1080.maxBufferBytes > p480.maxBufferBytes)
        assertTrue(p4k.maxBufferBytes > p1080.maxBufferBytes)
        assertTrue(p4k.bufferForPlaybackMs >= p1080.bufferForPlaybackMs)
    }

    @Test
    fun tightBandwidthAndRebuffersDeepenBufferWhilePreservingInvariants() {
        val fast = TvSmartBuffer.computeProfile(
            targetHeight = 1080,
            bandwidthBps = 30_000_000L,
            rebufferCount = 0,
        )
        val tight = TvSmartBuffer.computeProfile(
            targetHeight = 1080,
            bandwidthBps = 6_000_000L,
            rebufferCount = 0,
        )
        val rebuffered = TvSmartBuffer.computeProfile(
            targetHeight = 1080,
            bandwidthBps = 6_000_000L,
            rebufferCount = 2,
        )

        assertTrue(tight.minBufferMs > fast.minBufferMs)
        assertTrue(tight.bufferForPlaybackMs > fast.bufferForPlaybackMs)
        assertTrue(tight.bufferForPlaybackAfterRebufferMs > fast.bufferForPlaybackAfterRebufferMs)
        assertTrue(rebuffered.bufferForPlaybackAfterRebufferMs > tight.bufferForPlaybackAfterRebufferMs)
        assertTrue(rebuffered.bufferForPlaybackAfterRebufferMs <= 12_000)

        for (h in TvSmartBuffer.SUPPORTED_HEIGHTS) {
            for (reb in 0..5) {
                val p = TvSmartBuffer.computeProfile(
                    targetHeight = h,
                    activeVideoHeight = h,
                    bandwidthBps = 5_000_000L,
                    rebufferCount = reb,
                )
                assertTrue(p.bufferForPlaybackMs in 500..p.minBufferMs)
                assertTrue(p.bufferForPlaybackAfterRebufferMs in p.bufferForPlaybackMs..p.minBufferMs)
                assertTrue(p.minBufferMs <= p.maxBufferMs)
            }
        }
    }

    @Test
    fun memoryBudgetCapsBufferAllocationSafely() {
        val lowRam = TvSmartBuffer.computeProfile(
            targetHeight = 2160,
            deviceMemoryBudgetBytes = 32 * 1024 * 1024,
        )
        assertEquals(32 * 1024 * 1024, lowRam.maxBufferBytes)

        val tinyRam = TvSmartBuffer.computeProfile(
            targetHeight = 2160,
            deviceMemoryBudgetBytes = 8 * 1024 * 1024,
        )
        assertEquals(TvSmartBuffer.MIN_MEMORY_BUDGET_BYTES, tinyRam.maxBufferBytes)
    }

    @Test
    fun preferredVideoMimeTypesIncludeVp9ForHighResAndH264FirstForCapped1080p() {
        assertArrayEquals(
            arrayOf(MimeTypes.VIDEO_AV1, MimeTypes.VIDEO_VP9, MimeTypes.VIDEO_H264),
            TvSmartBuffer.preferredVideoMimeTypes(targetHeight = 0, hardwareAv1 = true, hardwareVp9 = true),
        )
        assertArrayEquals(
            arrayOf(MimeTypes.VIDEO_VP9, MimeTypes.VIDEO_H264),
            TvSmartBuffer.preferredVideoMimeTypes(targetHeight = 2160, hardwareAv1 = false, hardwareVp9 = true),
        )
        assertArrayEquals(
            arrayOf(MimeTypes.VIDEO_H264, MimeTypes.VIDEO_VP9),
            TvSmartBuffer.preferredVideoMimeTypes(targetHeight = 1080, hardwareAv1 = false, hardwareVp9 = true),
        )
    }
}

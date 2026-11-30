package com.kvtube.android

import com.kvtube.android.player.PlaybackManager
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackStartupRampTest {

    @Test
    fun `startup ramp stays low before 3s playback and 4s buffer`() {
        assertEquals(
            PlaybackManager.STARTUP_STAGE_LOW,
            PlaybackManager.nextStartupStage(PlaybackManager.STARTUP_STAGE_LOW, true, 0L, 6_000L)
        )
        assertEquals(
            PlaybackManager.STARTUP_STAGE_LOW,
            PlaybackManager.nextStartupStage(PlaybackManager.STARTUP_STAGE_LOW, true, 2_999L, 6_000L)
        )
        assertEquals(
            PlaybackManager.STARTUP_STAGE_LOW,
            PlaybackManager.nextStartupStage(PlaybackManager.STARTUP_STAGE_LOW, false, 4_000L, 6_000L)
        )
        assertEquals(
            PlaybackManager.STARTUP_STAGE_LOW,
            PlaybackManager.nextStartupStage(PlaybackManager.STARTUP_STAGE_LOW, true, 4_000L, 3_999L)
        )
    }

    @Test
    fun `startup ramp advances from low to mid then full with healthy buffer`() {
        assertEquals(
            PlaybackManager.STARTUP_STAGE_MID,
            PlaybackManager.nextStartupStage(PlaybackManager.STARTUP_STAGE_LOW, true, 3_000L, 4_000L)
        )
        assertEquals(
            PlaybackManager.STARTUP_STAGE_MID,
            PlaybackManager.nextStartupStage(PlaybackManager.STARTUP_STAGE_MID, true, 9_999L, 10_000L)
        )
        assertEquals(
            PlaybackManager.STARTUP_STAGE_MID,
            PlaybackManager.nextStartupStage(PlaybackManager.STARTUP_STAGE_MID, true, 12_000L, 7_999L)
        )
        assertEquals(
            PlaybackManager.STARTUP_STAGE_FULL,
            PlaybackManager.nextStartupStage(PlaybackManager.STARTUP_STAGE_MID, true, 10_000L, 8_000L)
        )
    }
}

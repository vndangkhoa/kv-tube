package com.kvtube.tv

import com.kvtube.tv.player.TvPlaybackBudget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvPlaybackBudgetTest {

    @Test
    fun veryLowRam1GbTvEnforces720pH264ZeroBackBuffer() {
        val budget = TvPlaybackBudget.resolve(
            isLowRamDevice = false,
            totalRamBytes = 1_000_000_000L,
            memoryClassMb = 96,
            displayHeightPx = 1080,
        )
        assertTrue(budget.isLowRamTier)
        assertTrue(budget.isVeryLowRamTier)
        assertEquals(0, budget.backBufferMs)
        assertEquals(14 * 1024 * 1024, budget.targetBufferBytes)
        assertEquals(720, budget.maxAutoHeight)
        assertEquals(30, budget.maxAutoFps)
        assertTrue(budget.preferH264Only)
    }

    @Test
    fun lowRamDeviceFlagForcesVeryLowRamTierRegardlessOfRam() {
        val budget = TvPlaybackBudget.resolve(
            isLowRamDevice = true,
            totalRamBytes = 4_000_000_000L,
            memoryClassMb = 256,
            displayHeightPx = 2160,
        )
        assertTrue(budget.isLowRamTier)
        assertTrue(budget.isVeryLowRamTier)
        assertEquals(0, budget.backBufferMs)
        assertEquals(14 * 1024 * 1024, budget.targetBufferBytes)
        assertEquals(720, budget.maxAutoHeight)
        assertEquals(30, budget.maxAutoFps)
        assertTrue(budget.preferH264Only)
    }

    @Test
    fun lowRam2GbTvCapsAt1080pAndPrefersH264() {
        val budget = TvPlaybackBudget.resolve(
            isLowRamDevice = false,
            totalRamBytes = 2_000_000_000L,
            memoryClassMb = 192,
            displayHeightPx = 1080,
        )
        assertTrue(budget.isLowRamTier)
        assertFalse(budget.isVeryLowRamTier)
        assertEquals(0, budget.backBufferMs)
        assertEquals(14 * 1024 * 1024, budget.targetBufferBytes)
        assertEquals(1080, budget.maxAutoHeight)
        assertEquals(30, budget.maxAutoFps)
        assertTrue(budget.preferH264Only)
    }

    @Test
    fun modern4Gb4kTvAllows4k60WithBoundedBuffer() {
        val budget = TvPlaybackBudget.resolve(
            isLowRamDevice = false,
            totalRamBytes = 4_000_000_000L,
            memoryClassMb = 256,
            displayHeightPx = 2160,
        )
        assertFalse(budget.isLowRamTier)
        assertFalse(budget.isVeryLowRamTier)
        assertEquals(4_000, budget.backBufferMs)
        assertEquals(28 * 1024 * 1024, budget.targetBufferBytes)
        assertEquals(2160, budget.maxAutoHeight)
        assertEquals(60, budget.maxAutoFps)
        assertFalse(budget.preferH264Only)
    }
}

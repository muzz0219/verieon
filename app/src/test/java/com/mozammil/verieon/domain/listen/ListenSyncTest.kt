package com.mozammil.verieon.domain.listen

import com.mozammil.verieon.data.backend.RoomState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Listen Together sync math (integrations, 30 Nov 2026). Pure
 * JVM tests — no Android, no player, no network.
 */
class ListenSyncTest {

    private fun playingState() = RoomState(
        track = null,
        status = "playing",
        basePositionMs = 45_000L,
        baseServerTimeMs = 1_000_000L,
        currentPositionMs = 47_500L,
        updatedBy = null,
        stateVersion = 12L,
    )

    @Test
    fun `playing extrapolates from base position and server time`() {
        val target = ListenSync.targetPositionMs(
            state = playingState(),
            nowMs = 1_002_500L,
            clockOffsetMs = 0L,
        )
        assertEquals(47_500L, target)
    }

    @Test
    fun `playing applies the clock offset`() {
        val target = ListenSync.targetPositionMs(
            state = playingState(),
            nowMs = 1_002_500L,
            clockOffsetMs = 500L,
        )
        assertEquals(48_000L, target)
    }

    @Test
    fun `paused sits exactly at base position`() {
        val paused = playingState().copy(status = "paused")
        val target = ListenSync.targetPositionMs(
            state = paused,
            nowMs = 1_099_000L,
            clockOffsetMs = 0L,
        )
        assertEquals(45_000L, target)
    }

    @Test
    fun `target never goes below zero`() {
        val early = playingState().copy(basePositionMs = 1_000L)
        val target = ListenSync.targetPositionMs(
            state = early,
            nowMs = 900_000L,
            clockOffsetMs = 0L,
        )
        assertEquals(0L, target)
    }

    @Test
    fun `drift is signed, ahead is positive`() {
        assertEquals(3_000L, ListenSync.driftMs(50_000L, 47_000L))
        assertEquals(-3_000L, ListenSync.driftMs(44_000L, 47_000L))
    }

    @Test
    fun `resync only outside the tolerance window`() {
        assertFalse(ListenSync.needsResync(2_500L, 2_500L))
        assertFalse(ListenSync.needsResync(-2_499L, 2_500L))
        assertTrue(ListenSync.needsResync(2_501L, 2_500L))
        assertTrue(ListenSync.needsResync(-3_000L, 2_500L))
    }

    @Test
    fun `offset smoothing keeps the last five samples`() {
        val samples = ListenSync.smoothOffset(
            listOf(10L, 20L, 30L, 40L, 50L),
            60L,
        )
        assertEquals(listOf(20L, 30L, 40L, 50L, 60L), samples)
    }

    @Test
    fun `median offset ignores one wild sample`() {
        assertEquals(12L, ListenSync.medianOffset(listOf(10L, 12L, 500L)))
        assertEquals(0L, ListenSync.medianOffset(emptyList()))
    }
}

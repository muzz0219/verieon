package com.mozammil.verieon.domain.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Slice 2.5: sleep-timer fade maths + A-B loop state. */
class SleepTimerMathTest {

    @Test
    fun `off timer has no remaining time and no fade`() {
        val state = SleepTimerMath.compute(SleepTimerDuration.OFF, 0L, 30)
        assertEquals(SleepTimerDuration.OFF, state.duration)
        assertEquals(0L, state.remainingMs)
        assertFalse(state.isFading)
        assertFalse(state.shakeArmed)
        assertEquals(1.0f, state.fadeVolume)
    }

    @Test
    fun `no fade outside the fade window`() {
        val state = SleepTimerMath.compute(SleepTimerDuration.MIN_30, 90_000L, 30)
        assertFalse(state.isFading)
        assertEquals(1.0f, state.fadeVolume)
        assertFalse(state.shakeArmed)
    }

    @Test
    fun `fade starts at the fade boundary at full volume`() {
        val state = SleepTimerMath.compute(SleepTimerDuration.MIN_30, 30_000L, 30)
        assertTrue(state.isFading)
        assertEquals(1.0f, state.fadeVolume, 0.001f)
    }

    @Test
    fun `fade volume halves halfway through the fade`() {
        val state = SleepTimerMath.compute(SleepTimerDuration.MIN_30, 15_000L, 30)
        assertTrue(state.isFading)
        assertEquals(0.5f, state.fadeVolume, 0.001f)
    }

    @Test
    fun `shake is armed only in the last minute`() {
        assertTrue(SleepTimerMath.compute(SleepTimerDuration.MIN_30, 45_000L, 30).shakeArmed)
        assertTrue(SleepTimerMath.compute(SleepTimerDuration.MIN_30, 60_000L, 30).shakeArmed)
        assertFalse(SleepTimerMath.compute(SleepTimerDuration.MIN_30, 61_000L, 30).shakeArmed)
    }

    @Test
    fun `end-of-track never fades and never arms shake`() {
        val state = SleepTimerMath.compute(SleepTimerDuration.END_OF_TRACK, -1L, 30)
        assertFalse(state.isFading)
        assertFalse(state.shakeArmed)
        assertEquals(1.0f, state.fadeVolume)
    }
}

class AbLoopTest {

    @Test
    fun `setting A arms the loop, setting B completes it`() {
        val loop = AbLoopState().withPointA(10_000L).withPointB(20_000L)
        assertTrue(loop.isComplete)
        assertTrue(loop.isActive)
        assertFalse(loop.shouldLoopBack(19_999L))
        assertTrue(loop.shouldLoopBack(20_000L))
        assertTrue(loop.shouldLoopBack(25_000L))
    }

    @Test
    fun `B at or before A is ignored`() {
        val loop = AbLoopState().withPointA(10_000L).withPointB(10_000L)
        assertFalse(loop.isComplete)
        assertTrue(loop.isArmed)
        val earlier = AbLoopState().withPointA(10_000L).withPointB(5_000L)
        assertFalse(earlier.isComplete)
    }

    @Test
    fun `B without A is ignored`() {
        val loop = AbLoopState().withPointB(20_000L)
        assertFalse(loop.isComplete)
        assertFalse(loop.isArmed)
    }

    @Test
    fun `setting a new A clears the old B`() {
        val loop = AbLoopState().withPointA(10_000L).withPointB(20_000L).withPointA(30_000L)
        assertFalse(loop.isComplete)
        assertTrue(loop.isArmed)
        assertEquals(30_000L, loop.pointA)
    }

    @Test
    fun `clear resets everything`() {
        val loop = AbLoopState().withPointA(10_000L).withPointB(20_000L).clear()
        assertFalse(loop.isActive)
        assertFalse(loop.shouldLoopBack(99_999L))
    }
}

class ShakeMathTest {

    @Test
    fun `resting phone is not a shake`() {
        assertFalse(ShakeMath.isShake(0f, 0f, 9.8f))
        assertFalse(ShakeMath.isShake(0f, 9.8f, 0f))
    }

    @Test
    fun `walking-level movement is not a shake`() {
        assertFalse(ShakeMath.isShake(2f, 9.8f, 3f))
    }

    @Test
    fun `a firm shake spike is a shake`() {
        assertTrue(ShakeMath.isShake(0f, 0f, 40f))
        assertTrue(ShakeMath.isShake(25f, 10f, 5f))
    }
}

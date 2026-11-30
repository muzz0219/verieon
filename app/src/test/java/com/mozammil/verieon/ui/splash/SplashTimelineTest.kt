package com.mozammil.verieon.ui.splash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Glow bloom (user-picked option C, 1 Dec 2026): the intro timeline
 * is a single frame-counted clock — these tests pin the approved
 * phase timings and the "stalls stretch time instead of skipping a
 * phase" property of [frameStep].
 *
 * Phase boundaries (fractions of the 4000 ms timeline): mark bloom
 * 0.00–0.225 (0–900 ms, glow peaks at 0.1125 / 450 ms), wordmark
 * 0.20–0.42 (800–1680 ms, 80 ms stagger per letter, 400 ms pop
 * each), credit 0.40–0.50 (1600–2000 ms), hold 0.50–1.00
 * (2000–4000 ms).
 */
class SplashTimelineTest {

    private val delta = 0.001f

    @Test
    fun startShowsNothing() {
        val phases = splashPhases(0f)
        assertEquals(0f, phases.markAlpha, delta)
        assertEquals(0.55f, phases.markScale, delta)
        assertEquals(0f, phases.glowAlpha, delta)
        assertEquals(0f, phases.textAlpha, delta)
        assertEquals(0f, phases.creditAlpha, delta)
    }

    @Test
    fun glowPeaksAt450ms() {
        // 450 ms = progress 0.1125: the bloom glow is at its peak
        // while the mark is still growing in.
        val phases = splashPhases(0.1125f)
        assertEquals(1f, phases.glowAlpha, delta)
        assertTrue(phases.markAlpha > 0f && phases.markAlpha < 1f)
        assertTrue(phases.markScale > 0.55f && phases.markScale < 1f)
        assertEquals(0f, phases.textAlpha, delta)
        assertEquals(0f, phases.creditAlpha, delta)
    }

    @Test
    fun markCompleteGlowSettledAt900ms() {
        // 900 ms = progress 0.225: mark fully in, glow settled to
        // its steady level, wordmark just starting.
        val phases = splashPhases(0.225f)
        assertEquals(1f, phases.markAlpha, delta)
        assertEquals(1f, phases.markScale, delta)
        assertEquals(GLOW_SETTLED, phases.glowAlpha, delta)
        assertTrue(phases.textAlpha > 0f && phases.textAlpha < 1f)
        assertEquals(0f, phases.creditAlpha, delta)
    }

    @Test
    fun creditCompleteAt2000ms() {
        // 2000 ms = progress 0.50: every phase is done (glow at its
        // settled level, not 1.0).
        val phases = splashPhases(0.50f)
        assertEquals(1f, phases.markAlpha, delta)
        assertEquals(1f, phases.markScale, delta)
        assertEquals(GLOW_SETTLED, phases.glowAlpha, delta)
        assertEquals(1f, phases.textAlpha, delta)
        assertEquals(1f, phases.creditAlpha, delta)
    }

    @Test
    fun creditStaysFullyVisibleThroughTheHold() {
        // The 2000–4000 ms hold: credit alpha is 1.0 throughout,
        // so it is fully visible for the full 2000 ms.
        for (progress in listOf(0.50f, 0.70f, 0.85f, 1.0f)) {
            assertEquals(1f, splashPhases(progress).creditAlpha, delta)
        }
    }

    @Test
    fun endShowsFinishedFrame() {
        val phases = splashPhases(1f)
        assertEquals(1f, phases.markAlpha, delta)
        assertEquals(1f, phases.markScale, delta)
        assertEquals(GLOW_SETTLED, phases.glowAlpha, delta)
        assertEquals(1f, phases.textAlpha, delta)
        assertEquals(1f, phases.creditAlpha, delta)
    }

    @Test
    fun frameStepIsRealTimeAtSteadyFrameRates() {
        // At 60 fps (16.7 ms) and 30 fps (33.3 ms) the step is the
        // real delta — the timeline runs in real time.
        assertEquals(16.7f / 4000f, frameStep(16.7f, 4000), 0.0001f)
        assertEquals(33.3f / 4000f, frameStep(33.3f, 4000), 0.0001f)
    }

    @Test
    fun frameStepClampsStallsSoNoPhaseIsSkipped() {
        // A 500 ms main-thread stall (cold-start jank) advances the
        // timeline by only 34 ms — the phases stretch in wall-clock
        // time instead of elapsing unseen.
        assertEquals(34f / 4000f, frameStep(500f, 4000), 0.0001f)
        assertEquals(34f / 4000f, frameStep(2000f, 4000), 0.0001f)
    }

    @Test
    fun wordmarkLettersInvisibleAt800ms() {
        // 800 ms = progress 0.20: no letter has started popping yet.
        for (index in 0 until SPLASH_WORDMARK_TEXT.length) {
            val pop = wordmarkLetterPop(0.20f, index)
            assertEquals(0f, pop.alpha, delta)
            assertEquals(0.7f, pop.scale, delta)
        }
    }

    @Test
    fun wordmarkLettersPopLeftToRight() {
        // 1200 ms = progress 0.30, mid-wordmark: the first letter
        // has fully popped in, a middle letter is mid-pop, the last
        // letter has not started — the word appears in order, never
        // as a block.
        val count = SPLASH_WORDMARK_TEXT.length
        val first = wordmarkLetterPop(0.30f, 0)
        assertEquals(1f, first.alpha, delta)
        assertEquals(1f, first.scale, delta)
        val middle = wordmarkLetterPop(0.30f, 3)
        assertTrue(middle.alpha > 0f && middle.alpha < 1f)
        assertTrue(middle.scale > 0.7f && middle.scale < 1f)
        val last = wordmarkLetterPop(0.30f, count - 1)
        assertEquals(0f, last.alpha, delta)
        assertEquals(0.7f, last.scale, delta)
        assertTrue(first.alpha > last.alpha)
    }

    @Test
    fun wordmarkLettersCompleteAt1680ms() {
        // 1680 ms = progress 0.42: every letter has fully popped in,
        // exactly when the wordmark phase ends.
        for (index in 0 until SPLASH_WORDMARK_TEXT.length) {
            val pop = wordmarkLetterPop(0.42f, index)
            assertEquals(1f, pop.alpha, delta)
            assertEquals(1f, pop.scale, delta)
        }
    }
}

package com.mozammil.verieon.ui.splash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Hotfix 2.2: the intro timeline is a single frame-counted clock —
 * these tests pin the approved phase timings and the "stalls stretch
 * time instead of skipping a phase" property of [frameStep].
 *
 * Phase boundaries (fractions of the 4000 ms timeline): outline
 * 0.00–0.20 (0–800 ms), note 0.075–0.30 (300–1200 ms), wordmark
 * 0.30–0.45 (1200–1800 ms), credit 0.45–0.625 (1800–2500 ms),
 * hold 0.625–1.00 (2500–4000 ms).
 */
class SplashTimelineTest {

    private val delta = 0.001f

    @Test
    fun startShowsNothing() {
        val phases = splashPhases(0f)
        assertEquals(0f, phases.outlineTrim, delta)
        assertEquals(0f, phases.noteAlpha, delta)
        assertEquals(0.94f, phases.noteScale, delta)
        assertEquals(0f, phases.textAlpha, delta)
        assertEquals(0f, phases.creditAlpha, delta)
    }

    @Test
    fun outlineHalfDrawnAt400ms() {
        // 400 ms = progress 0.10: outline is half drawn, note has
        // just started fading in, wordmark and credit are invisible.
        val phases = splashPhases(0.10f)
        assertEquals(0.5f, phases.outlineTrim, delta)
        assertTrue(phases.noteAlpha > 0f && phases.noteAlpha < 1f)
        assertEquals(0f, phases.textAlpha, delta)
        assertEquals(0f, phases.creditAlpha, delta)
    }

    @Test
    fun noteCompleteWordmarkStartsAt1200ms() {
        // 1200 ms = progress 0.30: outline + note done, wordmark at 0.
        val phases = splashPhases(0.30f)
        assertEquals(1f, phases.outlineTrim, delta)
        assertEquals(1f, phases.noteAlpha, delta)
        assertEquals(1f, phases.noteScale, delta)
        assertEquals(0f, phases.textAlpha, delta)
        assertEquals(0f, phases.creditAlpha, delta)
    }

    @Test
    fun wordmarkCompleteCreditStartsAt1800ms() {
        // 1800 ms = progress 0.45: wordmark done, credit at 0.
        val phases = splashPhases(0.45f)
        assertEquals(1f, phases.textAlpha, delta)
        assertEquals(0f, phases.creditAlpha, delta)
    }

    @Test
    fun creditCompleteAt2500ms() {
        // 2500 ms = progress 0.625: every phase is at 1.0.
        val phases = splashPhases(0.625f)
        assertEquals(1f, phases.outlineTrim, delta)
        assertEquals(1f, phases.noteAlpha, delta)
        assertEquals(1f, phases.textAlpha, delta)
        assertEquals(1f, phases.creditAlpha, delta)
    }

    @Test
    fun creditStaysFullyVisibleThroughTheHold() {
        // The 2500–4000 ms hold: credit alpha is 1.0 throughout,
        // so it is fully visible for the full 1500 ms.
        for (progress in listOf(0.625f, 0.70f, 0.85f, 1.0f)) {
            assertEquals(1f, splashPhases(progress).creditAlpha, delta)
        }
    }

    @Test
    fun endShowsFinishedFrame() {
        val phases = splashPhases(1f)
        assertEquals(1f, phases.outlineTrim, delta)
        assertEquals(1f, phases.noteAlpha, delta)
        assertEquals(1f, phases.noteScale, delta)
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
    fun wordmarkLettersInvisibleAt1200ms() {
        // 1200 ms = progress 0.30: no letter has started writing yet.
        for (index in 0 until SPLASH_WORDMARK_TEXT.length) {
            assertEquals(
                0f,
                wordmarkLetterAlpha(0.30f, index, SPLASH_WORDMARK_TEXT.length),
                delta,
            )
        }
    }

    @Test
    fun wordmarkLettersWriteLeftToRight() {
        // 1500 ms = progress 0.375, mid-wordmark: the first letters
        // are fully written, the last letter has not started — the
        // word appears in writing order, never as a block.
        val count = SPLASH_WORDMARK_TEXT.length
        assertEquals(1f, wordmarkLetterAlpha(0.375f, 0, count), delta)
        assertTrue(wordmarkLetterAlpha(0.375f, 3, count) > 0f)
        assertTrue(wordmarkLetterAlpha(0.375f, 3, count) < 1f)
        assertEquals(0f, wordmarkLetterAlpha(0.375f, count - 1, count), delta)
        assertTrue(
            wordmarkLetterAlpha(0.375f, 0, count) >
                wordmarkLetterAlpha(0.375f, count - 1, count),
        )
    }

    @Test
    fun wordmarkLettersCompleteAt1800ms() {
        // 1800 ms = progress 0.45: every letter is fully written,
        // exactly when the wordmark phase ends and the credit starts.
        for (index in 0 until SPLASH_WORDMARK_TEXT.length) {
            assertEquals(
                1f,
                wordmarkLetterAlpha(0.45f, index, SPLASH_WORDMARK_TEXT.length),
                delta,
            )
        }
    }
}

package com.mozammil.verieon.ui.splash

import androidx.compose.animation.core.FastOutSlowInEasing
import kotlin.math.min

/**
 * The intro timeline's pure math — no Compose UI, no graphics
 * objects, no Android framework classes — so it is unit-testable on
 * a plain JVM (see [SplashTimelineTest]). The composable
 * ([SplashScreen]) is the only thing that reads these values.
 *
 * Approved timings (artifact `octave-intro-preview`): phases
 * 0–2500 ms + 1500 ms hold = 4000 ms total, then a 300 ms fade-out
 * before `onFinished` fires. The credit completes at 2500 ms and is
 * fully visible for the whole 1500 ms hold.
 *
 * Rebrand (Verieon, 30 Nov): the wordmark is rendered text, and its
 * 1200–1800 ms phase writes it in letter by letter — each letter
 * gets its own 1/[letterCount] slice of the phase (see
 * [wordmarkLetterAlpha]). The phase window itself is unchanged.
 */

/** Phases 0–2500 ms + 1500 ms hold. */
internal const val SPLASH_TOTAL_MS = 4000

/** The splash wordmark text (rendered, not a baked image). */
internal const val SPLASH_WORDMARK_TEXT = "Verieon"

/** Fade-out after the hold, before onFinished. */
internal const val SPLASH_EXIT_FADE_MS = 300

/** One rendered frame may advance the timeline by at most this much. */
internal const val MAX_FRAME_STEP_MS = 34f // just over one frame at 30 fps

/** Progress of one phase: 0 before [start], 1 after [end], linear between. */
internal fun phase(progress: Float, start: Float, end: Float): Float =
    ((progress - start) / (end - start)).coerceIn(0f, 1f)

/** The five phase values for one timeline position (0 → 1). */
internal data class SplashPhases(
    val outlineTrim: Float,
    val noteAlpha: Float,
    val noteScale: Float,
    val textAlpha: Float,
    val creditAlpha: Float,
)

/**
 * Pure phase math — one source of truth for the approved timings.
 * Phases (fractions of the 4000 ms timeline): outline 0.00–0.20
 * (0–800 ms), note 0.075–0.30 (300–1200 ms), wordmark 0.30–0.45
 * (1200–1800 ms), credit 0.45–0.625 (1800–2500 ms), hold
 * 0.625–1.00 (2500–4000 ms). [SplashPhases.textAlpha] is the
 * wordmark phase as a whole; the per-letter writing effect is
 * [wordmarkLetterAlpha], which slices the same 0.30–0.45 window.
 */
internal fun splashPhases(progress: Float): SplashPhases {
    val outlineTrim = phase(progress, 0.00f, 0.20f)
    val noteAlpha = FastOutSlowInEasing.transform(phase(progress, 0.075f, 0.30f))
    val noteScale = 0.94f + 0.06f * noteAlpha
    val textAlpha = FastOutSlowInEasing.transform(phase(progress, 0.30f, 0.45f))
    val creditAlpha = FastOutSlowInEasing.transform(phase(progress, 0.45f, 0.625f))
    return SplashPhases(outlineTrim, noteAlpha, noteScale, textAlpha, creditAlpha)
}

/**
 * One wordmark letter's alpha — the writing animation. The 1200–1800 ms
 * wordmark phase (progress 0.30–0.45) is sliced into [letterCount]
 * equal windows, one per letter, left to right: letter 0 fades in
 * first, the last letter finishes exactly when the phase ends. Each
 * letter eases in over its own window, so the word reads as being
 * written rather than fading in as a block. Pure math, unit-tested
 * in [SplashTimelineTest].
 */
internal fun wordmarkLetterAlpha(progress: Float, index: Int, letterCount: Int): Float {
    val start = 0.30f + index * 0.15f / letterCount
    val end = 0.30f + (index + 1) * 0.15f / letterCount
    return FastOutSlowInEasing.transform(phase(progress, start, end))
}

/**
 * One rendered frame's worth of timeline advance. A stall between
 * frames (GC, Home recomposition, image decode behind the splash)
 * advances the timeline by at most [MAX_FRAME_STEP_MS] — the intro
 * stretches in wall-clock time instead of skipping a phase unseen.
 * At a steady 60 fps (16.7 ms/frame) or 30 fps (33.3 ms/frame) the
 * step is the real delta, so the timeline runs in real time.
 */
internal fun frameStep(dtMs: Float, totalMs: Int): Float =
    min(dtMs, MAX_FRAME_STEP_MS) / totalMs

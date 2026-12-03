package com.mozammil.verieon.ui.splash

import androidx.compose.animation.core.FastOutSlowInEasing
import kotlin.math.min

/**
 * The intro timeline's pure math — no Compose UI, no graphics
 * objects, no Android framework classes — so it is unit-testable on
 * a plain JVM (see [SplashTimelineTest]). The composable
 * ([SplashScreen]) is the only thing that reads these values.
 *
 * GLOW BLOOM (user-picked option C, 1 Dec 2026 — preview widget
 * "Intro animation", option C). The animation itself runs ~2 s,
 * then the finished frame holds until the unchanged 4000 ms total:
 *   (a) 0–900 ms     — the green-cyan V mark BLOOMS in: scale
 *                      0.55 → 1 with a cyan glow that swells to a
 *                      peak at ~450 ms, then settles to a soft
 *                      steady glow by 900 ms.
 *   (b) 800–1680 ms  — the "Verieon" wordmark POPS in letter by
 *                      letter, white Audiowide (user-picked font D):
 *                      each letter scales 0.7 → 1 + fades in over
 *                      its own 400 ms window, staggered 80 ms
 *                      apart, left to right.
 *   (c) 1600–2000 ms — "Tuned by Mozammil Siddiqui" fades in.
 *   hold 2000–4000 ms — the finished frame stays fully visible.
 * The total (4000 ms) + 300 ms exit fade are UNCHANGED from the
 * previous intro — only the animation inside changed, never the
 * navigation behaviour or how long the splash shows.
 *
 * The frame-counted clock (hotfix 2.2) is unchanged: progress
 * advances only on rendered frames, capped at [MAX_FRAME_STEP_MS]
 * per frame, so a main-thread stall stretches the intro instead of
 * skipping a phase unseen.
 */

/** Phases 0–2000 ms + hold to 4000 ms. */
internal const val SPLASH_TOTAL_MS = 4000

/** The splash wordmark text (rendered, not a baked image). */
internal const val SPLASH_WORDMARK_TEXT = "Verieon"

/** Fade-out after the hold, before onFinished. */
internal const val SPLASH_EXIT_FADE_MS = 300

/** One rendered frame may advance the timeline by at most this much. */
internal const val MAX_FRAME_STEP_MS = 34f // just over one frame at 30 fps

/** Mark bloom phase: 0–900 ms. */
internal const val MARK_BLOOM_END = 0.225f

/** Wordmark phase: first letter starts at 800 ms, 80 ms stagger. */
internal const val WORDMARK_START = 0.20f
internal const val WORDMARK_LETTER_STAGGER = 0.02f // 80 ms
internal const val WORDMARK_LETTER_WINDOW = 0.10f // 400 ms per letter

/** Credit phase: 1600–2000 ms. */
internal const val CREDIT_START = 0.40f
internal const val CREDIT_END = 0.50f

/** The glow's settled level after the bloom peak (0–1). */
internal const val GLOW_SETTLED = 0.35f

/** Progress of one phase: 0 before [start], 1 after [end], linear between. */
internal fun phase(progress: Float, start: Float, end: Float): Float =
    ((progress - start) / (end - start)).coerceIn(0f, 1f)

/** The five phase values for one timeline position (0 → 1). */
internal data class SplashPhases(
    val markAlpha: Float,
    val markScale: Float,
    val glowAlpha: Float,
    val textAlpha: Float,
    val creditAlpha: Float,
)

/**
 * Pure phase math — one source of truth for the approved timings.
 * [SplashPhases.textAlpha] is the wordmark phase as a whole (0 until
 * the first letter starts, 1 once the last letter has popped in);
 * the per-letter pop is [wordmarkLetterPop], which slices the same
 * window with the 80 ms stagger.
 */
internal fun splashPhases(progress: Float): SplashPhases {
    val markAlpha = FastOutSlowInEasing.transform(phase(progress, 0.00f, 0.15f))
    val markScale = 0.55f + 0.45f *
        FastOutSlowInEasing.transform(phase(progress, 0.00f, MARK_BLOOM_END))
    val glowAlpha = markGlowAlpha(progress)
    val textAlpha = FastOutSlowInEasing.transform(
        phase(progress, WORDMARK_START, WORDMARK_START + WORDMARK_LETTER_STAGGER * (SPLASH_WORDMARK_TEXT.length - 1) + WORDMARK_LETTER_WINDOW),
    )
    val creditAlpha = FastOutSlowInEasing.transform(phase(progress, CREDIT_START, CREDIT_END))
    return SplashPhases(markAlpha, markScale, glowAlpha, textAlpha, creditAlpha)
}

/**
 * The bloom glow: swells 0 → 1 over the first half of the bloom
 * (0–450 ms), then settles 1 → [GLOW_SETTLED] over the second half
 * (450–900 ms) and stays there for the rest of the splash — the
 * swell-then-settle from the approved C preview.
 */
internal fun markGlowAlpha(progress: Float): Float {
    val peak = MARK_BLOOM_END / 2f // 450 ms
    return if (progress < peak) {
        phase(progress, 0.00f, peak)
    } else if (progress < MARK_BLOOM_END) {
        val settle = phase(progress, peak, MARK_BLOOM_END)
        1f - (1f - GLOW_SETTLED) * settle
    } else {
        GLOW_SETTLED
    }
}

/** One wordmark letter's pop: alpha + scale for its staggered window. */
internal data class LetterPop(val alpha: Float, val scale: Float)

/**
 * One wordmark letter's pop — the C animation. The wordmark phase
 * starts at [WORDMARK_START] (800 ms); letter [index] starts
 * [WORDMARK_LETTER_STAGGER] (80 ms) after the previous one and pops
 * in over [WORDMARK_LETTER_WINDOW] (400 ms): scale 0.7 → 1 with a
 * matching fade, so the word pops in left to right, never as a
 * block. Pure math, unit-tested in [SplashTimelineTest].
 */
internal fun wordmarkLetterPop(progress: Float, index: Int): LetterPop {
    val start = WORDMARK_START + index * WORDMARK_LETTER_STAGGER
    val eased = FastOutSlowInEasing.transform(phase(progress, start, start + WORDMARK_LETTER_WINDOW))
    return LetterPop(alpha = eased, scale = 0.7f + 0.3f * eased)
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

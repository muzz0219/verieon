package com.mozammil.verieon.ui.splash

import android.graphics.BitmapFactory
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mozammil.verieon.R
import com.mozammil.verieon.ui.theme.Audiowide
import com.mozammil.verieon.ui.theme.GreatVibes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Animated intro splash — GLOW BLOOM (user-picked option C,
 * 1 Dec 2026, preview widget "Intro animation").
 *
 * The final frame is the new logo identity: the green-cyan V mark
 * (baked `verieon_mark_splash.webp` — the user's own logo, dark
 * backdrop stripped to transparency by a luminance alpha ramp so it
 * sits clean on black), the white "Verieon" wordmark in Audiowide
 * (user-picked font D), and the "Tuned by Mozammil Siddiqui"
 * credit. The wordmark is RENDERED TEXT, not a baked image, so
 * each letter can pop in during its phase.
 *
 * ONE animation timeline drives three phases over a fixed 4000 ms
 * (animation ~2000 ms + hold to 4000 ms) — the approved C sequence:
 *   (a) 0–900 ms     — the V mark BLOOMS in: scale 0.55 → 1, with
 *                      a cyan radial glow behind it that swells to
 *                      a peak at ~450 ms, then settles to a soft
 *                      steady glow by 900 ms.
 *   (b) 800–1680 ms  — the "Verieon" wordmark POPS in letter by
 *                      letter, white Audiowide: each letter scales
 *                      0.7 → 1 + fades in over its own 400 ms
 *                      window, staggered 80 ms apart.
 *   (c) 1600–2000 ms — "Tuned by Mozammil Siddiqui" fades in.
 *   hold 2000–4000 ms — the finished frame stays fully visible.
 * Layout (user's 30 Nov instruction, kept): the wordmark does NOT
 * sit tight under the logo — it lives in the gap between the logo
 * and the credit, a bit above his name.
 * The credit therefore completes at 2000 ms and is fully visible
 * for the whole 2000 ms hold, then the splash fades out over
 * 300 ms before [onFinished] fires, so the intro ends instead of
 * vanishing mid-frame. Total wall-clock on a smooth device is
 * ~4.3 s; under load it stretches — it never skips.
 *
 * Mechanics (hotfix 2.2, still in force — see the old splash for
 * the full story; the short version):
 *   * FRAME-COUNTED TIMELINE. Progress advances only inside
 *     `withFrameNanos`, by the real inter-frame delta, capped at
 *     [MAX_FRAME_STEP_MS] (34 ms) per frame. A main-thread stall
 *     stretches the intro instead of skipping a phase unseen. The
 *     clock starts only AFTER the first splash frame has actually
 *     been drawn, so first-composition cost can never eat the
 *     opening phase.
 *   * PRELOADED ASSETS. The mark bitmap is decoded on
 *     `Dispatchers.IO` before the timeline starts (with a
 *     `painterResource` fallback if a decode ever fails, so the
 *     splash can never get stuck waiting). Until it is ready the
 *     splash is plain black — identical to the window background —
 *     so the user never sees a half-built frame.
 *   * NO PER-FRAME RECOMPOSITION. Progress is read only inside
 *     `graphicsLayer {}` blocks, which re-draw without recomposing
 *     the tree.
 *   * SMOOTH EXIT. A 300 ms fade-out (same frame-counted clock)
 *     runs after the hold, then [onFinished] fires.
 *   * PINNED BLACK. Background is fixed `Color.Black` (matching
 *     the window background, so there is no flash at launch) and
 *     the credit colour is a fixed light value, independent of the
 *     system light/dark theme.
 *
 * What was NOT changed: the 4000 ms total, the 300 ms exit fade,
 * the credit text ("Tuned by Mozammil Siddiqui", Great Vibes,
 * bottom of splash) and the MainActivity guarantee (`showSplash`
 * via plain `remember`, warm resume stays instant because the
 * composition is alive and `showSplash` is already false). The
 * hide is still driven by animation completion, never a separate
 * delay. The old neon-note outline + gold Cormorant wordmark are
 * gone — replaced by the V mark + white Audiowide, per the user's
 * 1 Dec picks. The `verieon_logo_note` drawable itself is NOT
 * deleted: Settings still uses it.
 *
 * Honest limit: frame times on the user's phone cannot be measured
 * from this VM — no device, no profiler. The mechanism above is
 * proven from code; the remaining on-device evidence is a phone
 * run plus `adb shell dumpsys gfxinfo com.mozammil.verieon
 * framestats` to confirm no phase is skipped.
 */
@Composable
fun SplashScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val currentOnFinished = rememberUpdatedState(onFinished)

    // Preload: decode the mark bitmap off the main thread BEFORE the
    // timeline starts. `preloadDone` flips true on success AND on
    // decode failure (fallback below), so the splash can never wait
    // forever — a failed decode just falls back to painterResource.
    // (The wordmark is rendered text now, not a bitmap — nothing to
    // preload for it.)
    var markBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var preloadDone by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val decodedMark = withContext(Dispatchers.IO) {
            runCatching {
                BitmapFactory.decodeResource(context.resources, R.drawable.verieon_mark_splash)
            }.getOrNull()
        }
        markBitmap = decodedMark?.asImageBitmap()
        preloadDone = true
    }

    // Frame-counted progress: 0 → 1 over SPLASH_TOTAL_MS of RENDERED
    // frames. Read only in graphicsLayer blocks, never in the
    // composable body, so animation frames re-draw without
    // recomposing this tree.
    val progress = remember { mutableFloatStateOf(0f) }
    val exitProgress = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(preloadDone) {
        if (!preloadDone) return@LaunchedEffect
        runFrameCountedTimeline(progress, SPLASH_TOTAL_MS)
        runFrameCountedTimeline(exitProgress, SPLASH_EXIT_FADE_MS)
        currentOnFinished.value()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            // Pinned black: matches the window background (no launch
            // flash) and is the backdrop the mark art was derived
            // for, in either system theme.
            .background(Color.Black)
            .graphicsLayer { alpha = 1f - exitProgress.floatValue },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // The mark + its bloom glow. The glow is a radial
            // gradient disc behind the mark, larger than it, whose
            // alpha swells then settles (markGlowAlpha) — the C
            // preview's drop-shadow bloom, done without a blur.
            Box(
                modifier = Modifier.size(MARK_WIDTH_DP, MARK_HEIGHT_DP),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(GLOW_SIZE_DP)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFF2DD4BF).copy(alpha = 0.55f),
                                    Color(0xFF2DD4BF).copy(alpha = 0.18f),
                                    Color.Transparent,
                                ),
                            ),
                        )
                        .graphicsLayer {
                            alpha = markGlowAlpha(progress.floatValue)
                        },
                )
                // Until the preload lands the box is empty black —
                // the timeline has not started yet, so the user never
                // sees a half-built first frame.
                val mark = markBitmap
                if (mark != null) {
                    Image(
                        bitmap = mark,
                        contentDescription = "Verieon logo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val phases = splashPhases(progress.floatValue)
                                alpha = phases.markAlpha
                                scaleX = phases.markScale
                                scaleY = phases.markScale
                            },
                    )
                } else if (preloadDone) {
                    // Decode failed (should not happen): fall back to
                    // the old painterResource path rather than
                    // showing no logo at all.
                    Image(
                        painter = painterResource(id = R.drawable.verieon_mark_splash),
                        contentDescription = "Verieon logo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val phases = splashPhases(progress.floatValue)
                                alpha = phases.markAlpha
                                scaleX = phases.markScale
                                scaleY = phases.markScale
                            },
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            // Placeholder, NOT the wordmark: the rendered wordmark
            // lives lower down (see the Row below, above the credit).
            // This spacer keeps the Column exactly the height it had
            // with the old baked wordmark image (~25 dp tall), so the
            // mark above stays where it was — only the wordmark
            // moved, never the logo.
            Spacer(modifier = Modifier.height(25.dp))
        }
        // The wordmark, rendered text — one Text per letter so each
        // letter pops in during its own staggered window
        // (wordmarkLetterPop: scale 0.7 → 1 + fade, 80 ms apart).
        // BottomCenter, 112 dp up: 56 dp credit bottom + ~33 dp
        // credit line + ~23 dp gap — in the space between the logo
        // and the credit, a bit above his name.
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = WORDMARK_BOTTOM_DP),
        ) {
            for ((index, letter) in SPLASH_WORDMARK_TEXT.withIndex()) {
                Text(
                    text = letter.toString(),
                    fontFamily = Audiowide,
                    fontSize = WORDMARK_FONT_SIZE,
                    letterSpacing = WORDMARK_LETTER_SPACING,
                    color = Color.White,
                    modifier = Modifier.graphicsLayer {
                        val pop = wordmarkLetterPop(progress.floatValue, index)
                        alpha = pop.alpha
                        scaleX = pop.scale
                        scaleY = pop.scale
                    },
                )
            }
        }
        Text(
            text = "Tuned by Mozammil Siddiqui",
            fontFamily = GreatVibes,
            fontSize = 28.sp,
            // Fixed light colour: Material 3 dark onSurfaceVariant
            // (0xFFCAC4D0), pinned so the credit stays readable on
            // the black splash in either theme.
            color = Color(0xFFCAC4D0),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 56.dp)
                .graphicsLayer {
                    alpha = FastOutSlowInEasing.transform(
                        phase(progress.floatValue, CREDIT_START, CREDIT_END),
                    )
                },
        )
    }
}

/**
 * Advances [progress] from its current value to 1.0 on the frame
 * clock: each loop iteration awaits one vsync, then advances by the
 * real inter-frame delta, clamped by [frameStep]. The FIRST frame
 * only records the timestamp — the timeline starts once the splash
 * has actually been drawn, so first-composition cost can never eat
 * the opening phase. Suspends until the timeline is complete, so
 * the caller (the splash's LaunchedEffect) fires [onFinished] only
 * after every phase has been rendered.
 */
private suspend fun runFrameCountedTimeline(progress: MutableFloatState, totalMs: Int) {
    var lastNanos = -1L
    while (progress.floatValue < 1f) {
        withFrameNanos { nanos ->
            if (lastNanos < 0) {
                lastNanos = nanos
            } else {
                val dtMs = (nanos - lastNanos) / 1_000_000f
                lastNanos = nanos
                progress.floatValue =
                    (progress.floatValue + frameStep(dtMs, totalMs)).coerceAtMost(1f)
            }
        }
    }
}

// The mark asset is the trimmed V crop: 943 × 719 px. At 230 dp wide
// it renders ~175 dp tall.
private val MARK_WIDTH_DP = 230.dp
private val MARK_HEIGHT_DP = 175.dp
// The bloom glow disc, larger than the mark so the swell reads.
private val GLOW_SIZE_DP = 330.dp

// Wordmark (rendered text): white Audiowide (user-picked font D),
// 28 sp — "Verieon" renders ~155 dp wide, centred.
private val WORDMARK_FONT_SIZE = 28.sp
private val WORDMARK_LETTER_SPACING = 0.5.sp
// Bottom offset: credit bottom 56 dp + credit line ~33 dp + ~23 dp gap.
private val WORDMARK_BOTTOM_DP = 112.dp

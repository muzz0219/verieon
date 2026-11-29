package com.mozammil.octave.ui.splash

import android.graphics.BitmapFactory
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mozammil.octave.R
import com.mozammil.octave.ui.theme.GreatVibes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min

/**
 * Animated intro splash (ARCHITECTURE.md Rules 0.7/0.8, Slice 2.3c).
 *
 * The final logo is the v2 lockup (`octave-logo-final-v2.webp`):
 * a chrome note with a cyan→magenta neon outline and a small gold
 * serif "Octave" wordmark below it. The lockup is split into two
 * layers so they can animate separately — `octave_logo_note.webp`
 * (note only) and `octave_logo_text.webp` (wordmark only) — both
 * cropped from the same file, dark backdrop stripped to transparency
 * by a luminance alpha ramp (see the crop notes in ARCHITECTURE.md).
 *
 * ONE animation timeline drives four phases over a fixed 4000 ms
 * (phases 0–2500 ms + 1500 ms hold) — the exact sequence and timing of the
 * user-approved intro preview (artifact `octave-intro-preview`,
 * approved 30 Nov 2026, "Mst h isi ko aage badhao"):
 *   (a) 0–800 ms    — the neon outline draws itself around the note
 *                    (hand-rolled Canvas stroke, PathMeasure trim —
 *                    no Lottie, no new dependency).
 *   (b) 300–1200 ms — the note fades + scales in (0.94 → 1) with glow.
 *   (c) 1200–1800 ms — the "Octave" wordmark fades in below, gold serif.
 *   (d) 1800–2500 ms — "Tuned by Mozammil Siddiqui" fades in.
 *   hold 2500–4000 ms — the finished frame stays fully visible.
 * The credit therefore completes at 2500 ms and is fully visible
 * for 1500 ms (≥ the 1.5 s guarantee) on EVERY cold start, then the
 * splash fades out over 300 ms before [onFinished] fires, so the
 * intro ends instead of vanishing mid-frame. Total wall-clock on a
 * smooth device is ~4.3 s; under load it stretches — it never skips.
 *
 * ------------------------------------------------------------------
 * HOTFIX 2.2 — WHY THE 2.1 INTRO PLAYED AS "ONLY 2 SCENES THEN ENDS"
 * (user-verified on his phone, 30 Nov ~03:12, on hotfix 2.1).
 *
 * The 2.1 guarantee was real and is still intact: MainActivity
 * (`showSplash` via plain `remember`, MainActivity.kt) fires
 * [onFinished] only when the single animation clock completes, and
 * there is no timer or navigation that can cut the splash short —
 * that was verified in the merged `hotfix/stage-2.2` tree before
 * this fix (no second `onFinished` caller, no competing delay).
 * The intro was NOT being cut short. It was being STARVED:
 *
 *   1. Wall-clock clock + starved frames. The 2.1 clock was one
 *      `Animatable` driven by `tween(4000 ms, LinearEasing)` — a
 *      WALL-CLOCK tween. While the main thread is saturated, the
 *      tween keeps advancing in real time but no frames are drawn,
 *      so whole phases elapse unseen and the user perceives a few
 *      discrete jumps ("2 scenes") instead of a continuous intro.
 *      Cold start saturates the main thread by design: the splash
 *      is drawn OVER the app, so the same first frames also pay
 *      Hilt graph creation + MainViewModel (PlayerManager, Room,
 *      DataStore) + the full NavHost/Home first composition +
 *      HomeViewModel firing five parallel InnerTube browse calls
 *      whose responses recompose Home behind the splash.
 *   2. First-frame bitmap decode on the main thread. The 900×1220
 *      note webp (~300 KB file, ~4.4 MB decoded) was loaded with
 *      `painterResource`, which decodes synchronously during the
 *      first composition — so the opening outline phase (0–800 ms)
 *      was spent decoding, not animating.
 *   3. Per-frame allocation in the outline canvas. Every frame
 *      rebuilt the scaled outline Path (copy + Matrix transform),
 *      reset a PathMeasure, and created a new linear-gradient
 *      Brush — plus two stroked drawPath calls — while the device
 *      was already busy (see 1). Every drawn frame was expensive.
 *   4. Per-frame recomposition. The clock value was read in the
 *      composable body, so every animation frame recomposed the
 *      whole splash tree (Box/Column/Images/Text) instead of just
 *      re-drawing it.
 *   5. Abrupt exit. When the clock ended the splash vanished in a
 *      single frame — no fade — which reads as "it ends" suddenly.
 *   6. Theme-dependent background. The splash used
 *      `MaterialTheme.colorScheme.background`, which in the LIGHT
 *      theme is near-white — the logo art is derived for a black
 *      backdrop, so on a light-theme phone the feathered dark edge
 *      pixels would show as a visible smudge/rectangle, and the
 *      credit colour (`onSurfaceVariant`) would be dark-on-black
 *      once the background is forced black. (Pixel check, 30 Nov:
 *      both logo drawables have fully transparent corners, alpha 0
 *      — no baked rectangle in the art itself; the risk was the
 *      background/colour the splash put behind it.)
 *
 * The fix below addresses every contributor, so it does not depend
 * on which one dominated on the user's phone:
 *
 *   * FRAME-COUNTED TIMELINE (the core fix). Progress advances only
 *     inside `withFrameNanos`, by the real inter-frame delta, and
 *     each rendered frame may advance the timeline by at most
 *     [MAX_FRAME_STEP_MS] (34 ms — just over one frame at 30 fps).
 *     A 500 ms main-thread stall therefore advances the timeline
 *     by 34 ms, not 500 ms: phases are SEEN, never skipped. Wall
 *     time stretches under load; the sequence always plays fully.
 *     The clock also starts only AFTER the first splash frame has
 *     actually been drawn (the first `withFrameNanos` callback only
 *     records the timestamp), so first-composition cost can never
 *     eat the opening phase.
 *   * PRELOADED ASSETS. Both logo bitmaps are decoded on
 *     `Dispatchers.IO` before the timeline starts (with a
 *     `painterResource` fallback if a decode ever fails, so the
 *     splash can never get stuck waiting). Until they are ready the
 *     splash is plain black — identical to the window background —
 *     so the user never sees a half-built frame.
 *   * NO PER-FRAME RECOMPOSITION. Progress is read only inside
 *     `graphicsLayer {}` blocks and the Canvas draw scope, which
 *     re-draw without recomposing the tree.
 *   * HOISTED OUTLINE MATH. The scaled path, PathMeasure, gradient
 *     brush and stroke widths are built ONCE per canvas size; each
 *     frame only rewinds one segment Path and calls `getSegment`.
 *   * SMOOTH EXIT. A 300 ms fade-out (same frame-counted clock)
 *     runs after the hold, then [onFinished] fires.
 *   * PINNED BLACK. Background is fixed `Color.Black` (matching the
 *     window background, so there is no flash at launch) and the
 *     credit colour is a fixed light value, independent of the
 *     system light/dark theme — the logo blend holds on every phone.
 *
 * What was NOT changed: the approved sequence, timings, phases,
 * logo art, outline path, credit text ("Tuned by Mozammil
 * Siddiqui", Great Vibes, bottom of splash) and the MainActivity
 * guarantee (`showSplash` via plain `remember`, warm resume stays
 * instant because the composition is alive and `showSplash` is
 * already false). The hide is still driven by animation completion,
 * never a separate delay.
 *
 * Honest limit (see also the coordinator report): frame times on
 * the user's phone cannot be measured from this VM — no device,
 * no profiler. The mechanism above is proven from code (wall-clock
 * tween + cold-start main-thread load + sync decode + per-frame
 * allocation all exist in the 2.1 code); the remaining on-device
 * evidence is a phone run plus `adb shell dumpsys gfxinfo
 * com.mozammil.octave framestats` to confirm no phase is skipped.
 */
@Composable
fun SplashScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val currentOnFinished = rememberUpdatedState(onFinished)

    // Preload (fix 2): decode both logo bitmaps off the main thread
    // BEFORE the timeline starts. `preloadDone` flips true on success
    // AND on decode failure (fallback below), so the splash can never
    // wait forever — a failed decode just falls back to painterResource.
    var noteBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var wordmarkBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var preloadDone by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val decodedNote = withContext(Dispatchers.IO) {
            runCatching {
                BitmapFactory.decodeResource(context.resources, R.drawable.octave_logo_note)
            }.getOrNull()
        }
        val decodedWordmark = withContext(Dispatchers.IO) {
            runCatching {
                BitmapFactory.decodeResource(context.resources, R.drawable.octave_logo_text)
            }.getOrNull()
        }
        noteBitmap = decodedNote?.asImageBitmap()
        wordmarkBitmap = decodedWordmark?.asImageBitmap()
        preloadDone = true
    }

    // Frame-counted progress (fix 1): 0 → 1 over SPLASH_TOTAL_MS of
    // RENDERED frames. Read only in graphicsLayer/draw scopes (fix 3),
    // never in the composable body, so animation frames re-draw
    // without recomposing this tree.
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
            // Pinned black (fix 6): matches the window background (no
            // launch flash) and is the backdrop the logo art was
            // derived for, in either system theme.
            .background(Color.Black)
            .graphicsLayer { alpha = 1f - exitProgress.floatValue },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // The scale applies to the note bitmap AND the outline
            // canvas together, so the drawn stroke stays registered
            // on the note while it grows. The note alpha applies to
            // the bitmap only — the outline has its own trim.
            // Both are read in graphicsLayer blocks: layout/draw
            // reads, not recompositions.
            Box(
                modifier = Modifier
                    .size(NOTE_WIDTH_DP, NOTE_HEIGHT_DP)
                    .graphicsLayer {
                        val noteAlpha = splashNoteAlpha(progress.floatValue)
                        val scale = 0.94f + 0.06f * noteAlpha
                        scaleX = scale
                        scaleY = scale
                    },
            ) {
                // Until the preload lands the box is empty black —
                // the timeline has not started yet, so the user never
                // sees a half-built first frame.
                val note = noteBitmap
                if (note != null) {
                    Image(
                        bitmap = note,
                        contentDescription = "Octave logo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = splashNoteAlpha(progress.floatValue)
                            },
                    )
                } else if (preloadDone) {
                    // Decode failed (should not happen): fall back to
                    // the old painterResource path rather than
                    // showing no logo at all.
                    Image(
                        painter = painterResource(id = R.drawable.octave_logo_note),
                        contentDescription = "Octave logo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = splashNoteAlpha(progress.floatValue)
                            },
                    )
                }
                NeonOutlineCanvas(progress = progress)
            }
            Spacer(modifier = Modifier.height(10.dp))
            val wordmark = wordmarkBitmap
            if (wordmark != null) {
                Image(
                    bitmap = wordmark,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .width(WORDMARK_WIDTH_DP)
                        .graphicsLayer {
                            alpha = splashTextAlpha(progress.floatValue)
                        },
                )
            } else if (preloadDone) {
                Image(
                    painter = painterResource(id = R.drawable.octave_logo_text),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .width(WORDMARK_WIDTH_DP)
                        .graphicsLayer {
                            alpha = splashTextAlpha(progress.floatValue)
                        },
                )
            }
        }
        Text(
            text = "Tuned by Mozammil Siddiqui",
            fontFamily = GreatVibes,
            fontSize = 28.sp,
            // Fixed light colour (fix 6): Material 3 dark
            // onSurfaceVariant (0xFFCAC4D0), pinned so the credit
            // stays readable on the black splash in either theme.
            color = Color(0xFFCAC4D0),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 56.dp)
                .graphicsLayer {
                    alpha = splashCreditAlpha(progress.floatValue)
                },
        )
    }
}

/** Progress of one phase: 0 before [start], 1 after [end], linear between. */
private fun phase(progress: Float, start: Float, end: Float): Float =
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
 * Pure phase math, shared by the UI and the unit test — one source of
 * truth for the approved timings. Phases (fractions of the 4000 ms
 * timeline): outline 0.00–0.20 (0–800 ms), note 0.075–0.30
 * (300–1200 ms), wordmark 0.30–0.45 (1200–1800 ms), credit
 * 0.45–0.625 (1800–2500 ms), hold 0.625–1.00 (2500–4000 ms).
 */
internal fun splashPhases(progress: Float): SplashPhases {
    val outlineTrim = phase(progress, 0.00f, 0.20f)
    val noteAlpha = FastOutSlowInEasing.transform(phase(progress, 0.075f, 0.30f))
    val noteScale = 0.94f + 0.06f * noteAlpha
    val textAlpha = FastOutSlowInEasing.transform(phase(progress, 0.30f, 0.45f))
    val creditAlpha = FastOutSlowInEasing.transform(phase(progress, 0.45f, 0.625f))
    return SplashPhases(outlineTrim, noteAlpha, noteScale, textAlpha, creditAlpha)
}

/** Single-phase readers, so graphicsLayer blocks pay for one value. */
private fun splashNoteAlpha(progress: Float): Float =
    FastOutSlowInEasing.transform(phase(progress, 0.075f, 0.30f))

private fun splashTextAlpha(progress: Float): Float =
    FastOutSlowInEasing.transform(phase(progress, 0.30f, 0.45f))

private fun splashCreditAlpha(progress: Float): Float =
    FastOutSlowInEasing.transform(phase(progress, 0.45f, 0.625f))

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

/**
 * The neon outline, drawn as a single stroked path over the note
 * bitmap. Coordinates are in the note-crop space (900 × 1220 px,
 * crop box (360, 180)–(1260, 1400) of the 1600 × 1600 lockup),
 * measured off the artwork's brightness profile:
 * stem left edge x≈694, stem top y≈223, flag tip ≈(1170, 880),
 * note-head ellipse x 407–905, y 920–1362. The path is one
 * continuous outline — stem left edge, around the note head,
 * up the stem right edge, out along the flag's inner edge to the
 * tip, back along the outer edge to the stem top — so a single
 * [PathMeasure] trim draws it in one stroke, like a neon tube
 * being lit. Scaled to the canvas at draw time; the stroke is a
 * cyan→violet→magenta gradient matching the baked-in neon.
 *
 * Hotfix 2.2 (fix 4): the scaled path, PathMeasure, gradient brush
 * and stroke widths are built ONCE per canvas size in [remember] —
 * the old code rebuilt all of them on every frame. Each frame now
 * only rewinds one segment Path and calls `getSegment`. The trim is
 * read inside the Canvas draw scope, so it re-draws without
 * recomposing.
 */
@Composable
private fun NeonOutlineCanvas(progress: State<Float>) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val glowWidthPx = with(density) { 12.dp.toPx() }
        val coreWidthPx = with(density) { 4.dp.toPx() }
        val outline = remember(widthPx, heightPx, glowWidthPx, coreWidthPx) {
            val scaled = Path().apply {
                addPath(noteOutlinePath)
                // Compose's Path has no addPath(path, matrix) overload —
                // transform the copy in place instead.
                transform(
                    Matrix().apply {
                        scale(widthPx / NOTE_CROP_WIDTH, heightPx / NOTE_CROP_HEIGHT)
                    },
                )
            }
            val measure = PathMeasure().apply { setPath(scaled, false) }
            val brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFF37F4FF), // cyan (top, like the artwork)
                    Color(0xFF7B5CFF), // violet (middle)
                    Color(0xFFFF2E9A), // magenta (bottom)
                ),
                start = Offset(widthPx / 2f, 0f),
                end = Offset(widthPx / 2f, heightPx),
            )
            OutlineAssets(
                measure = measure,
                brush = brush,
                segment = Path(),
                glowWidthPx = glowWidthPx,
                coreWidthPx = coreWidthPx,
            )
        }
        Canvas(modifier = Modifier.fillMaxSize()) {
            val trim = phase(progress.value, 0.00f, 0.20f)
            outline.segment.rewind()
            outline.measure.getSegment(
                startDistance = 0f,
                stopDistance = outline.measure.length * trim,
                destination = outline.segment,
                startWithMoveTo = true,
            )
            // Wide soft pass = the neon glow, narrow bright pass = the tube.
            drawPath(
                path = outline.segment,
                brush = outline.brush,
                style = Stroke(width = outline.glowWidthPx, cap = StrokeCap.Round),
                alpha = 0.35f,
            )
            drawPath(
                path = outline.segment,
                brush = outline.brush,
                style = Stroke(width = outline.coreWidthPx, cap = StrokeCap.Round),
            )
        }
    }
}

/** The outline's per-size assets, built once — never per frame. */
private data class OutlineAssets(
    val measure: PathMeasure,
    val brush: Brush,
    val segment: Path,
    val glowWidthPx: Float,
    val coreWidthPx: Float,
)

/** Single continuous outline of the note, in note-crop coordinates. */
private val noteOutlinePath: Path = Path().apply {
    // Stem top-left, down the left edge of the stem to the note head.
    moveTo(334f, 83f)
    lineTo(334f, 740f)
    // Around the note-head ellipse (rect 47,740–545,1182): start where
    // the stem's left edge meets the head top (279°) and sweep
    // counter-clockwise 314° to where the stem's right edge meets the
    // head top-right (325°), i.e. down the left side, around the
    // bottom, up to the top-right. Starting at 279° (not 250°) keeps
    // the arc start on the current point, so arcTo adds no stray line.
    arcTo(
        rect = androidx.compose.ui.geometry.Rect(47f, 740f, 545f, 1182f),
        startAngleDegrees = 279f,
        sweepAngleDegrees = -314f,
        forceMoveTo = false,
    )
    // Up the right edge of the stem to the notch where the flag's
    // inner edge leaves it (~y 380 — above that the blade's left
    // boundary IS the stem edge, so the inner edge must start here,
    // not at the stem top, or the stroke cuts across the gold blade).
    lineTo(510f, 380f)
    // Flag inner (concave) edge, down to the tip. Anchors from the
    // colour-classified tube (cyan/magenta, not brightness — the gold
    // blade body is bright too): ≈ (533, 400), (650, 450), (674, 500),
    // (683, 550), (727, 600).
    cubicTo(515f, 392f, 570f, 415f, 650f, 450f)
    cubicTo(665f, 480f, 685f, 540f, 727f, 600f)
    // Around the tip to the outer edge (tip bottom ≈ (700, 700)).
    cubicTo(690f, 700f, 720f, 725f, 810f, 640f)
    // Flag outer (convex) edge, back up to the stem top. Anchors:
    // ≈ (823, 600), (813, 550), (804, 500), (790, 400), (766, 350),
    // (723, 300), (680, 260), (620, 220), (567, 180), (526, 140),
    // (495, 100), (477, 60).
    cubicTo(822f, 540f, 815f, 460f, 790f, 400f)
    cubicTo(770f, 340f, 700f, 270f, 620f, 220f)
    cubicTo(560f, 180f, 500f, 90f, 460f, 43f)
    // Close along the slanted stem top edge.
    lineTo(334f, 83f)
}

private const val SPLASH_TOTAL_MS = 4000 // phases 0–2500 ms + 1500 ms hold
private const val SPLASH_EXIT_FADE_MS = 300 // fade-out after the hold, before onFinished
/** One rendered frame may advance the timeline by at most this much. */
private const val MAX_FRAME_STEP_MS = 34f // just over one frame at 30 fps
private const val NOTE_CROP_WIDTH = 900f
private const val NOTE_CROP_HEIGHT = 1220f
private val NOTE_WIDTH_DP = 230.dp
private val NOTE_HEIGHT_DP = 313.dp // 230 * 1220 / 900
private val WORDMARK_WIDTH_DP = 96.dp // lockup ratio is 76 dp; +20 dp for legibility

package com.mozammil.octave.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mozammil.octave.R
import com.mozammil.octave.ui.theme.GreatVibes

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
 * ONE animation clock drives four phases over a fixed 4000 ms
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
 * for 1500 ms (≥ the 1.5 s guarantee) on EVERY cold start, and the
 * splash total is ~4.0 s. The earlier "total ~2.5 s, credit done by
 * ~900 ms" timing (2.3b) is void — the approved preview governs,
 * and it supersedes the user's earlier "2–3 s" order.
 *
 * The hide is driven by ANIMATION COMPLETION, not a separate delay:
 * [onFinished] fires when the 4000 ms clock reaches 1.0 — after the
 * phases AND the 1.5 s hold. The old bug (2.3b: splash hid on a fixed
 * 2500 ms delay in MainActivity while the credit faded on its own
 * clock — the two could race and the credit "got skipped most of the
 * time") cannot recur, because there is only one clock. Warm resume
 * stays instant: MainActivity only composes this screen on cold start.
 */
@Composable
fun SplashScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnFinished = rememberUpdatedState(onFinished)
    val clock = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        clock.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = SPLASH_TOTAL_MS,
                easing = LinearEasing,
            ),
        )
        currentOnFinished.value()
    }

    val p = clock.value
    val outlineTrim = phase(p, 0.00f, 0.20f) // 0–800 ms
    val noteAlpha = FastOutSlowInEasing.transform(phase(p, 0.075f, 0.30f)) // 300–1200 ms
    val noteScale = 0.94f + 0.06f * noteAlpha
    val textAlpha = FastOutSlowInEasing.transform(phase(p, 0.30f, 0.45f)) // 1200–1800 ms
    val creditAlpha = FastOutSlowInEasing.transform(phase(p, 0.45f, 0.625f)) // 1800–2500 ms
    // 2500–4000 ms: hold — every phase is at 1.0, the finished frame
    // stays fully visible until the clock ends and onFinished fires.

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // The scale applies to the note bitmap AND the outline
            // canvas together, so the drawn stroke stays registered
            // on the note while it grows. The note alpha applies to
            // the bitmap only — the outline has its own trim.
            Box(
                modifier = Modifier
                    .size(NOTE_WIDTH_DP, NOTE_HEIGHT_DP)
                    .graphicsLayer(scaleX = noteScale, scaleY = noteScale),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.octave_logo_note),
                    contentDescription = "Octave logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(alpha = noteAlpha),
                )
                NeonOutlineCanvas(trim = outlineTrim)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Image(
                painter = painterResource(id = R.drawable.octave_logo_text),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .width(WORDMARK_WIDTH_DP)
                    .graphicsLayer(alpha = textAlpha),
            )
        }
        Text(
            text = "Tuned by Mozammil Siddiqui",
            fontFamily = GreatVibes,
            fontSize = 28.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 56.dp)
                .graphicsLayer(alpha = creditAlpha),
        )
    }
}

/** Progress of one phase: 0 before [start], 1 after [end], linear between. */
private fun phase(progress: Float, start: Float, end: Float): Float =
    ((progress - start) / (end - start)).coerceIn(0f, 1f)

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
 */
@Composable
private fun NeonOutlineCanvas(trim: Float) {
    val pathMeasure = remember { PathMeasure() }
    Canvas(modifier = Modifier.fillMaxSize()) {
        val scaleX = size.width / NOTE_CROP_WIDTH
        val scaleY = size.height / NOTE_CROP_HEIGHT
        val scaled = Path().apply {
            addPath(noteOutlinePath)
            // Compose's Path has no addPath(path, matrix) overload —
            // transform the copy in place instead.
            transform(Matrix().apply { scale(scaleX, scaleY) })
        }
        pathMeasure.setPath(scaled, false)
        val segment = Path()
        pathMeasure.getSegment(
            startDistance = 0f,
            stopDistance = pathMeasure.length * trim,
            destination = segment,
            startWithMoveTo = true,
        )
        val brush = Brush.linearGradient(
            colors = listOf(
                Color(0xFF37F4FF), // cyan (top, like the artwork)
                Color(0xFF7B5CFF), // violet (middle)
                Color(0xFFFF2E9A), // magenta (bottom)
            ),
            start = Offset(size.width / 2f, 0f),
            end = Offset(size.width / 2f, size.height),
        )
        // Wide soft pass = the neon glow, narrow bright pass = the tube.
        drawPath(
            path = segment,
            brush = brush,
            style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round),
            alpha = 0.35f,
        )
        drawPath(
            path = segment,
            brush = brush,
            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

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
private const val NOTE_CROP_WIDTH = 900f
private const val NOTE_CROP_HEIGHT = 1220f
private val NOTE_WIDTH_DP = 230.dp
private val NOTE_HEIGHT_DP = 313.dp // 230 * 1220 / 900
private val WORDMARK_WIDTH_DP = 96.dp // lockup ratio is 76 dp; +20 dp for legibility

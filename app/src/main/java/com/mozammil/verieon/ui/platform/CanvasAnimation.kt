package com.mozammil.verieon.ui.platform

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import com.mozammil.verieon.model.CanvasStyle
import com.mozammil.verieon.ui.player.reduceMotionRequested
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Canvas animations in the player (fix/features-platform, 1 Dec
 * 2026 — Echo §1.6 "Canvas animations" parity, own code).
 *
 * A real animated [Canvas] drawn over the player (low alpha, never
 * intercepting touches) in every skin — the player wrapper draws
 * this once, so no skin file changes. Colours come from the
 * playing song's artwork colour + the skin accent.
 *
 * Driven by playback state, honestly: while playing, the phase
 * advances and the amplitude is full; when paused, the phase
 * freezes and the amplitude eases down to a calm 30%. System
 * reduced-motion shows one still frame. This is NOT audio-reactive
 * — there is no live analyser on the player — the motion follows
 * play/pause, not the waveform, and the Settings copy says so.
 *
 * Styles: ORBS (slow-drifting glowing orbs), BARS (vertical bars
 * rising and falling while playing), AURORA_FLOW (wide soft aurora
 * bands), FIREFLIES (tiny wandering lights), SMOKE (faint drifting
 * mist). The WAVES style (flowing sine lines, top + bottom bands)
 * was REMOVED 2 Dec 2026 — the lines cut across the player screen
 * (his words: "wo kaat dera h"). AURORA_FLOW is deliberately NOT
 * lines: wide soft ovals, low alpha, no strokes, no fixed heights.
 *
 * Per-skin motion (2 Dec 2026): [CanvasStyle.motionForSkin] maps a
 * skin to one of the three kept motions where it matches; the
 * player resolves it in NowPlayingScreen and falls back to the
 * user's global style otherwise.
 */
@Composable
fun CanvasAnimation(
    isPlaying: Boolean,
    style: CanvasStyle,
    primaryColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val reduceMotion = reduceMotionRequested(context)

    // Amplitude follows play/pause (600 ms ease): full while
    // playing, calm 30% when paused.
    val amplitudeTarget = if (isPlaying) 1f else 0.3f
    val amplitude by animateFloatAsState(
        targetValue = amplitudeTarget,
        animationSpec = tween(durationMillis = 600, easing = LinearEasing),
        label = "canvasAmplitude",
    )

    // Phase advances forever while playing; when paused the
    // transition keeps running but the phase is held (see below).
    val transition = rememberInfiniteTransition(label = "canvasPhase")
    val rawPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6000, easing = LinearEasing),
        ),
        label = "canvasRawPhase",
    )
    // Freeze the phase on pause: the drawn phase only follows the
    // running clock while playing (reduced-motion: phase 0 always).
    // The last playing phase is remembered, so pausing freezes the
    // picture in place instead of snapping it back to zero.
    var frozenPhase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(rawPhase, isPlaying) {
        if (isPlaying) frozenPhase = rawPhase
    }
    val phase = when {
        reduceMotion -> 0f
        isPlaying -> rawPhase
        else -> frozenPhase
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        when (style) {
            CanvasStyle.ORBS -> drawOrbs(phase, amplitude, primaryColor, accentColor)
            CanvasStyle.BARS -> drawBars(phase, amplitude, primaryColor, accentColor)
            CanvasStyle.AURORA_FLOW -> drawAuroraFlow(phase, amplitude, primaryColor, accentColor)
            CanvasStyle.FIREFLIES -> drawFireflies(phase, amplitude, primaryColor, accentColor)
            CanvasStyle.SMOKE -> drawSmoke(phase, amplitude, primaryColor, accentColor)
        }
    }
}

private fun DrawScope.drawOrbs(
    phase: Float,
    amplitude: Float,
    primary: Color,
    accent: Color,
) {
    val w = size.width
    val h = size.height
    // Five orbs drifting on slow Lissajous paths; radius breathes
    // with the play/pause amplitude.
    val orbs = listOf(
        Triple(0.22f, 0.28f, 0.16f),
        Triple(0.78f, 0.20f, 0.12f),
        Triple(0.15f, 0.72f, 0.13f),
        Triple(0.85f, 0.68f, 0.17f),
        Triple(0.50f, 0.45f, 0.10f),
    )
    orbs.forEachIndexed { index, (fx, fy, fr) ->
        val speed = 0.35f + index * 0.11f
        val cx = w * (fx + 0.06f * sin(phase * speed + index * 2.1f).toFloat())
        val cy = h * (fy + 0.05f * sin(phase * speed * 0.8f + index * 1.3f).toFloat())
        val radius = size.minDimension * fr * (0.7f + 0.3f * amplitude)
        val color = if (index % 2 == 0) primary else accent
        drawCircle(
            color = color.copy(alpha = 0.10f),
            radius = radius,
            center = Offset(cx, cy),
            blendMode = BlendMode.Screen,
        )
    }
}

private fun DrawScope.drawBars(
    phase: Float,
    amplitude: Float,
    primary: Color,
    accent: Color,
) {
    val w = size.width
    val h = size.height
    val barCount = 48
    val barWidth = w / barCount
    val baseY = h * 0.96f
    val maxHeight = h * 0.10f
    for (i in 0 until barCount) {
        val t = i * 0.55f + phase * 2f
        val heightFrac = (0.25f + 0.75f * kotlin.math.abs(sin(t))) * amplitude
        val barHeight = maxHeight * heightFrac.coerceIn(0.05f, 1f)
        val color = if (i % 3 == 0) accent else primary
        drawRoundRect(
            color = color.copy(alpha = 0.28f),
            topLeft = Offset(i * barWidth + barWidth * 0.2f, baseY - barHeight),
            size = androidx.compose.ui.geometry.Size(barWidth * 0.6f, barHeight),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth * 0.3f),
        )
    }
}

private fun DrawScope.drawAuroraFlow(
    phase: Float,
    amplitude: Float,
    primary: Color,
    accent: Color,
) {
    val w = size.width
    val h = size.height
    // Three wide, soft, low-alpha bands drifting sideways — aurora
    // curtains, NOT lines: no strokes, no fixed heights, nothing
    // spanning the screen as a hard edge (the removed WAVES style
    // was exactly that, and it cut across the player).
    val bands = listOf(
        Triple(0.24f, 0.20f, 0),
        Triple(0.52f, 0.26f, 1),
        Triple(0.76f, 0.18f, 0),
    )
    bands.forEachIndexed { index, (fy, fh, colorPick) ->
        val speed = 0.22f + index * 0.09f
        val cx = w * (0.5f + 0.28f * sin(phase * speed + index * 2.4f).toFloat())
        val cy = h * (fy + 0.04f * sin(phase * speed * 0.7f + index).toFloat())
        val color = if (colorPick == 0) primary else accent
        drawOval(
            color = color.copy(alpha = 0.03f + 0.07f * amplitude),
            topLeft = Offset(cx - w * 0.36f, cy - h * fh / 2f),
            size = androidx.compose.ui.geometry.Size(w * 0.72f, h * fh),
            blendMode = BlendMode.Screen,
        )
    }
}

private fun DrawScope.drawFireflies(
    phase: Float,
    amplitude: Float,
    primary: Color,
    accent: Color,
) {
    val w = size.width
    val h = size.height
    // Fourteen tiny fireflies wandering on slow Lissajous paths,
    // twinkling as they go; a faint halo around each one.
    for (i in 0 until 14) {
        val speed = 0.30f + (i % 5) * 0.13f
        val fx = 0.08f + (i * 0.067f) % 0.84f
        val fy = 0.10f + (i * 0.113f) % 0.75f
        val cx = w * (fx + 0.05f * sin(phase * speed + i * 1.7f).toFloat())
        val cy = h * (fy + 0.06f * cos(phase * speed * 0.9f + i * 2.3f).toFloat())
        val twinkle = 0.25f + 0.75f * kotlin.math.abs(sin(phase * speed * 1.6f + i * 0.9f))
        val color = if (i % 3 == 0) accent else primary
        drawCircle(
            color = color.copy(alpha = 0.05f * twinkle),
            radius = size.minDimension * 0.02f * (0.7f + 0.3f * amplitude),
            center = Offset(cx, cy),
            blendMode = BlendMode.Screen,
        )
        drawCircle(
            color = Color(0xFFFFE9A8).copy(alpha = (0.35f + 0.55f * twinkle) * (0.5f + 0.5f * amplitude)),
            radius = size.minDimension * 0.006f,
            center = Offset(cx, cy),
            blendMode = BlendMode.Screen,
        )
    }
}

private fun DrawScope.drawSmoke(
    phase: Float,
    amplitude: Float,
    primary: Color,
    accent: Color,
) {
    val w = size.width
    val h = size.height
    // Four big, very faint mist blobs drifting sideways — cold
    // haze, not shapes: alpha stays low so the artwork shows
    // through.
    val blobs = listOf(
        Triple(0.20f, 0.30f, 0.20f),
        Triple(0.70f, 0.22f, 0.26f),
        Triple(0.45f, 0.68f, 0.22f),
        Triple(0.85f, 0.75f, 0.18f),
    )
    blobs.forEachIndexed { index, (fx, fy, fr) ->
        val speed = 0.16f + index * 0.05f
        val cx = w * (fx + 0.10f * sin(phase * speed + index * 1.9f).toFloat())
        val cy = h * (fy + 0.03f * cos(phase * speed * 0.8f + index).toFloat())
        val radius = size.minDimension * fr * (0.8f + 0.2f * amplitude)
        val color = if (index % 2 == 0) primary else accent
        drawCircle(
            color = color.copy(alpha = 0.05f),
            radius = radius,
            center = Offset(cx, cy),
            blendMode = BlendMode.Screen,
        )
    }
}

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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import com.mozammil.verieon.model.CanvasStyle
import com.mozammil.verieon.ui.player.reduceMotionRequested
import kotlin.math.PI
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
 * Styles: WAVES (flowing sine waves, top + bottom bands), ORBS
 * (slow-drifting glowing orbs), BARS (vertical bars rising and
 * falling while playing).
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
            CanvasStyle.WAVES -> drawWaves(phase, amplitude, primaryColor, accentColor)
            CanvasStyle.ORBS -> drawOrbs(phase, amplitude, primaryColor, accentColor)
            CanvasStyle.BARS -> drawBars(phase, amplitude, primaryColor, accentColor)
        }
    }
}

private fun DrawScope.drawWaves(
    phase: Float,
    amplitude: Float,
    primary: Color,
    accent: Color,
) {
    val w = size.width
    val h = size.height
    // Bottom band + top band, low alpha so lyrics/controls stay
    // readable; Screen blend so the waves glow over dark skins
    // instead of muddying them.
    drawWaveBand(
        phase = phase,
        amplitude = amplitude,
        color = primary.copy(alpha = 0.22f),
        baseY = h * 0.88f,
        bandHeight = h * 0.12f,
        waves = 2,
    )
    drawWaveBand(
        phase = phase + 1.4f,
        amplitude = amplitude,
        color = accent.copy(alpha = 0.16f),
        baseY = h * 0.10f,
        bandHeight = h * 0.07f,
        waves = 3,
    )
}

private fun DrawScope.drawWaveBand(
    phase: Float,
    amplitude: Float,
    color: Color,
    baseY: Float,
    bandHeight: Float,
    waves: Int,
) {
    val w = size.width
    val path = Path()
    val steps = 120
    for (i in 0..steps) {
        val x = w * i / steps
        val t = (i.toFloat() / steps) * waves * 2f * PI.toFloat()
        val y = baseY + sin(t + phase).toFloat() * bandHeight * 0.5f * amplitude +
            sin(t * 0.5f - phase * 0.7f).toFloat() * bandHeight * 0.25f * amplitude
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(path, color, style = Stroke(width = 3f))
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

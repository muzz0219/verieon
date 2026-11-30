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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import com.mozammil.verieon.model.CanvasStyle
import com.mozammil.verieon.ui.player.reduceMotionRequested
import kotlin.math.PI
import kotlin.math.sin

/**
 * Canvas animations (fix/content-settings, 1 Dec 2026 — Echo §1.6
 * "Canvas animations" parity, own code; same composable signature
 * and DataStore keys as the features-platform track so the merge
 * keeps one copy).
 *
 * A real animated [Canvas] drawn behind the album header (and, on
 * the features-platform branch, over the player). Colours come from
 * the artwork colour + the skin accent. It never intercepts touches.
 *
 * Honestly driven by playback state: while playing, the phase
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
    // transition keeps its last value (the canvas settles).
    val transition = rememberInfiniteTransition(label = "canvasPhase")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6_000, easing = LinearEasing),
        ),
        label = "canvasPhase",
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val frozenPhase = if (reduceMotion) 0.8f else phase
        when (style) {
            CanvasStyle.WAVES -> drawWaves(frozenPhase, amplitude, primaryColor, accentColor)
            CanvasStyle.ORBS -> drawOrbs(frozenPhase, amplitude, primaryColor, accentColor)
            CanvasStyle.BARS -> drawBars(frozenPhase, amplitude, primaryColor, accentColor)
        }
    }
}

private fun DrawScope.drawWaves(
    phase: Float,
    amplitude: Float,
    primary: Color,
    accent: Color,
) {
    val width = size.width
    val height = size.height
    val waveHeight = height * 0.28f * amplitude
    listOf(
        Triple(0.30f, primary.copy(alpha = 0.35f), 2.2f),
        Triple(0.62f, accent.copy(alpha = 0.30f), 1.6f),
        Triple(0.85f, primary.copy(alpha = 0.20f), 2.8f),
    ).forEach { (yFraction, color, frequency) ->
        val path = Path()
        val baseY = height * yFraction
        path.moveTo(0f, baseY)
        var x = 0f
        while (x <= width) {
            val y = baseY + sin(x / width * frequency * PI.toFloat() * 2 + phase) * waveHeight
            path.lineTo(x, y)
            x += 8f
        }
        path.lineTo(width, height)
        path.lineTo(0f, height)
        path.close()
        drawPath(path, color)
    }
}

private fun DrawScope.drawOrbs(
    phase: Float,
    amplitude: Float,
    primary: Color,
    accent: Color,
) {
    val width = size.width
    val height = size.height
    val drift = 28f * amplitude
    val orbs = listOf(
        Triple(0.22f to 0.28f, 0.16f, primary.copy(alpha = 0.30f)),
        Triple(0.78f to 0.62f, 0.20f, accent.copy(alpha = 0.26f)),
        Triple(0.52f to 0.80f, 0.12f, primary.copy(alpha = 0.22f)),
    )
    orbs.forEachIndexed { index, (position, radiusFraction, color) ->
        val (fx, fy) = position
        val offsetX = sin(phase + index * 2.1f) * drift
        val offsetY = sin(phase * 0.7f + index * 1.3f) * drift * 0.6f
        drawCircle(
            color = color,
            radius = size.minDimension * radiusFraction,
            center = Offset(width * fx + offsetX, height * fy + offsetY),
        )
    }
}

private fun DrawScope.drawBars(
    phase: Float,
    amplitude: Float,
    primary: Color,
    accent: Color,
) {
    val width = size.width
    val height = size.height
    val barCount = 24
    val barWidth = width / barCount
    for (i in 0 until barCount) {
        val wave = sin(phase * 2f + i * 0.55f) * 0.5f + 0.5f
        val barHeight = height * (0.12f + 0.55f * wave * amplitude)
        val color = if (i % 3 == 0) accent.copy(alpha = 0.35f) else primary.copy(alpha = 0.28f)
        val x = i * barWidth + barWidth * 0.18f
        drawRoundRect(
            color = color,
            topLeft = Offset(x, height - barHeight),
            size = androidx.compose.ui.geometry.Size(barWidth * 0.64f, barHeight),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth * 0.32f),
        )
    }
}

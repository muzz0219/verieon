package com.mozammil.verieon.ui.waveform

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.floor
import kotlin.math.sin

/**
 * Waveform bars (redesign Stage 4 — WAVEFORM LIVE).
 *
 * The skin's signature visual: a row of vertical green bars.
 * Heights come from a deterministic per-track seed — stable,
 * never random per frame — and gently pulse while the track
 * plays, freezing when paused. This is a visual pulse driven by
 * playback state and position, never a claim of live audio
 * analysis: no microphone or audio data is read.
 *
 * Own code only.
 */
@Composable
fun WaveformBars(
    seed: String,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    barCount: Int = 48,
    height: Dp = 120.dp,
    barColor: Color = WaveformTokens.Green,
    barWidth: Dp = 3.dp,
    gap: Dp = 2.dp,
) {
    val infinite = rememberInfiniteTransition(label = "waveformLive")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "waveformPhase",
    )
    val effectivePhase = if (isPlaying) phase else 0f
    val base = remember(seed, barCount) { waveformBarFractions(seed, barCount) }
    Row(
        modifier = modifier.height(height),
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        base.forEachIndexed { index, fraction ->
            val pulse = 0.8f + 0.2f * sin(effectivePhase + index * 0.9f)
            val heightFraction = (fraction * pulse).coerceIn(0.12f, 1f)
            Box(
                modifier = Modifier
                    .width(barWidth)
                    .height(height * heightFraction)
                    .background(barColor, androidx.compose.foundation.shape.RoundedCornerShape(2.dp)),
            )
        }
    }
}

/** A compact mini-waveform icon, used in place of artwork in Up Next rows. */
@Composable
fun MiniWaveformIcon(
    seed: String,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .background(WaveformTokens.Panel, androidx.compose.foundation.shape.RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        WaveformBars(
            seed = seed,
            isPlaying = isPlaying,
            barCount = 12,
            height = 28.dp,
            barWidth = 2.dp,
            gap = 2.dp,
            modifier = Modifier.fillMaxWidth(0.7f),
        )
    }
}

/** Deterministic 0.25–1.0 bar heights from a seed string. */
fun waveformBarFractions(seed: String, count: Int): List<Float> {
    val hash = seed.hashCode().toDouble()
    return List(count) { i ->
        val x = sin(hash * 0.017 + i * 12.9898) * 43758.5453
        val frac = (x - floor(x)).toFloat()
        0.25f + 0.75f * frac
    }
}

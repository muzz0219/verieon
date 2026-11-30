package com.mozammil.verieon.ui.neon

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.floor
import kotlin.math.sin

/**
 * Neon waveform strip (redesign Stage 4 — NEON GRID).
 *
 * A row of thin cyan bars under the player transport (the mockup's
 * waveform strip under the likes row). Bar heights come from a
 * deterministic per-track seed — stable, never random per frame —
 * and the bars gently pulse while the track plays, freezing when
 * paused. This is a visual pulse driven by playback state, never
 * a claim of live audio analysis.
 *
 * Own code only.
 */
@Composable
fun NeonWaveformStrip(
    seed: String,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    barCount: Int = 48,
    barColor: Color = NeonTokens.Cyan,
) {
    val infinite = rememberInfiniteTransition(label = "neonWave")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "neonWavePhase",
    )
    val effectivePhase = if (isPlaying) phase else 0f
    val base = remember(seed, barCount) { barFractions(seed, barCount) }
    Row(
        modifier = modifier.height(24.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        base.forEachIndexed { index, fraction ->
            val pulse = 0.8f + 0.2f * sin(effectivePhase + index * 0.9f)
            val heightFraction = (fraction * pulse).coerceIn(0.15f, 1f)
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height((24 * heightFraction).dp)
                    .background(barColor),
            )
        }
    }
}

/** Deterministic 0.25–1.0 bar heights from a seed string. */
fun barFractions(seed: String, count: Int): List<Float> {
    val hash = seed.hashCode().toDouble()
    return List(count) { i ->
        val x = sin(hash * 0.013 + i * 12.9898) * 43758.5453
        val frac = (x - floor(x)).toFloat()
        0.25f + 0.75f * frac
    }
}

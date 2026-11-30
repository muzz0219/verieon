package com.mozammil.verieon.ui.waveform

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow

/**
 * Waveform Live heading (redesign Stage 4 — WAVEFORM LIVE).
 *
 * "Verieon" in bold white with a green mini-waveform chip beside
 * it — the same motif as the Home greeting. The coordinator wires
 * this into the top bar at merge; this file only defines the
 * treatment.
 *
 * Own code only.
 */
@Composable
fun WaveformHeading(
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(WaveformTokens.Panel, androidx.compose.foundation.shape.RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            WaveformBars(
                seed = "octave",
                isPlaying = true,
                barCount = 7,
                height = 18.dp,
                barWidth = 2.dp,
                gap = 2.dp,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = "Verieon",
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
            ),
            color = Color.White,
maxLines = 1,
overflow = TextOverflow.Ellipsis,
        )
    }
}

package com.mozammil.verieon.ui.waveform

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Waveform Live skin preview (redesign Stage 4 — WAVEFORM
 * LIVE): a miniature of the Waveform player for the Appearance
 * switcher — a dark green field, a tall green waveform, and the
 * glowing green ring play button. No real artwork or data. The
 * coordinator wires this into the switcher at merge; this file
 * only defines the miniature.
 *
 * Own code only.
 */
@Composable
fun WaveformSkinPreview(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(WaveformTokens.Background)
            .semantics { contentDescription = "Preview for Waveform Live" },
        contentAlignment = Alignment.Center,
    ) {
        WaveformBars(
            seed = "waveform-preview",
            isPlaying = false,
            barCount = 28,
            height = 72.dp,
            barWidth = 3.dp,
            gap = 2.dp,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
        )
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(WaveformTokens.Background.copy(alpha = 0.6f), CircleShape)
                .border(2.dp, WaveformTokens.Green, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = WaveformTokens.Green,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

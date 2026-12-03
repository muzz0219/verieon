package com.mozammil.verieon.ui.neon

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Neon Grid skin preview (redesign Stage 4 — NEON GRID): a
 * miniature of the Neon player for the Appearance switcher — a
 * black grid, an angular double frame (cyan + magenta) around a
 * dark panel, and the glowing cyan play disc. No real artwork or
 * data. The coordinator wires this into the switcher at merge;
 * this file only defines the miniature.
 *
 * Own code only.
 */
@Composable
fun NeonSkinPreview(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(NeonTokens.Background)
            .semantics { contentDescription = "Preview for Neon Grid" },
        contentAlignment = Alignment.Center,
    ) {
        // Faint grid.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stepX = size.width / 5f
            val stepY = size.height / 6f
            for (i in 0..5) {
                drawLine(
                    color = NeonTokens.Cyan.copy(alpha = 0.25f),
                    start = Offset(i * stepX, 0f),
                    end = Offset(i * stepX, size.height),
                    strokeWidth = 1f,
                )
            }
            for (j in 0..6) {
                drawLine(
                    color = NeonTokens.Cyan.copy(alpha = 0.25f),
                    start = Offset(0f, j * stepY),
                    end = Offset(size.width, j * stepY),
                    strokeWidth = 1f,
                )
            }
        }
        // Angular double frame.
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(NeonTokens.FrameCut)
                .background(NeonTokens.Panel, NeonTokens.FrameCut)
                .border(2.dp, NeonTokens.Cyan, NeonTokens.FrameCut)
                .padding(4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(1.dp, NeonTokens.Magenta, NeonTokens.CardCut),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(NeonTokens.Cyan, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

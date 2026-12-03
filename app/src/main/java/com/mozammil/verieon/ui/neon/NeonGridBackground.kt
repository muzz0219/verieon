package com.mozammil.verieon.ui.neon

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset

/**
 * Neon Grid background (redesign Stage 4 — NEON GRID).
 *
 * A faint cyan perspective grid over the black background: vertical
 * + horizontal hairlines, plus one magenta horizon line. Pure
 * decoration — no data, no motion.
 *
 * Own code only.
 */
@Composable
fun NeonGridBackground(
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val stepX = size.width / 8f
        val stepY = size.height / 14f
        for (i in 0..8) {
            drawLine(
                color = NeonTokens.GridLine,
                start = Offset(i * stepX, 0f),
                end = Offset(i * stepX, size.height),
                strokeWidth = 1f,
            )
        }
        for (j in 0..14) {
            drawLine(
                color = NeonTokens.GridLine,
                start = Offset(0f, j * stepY),
                end = Offset(size.width, j * stepY),
                strokeWidth = 1f,
            )
        }
        // Magenta horizon line, two-thirds down.
        drawLine(
            color = NeonTokens.Magenta.copy(alpha = 0.22f),
            start = Offset(0f, size.height * 0.66f),
            end = Offset(size.width, size.height * 0.66f),
            strokeWidth = 2f,
        )
    }
}

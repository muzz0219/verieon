package com.mozammil.verieon.ui.frost

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import kotlin.math.cos
import kotlin.math.sin

/**
 * Frost snowflake (Stage 4) — a six-spoked flake drawn with
 * Canvas lines, no emoji, no image asset: three diameters
 * through the centre plus a dot at each spoke tip. Used as the
 * quiet snowflake accent in Frost's Home hero, player frame
 * corners and switcher miniature.
 *
 * Own code only.
 */
@Composable
fun FrostSnowflake(
    color: Color = FrostTokens.Ice,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension / 2f
        val spoke = radius * 0.92f
        val tip = radius * 0.62f
        for (spokeIndex in 0 until 3) {
            val angle = Math.PI * spokeIndex / 3.0
            val dx = cos(angle).toFloat()
            val dy = sin(angle).toFloat()
            drawLine(
                color = color,
                start = center - Offset(dx * spoke, dy * spoke),
                end = center + Offset(dx * spoke, dy * spoke),
                strokeWidth = size.minDimension * 0.07f,
                cap = StrokeCap.Round,
            )
        }
        for (spokeIndex in 0 until 6) {
            val angle = Math.PI * spokeIndex / 3.0
            val dx = cos(angle).toFloat()
            val dy = sin(angle).toFloat()
            drawCircle(
                color = color,
                radius = size.minDimension * 0.06f,
                center = center + Offset(dx * tip, dy * tip),
            )
        }
    }
}

package com.mozammil.verieon.ui.orbit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Orbit skin preview (Stage 3 fidelity pass) — a miniature of
 * Orbit's Home hero for the Appearance switcher: a disc ringed by
 * two orbit rings, with the gold play button. No real artwork or
 * data: the disc is a violet/gold gradient, the rings are gold
 * hairlines. The coordinator wires this into the switcher at
 * merge; this file only defines the miniature.
 *
 * Own code only.
 */
@Composable
fun OrbitSkinPreview(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(OrbitTokens.Background)
            .semantics { contentDescription = "Preview for Orbit" },
        contentAlignment = Alignment.Center,
    ) {
        // Outer orbit rings.
        Box(
            modifier = Modifier
                .size(96.dp)
                .border(1.dp, OrbitTokens.Gold.copy(alpha = 0.35f), CircleShape),
        )
        Box(
            modifier = Modifier
                .size(80.dp)
                .border(1.dp, OrbitTokens.Gold.copy(alpha = 0.55f), CircleShape),
        )
        // The disc: violet/gold gradient with a gold rim.
        Box(
            modifier = Modifier
                .size(60.dp)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            OrbitTokens.Violet.copy(alpha = 0.85f),
                            OrbitTokens.Background,
                        ),
                    ),
                    CircleShape,
                )
                .border(2.dp, OrbitTokens.Gold, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(OrbitTokens.Gold, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.Black,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

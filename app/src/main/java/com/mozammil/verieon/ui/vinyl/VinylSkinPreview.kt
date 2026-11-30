package com.mozammil.verieon.ui.vinyl

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Vinyl Flow skin preview (redesign Stage 4) — a miniature of
 * Vinyl's Home hero for the Appearance switcher: a black vinyl
 * disc with groove rings and a gold label, the amber play button
 * overlapping its lower edge, on the warm dark background. No
 * real artwork or data. The coordinator wires this into the
 * switcher at merge; this file only defines the miniature.
 *
 * Own code only.
 */
@Composable
fun VinylSkinPreview(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(VinylTokens.Background)
            .semantics { contentDescription = "Preview for Vinyl Flow" },
        contentAlignment = Alignment.Center,
    ) {
        // The disc: black with groove rings and a gold label.
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(VinylTokens.VinylBlack, CircleShape)
                .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape),
            )
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape),
            )
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(VinylTokens.GoldLabel, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(VinylTokens.Background, CircleShape),
                )
            }
        }
        // Amber play button overlapping the disc's lower edge.
        Box(
            modifier = Modifier
                .offset(y = 28.dp)
                .size(28.dp)
                .clip(CircleShape)
                .background(VinylTokens.Amber, CircleShape),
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

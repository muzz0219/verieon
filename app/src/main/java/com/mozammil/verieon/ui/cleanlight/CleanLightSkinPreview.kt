package com.mozammil.verieon.ui.cleanlight

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
 * Clean Light skin preview (Stage 4) — a miniature of Clean
 * Light's player for the Appearance switcher: dark charcoal,
 * a square artwork block, a huge bold title bar, a thin pale
 * progress line and the pale round play button. No real artwork
 * or data. The coordinator wires this into the switcher at
 * merge; this file only defines the miniature.
 *
 * Own code only.
 */
@Composable
fun CleanLightSkinPreview(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CleanLightTokens.Background)
            .semantics { contentDescription = "Preview for Clean Light" }
            .padding(12.dp),
        contentAlignment = Alignment.TopStart,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Square artwork block.
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(CleanLightTokens.ArtRadius))
                    .background(CleanLightTokens.Surface),
            )
            Spacer(modifier = Modifier.height(8.dp))
            // Huge bold title bar.
            Box(
                modifier = Modifier
                    .width(72.dp)
                    .height(10.dp)
                    .background(CleanLightTokens.Ink),
            )
            Spacer(modifier = Modifier.height(4.dp))
            // Small grey artist line.
            Box(
                modifier = Modifier
                    .width(48.dp)
                    .height(6.dp)
                    .background(CleanLightTokens.Muted),
            )
            Spacer(modifier = Modifier.height(8.dp))
            // Thin pale progress line.
            Box(
                modifier = Modifier
                    .width(88.dp)
                    .height(3.dp)
                    .background(CleanLightTokens.Track),
            ) {
                Box(
                    modifier = Modifier
                        .width(52.dp)
                        .height(3.dp)
                        .background(CleanLightTokens.Accent),
                )
            }
        }
        // Pale round play button, bottom-right.
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = (-4).dp, y = (-4).dp)
                .size(28.dp)
                .clip(CircleShape)
                .background(CleanLightTokens.PlayDisc, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = CleanLightTokens.OnPlayDisc,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

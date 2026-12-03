package com.mozammil.verieon.ui.frost

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
 * Frost skin preview (Stage 4) — a miniature of Frost's
 * player for the Appearance switcher: dark blue-black, an
 * ice-framed artwork block, a serif title bar, a thin ice
 * progress line, the frosted circular play button, and a
 * snowflake in the corner. No real artwork or data. The
 * coordinator wires this into the switcher at merge; this file
 * only defines the miniature.
 *
 * Own code only.
 */
@Composable
fun FrostSkinPreview(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(FrostTokens.Background)
            .semantics { contentDescription = "Preview for Frost" }
            .padding(12.dp),
        contentAlignment = Alignment.TopStart,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Ice-framed artwork block.
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(FrostTokens.ArtRadius))
                    .background(FrostTokens.Glass)
                    .border(
                        2.dp,
                        FrostTokens.IceFrame,
                        RoundedCornerShape(FrostTokens.ArtRadius),
                    ),
            )
            Spacer(modifier = Modifier.height(8.dp))
            // Serif title bar.
            Box(
                modifier = Modifier
                    .width(64.dp)
                    .height(10.dp)
                    .background(FrostTokens.Ink),
            )
            Spacer(modifier = Modifier.height(4.dp))
            // Cool grey-blue artist line.
            Box(
                modifier = Modifier
                    .width(44.dp)
                    .height(6.dp)
                    .background(FrostTokens.Muted),
            )
            Spacer(modifier = Modifier.height(8.dp))
            // Thin ice progress line.
            Box(
                modifier = Modifier
                    .width(88.dp)
                    .height(3.dp)
                    .background(FrostTokens.Track),
            ) {
                Box(
                    modifier = Modifier
                        .width(48.dp)
                        .height(3.dp)
                        .background(FrostTokens.Ice),
                )
            }
        }
        // Snowflake accent, top-right.
        FrostSnowflake(
            color = FrostTokens.Ice.copy(alpha = 0.8f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(18.dp),
        )
        // Frosted circular play button, bottom-right.
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = (-4).dp, y = (-4).dp)
                .size(28.dp)
                .clip(CircleShape)
                .background(FrostTokens.GlassTop, CircleShape)
                .border(1.5.dp, FrostTokens.IceFrame, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = FrostTokens.Ice,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

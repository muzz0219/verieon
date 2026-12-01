package com.mozammil.verieon.ui.spotify

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
 * Spotify Minimal skin preview (launch, 1 Dec 2026) — a miniature
 * of Spotify's Home for the Appearance switcher: #121212 canvas,
 * a bold white greeting bar, two #2A2A2A quick-access tiles, a row
 * of square shelf cards, and the green circular play button
 * bottom-right. No real artwork or data.
 *
 * Own code only.
 */
@Composable
fun SpotifySkinPreview(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SpotifyTokens.Background)
            .semantics { contentDescription = "Preview for Spotify Minimal" }
            .padding(12.dp),
        contentAlignment = Alignment.TopStart,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Bold greeting bar.
            Box(
                modifier = Modifier
                    .width(64.dp)
                    .height(10.dp)
                    .background(Color.White),
            )
            Spacer(modifier = Modifier.height(10.dp))
            // Two quick-access tiles.
            Row {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(SpotifyTokens.Card),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(SpotifyTokens.Card),
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            // Shelf row: three square cards.
            Row {
                repeat(3) { index ->
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (index == 1) SpotifyTokens.Green.copy(alpha = 0.35f)
                                else SpotifyTokens.Card,
                            ),
                    )
                    if (index < 2) Spacer(modifier = Modifier.width(6.dp))
                }
            }
        }
        // Green circular play button, bottom-right.
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = (-4).dp, y = (-4).dp)
                .size(28.dp)
                .clip(CircleShape)
                .background(SpotifyTokens.Green, CircleShape),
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

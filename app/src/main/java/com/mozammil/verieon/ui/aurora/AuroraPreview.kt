package com.mozammil.verieon.ui.aurora

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Aurora's real miniature preview for the Appearance switcher
 * (redesign Stage 2b, item 7).
 *
 * A miniature of the skin itself — the aurora gradient, a hero card
 * with a serif title line, and the gold circular play button — not
 * colour dots. Static (no network, no artwork fetch): the "artwork"
 * is a violet → teal gradient block, so the preview renders
 * instantly in Settings.
 *
 * Registered in [com.mozammil.verieon.ui.skin.SkinPreviews] as the
 * REAL preview for key "aurora"; the other skins plug their own
 * preview composables into the same slot in their skin stages.
 */
@Composable
fun AuroraSkinPreview(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF7C4DFF),
                        Color(0xFF121016),
                        Color(0xFF0F766E),
                    ),
                ),
                RoundedCornerShape(12.dp),
            )
            .padding(8.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Miniature hero card: gradient "artwork" + serif title.
            // Fixed height (not weight): the preview is self-sizing
            // and must never expand to fill an unconstrained parent.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xFFB388FF),
                                Color(0xFF4A2C8A),
                                Color(0xFF0D9488),
                            ),
                        ),
                    ),
            ) {
                Text(
                    text = "Midnight",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp),
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            // Gold circular play button, centred under the card.
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .align(Alignment.CenterHorizontally)
                    .clip(CircleShape)
                    .background(AuroraTokens.Gold, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.Black,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

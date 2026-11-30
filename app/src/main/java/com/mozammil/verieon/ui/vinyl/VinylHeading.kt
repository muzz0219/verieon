package com.mozammil.verieon.ui.vinyl

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow

/**
 * Vinyl Flow heading (redesign Stage 4, per-skin headings).
 *
 * "Verieon" in warm amber bold, beside a mini vinyl disc — black
 * with a gold centre, the same motif as the Home hero. The
 * coordinator wires this into the top bar at merge; this file
 * only defines the treatment.
 *
 * Own code only.
 */
@Composable
fun VinylHeading(
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(VinylTokens.VinylBlack, CircleShape)
                .border(1.dp, VinylTokens.GoldLabel, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(VinylTokens.GoldLabel, CircleShape),
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = "Verieon",
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Black,
                letterSpacing = 2.sp,
                fontSize = 28.sp,
            ),
            color = VinylTokens.AmberText,
maxLines = 1,
overflow = TextOverflow.Ellipsis,
        )
    }
}

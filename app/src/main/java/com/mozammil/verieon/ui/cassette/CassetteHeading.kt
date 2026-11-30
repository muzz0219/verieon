package com.mozammil.verieon.ui.cassette

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
 * Retro Cassette heading (redesign Stage 4, per-skin headings).
 *
 * "VERIEON" in chunky orange black-weight caps, beside a mini
 * cassette — an orange shell with two cream reels, the same motif
 * as the Home hero. The coordinator wires this into the top bar
 * at merge; this file only defines the treatment.
 *
 * Own code only.
 */
@Composable
fun CassetteHeading(
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 36.dp, height = 24.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(CassetteTokens.ShellOrange, RoundedCornerShape(4.dp))
                .border(1.dp, CassetteTokens.Cream.copy(alpha = 0.5f), RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(CassetteTokens.Cream, CircleShape),
                )
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(CassetteTokens.Cream, CircleShape),
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = "VERIEON",
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Black,
                letterSpacing = 3.sp,
                fontSize = 26.sp,
            ),
            color = CassetteTokens.OrangeText,
maxLines = 1,
overflow = TextOverflow.Ellipsis,
        )
    }
}

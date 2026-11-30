package com.mozammil.verieon.ui.concert

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow

/**
 * Concert heading (Stage 4, per-skin headings).
 *
 * "VERIEON" as a big condensed white wordmark in all caps, with a
 * red spotlight bar under it and the amber stage-light dot — the
 * concert-poster treatment. The coordinator wires this into the
 * top bar at merge; this file only defines the treatment.
 *
 * Own code only.
 */
@Composable
fun ConcertHeading(
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(ConcertTokens.Amber, CircleShape),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "VERIEON",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Black,
                    letterSpacing = 4.sp,
                    fontSize = 26.sp,
                ),
                color = Color.White,
maxLines = 1,
overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .size(width = 96.dp, height = 3.dp)
                .background(ConcertTokens.Red),
        )
    }
}

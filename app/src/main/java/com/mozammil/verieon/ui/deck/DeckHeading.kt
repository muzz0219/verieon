package com.mozammil.verieon.ui.deck

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow

/**
 * Deck heading (Stage 3 fidelity pass, per-skin headings).
 *
 * "Verieon" as a bold gold stamp — uppercase, wide letterspacing,
 * in a thin gold-bordered box, like a rubber stamp on a card.
 * The coordinator wires this into the top bar at merge; this file
 * only defines the treatment.
 *
 * Own code only.
 */
@Composable
fun DeckHeading(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .border(1.5.dp, DeckTokens.Gold, RoundedCornerShape(4.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = "VERIEON",
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Black,
                letterSpacing = 4.sp,
                fontSize = 22.sp,
            ),
            color = DeckTokens.Gold,
maxLines = 1,
overflow = TextOverflow.Ellipsis,
        )
    }
}

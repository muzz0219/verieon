package com.mozammil.verieon.ui.orbit

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow

/**
 * Orbit heading (Stage 3 fidelity pass, per-skin headings).
 *
 * "Verieon" in gold serif on black, beside the circular motif — a
 * gold-ringed note circle, the same motif as the Home greeting.
 * The coordinator wires this into the top bar at merge; this file
 * only defines the treatment.
 *
 * Own code only.
 */
@Composable
fun OrbitHeading(
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .border(1.5.dp, OrbitTokens.Gold, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.MusicNote,
                contentDescription = null,
                tint = OrbitTokens.Gold,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = "Verieon",
            // titleLarge is the serif display face.
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 28.sp,
            ),
            color = OrbitTokens.GoldText,
maxLines = 1,
overflow = TextOverflow.Ellipsis,
        )
    }
}

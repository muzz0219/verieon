package com.mozammil.verieon.ui.cleanlight

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow

/**
 * Clean Light heading (Stage 4 fidelity pass, per-skin headings).
 *
 * "Verieon" as a huge bold sans wordmark in near-white, with a
 * small pale-blue square full stop — the reference's minimal
 * typographic treatment, translated to dark. The coordinator
 * wires this into the top bar at merge; this file only defines
 * the treatment.
 *
 * Own code only.
 */
@Composable
fun CleanLightHeading(
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Verieon",
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Black,
                fontSize = 28.sp,
            ),
            color = CleanLightTokens.Ink,
maxLines = 1,
overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.width(4.dp))
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(CleanLightTokens.Accent),
        )
    }
}

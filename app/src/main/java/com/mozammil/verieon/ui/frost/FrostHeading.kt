package com.mozammil.verieon.ui.frost

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow

/**
 * Frost heading (Stage 4 fidelity pass, per-skin headings).
 *
 * "Verieon" in letterspaced serif ice-white, with a small
 * snowflake beside it — the reference's calm serif treatment,
 * translated to dark. The coordinator wires this into the top
 * bar at merge; this file only defines the treatment.
 *
 * Own code only.
 */
@Composable
fun FrostHeading(
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FrostSnowflake(
            color = FrostTokens.Ice,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "Verieon",
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = FontFamily.Serif,
                letterSpacing = 4.sp,
                fontSize = 26.sp,
            ),
            color = FrostTokens.Ink,
maxLines = 1,
overflow = TextOverflow.Ellipsis,
        )
    }
}

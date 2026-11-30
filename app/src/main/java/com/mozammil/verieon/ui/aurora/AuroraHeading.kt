package com.mozammil.verieon.ui.aurora

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow

/**
 * The Aurora heading (redesign Stage 2b — the user's words, 30 Nov):
 * the "Verieon" wordmark at the top of Home must be an aesthetic
 * GOLD SERIF wordmark like the app logo, not plain text.
 *
 * The serif is the existing display face (Cormorant Garamond Bold,
 * [MaterialTheme.typography.titleLarge]) in solid gold at 28 sp —
 * clearly gold serif at a glance, never a slightly different white.
 *
 * Standing rule (item 12): a skin change changes EVERYTHING, so
 * each skin gets its own heading treatment — Aurora's is this
 * composable; the other skins keep the plain title until their own
 * skin stages build theirs, and the coordinator wires them in the
 * top bar at merge.
 */
@Composable
fun AuroraHeading(
    modifier: Modifier = Modifier,
) {
    Text(
        text = "Verieon",
        style = MaterialTheme.typography.titleLarge.copy(fontSize = 28.sp),
        color = AuroraTokens.Gold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(vertical = 4.dp),
    )
}

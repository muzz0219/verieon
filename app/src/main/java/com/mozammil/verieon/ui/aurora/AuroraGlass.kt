package com.mozammil.verieon.ui.aurora

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Aurora glass surfaces (redesign Stage 2): frosted panels floating
 * over the living gradient, and the small-caps section label with a
 * gold rule. Shared by Home, Search, Library and Settings so the
 * glass treatment is one treatment everywhere, not four.
 */

/** Frosted-glass panel modifier: translucent fill + hairline border. */
fun Modifier.auroraGlass(
    strong: Boolean = false,
): Modifier = this
    .clip(RoundedCornerShape(AuroraTokens.GlassRadius))
    .background(
        if (strong) AuroraTokens.GlassFillStrong else AuroraTokens.GlassFill,
        RoundedCornerShape(AuroraTokens.GlassRadius),
    )
    .border(1.dp, AuroraTokens.GlassBorder, RoundedCornerShape(AuroraTokens.GlassRadius))

/**
 * A frosted glass panel with the Aurora inner padding (16 dp).
 * [content] is the panel's body — shelves, rows, tiles.
 */
@Composable
fun AuroraGlassPanel(
    modifier: Modifier = Modifier,
    strong: Boolean = false,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .auroraGlass(strong = strong)
            .padding(DesignTokens.CardPadding),
    ) {
        content()
    }
}

/**
 * Section label in small caps with a gold rule — "FOR YOU",
 * "CHARTS", "NEW RELEASES". The label is uppercase with wide
 * letter-spacing; the rule is a 1 dp gold hairline filling the rest
 * of the row. H4: an optional item [count] ("— N") so Aurora labels
 * match the other skins, which all show one.
 */
@Composable
fun AuroraSectionLabel(
    title: String,
    count: Int? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = DesignTokens.ScreenPadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 2.sp,
            ),
            color = AuroraTokens.GoldText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (count != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "— $count",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.sp,
                ),
                color = AuroraTokens.GoldText,
                maxLines = 1,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Spacer(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(AuroraTokens.Gold.copy(alpha = 0.45f)),
        )
    }
}

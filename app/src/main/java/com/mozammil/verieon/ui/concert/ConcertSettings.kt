package com.mozammil.verieon.ui.concert

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mozammil.verieon.ui.settings.SettingsRegistry

/**
 * Concert Settings (redesign Stage 4 — CONCERT STAGE).
 *
 * Settings is a stage bill — one bill card per group, each with
 * a red left edge (the stage curtain), its icon, name, and the
 * 2–3 settings most people change (the first Simple entries of
 * that group in the registry — real rows, never invented), with
 * an "Open" chevron. Tapping one jumps to that section on the
 * Settings screen and highlights it in red (the screen's existing
 * jump + highlight mechanism).
 *
 * The search field stays at the top of the Settings screen (owned
 * by the screen); this bill sits directly under it. Simple bill
 * by default; "Show full bill" reveals Advanced (the screen's own
 * Simple/Advanced chips, unchanged).
 */
data class ConcertSectionCard(
    val group: String,
    val subtitle: String,
    val icon: ImageVector,
    /** The 2–3 most-changed settings in this group (registry rows). */
    val topSettings: List<String>,
)

private val CONCERT_SECTION_ICONS: Map<String, ImageVector> = mapOf(
    SettingsRegistry.GROUP_PLAYBACK to Icons.Filled.PlayArrow,
    SettingsRegistry.GROUP_AUDIO to Icons.Filled.VolumeUp,
    SettingsRegistry.GROUP_PLAYER to Icons.Filled.PlayArrow,
    SettingsRegistry.GROUP_LYRICS to Icons.Filled.Info,
    SettingsRegistry.GROUP_APPEARANCE to Icons.Filled.Palette,
    SettingsRegistry.GROUP_PRIVACY to Icons.Filled.Info,
    SettingsRegistry.GROUP_NETWORK to Icons.Filled.Info,
    SettingsRegistry.GROUP_SUPPORT to Icons.Filled.Info,
    SettingsRegistry.GROUP_ABOUT to Icons.Filled.Info,
)

/** Stage bill, in screen order, with real top settings. */
fun concertSectionCards(): List<ConcertSectionCard> =
    SettingsRegistry.groupOrder.map { group ->
        val top = SettingsRegistry.simpleEntries
            .filter { it.group == group }
            .take(3)
            .map { it.title }
        ConcertSectionCard(
            group = group,
            subtitle = when (group) {
                SettingsRegistry.GROUP_PLAYBACK -> "Play, queue & history"
                SettingsRegistry.GROUP_AUDIO -> "Quality, downloads & storage"
                SettingsRegistry.GROUP_PLAYER -> "Style, artwork & stage"
                SettingsRegistry.GROUP_LYRICS -> "Synced lyrics & translation"
                SettingsRegistry.GROUP_APPEARANCE -> "Skin, accent & ambient"
                SettingsRegistry.GROUP_PRIVACY -> "History & data"
                SettingsRegistry.GROUP_NETWORK -> "Proxy & connection"
                SettingsRegistry.GROUP_SUPPORT -> "Help & diagnostics"
                SettingsRegistry.GROUP_ABOUT -> "Version & credits"
                else -> ""
            },
            icon = CONCERT_SECTION_ICONS[group] ?: Icons.Filled.Info,
            topSettings = top,
        )
    }

/**
 * One search-result card: the matched row red-highlighted, grouped
 * by section by the caller. Tapping jumps to that section.
 */
@Composable
fun ConcertSettingsResultRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(ConcertTokens.CardRadius))
            .background(
                ConcertTokens.Surface,
                RoundedCornerShape(ConcertTokens.CardRadius),
            )
            .border(1.dp, ConcertTokens.Red, RoundedCornerShape(ConcertTokens.CardRadius))
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
            ),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.7f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The stage bill itself: one card per settings group, each with
 * a red left edge, icon, name, and the 2–3 most-changed settings
 * with an "Open" chevron. Tapping a card jumps to that section.
 * "Show full bill" is the screen's existing Simple/Advanced chips.
 */
@Composable
fun ConcertSettingsStage(
    onJumpToSection: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        concertSectionCards().forEach { card ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ConcertTokens.CardRadius))
                    .background(
                        ConcertTokens.Surface,
                        RoundedCornerShape(ConcertTokens.CardRadius),
                    )
                    .border(
                        1.dp,
                        ConcertTokens.CardBorder,
                        RoundedCornerShape(ConcertTokens.CardRadius),
                    )
                    .clickable { onJumpToSection(card.group) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Red stage-curtain edge.
                Box(
                    modifier = Modifier
                        .size(width = 4.dp, height = 88.dp)
                        .background(
                            ConcertTokens.Red,
                            RoundedCornerShape(
                                topStart = 16.dp,
                                bottomStart = 16.dp,
                            ),
                        ),
                )
                Icon(
                    imageVector = card.icon,
                    contentDescription = null,
                    tint = ConcertTokens.Amber,
                    modifier = Modifier
                        .padding(start = 12.dp)
                        .size(28.dp),
                )
                Spacer(modifier = Modifier.size(12.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 16.dp),
                ) {
                    Text(
                        text = card.group,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = card.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (card.topSettings.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = card.topSettings.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = ConcertTokens.AmberText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = "Open ${card.group}",
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.padding(end = 16.dp),
                )
            }
        }
    }
}

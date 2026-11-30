package com.mozammil.verieon.ui.cassette

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.LibraryMusic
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
 * Retro Cassette Settings (redesign Stage 4 — RETRO CASSETTE).
 *
 * Settings is a tape box of labelled tapes — one card per group,
 * each showing its icon, name, and the 2–3 settings most people
 * change (the first Simple entries of that group in the registry
 * — real rows, never invented), with an "Open" chevron. Tapping
 * one jumps to that section on the Settings screen and highlights
 * it in orange (the screen's existing jump + highlight mechanism).
 *
 * The search field stays at the top of the Settings screen (owned
 * by the screen); this tape box sits directly under it. Simple box
 * by default; "Show full box" reveals Advanced (the screen's own
 * Simple/Advanced chips, unchanged).
 */
data class CassetteSectionCard(
    val group: String,
    val subtitle: String,
    val icon: ImageVector,
    /** The 2–3 most-changed settings in this group (registry rows). */
    val topSettings: List<String>,
)

private val CASSETTE_SECTION_ICONS: Map<String, ImageVector> = mapOf(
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

/** Tape box of section cards, in screen order, with real top settings. */
fun cassetteSectionCards(): List<CassetteSectionCard> =
    SettingsRegistry.groupOrder.map { group ->
        val top = SettingsRegistry.simpleEntries
            .filter { it.group == group }
            .take(3)
            .map { it.title }
        CassetteSectionCard(
            group = group,
            subtitle = when (group) {
                SettingsRegistry.GROUP_PLAYBACK -> "Play, queue & history"
                SettingsRegistry.GROUP_AUDIO -> "Quality, downloads & storage"
                SettingsRegistry.GROUP_PLAYER -> "Style, artwork & glass"
                SettingsRegistry.GROUP_LYRICS -> "Synced lyrics & translation"
                SettingsRegistry.GROUP_APPEARANCE -> "Skin, accent & ambient"
                SettingsRegistry.GROUP_PRIVACY -> "History & data"
                SettingsRegistry.GROUP_NETWORK -> "Proxy & connection"
                SettingsRegistry.GROUP_SUPPORT -> "Help & diagnostics"
                SettingsRegistry.GROUP_ABOUT -> "Version & credits"
                else -> ""
            },
            icon = CASSETTE_SECTION_ICONS[group] ?: Icons.Filled.Info,
            topSettings = top,
        )
    }

/**
 * One search-result card: the matched row orange-highlighted,
 * grouped by section by the caller. Tapping jumps to that section.
 */
@Composable
fun CassetteSettingsResultRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(CassetteTokens.CardRadius))
            .background(CassetteTokens.Surface, RoundedCornerShape(CassetteTokens.CardRadius))
            .border(1.dp, CassetteTokens.Orange, RoundedCornerShape(CassetteTokens.CardRadius))
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
            ),
            color = CassetteTokens.Cream,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = CassetteTokens.Cream.copy(alpha = 0.7f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The settings tape box itself: one tape per settings group, each
 * showing its icon, name, and the 2–3 most-changed settings with
 * an "Open" chevron. Tapping a tape jumps to that section.
 * "Show full box" is the screen's existing Simple/Advanced chips.
 */
@Composable
fun CassetteSettingsDeck(
    onJumpToSection: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        cassetteSectionCards().forEach { card ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(CassetteTokens.CardRadius))
                    .background(
                        CassetteTokens.Surface,
                        RoundedCornerShape(CassetteTokens.CardRadius),
                    )
                    .border(
                        1.dp,
                        CassetteTokens.DashedBorder.copy(alpha = 0.6f),
                        RoundedCornerShape(CassetteTokens.CardRadius),
                    )
                    .clickable { onJumpToSection(card.group) }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = card.icon,
                    contentDescription = null,
                    tint = CassetteTokens.Orange,
                    modifier = Modifier.size(28.dp),
                )
                Spacer(modifier = Modifier.size(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = card.group.uppercase(),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Black,
                        ),
                        color = CassetteTokens.Cream,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = card.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = CassetteTokens.Cream.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (card.topSettings.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = card.topSettings.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = CassetteTokens.OrangeText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = "Open ${card.group}",
                    tint = CassetteTokens.Cream.copy(alpha = 0.7f),
                )
            }
        }
    }
}

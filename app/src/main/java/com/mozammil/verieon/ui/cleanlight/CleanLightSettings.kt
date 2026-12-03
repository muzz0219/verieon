package com.mozammil.verieon.ui.cleanlight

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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mozammil.verieon.ui.settings.SettingsRegistry

/**
 * Clean Light Settings (redesign Stage 4, Direction 6 — CLEAN
 * LIGHT).
 *
 * Settings as a clean list of section cards — one card per
 * group, each showing its icon in pale blue, the group name in
 * bold, and the 2–3 settings most people change (the first
 * Simple entries of that group in the registry — real rows,
 * never invented), with an "Open" chevron. Tapping one jumps
 * to that section on the Settings screen (the screen's
 * existing jump + highlight mechanism).
 *
 * The search field stays at the top of the Settings screen
 * (owned by the screen); this list sits directly under it.
 * Simple by default; "Show full deck" is the screen's own
 * Simple/Advanced chips, unchanged.
 */
data class CleanLightSectionCard(
    val group: String,
    val subtitle: String,
    val icon: ImageVector,
    /** The 2–3 most-changed settings in this group (registry rows). */
    val topSettings: List<String>,
)

private val CLEAN_LIGHT_SECTION_ICONS: Map<String, ImageVector> = mapOf(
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

/** Clean list of section cards, in screen order, with real top settings. */
fun cleanLightSectionCards(): List<CleanLightSectionCard> =
    SettingsRegistry.groupOrder.map { group ->
        val top = SettingsRegistry.simpleEntries
            .filter { it.group == group }
            .take(3)
            .map { it.title }
        CleanLightSectionCard(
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
            icon = CLEAN_LIGHT_SECTION_ICONS[group] ?: Icons.Filled.Info,
            topSettings = top,
        )
    }

/**
 * One search-result card: the matched row pale-blue-bordered,
 * grouped by section by the caller. Tapping jumps to that section.
 */
@Composable
fun CleanLightSettingsResultRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(CleanLightTokens.CardRadius))
            .background(
                CleanLightTokens.Surface,
                RoundedCornerShape(CleanLightTokens.CardRadius),
            )
            .border(
                1.dp,
                CleanLightTokens.Accent,
                RoundedCornerShape(CleanLightTokens.CardRadius),
            )
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
            ),
            color = CleanLightTokens.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = CleanLightTokens.Muted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The settings list itself: one clean card per settings group,
 * each showing its icon, name, and the 2–3 most-changed
 * settings with an "Open" chevron. Tapping a card jumps to
 * that section.
 */
@Composable
fun CleanLightSettingsList(
    onJumpToSection: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        cleanLightSectionCards().forEach { card ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(CleanLightTokens.CardRadius))
                    .background(
                        CleanLightTokens.Surface,
                        RoundedCornerShape(CleanLightTokens.CardRadius),
                    )
                    .border(
                        1.dp,
                        CleanLightTokens.Hairline,
                        RoundedCornerShape(CleanLightTokens.CardRadius),
                    )
                    .clickable { onJumpToSection(card.group) }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = card.icon,
                    contentDescription = null,
                    tint = CleanLightTokens.Accent,
                    modifier = Modifier.size(28.dp),
                )
                Spacer(modifier = Modifier.size(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = card.group,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = CleanLightTokens.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = card.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = CleanLightTokens.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (card.topSettings.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = card.topSettings.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = CleanLightTokens.AccentText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = "Open ${card.group}",
                    tint = CleanLightTokens.Muted,
                )
            }
        }
    }
}

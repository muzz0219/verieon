package com.mozammil.verieon.ui.vinyl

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
 * Vinyl Flow Settings (redesign Stage 4 — VINYL FLOW).
 *
 * Settings is a crate of record sleeves — one card per group,
 * each showing its icon, name, and the 2–3 settings most people
 * change (the first Simple entries of that group in the registry
 * — real rows, never invented), with an "Open" chevron. Tapping
 * one jumps to that section on the Settings screen and highlights
 * it in amber (the screen's existing jump + highlight mechanism).
 *
 * The search field stays at the top of the Settings screen (owned
 * by the screen); this crate sits directly under it. Simple crate
 * by default; "Show full crate" reveals Advanced (the screen's own
 * Simple/Advanced chips, unchanged).
 */
data class VinylSectionCard(
    val group: String,
    val subtitle: String,
    val icon: ImageVector,
    /** The 2–3 most-changed settings in this group (registry rows). */
    val topSettings: List<String>,
)

private val VINYL_SECTION_ICONS: Map<String, ImageVector> = mapOf(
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

/** Crate of section cards, in screen order, with real top settings. */
fun vinylSectionCards(): List<VinylSectionCard> =
    SettingsRegistry.groupOrder.map { group ->
        val top = SettingsRegistry.simpleEntries
            .filter { it.group == group }
            .take(3)
            .map { it.title }
        VinylSectionCard(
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
            icon = VINYL_SECTION_ICONS[group] ?: Icons.Filled.Info,
            topSettings = top,
        )
    }

/**
 * One search-result card: the matched row amber-highlighted,
 * grouped by section by the caller. Tapping jumps to that section.
 */
@Composable
fun VinylSettingsResultRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(VinylTokens.CardRadius))
            .background(VinylTokens.Surface, RoundedCornerShape(VinylTokens.CardRadius))
            .border(1.dp, VinylTokens.Amber, RoundedCornerShape(VinylTokens.CardRadius))
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
            ),
            color = VinylTokens.Cream,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = VinylTokens.Cream.copy(alpha = 0.7f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The settings crate itself: one sleeve per settings group, each
 * showing its icon, name, and the 2–3 most-changed settings with
 * an "Open" chevron. Tapping a sleeve jumps to that section.
 * "Show full crate" is the screen's existing Simple/Advanced chips.
 */
@Composable
fun VinylSettingsDeck(
    onJumpToSection: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        vinylSectionCards().forEach { card ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(VinylTokens.CardRadius))
                    .background(
                        VinylTokens.Surface,
                        RoundedCornerShape(VinylTokens.CardRadius),
                    )
                    .border(
                        1.dp,
                        VinylTokens.CardBorder,
                        RoundedCornerShape(VinylTokens.CardRadius),
                    )
                    .clickable { onJumpToSection(card.group) }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VinylMiniDisc(size = 32.dp)
                Spacer(modifier = Modifier.size(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = card.group,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = VinylTokens.Cream,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = card.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = VinylTokens.Cream.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (card.topSettings.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = card.topSettings.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = VinylTokens.AmberText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = "Open ${card.group}",
                    tint = VinylTokens.Cream.copy(alpha = 0.7f),
                )
            }
        }
    }
}

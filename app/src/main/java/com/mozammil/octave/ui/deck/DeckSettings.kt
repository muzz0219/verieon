package com.mozammil.octave.ui.deck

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
import androidx.compose.material.icons.automirrored.filled.ChevronRight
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
import com.mozammil.octave.ui.settings.SettingsRegistry

/**
 * Deck Settings (redesign Stage 3, Direction 3 — DECK).
 *
 * Settings is a deck of section cards — one card per group, each
 * showing its icon, name, and the 2–3 settings most people change
 * (the first Simple entries of that group in the registry — real
 * rows, never invented), with an "Open" chevron. Tapping one jumps
 * to that section on the Settings screen and highlights it in gold
 * (the screen's existing jump + highlight mechanism).
 *
 * The search field stays at the top of the Settings screen (owned
 * by the screen); this deck sits directly under it. Simple deck by
 * default; "Show full deck" reveals Advanced (the screen's own
 * Simple/Advanced chips, unchanged).
 */
data class DeckSectionCard(
    val group: String,
    val subtitle: String,
    val icon: ImageVector,
    /** The 2–3 most-changed settings in this group (registry rows). */
    val topSettings: List<String>,
)

private val DECK_SECTION_ICONS: Map<String, ImageVector> = mapOf(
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

/** Deck of section cards, in screen order, with real top settings. */
fun deckSectionCards(): List<DeckSectionCard> =
    SettingsRegistry.groupOrder.map { group ->
        val top = SettingsRegistry.simpleEntries
            .filter { it.group == group }
            .take(3)
            .map { it.title }
        DeckSectionCard(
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
            icon = DECK_SECTION_ICONS[group] ?: Icons.Filled.Info,
            topSettings = top,
        )
    }

/**
 * One search-result card: the matched row gold-highlighted, grouped
 * by section by the caller. Tapping jumps to that section.
 */
@Composable
fun DeckSettingsResultRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(DeckTokens.CardRadius))
            .background(DeckTokens.CardSurface, RoundedCornerShape(DeckTokens.CardRadius))
            .border(1.dp, DeckTokens.Gold, RoundedCornerShape(DeckTokens.CardRadius))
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
 * The settings deck itself: one card per settings group, each
 * showing its icon, name, and the 2–3 most-changed settings with
 * an "Open" chevron. Tapping a card jumps to that section.
 * "Show full deck" is the screen's existing Simple/Advanced chips.
 */
@Composable
fun DeckSettingsDeck(
    onJumpToSection: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        deckSectionCards().forEach { card ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(DeckTokens.CardRadius))
                    .background(
                        DeckTokens.CardSurface,
                        RoundedCornerShape(DeckTokens.CardRadius),
                    )
                    .border(
                        1.dp,
                        DeckTokens.CardBorder,
                        RoundedCornerShape(DeckTokens.CardRadius),
                    )
                    .clickable { onJumpToSection(card.group) }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = card.icon,
                    contentDescription = null,
                    tint = DeckTokens.Gold,
                    modifier = Modifier.size(28.dp),
                )
                Spacer(modifier = Modifier.size(12.dp))
                Column(modifier = Modifier.weight(1f)) {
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
                            color = DeckTokens.GoldText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ChevronRight,
                    contentDescription = "Open ${card.group}",
                    tint = Color.White.copy(alpha = 0.7f),
                )
            }
        }
    }
}

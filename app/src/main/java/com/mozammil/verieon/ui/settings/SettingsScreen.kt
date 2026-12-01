package com.mozammil.verieon.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.ui.avatar.Avatar
import com.mozammil.verieon.ui.avatar.AvatarPickerDialog
import com.mozammil.verieon.ui.avatar.AvatarView
import com.mozammil.verieon.ui.cassette.CassetteSettingsResultRow
import com.mozammil.verieon.ui.concert.ConcertSettingsResultRow
import com.mozammil.verieon.ui.cleanlight.CleanLightSettingsResultRow
import com.mozammil.verieon.ui.deck.DeckSettingsResultRow
import com.mozammil.verieon.ui.neon.NeonSettingsResultRow
import com.mozammil.verieon.ui.frost.FrostSettingsResultRow
import com.mozammil.verieon.ui.waveform.WaveformSettingsResultRow
import com.mozammil.verieon.ui.skin.LocalSkin
import com.mozammil.verieon.ui.skin.Skin
import com.mozammil.verieon.ui.vinyl.VinylSettingsResultRow
import com.mozammil.verieon.ui.theme.DesignTokens
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * Settings hub (settings-hub reorg, 1 Dec 2026): Echo-simple — a
 * short list of grouped rows, each opening its own sub-screen.
 * The old single-scroll screen (3,789 lines, ~200 inline rows) is
 * gone; every row moved verbatim into a sub-screen. No setting
 * removed, no row UI rebuilt. Search is registry-backed and opens
 * the sub-screen that holds the setting.
 */
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
    onAccountClick: () -> Unit = {},
    onIntegrationsClick: () -> Unit = {},
    onEchoConnectClick: () -> Unit = {},
    onListenTogetherSettingsClick: () -> Unit = {},
    onUpdatesClick: () -> Unit = {},
    onAboutClick: () -> Unit = {},
    onAdminClick: () -> Unit = {},
    onDiagnosticsClick: () -> Unit = {},
    onBack: () -> Unit = {},
    onNavigateToRoute: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val updateAvailable by viewModel.updateAvailable.collectAsState()
    val updateAvailableVersion by viewModel.updateAvailableVersion.collectAsState()
    val accountSummary by viewModel.accountSummary.collectAsState()
    val avatarId by viewModel.avatarId.collectAsState()
    val userName by viewModel.userName.collectAsState()
    var showAvatarPicker by remember { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val isDeck = LocalSkin.current.key == "deck"
    val isVinyl = LocalSkin.current.key == "vinyl_flow"
    val isCassette = LocalSkin.current.key == "retro_cassette"
    val isConcert = LocalSkin.current.key == "concert_stage"
    val isNeon = LocalSkin.current.key == "neon_grid"
    val isWaveform = LocalSkin.current.key == "waveform_live"
    val isCleanLight = LocalSkin.current.key == "clean_light"
    val isFrost = LocalSkin.current.key == "frost"

    Box(modifier = modifier.fillMaxSize()) {
        SettingsBackground()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = DesignTokens.ScreenPadding,
                    vertical = 16.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.SectionGap),
        ) {
            Text(text = "Settings", style = MaterialTheme.typography.titleLarge)

            // Registry-backed search (settings-hub reorg): searches
            // every shipped setting; tapping a result opens the
            // sub-screen that holds it.
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search settings") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
            )

            if (searchQuery.isBlank()) {
                SettingsSection(title = "Profile") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAvatarPicker = true }
                            .padding(vertical = DesignTokens.RowVerticalPadding),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AvatarView(
                            spec = Avatar.resolve(avatarId),
                            size = 56.dp,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Avatar", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (userName.isBlank()) "Tap to choose + set your name"
                                else "$userName · Tap to change",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HubDivider()
                    // Name (Style B, 30 Nov 2026): the user types their own
                    // name freely — no preset names. Editable here anytime;
                    // opens the same picker, prefilled with the current name.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAvatarPicker = true }
                            .padding(vertical = DesignTokens.RowVerticalPadding),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Name", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (userName.isBlank()) "Not set — tap to add your name"
                                else userName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Content settings are RESERVED for the full build
                // (content-settings track, fix/content-settings): the
                // hub row lands with that track, not here.
                SettingsNavRow(
                    title = "Account",
                    subtitle = accountSummary,
                    onClick = onAccountClick,
                )
                HubDivider()
                SettingsNavRow(
                    title = "Connected services",
                    subtitle = "YouTube Music sync · Spotify · Last.fm",
                    onClick = onIntegrationsClick,
                )
                HubDivider()
                SettingsNavRow(
                    title = "Echo Connect",
                    subtitle = "Pair with a desktop or another phone on this Wi-Fi — sync playlists and liked songs",
                    onClick = onEchoConnectClick,
                )
                HubDivider()
                SettingsNavRow(
                    title = "AI Hub",
                    subtitle = "AI Hub · Listening Summary · Wrapped · Discover",
                    onClick = { onNavigateToRoute("settings_ai") },
                )
                HubDivider()
                SettingsNavRow(
                    title = "Appearance",
                    subtitle = "Skin, theme, font, app icon, player look",
                    onClick = { onNavigateToRoute("settings_appearance") },
                )
                HubDivider()
                SettingsNavRow(
                    title = "Player & audio",
                    subtitle = "Playback, audio, downloads, network",
                    onClick = { onNavigateToRoute("settings_player_audio") },
                )
                HubDivider()
                SettingsNavRow(
                    title = "Lyrics",
                    subtitle = "Providers, translation, text, romanization",
                    onClick = { onNavigateToRoute("settings_lyrics") },
                )
                HubDivider()
                SettingsNavRow(
                    title = "Listen Together",
                    subtitle = "Server, join approval, volume sync, blocked users, logs",
                    onClick = onListenTogetherSettingsClick,
                    icon = Icons.Filled.People,
                )
                HubDivider()
                SettingsNavRow(
                    title = "Privacy",
                    subtitle = "History, screenshots and data",
                    onClick = { onNavigateToRoute("settings_privacy") },
                )
                HubDivider()
                SettingsNavRow(
                    title = "Storage",
                    subtitle = "Cache, downloads and export folder",
                    onClick = { onNavigateToRoute("settings_storage") },
                )
                HubDivider()
                SettingsNavRow(
                    title = "Backup & Restore",
                    subtitle = "Local backup, imports, Drive backup",
                    onClick = { onNavigateToRoute("settings_backup") },
                )
                HubDivider()
                SettingsNavRow(
                    title = "System Update",
                    subtitle = if (updateAvailable) {
                        "Update available: $updateAvailableVersion — tap to download"
                    } else {
                        "Check for a new build, and what is coming next"
                    },
                    onClick = onUpdatesClick,
                    icon = Icons.Filled.SystemUpdate,
                    badgeText = if (updateAvailable) "New" else null,
                )
                HubDivider()
                SettingsNavRow(
                    title = "About",
                    subtitle = "Version, changelog, contributors",
                    onClick = onAboutClick,
                )
                HubDivider()
                SettingsNavRow(
                    title = "Admin panel",
                    subtitle = "Stats, content and settings — owner sign-in",
                    onClick = onAdminClick,
                    icon = Icons.Filled.AdminPanelSettings,
                )
                HubDivider()
                SettingsNavRow(
                    title = "Diagnostics",
                    subtitle = "Crash log & app info — service status, resolutions, signing key",
                    onClick = onDiagnosticsClick,
                    icon = Icons.Filled.BugReport,
                )
            } else {
                // Search results (settings-hub reorg): grouped by
                // section, in screen order. Tapping one opens the
                // sub-screen that holds the setting. No remember:
                // the search is a cheap pure function over ~200 rows.
                val results = SettingsRegistry.search(searchQuery)
                if (results.isEmpty()) {
                    Text(
                        "No settings match \"$searchQuery\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    SettingsRegistry.groupOrder.forEach { group ->
                        val groupResults = results.filter { it.group == group }
                        if (groupResults.isNotEmpty()) {
                            HubSectionLabel(group)
                            groupResults.forEach { entry ->
                                if (isDeck) {
                                    DeckSettingsResultRow(
                                        title = entry.title,
                                        subtitle = entry.description,
                                        onClick = {
                                            searchQuery = ""
                                            onNavigateToRoute(SettingsRegistry.routeFor(entry))
                                        },
                                    )
                                } else if (isVinyl) {
                                    VinylSettingsResultRow(
                                        title = entry.title,
                                        subtitle = entry.description,
                                        onClick = {
                                            searchQuery = ""
                                            onNavigateToRoute(SettingsRegistry.routeFor(entry))
                                        },
                                    )
                                } else if (isCassette) {
                                    CassetteSettingsResultRow(
                                        title = entry.title,
                                        subtitle = entry.description,
                                        onClick = {
                                            searchQuery = ""
                                            onNavigateToRoute(SettingsRegistry.routeFor(entry))
                                        },
                                    )
                                } else if (isConcert) {
                                    ConcertSettingsResultRow(
                                        title = entry.title,
                                        subtitle = entry.description,
                                        onClick = {
                                            searchQuery = ""
                                            onNavigateToRoute(SettingsRegistry.routeFor(entry))
                                        },
                                    )
                                } else if (isNeon) {
                                    NeonSettingsResultRow(
                                        title = entry.title,
                                        subtitle = entry.description,
                                        onClick = {
                                            searchQuery = ""
                                            onNavigateToRoute(SettingsRegistry.routeFor(entry))
                                        },
                                    )
                                } else if (isWaveform) {
                                    WaveformSettingsResultRow(
                                        title = entry.title,
                                        subtitle = entry.description,
                                        onClick = {
                                            searchQuery = ""
                                            onNavigateToRoute(SettingsRegistry.routeFor(entry))
                                        },
                                    )
                                } else if (isCleanLight) {
                                    CleanLightSettingsResultRow(
                                        title = entry.title,
                                        subtitle = entry.description,
                                        onClick = {
                                            searchQuery = ""
                                            onNavigateToRoute(SettingsRegistry.routeFor(entry))
                                        },
                                    )
                                } else if (isFrost) {
                                    FrostSettingsResultRow(
                                        title = entry.title,
                                        subtitle = entry.description,
                                        onClick = {
                                            searchQuery = ""
                                            onNavigateToRoute(SettingsRegistry.routeFor(entry))
                                        },
                                    )
                                } else {
                                    SettingsNavRow(
                                        title = entry.title,
                                        subtitle = entry.description,
                                        onClick = {
                                            searchQuery = ""
                                            onNavigateToRoute(SettingsRegistry.routeFor(entry))
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }


    if (showAvatarPicker) {
        AvatarPickerDialog(
            currentId = avatarId,
            currentName = userName,
            onConfirm = { id, name ->
                viewModel.setAvatarAndName(id, name)
                showAvatarPicker = false
            },
            onDismiss = { showAvatarPicker = false },
        )
    }
}

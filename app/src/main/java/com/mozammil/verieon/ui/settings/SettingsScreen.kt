package com.mozammil.verieon.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.ui.aurora.AuroraTokens
import com.mozammil.verieon.ui.cassette.CassetteTokens
import com.mozammil.verieon.ui.cleanlight.CleanLightTokens
import com.mozammil.verieon.ui.concert.ConcertTokens
import com.mozammil.verieon.ui.deck.DeckTokens
import com.mozammil.verieon.ui.frost.FrostTokens
import com.mozammil.verieon.ui.neon.NeonTokens
import com.mozammil.verieon.ui.orbit.OrbitTokens
import com.mozammil.verieon.ui.vinyl.VinylTokens
import com.mozammil.verieon.ui.ytmusic.YtMusicTokens
import com.mozammil.verieon.ui.avatar.Avatar
import com.mozammil.verieon.ui.avatar.AvatarPickerDialog
import com.mozammil.verieon.ui.avatar.AvatarView
import com.mozammil.verieon.ui.cassette.CassetteSettingsResultRow
import com.mozammil.verieon.ui.concert.ConcertSettingsResultRow
import com.mozammil.verieon.ui.cleanlight.CleanLightSettingsResultRow
import com.mozammil.verieon.ui.deck.DeckSettingsResultRow
import com.mozammil.verieon.ui.neon.NeonSettingsResultRow
import com.mozammil.verieon.ui.frost.FrostSettingsResultRow
import com.mozammil.verieon.ui.ytmusic.YtMusicSettingsResultRow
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
    val isAurora = LocalSkin.current.key == "aurora"
    val isDeck = LocalSkin.current.key == "deck"
    val isVinyl = LocalSkin.current.key == "vinyl_flow"
    val isCassette = LocalSkin.current.key == "retro_cassette"
    val isConcert = LocalSkin.current.key == "concert_stage"
    val isNeon = LocalSkin.current.key == "neon_grid"
    val isYtMusic = LocalSkin.current.key == "youtube_music"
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
            // Hub redesign (Variant C layout, 1 Dec 2026): the
            // screen title is the big serif display face, like the
            // Search screen's 40 sp title — not the flat 26 sp.
            Text(
                text = "Settings",
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 40.sp),
            )

            // Registry-backed search (settings-hub reorg): searches
            // every shipped setting; tapping a result opens the
            // sub-screen that holds it. Frosted-glass pill under
            // Aurora (Variant C mockup); plain pill elsewhere.
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search settings") },
                leadingIcon = {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = null,
                        tint = if (isAurora) {
                            AuroraTokens.GoldText
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = if (isAurora) {
                    OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.White.copy(alpha = 0.10f),
                        unfocusedContainerColor = Color.White.copy(alpha = 0.10f),
                        disabledContainerColor = Color.White.copy(alpha = 0.10f),
                        focusedBorderColor = AuroraTokens.Gold.copy(alpha = 0.55f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = AuroraTokens.Gold,
                        focusedPlaceholderColor = Color.White.copy(alpha = 0.55f),
                        unfocusedPlaceholderColor = Color.White.copy(alpha = 0.55f),
                    )
                } else {
                    OutlinedTextFieldDefaults.colors()
                },
            )

            if (searchQuery.isBlank()) {
                // Hub redesign (1 Dec 2026, the photo he sent):
                // every row is its own rounded card with a glossy
                // 3D glowing icon chip — no section labels, no
                // dividers. Avatar + name are one row; Account +
                // Connected services are one row (user order: the
                // same thing must not appear twice under two names).
                // Every row keeps its old destination; nothing is
                // removed or re-routed.
                // Profile (merged 1 Dec 2026, user order): avatar +
                // name are ONE row — the separate "Name" row opened
                // the same picker, so it is gone. Hub rows are
                // separate rounded cards (the photo he sent), not a
                // flat list — no section labels, no dividers.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.5f))
                        .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f), RoundedCornerShape(20.dp))
                        .clickable { showAvatarPicker = true }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .shadow(10.dp, RoundedCornerShape(12.dp), spotColor = hubAccent().copy(alpha = 0.55f))
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        hubAccent().copy(alpha = 0.35f),
                                        hubAccent().copy(alpha = 0.12f),
                                    ),
                                ),
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        AvatarView(
                            spec = Avatar.resolve(avatarId),
                            size = 52.dp,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (userName.isBlank()) "Avatar" else userName,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            if (userName.isBlank()) "Tap to choose + set your name"
                            else "Tap to change",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Light,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // Account (merged 1 Dec 2026, user order): "Account"
                // and "Connected services" are the same thing — one
                // row, opening Connected services where the sign-ins
                // live. The Account screen stays reachable from
                // inside Connected services. The subtitle keeps the
                // sign-in state visible next to the services.
                HubNavRow(
                    title = "Account",
                    subtitle = if (accountSummary.startsWith("Not signed in")) {
                        "Not signed in · YouTube Music · Spotify · Last.fm"
                    } else {
                        "$accountSummary · YouTube Music · Spotify · Last.fm"
                    },
                    icon = Icons.Filled.Link,
                    chipColor = Color(0xFF14B8A6),
                    onClick = onIntegrationsClick,
                )

                // Content settings are RESERVED for the full build
                // (content-settings track, fix/content-settings): the
                // hub row lands with that track, not here.
                HubNavRow(
                    title = "AI Hub",
                    subtitle = "AI Hub · Listening Summary · Wrapped · Discover",
                    icon = Icons.Filled.AutoAwesome,
                    chipColor = Color(0xFF8B5CF6),
                    onClick = { onNavigateToRoute("settings_ai") },
                )

                HubNavRow(
                    title = "Appearance",
                    subtitle = "Skin, theme, font, app icon, player look",
                    icon = Icons.Filled.Palette,
                    chipColor = Color(0xFFEC4899),
                    onClick = { onNavigateToRoute("settings_appearance") },
                )
                HubNavRow(
                    title = "Player & audio",
                    subtitle = "Playback, audio, network",
                    icon = Icons.Filled.VolumeUp,
                    chipColor = Color(0xFFF97316),
                    onClick = { onNavigateToRoute("settings_player_audio") },
                )
                HubNavRow(
                    title = "Downloads",
                    subtitle = "Wi-Fi only, smart downloads, cache alerts",
                    icon = Icons.Filled.Download,
                    chipColor = Color(0xFF14B8A6),
                    onClick = { onNavigateToRoute("settings_downloads") },
                )
                HubNavRow(
                    title = "Lyrics",
                    subtitle = "Providers, translation, text, romanization",
                    icon = Icons.Filled.MusicNote,
                    chipColor = Color(0xFFA855F7),
                    onClick = { onNavigateToRoute("settings_lyrics") },
                )
                HubNavRow(
                    title = "Listen Together",
                    subtitle = "Server, join approval, volume sync, blocked users, logs",
                    icon = Icons.Filled.People,
                    chipColor = Color(0xFF22C55E),
                    onClick = onListenTogetherSettingsClick,
                )
                HubNavRow(
                    title = "Privacy",
                    subtitle = "History, screenshots and data",
                    icon = Icons.Filled.Shield,
                    chipColor = Color(0xFF0D9488),
                    onClick = { onNavigateToRoute("settings_privacy") },
                )
                HubNavRow(
                    title = "Storage",
                    subtitle = "Cache, downloads and export folder",
                    icon = Icons.Filled.Folder,
                    chipColor = Color(0xFFEAB308),
                    onClick = { onNavigateToRoute("settings_storage") },
                )
                HubNavRow(
                    title = "Backup & Restore",
                    subtitle = "Local backup, imports, Drive backup",
                    icon = Icons.Filled.CloudUpload,
                    chipColor = Color(0xFF0EA5E9),
                    onClick = { onNavigateToRoute("settings_backup") },
                )
                HubNavRow(
                    title = "Sync to PC",
                    subtitle = "Scan the PC app's QR code — send liked songs, playlists and history to your PC",
                    icon = Icons.Filled.QrCodeScanner,
                    chipColor = Color(0xFF0EA5E9),
                    onClick = { onNavigateToRoute("pc_sync") },
                )
                // PC Remote only (21 Dec 2026, boss order): Audiobooks,
                // Podcasts and Radio live on Home as their own cards —
                // listening content is not a setting. Remote stays here
                // in Profile, separate from Sync to PC above.
                HubNavRow(
                    title = "PC Remote",
                    subtitle = "Control Verieon PC from this phone — scan the PC app's Phone Remote QR once",
                    icon = Icons.Filled.QrCodeScanner,
                    chipColor = Color(0xFF7C3AED),
                    onClick = { onNavigateToRoute("pc_remote") },
                )
                HubNavRow(
                    title = "System Update",
                    subtitle = if (updateAvailable) {
                        "Update available: $updateAvailableVersion — tap to download"
                    } else {
                        "Check for a new build, and what is coming next"
                    },
                    icon = Icons.Filled.SystemUpdate,
                    chipColor = Color(0xFF059669),
                    onClick = onUpdatesClick,
                    badgeText = if (updateAvailable) "New" else null,
                )
                HubNavRow(
                    title = "About",
                    subtitle = "Version, changelog, contributors",
                    icon = Icons.Filled.Info,
                    chipColor = Color(0xFF6366F1),
                    onClick = onAboutClick,
                )
                // Advanced (2 Dec 2026, his order): the power-user
                // rows live behind one row now, so the hub stays
                // short — Echo Connect, Admin panel, Diagnostics.
                HubNavRow(
                    title = "Advanced",
                    subtitle = "Echo Connect, Admin panel, Diagnostics — power-user tools",
                    icon = Icons.Filled.Tune,
                    chipColor = Color(0xFF64748B),
                    onClick = { onNavigateToRoute("settings_advanced") },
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
                                } else if (isYtMusic) {
                                    YtMusicSettingsResultRow(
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

/** Hub redesign (1 Dec 2026, the photo he sent): every hub row is
 * its own rounded card — glassy surface, hairline border — with a
 * glossy 3D icon chip: gradient + white top sheen + a coloured
 * outer glow (spot shadow in the chip's own colour), like the
 * mockup's icons. No section labels, no dividers.
 *
 * Three clearly different fonts, per the user's order (1 Dec 2026):
 * the row title is the serif display face ([titleMedium] —
 * Cormorant Garamond Bold), the subtitle is a lighter, smaller
 * system sans — so a title and its subtitle can never blend into
 * one flat line again. The icon is a big 44 dp coloured chip with
 * a white glyph, not a bare tinted glyph.
 */
@Composable
private fun HubNavRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    chipColor: Color,
    onClick: () -> Unit,
    badgeText: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.5f))
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .heightIn(min = DesignTokens.MinTouchTarget),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .shadow(10.dp, RoundedCornerShape(12.dp), spotColor = chipColor.copy(alpha = 0.65f))
                .clip(RoundedCornerShape(12.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(chipColor, chipColor.darker(0.72f)),
                    ),
                )
                .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            // Gloss: a white sheen fading down the top half — the
            // 3D depth in the photo's icons. Drawn under the glyph.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = 0.32f),
                            0.55f to Color.Transparent,
                        ),
                    ),
            )
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Light,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (badgeText != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    badgeText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
        }
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The skin's accent in its readable-on-dark form — the colour the
 * avatar frame takes. Mirrors the token picks in
 * [SettingsBackground]. */
@Composable
private fun hubAccent(): Color {
    return when (LocalSkin.current.key) {
        "aurora" -> AuroraTokens.GoldText
        "orbit" -> OrbitTokens.GoldText
        "deck" -> DeckTokens.GoldText
        "vinyl_flow" -> VinylTokens.AmberText
        "retro_cassette" -> CassetteTokens.OrangeText
        "concert_stage" -> ConcertTokens.RedText
        "neon_grid" -> NeonTokens.CyanText
        "youtube_music" -> YtMusicTokens.Accent
        "clean_light" -> CleanLightTokens.AccentText
        "frost" -> FrostTokens.IceText
        else -> MaterialTheme.colorScheme.primary
    }
}

/** Darken a chip colour for the bottom of its gradient (Variant B
 * tiles shade from the flat colour down to a deeper one). */
private fun Color.darker(factor: Float): Color =
    copy(red = red * factor, green = green * factor, blue = blue * factor)

/**
 * Advanced settings (2 Dec 2026, his order): the power-user rows
 * live behind one hub row now, so the main Settings screen stays
 * short — Echo Connect, Admin panel, Diagnostics, each opening
 * its own screen. Nothing removed, only moved.
 */
@Composable
fun AdvancedSettingsScreen(
    onEchoConnectClick: () -> Unit = {},
    onAdminClick: () -> Unit = {},
    onDiagnosticsClick: () -> Unit = {},
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = "Advanced",
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "Power-user tools — pairing, owner controls and app diagnostics.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HubNavRow(
                title = "Echo Connect",
                subtitle = "Pair with a desktop or another phone on this Wi-Fi — sync playlists and liked songs",
                icon = Icons.Filled.Wifi,
                chipColor = Color(0xFF10B981),
                onClick = onEchoConnectClick,
            )
            HubNavRow(
                title = "Admin panel",
                subtitle = "Stats, content and settings — owner sign-in",
                icon = Icons.Filled.AdminPanelSettings,
                chipColor = Color(0xFFD97706),
                onClick = onAdminClick,
            )
            HubNavRow(
                title = "Diagnostics",
                subtitle = "Crash log & app info — service status, resolutions, signing key",
                icon = Icons.Filled.BugReport,
                chipColor = Color(0xFFEA580C),
                onClick = onDiagnosticsClick,
            )
        }
    }
}

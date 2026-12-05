package com.mozammil.verieon.ui.settings

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.model.AppFont
import com.mozammil.verieon.model.AppIcon
import com.mozammil.verieon.model.DefaultLibraryChip
import com.mozammil.verieon.model.DefaultOpenTab
import com.mozammil.verieon.model.CanvasStyle
import com.mozammil.verieon.ui.platform.widget.PlayerWidgetProvider
import com.mozammil.verieon.model.LiquidGlassIntensity
import com.mozammil.verieon.model.HapticIntensity
import com.mozammil.verieon.model.LyricsAnimationStyle
import com.mozammil.verieon.model.LyricsPosition
import com.mozammil.verieon.model.PlayerButtonsStyle
import com.mozammil.verieon.model.PlayerSliderStyle
import com.mozammil.verieon.model.ThemeMode
import com.mozammil.verieon.ui.appearance.CustomFontStore
import com.mozammil.verieon.ui.appearance.displaySubtitle
import com.mozammil.verieon.ui.appearance.displayTitle
import com.mozammil.verieon.ui.appearance.previewRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import com.mozammil.verieon.ui.haptics.LocalVerieonHaptics
import com.mozammil.verieon.ui.haptics.rememberVerieonHaptics
import com.mozammil.verieon.ui.player.MiniPlayerStyle
import com.mozammil.verieon.ui.skin.Skin
import com.mozammil.verieon.ui.skin.SkinRegistry
import com.mozammil.verieon.ui.theme.AccentOptions
import com.mozammil.verieon.ui.theme.DesignTokens
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.IconButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** Appearance tabs (2 Dec 2026, his order): one topic per tab — the
 * screen was a ~1200-line single scroll. Tapping a tab shows only
 * that topic's options. */

/**
 * Appearance settings (settings-hub reorg, 1 Dec 2026): everything
 * that changes how Verieon looks — moved verbatim out of the old
 * single-scroll Settings screen. No setting removed, no row rebuilt.
 */
@Composable
fun AppearanceSettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
    onAmbientClick: () -> Unit = {},
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val accentKey by viewModel.accentColor.collectAsState()
    val liquidGlass by viewModel.liquidGlass.collectAsState()
    val liquidGlassIntensity by viewModel.liquidGlassIntensity.collectAsState()
    val liquidGlassTintFromArtwork by viewModel.liquidGlassTintFromArtwork.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val followSystemTheme by viewModel.followSystemTheme.collectAsState()
    val pureBlack by viewModel.pureBlack.collectAsState()
    val pureBlackMiniPlayer by viewModel.pureBlackMiniPlayer.collectAsState()
    val dynamicColor by viewModel.dynamicColor.collectAsState()
    val monochromeTheme by viewModel.monochromeTheme.collectAsState()
    val appFont by viewModel.appFont.collectAsState()
    val customFontName by viewModel.customFontName.collectAsState()
    val appIcon by viewModel.appIcon.collectAsState()
    val dynamicIcon by viewModel.dynamicIcon.collectAsState()
    val playerButtonsStyle by viewModel.playerButtonsStyle.collectAsState()
    val playerSliderStyle by viewModel.playerSliderStyle.collectAsState()
    val squigglySlider by viewModel.squigglySlider.collectAsState()
    val wavyPlayPause by viewModel.wavyPlayPause.collectAsState()
    val hidePlayerSlider by viewModel.hidePlayerSlider.collectAsState()
    val swipeThumbnail by viewModel.swipeThumbnail.collectAsState()
    val swipeSensitivity by viewModel.swipeSensitivity.collectAsState()
    val canvasThumbnail by viewModel.canvasThumbnail.collectAsState()
    val albumCanvas by viewModel.albumCanvas.collectAsState()
    val slimNavBar by viewModel.slimNavBar.collectAsState()
    val showCommentButton by viewModel.showCommentButton.collectAsState()
    val defaultOpenTab by viewModel.defaultOpenTab.collectAsState()
    val defaultLibraryChip by viewModel.defaultLibraryChip.collectAsState()
    val densityScale by viewModel.densityScale.collectAsState()
    val highRefreshRate by viewModel.highRefreshRate.collectAsState()
    val playerSwipe by viewModel.playerSwipe.collectAsState()
    val canvasAnimation by viewModel.canvasAnimation.collectAsState()
    val canvasStyle by viewModel.canvasStyle.collectAsState()
    val dynamicIsland by viewModel.dynamicIsland.collectAsState()
    val settingsContext = LocalContext.current
    val autoVisibility by viewModel.autoPlaylistVisibility.collectAsState()
    val lyricsDisplay by viewModel.lyricsDisplay.collectAsState()
    val hapticSettings by viewModel.hapticSettings.collectAsState()
    val ambientSettings by viewModel.ambientSettings.collectAsState()
    val haptics = rememberVerieonHaptics(hapticSettings)
    val currentSkin by viewModel.skin.collectAsState()
    val miniPlayerStyle by viewModel.miniPlayerStyle.collectAsState()
    var showMiniPlayerStylePicker by remember { mutableStateOf(false) }
    // Appearance tabs (2 Dec 2026): the selected topic — the
    // screen shows only this tab's options.
    val tabLabels = listOf("Skin", "Glass", "Colour", "Font", "App icon", "Layout", "Player", "Mini player", "Canvas", "Lyrics", "Haptics", "Ambient", "Playlists", "Widgets")
    val (selectedTab, setSelectedTab) = remember { mutableStateOf(0) }
    val settingsScope = rememberCoroutineScope()
    var fontImportError by remember { mutableStateOf<String?>(null) }
    val fontPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        settingsScope.launch(Dispatchers.IO) {
            val displayName = settingsContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
            val imported = CustomFontStore.importFont(
                settingsContext,
                uri,
                displayName,
            )
            withContext(Dispatchers.Main) {
                if (imported != null) {
                    viewModel.setCustomFontName(imported)
                    viewModel.setAppFont(AppFont.CUSTOM)
                    fontImportError = null
                } else {
                    fontImportError =
                        "That file is not a usable font — pick a .ttf or .otf file."
                }
            }
        }
    }

    CompositionLocalProvider(LocalVerieonHaptics provides haptics) {
        Box(modifier = modifier.fillMaxSize()) {
            SettingsBackground()
            Column(modifier = Modifier.fillMaxSize()) {
                // Fixed header — the tab row stays visible while the
                // selected tab's content scrolls below it.
                Column(
                    modifier = Modifier.padding(
                        start = DesignTokens.ScreenPadding, end = DesignTokens.ScreenPadding,
                        top = 16.dp,
                        bottom = 8.dp,
                    ),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                        }
                        Text(
                            text = "Appearance",
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "The look of the whole app — skin, theme, font, icon and player look.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    edgePadding = DesignTokens.ScreenPadding,
                    // Light-mode fix (v1.2): the default tab-row
                    // container is the theme surface, which goes
                    // white in light mode while the settings content
                    // under Aurora stays on the dark aurora canvas.
                    // Under Aurora the row is a translucent glass
                    // strip with white labels, matching the dark
                    // content below it; every other skin keeps the
                    // theme surface + onSurface labels.
                    containerColor = if (currentSkin.key == "aurora") {
                        Color.White.copy(alpha = 0.10f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    contentColor = if (currentSkin.key == "aurora") {
                        Color.White
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                ) {
                    tabLabels.forEachIndexed { index, label ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { setSelectedTab(index) },
                            text = { Text(label) },
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(
                            horizontal = DesignTokens.ScreenPadding,
                            vertical = 16.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(DesignTokens.SectionGap),
                ) {
                    when (selectedTab) {
                    0 -> SettingsSection(title = "Skin") {
                    Text(
                        "The look of the whole app — applies immediately.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SkinRegistry.allSkins.forEach { skinOption ->
                        SkinRow(
                            skin = skinOption,
                            selected = skinOption.key == currentSkin.key,
                            onClick = { viewModel.setSkin(skinOption) },
                        )
                    }
                    }
                    1 -> SettingsSection(title = "Glass") {
                    // Liquid Glass (Slice 2.1e): Verieon's own glass player look.
                    // Own small set — NOT Echo's 13 Liquid Glass settings.
                    SwitchRow(
                        title = "Liquid Glass",
                        icon = Icons.Filled.BlurOn,
                        subtitle = "Glassy player background with real blur from the album art.",
                        checked = liquidGlass,
                        onCheckedChange = { viewModel.setLiquidGlass(it) },
                    )
                    if (liquidGlass) {
                        HubDivider()
                        HubSubheader("Glass intensity")
                        Text(
                            "Low is a soft blur, High is the strongest. On " +
                                "low-memory phones the glass turns off by itself.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        AudioQualityRow(
                            title = "Low",
                            subtitle = "Soft blur, light gloss",
                            selected = liquidGlassIntensity == LiquidGlassIntensity.LOW,
                            onClick = { viewModel.setLiquidGlassIntensity(LiquidGlassIntensity.LOW) },
                        )
                        AudioQualityRow(
                            title = "Medium",
                            subtitle = "Balanced blur and gloss",
                            selected = liquidGlassIntensity == LiquidGlassIntensity.MEDIUM,
                            onClick = { viewModel.setLiquidGlassIntensity(LiquidGlassIntensity.MEDIUM) },
                        )
                        AudioQualityRow(
                            title = "High",
                            subtitle = "Strongest blur, brightest gloss",
                            selected = liquidGlassIntensity == LiquidGlassIntensity.HIGH,
                            onClick = { viewModel.setLiquidGlassIntensity(LiquidGlassIntensity.HIGH) },
                        )
                        HubDivider()
                        SwitchRow(
                            title = "Tint glass from artwork",
                            icon = Icons.Filled.Colorize,
                            subtitle = "Colour the glass from the album art. Off means neutral dark glass.",
                            checked = liquidGlassTintFromArtwork,
                            onCheckedChange = { viewModel.setLiquidGlassTintFromArtwork(it) },
                        )
                    }
                    }
                    2 -> SettingsSection(title = "Colour") {
                    HubSubheader("Accent colour")
                    Text(
                        "Applies across the whole app, immediately",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    // Organisation pass (30 Nov 2026): SpaceBetween, not a
                    // fixed 16 dp gap — six 44 dp dots + five 16 dp gaps is
                    // 344 dp, wider than the ~288 dp a 360 dp phone has
                    // inside this card, so the last dot was cut off.
                    // SpaceBetween spreads the dots across whatever width
                    // the phone has, so it can never overflow.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        AccentOptions.forEach { accent ->
                            val selected = accent.key == accentKey
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(accent.light)
                                    .then(
                                        if (selected) {
                                            Modifier.border(
                                                width = 2.dp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                shape = CircleShape,
                                            )
                                        } else Modifier
                                    )
                                    .clickable { viewModel.setAccentColor(accent.key) },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "${accent.label} selected",
                                        tint = androidx.compose.ui.graphics.Color.White,
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        AccentOptions.firstOrNull { it.key == accentKey }?.label ?: "Deep Purple",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    // Appearance core — theme (Echo §9.5.1, Dec 2026).
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "Theme mode",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "Follow the system, or pick light or dark.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    AudioQualityRow(
                        title = "Follow system",
                        subtitle = "Dark when the system is dark, light when it is light",
                        selected = themeMode == ThemeMode.SYSTEM,
                        onClick = { viewModel.setThemeMode(ThemeMode.SYSTEM) },
                    )
                    AudioQualityRow(
                        title = "Light",
                        subtitle = "Always the light theme",
                        selected = themeMode == ThemeMode.LIGHT,
                        onClick = { viewModel.setThemeMode(ThemeMode.LIGHT) },
                    )
                    AudioQualityRow(
                        title = "Dark",
                        subtitle = "Always the dark theme",
                        selected = themeMode == ThemeMode.DARK,
                        onClick = { viewModel.setThemeMode(ThemeMode.DARK) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Follow system theme",
                        subtitle = "Automatically switch with the system theme.",
                        checked = followSystemTheme,
                        onCheckedChange = { viewModel.setFollowSystemTheme(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Pure black",
                        subtitle = "True black backgrounds (AMOLED). Dark theme only.",
                        checked = pureBlack,
                        onCheckedChange = { viewModel.setPureBlack(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Pure-black mini-player",
                        subtitle = "A true black mini-player, even with pure black off.",
                        checked = pureBlackMiniPlayer,
                        onCheckedChange = { viewModel.setPureBlackMiniPlayer(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Dynamic colour",
                        subtitle = "Accent colours from your wallpaper. Android 12+.",
                        checked = dynamicColor,
                        onCheckedChange = { viewModel.setDynamicColor(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Monochrome theme",
                        subtitle = "Everything in shades of grey.",
                        checked = monochromeTheme,
                        onCheckedChange = { viewModel.setMonochromeTheme(it) },
                    )
                    }
                    3 -> SettingsSection(title = "Font") {
                    // Appearance core — font (Echo §9.5.2, Dec 2026).
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "App font",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "The typeface used across the app.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    AudioQualityRow(
                        title = "Verieon",
                        subtitle = "The default Verieon look",
                        selected = appFont == AppFont.VERIEON,
                        onClick = { viewModel.setAppFont(AppFont.VERIEON) },
                    )
                    AudioQualityRow(
                        title = "System",
                        subtitle = "Your device's default font",
                        selected = appFont == AppFont.SYSTEM,
                        onClick = { viewModel.setAppFont(AppFont.SYSTEM) },
                    )
                    AudioQualityRow(
                        title = "Serif",
                        subtitle = "A serif face throughout",
                        selected = appFont == AppFont.SERIF,
                        onClick = { viewModel.setAppFont(AppFont.SERIF) },
                    )
                    AudioQualityRow(
                        title = "Custom",
                        subtitle = if (customFontName != null) {
                            "Using $customFontName"
                        } else {
                            "Import a .ttf or .otf file"
                        },
                        selected = appFont == AppFont.CUSTOM,
                        onClick = {
                            if (customFontName != null) {
                                viewModel.setAppFont(AppFont.CUSTOM)
                            } else {
                                fontPicker.launch("font/*")
                            }
                        },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { fontPicker.launch("font/*") },
                        ) {
                            Text(if (customFontName != null) "Import another font" else "Import font")
                        }
                        if (customFontName != null) {
                            TextButton(
                                onClick = {
                                    CustomFontStore.removeFont(settingsContext)
                                    viewModel.setCustomFontName(null)
                                    viewModel.setAppFont(AppFont.VERIEON)
                                },
                            ) {
                                Text("Remove custom font")
                            }
                        }
                    }
                    if (fontImportError != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            fontImportError!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    }
                    4 -> SettingsSection(title = "App icon") {
                    // Appearance core — app icon (Echo §9.5.3, Dec 2026).
                    // FINAL 15 picks (1 Dec 01:35): the two Verieon designs,
                    // then the 13 earlier designs he picked. The loop reads
                    // AppIcon.entries, so the picker can never drift from
                    // the manifest aliases (see AppIconResources).
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "App icon",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "The launcher icon. The home screen may take a moment to refresh — restart the app if it still shows the old icon.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Verieon designs",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    AppIcon.entries.take(2).forEach { icon ->
                        AppIconRow(
                            previewRes = icon.previewRes(),
                            title = icon.displayTitle(),
                            subtitle = icon.displaySubtitle(),
                            selected = appIcon == icon,
                            onClick = { viewModel.setAppIcon(icon) },
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Earlier designs",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    AppIcon.entries.drop(2).forEach { icon ->
                        AppIconRow(
                            previewRes = icon.previewRes(),
                            title = icon.displayTitle(),
                            subtitle = icon.displaySubtitle(),
                            selected = appIcon == icon,
                            onClick = { viewModel.setAppIcon(icon) },
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Dynamic icon",
                        subtitle = "Change the icon with the skin — copper-gold for Aurora, Orbit and Deck, the original note for Cassette.",
                        checked = dynamicIcon,
                        onCheckedChange = { viewModel.setDynamicIcon(it) },
                    )
                    }
                    5 -> SettingsSection(title = "Layout") {
                    // Appearance core — layout & defaults (Echo §9.5.4, Dec 2026).
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Slim nav bar",
                        subtitle = "A shorter bottom navigation bar.",
                        checked = slimNavBar,
                        onCheckedChange = { viewModel.setSlimNavBar(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "Default open tab",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "Which tab opens when the app starts.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    AudioQualityRow(
                        title = "Home",
                        subtitle = "The home feed",
                        selected = defaultOpenTab == DefaultOpenTab.HOME,
                        onClick = { viewModel.setDefaultOpenTab(DefaultOpenTab.HOME) },
                    )
                    AudioQualityRow(
                        title = "Search",
                        subtitle = "Open on Search",
                        selected = defaultOpenTab == DefaultOpenTab.SEARCH,
                        onClick = { viewModel.setDefaultOpenTab(DefaultOpenTab.SEARCH) },
                    )
                    AudioQualityRow(
                        title = "Library",
                        subtitle = "Open on your Library",
                        selected = defaultOpenTab == DefaultOpenTab.LIBRARY,
                        onClick = { viewModel.setDefaultOpenTab(DefaultOpenTab.LIBRARY) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "Default library chip",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "Which Songs filter the Library opens on.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    AudioQualityRow(
                        title = "All",
                        subtitle = "Every song in the Library",
                        selected = defaultLibraryChip == DefaultLibraryChip.ALL,
                        onClick = { viewModel.setDefaultLibraryChip(DefaultLibraryChip.ALL) },
                    )
                    AudioQualityRow(
                        title = "Liked",
                        subtitle = "Only songs you liked",
                        selected = defaultLibraryChip == DefaultLibraryChip.LIKED,
                        onClick = { viewModel.setDefaultLibraryChip(DefaultLibraryChip.LIKED) },
                    )
                    AudioQualityRow(
                        title = "Downloaded",
                        subtitle = "Only downloaded songs",
                        selected = defaultLibraryChip == DefaultLibraryChip.DOWNLOADED,
                        onClick = { viewModel.setDefaultLibraryChip(DefaultLibraryChip.DOWNLOADED) },
                    )
                    AudioQualityRow(
                        title = "Played",
                        subtitle = "Songs from your listening history",
                        selected = defaultLibraryChip == DefaultLibraryChip.PLAYED,
                        onClick = { viewModel.setDefaultLibraryChip(DefaultLibraryChip.PLAYED) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "UI density",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "How compact the interface is. Applies immediately.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    listOf("100" to "100% — default", "85" to "85%", "75" to "75%", "65" to "65%", "55" to "55% — most compact").forEach { (key, label) ->
                        AudioQualityRow(
                            title = label,
                            subtitle = "",
                            selected = densityScale == key,
                            onClick = { viewModel.setDensityScale(key) },
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "High refresh rate",
                        subtitle = "Use the display's fastest refresh rate when available.",
                        checked = highRefreshRate,
                        onCheckedChange = { viewModel.setHighRefreshRate(it) },
                    )
                    }
                    6 ->
                SettingsSection(title = "Player look") {
                    // Appearance core — player look (Echo §9.5.4, Dec 2026).
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "Player buttons",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "Colour treatment for the transport controls.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    AudioQualityRow(
                        title = "Default",
                        subtitle = "Song colour on the play button",
                        selected = playerButtonsStyle == PlayerButtonsStyle.DEFAULT,
                        onClick = { viewModel.setPlayerButtonsStyle(PlayerButtonsStyle.DEFAULT) },
                    )
                    AudioQualityRow(
                        title = "Primary",
                        subtitle = "Song colour on the play button and side buttons",
                        selected = playerButtonsStyle == PlayerButtonsStyle.PRIMARY,
                        onClick = { viewModel.setPlayerButtonsStyle(PlayerButtonsStyle.PRIMARY) },
                    )
                    AudioQualityRow(
                        title = "Tertiary",
                        subtitle = "Theme tertiary colour on the play button",
                        selected = playerButtonsStyle == PlayerButtonsStyle.TERTIARY,
                        onClick = { viewModel.setPlayerButtonsStyle(PlayerButtonsStyle.TERTIARY) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "Seek bar style",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "How the seek bar in Now Playing is drawn.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    AudioQualityRow(
                        title = "Default",
                        subtitle = "The standard slider",
                        selected = playerSliderStyle == PlayerSliderStyle.DEFAULT,
                        onClick = { viewModel.setPlayerSliderStyle(PlayerSliderStyle.DEFAULT) },
                    )
                    AudioQualityRow(
                        title = "Wavy",
                        subtitle = "The track is a sine wave",
                        selected = playerSliderStyle == PlayerSliderStyle.WAVY,
                        onClick = { viewModel.setPlayerSliderStyle(PlayerSliderStyle.WAVY) },
                    )
                    AudioQualityRow(
                        title = "Slim",
                        subtitle = "A thin 2 dp line with a small thumb",
                        selected = playerSliderStyle == PlayerSliderStyle.SLIM,
                        onClick = { viewModel.setPlayerSliderStyle(PlayerSliderStyle.SLIM) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Squiggly slider",
                        subtitle = "Wavy seek-bar track, whatever the style is.",
                        checked = squigglySlider,
                        onCheckedChange = { viewModel.setSquigglySlider(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Wavy play/pause button",
                        subtitle = "The play/pause icon gently bobs while playing.",
                        checked = wavyPlayPause,
                        onCheckedChange = { viewModel.setWavyPlayPause(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Hide player slider",
                        subtitle = "Removes the seek bar from the full player. Times stay visible.",
                        checked = hidePlayerSlider,
                        onCheckedChange = { viewModel.setHidePlayerSlider(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Swipe artwork to skip",
                        subtitle = "Swipe the album art left or right to change songs.",
                        checked = swipeThumbnail,
                        onCheckedChange = { viewModel.setSwipeThumbnail(it) },
                    )
                    if (swipeThumbnail) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            "Swipe sensitivity — ${(swipeSensitivity * 100).roundToInt()}%",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            "Higher means a shorter swipe skips the song.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Slider(
                            value = swipeSensitivity,
                            onValueChange = { viewModel.setSwipeSensitivity(it) },
                            valueRange = 0.3f..1.0f,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Canvas thumbnail",
                        subtitle = "Animated equaliser bars dance at the bottom of the artwork.",
                        checked = canvasThumbnail,
                        onCheckedChange = { viewModel.setCanvasThumbnail(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Album canvas",
                        subtitle = "Animated canvas waves behind the cover on album pages.",
                        checked = albumCanvas,
                        onCheckedChange = { viewModel.setAlbumCanvas(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Show comments button",
                        subtitle = "Adds a Comments action that opens the song's YouTube comments.",
                        checked = showCommentButton,
                        onCheckedChange = { viewModel.setShowCommentButton(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Player swipe",
                        subtitle = "Swipe anywhere on the player screen to skip tracks.",
                        checked = playerSwipe,
                        onCheckedChange = { viewModel.setPlayerSwipe(it) },
                    )
                }
                    7 ->
                SettingsSection(title = "Mini player") {
                    // Mini-player style (1 Dec 2026): opens the picker
                    // dialog — Skin default follows the current skin, or pin
                    // one style for every skin. Applies immediately.
                    SettingsNavRow(
                        title = "Mini player style",
                        subtitle = MiniPlayerStyle.displayName(miniPlayerStyle) +
                            " — tap to change the mini-player design",
                        onClick = { showMiniPlayerStylePicker = true },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Dynamic Island",
                        subtitle = "Show the now-playing pill at the top of the screen instead of the mini-player at the bottom. Same song, same controls — only the pill moves.",
                        checked = dynamicIsland,
                        onCheckedChange = { viewModel.setDynamicIsland(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
                    8 ->
                // Canvas (restored 2 Dec 2026, his order): the
                // motion stays, but OFF by default — anyone can
                // turn it on here anytime.
                SettingsSection(title = "Canvas") {
                    SwitchRow(
                        title = "Canvas animation",
                        subtitle = "Animated orbs or bars over the player while a song plays — settles when paused. Off by default.",
                        checked = canvasAnimation,
                        onCheckedChange = { viewModel.setCanvasAnimation(it) },
                    )
                    if (canvasAnimation) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            "Canvas style",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        AudioQualityRow(
                            title = "Orbs",
                            subtitle = "Slow-drifting glowing orbs",
                            selected = canvasStyle == CanvasStyle.ORBS,
                            onClick = { viewModel.setCanvasStyle(CanvasStyle.ORBS) },
                        )
                        AudioQualityRow(
                            title = "Bars",
                            subtitle = "Vertical bars rising and falling while playing",
                            selected = canvasStyle == CanvasStyle.BARS,
                            onClick = { viewModel.setCanvasStyle(CanvasStyle.BARS) },
                        )
                        AudioQualityRow(
                            title = "Aurora flow",
                            subtitle = "Wide soft aurora bands drifting slowly",
                            selected = canvasStyle == CanvasStyle.AURORA_FLOW,
                            onClick = { viewModel.setCanvasStyle(CanvasStyle.AURORA_FLOW) },
                        )
                        AudioQualityRow(
                            title = "Fireflies",
                            subtitle = "Tiny glowing fireflies wandering and twinkling",
                            selected = canvasStyle == CanvasStyle.FIREFLIES,
                            onClick = { viewModel.setCanvasStyle(CanvasStyle.FIREFLIES) },
                        )
                        AudioQualityRow(
                            title = "Smoke",
                            subtitle = "Slow-drifting mist, low and faint",
                            selected = canvasStyle == CanvasStyle.SMOKE,
                            onClick = { viewModel.setCanvasStyle(CanvasStyle.SMOKE) },
                        )
                    }
                }
                    9 ->
                SettingsSection(title = "Lyrics display") {
                    // Lyrics display (Echo #86–99; #100 romanization is a
                    // separate agent's). Every row wires a real behaviour
                    // in the lyrics sheet / karaoke view — no dead switches.
                    SwitchRow(
                        title = "Show lyrics",
                        subtitle = "Show the lyrics view on the player. Off hides every Lyrics button.",
                        checked = lyricsDisplay.showLyrics,
                        onCheckedChange = { viewModel.setLyricsShow(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Show lyrics on player",
                        subtitle = "Show the inline lyrics panel on the full player (Aurora ribbon).",
                        checked = lyricsDisplay.showOnPlayer,
                        onCheckedChange = { viewModel.setLyricsShowOnPlayer(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "Lyrics animation style",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "How the active line moves — none keeps today's instant highlight.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LyricsAnimationStyle.entries.forEach { style ->
                        AudioQualityRow(
                            title = style.key.replaceFirstChar { it.uppercase() },
                            subtitle = when (style) {
                                LyricsAnimationStyle.NONE -> "Instant highlight, as today"
                                LyricsAnimationStyle.FADE -> "Inactive lines dim, active line fades in"
                                LyricsAnimationStyle.SLIDE -> "Active line slides in from the side"
                                LyricsAnimationStyle.GLOW -> "Active line glows"
                                LyricsAnimationStyle.SCALE -> "Active line grows, EchoMusic 1-style"
                                LyricsAnimationStyle.CONSTELLATION -> "Words float as a star map and light up as they're sung"
                                LyricsAnimationStyle.NEEDLE -> "One word per line, largest at the bottom, over blurred artwork"
                            },
                            selected = lyricsDisplay.animation == style,
                            onClick = { viewModel.setLyricsAnimation(style) },
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "Lyrics text position",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LyricsPosition.entries.forEach { position ->
                        AudioQualityRow(
                            title = position.key.replaceFirstChar { it.uppercase() },
                            subtitle = "",
                            selected = lyricsDisplay.position == position,
                            onClick = { viewModel.setLyricsPosition(position) },
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    SliderRow(
                        title = "Lyrics line spacing",
                        subtitle = "Space between lyric lines.",
                        value = lyricsDisplay.lineSpacing,
                        valueRange = 1.0f..4.0f,
                        steps = 29,
                        valueLabel = { "%.1f×".format(it) },
                        onCommit = { viewModel.setLyricsLineSpacing(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Lyrics glow effect",
                        subtitle = "A coloured glow on the active lyric line.",
                        checked = lyricsDisplay.glow,
                        onCheckedChange = { viewModel.setLyricsGlow(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Fullscreen lyrics blur",
                        subtitle = "Blurred artwork behind the fullscreen (karaoke) lyrics view.",
                        checked = lyricsDisplay.blurApple,
                        onCheckedChange = { viewModel.setLyricsBlurApple(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Standard lyrics blur",
                        subtitle = "Blurred artwork behind the standard lyrics sheet.",
                        checked = lyricsDisplay.blurStandard,
                        onCheckedChange = { viewModel.setLyricsBlurStandard(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Swipe lyrics to change song",
                        subtitle = "Swipe the lyrics left or right to skip tracks.",
                        checked = lyricsDisplay.swipeToChange,
                        onCheckedChange = { viewModel.setLyricsSwipeToChange(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Lyrics thumbnail play/pause",
                        subtitle = "Show artwork with a play/pause button at the top of the lyrics.",
                        checked = lyricsDisplay.thumbnailPlayPause,
                        onCheckedChange = { viewModel.setLyricsThumbnailPlayPause(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Hide status bar on fullscreen lyrics",
                        subtitle = "Hide the status bar while the fullscreen lyrics view is open.",
                        checked = lyricsDisplay.hideStatusBar,
                        onCheckedChange = { viewModel.setLyricsHideStatusBar(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
                    10 ->
                SettingsSection(title = "Haptics") {
                    // Haptics (Echo #101–106): master switch, intensity,
                    // and one toggle per gesture. Every toggle wires a
                    // real call site — transport taps, settings switches,
                    // Library long-press, list edges, seek/volume sliders.
                    SwitchRow(
                        title = "Enable haptics",
                        subtitle = "Master switch for all vibration feedback.",
                        checked = hapticSettings.enabled,
                        onCheckedChange = { viewModel.setHapticsEnabled(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "Haptic intensity",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "Light is a soft tick, Strong is a firm buzz.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    HapticIntensity.entries.forEach { intensity ->
                        AudioQualityRow(
                            title = intensity.key.replaceFirstChar { it.uppercase() },
                            subtitle = when (intensity) {
                                HapticIntensity.LIGHT -> "0.4× — soft tick"
                                HapticIntensity.MEDIUM -> "0.75× — balanced"
                                HapticIntensity.STRONG -> "1.0× — firm buzz"
                            },
                            selected = hapticSettings.intensity == intensity,
                            onClick = { viewModel.setHapticIntensity(intensity) },
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Click haptics",
                        subtitle = "Vibrate on taps — transport buttons and settings switches.",
                        checked = hapticSettings.click,
                        onCheckedChange = { viewModel.setHapticsClick(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Long-press haptics",
                        subtitle = "Vibrate on long press — entering multi-select in the Library.",
                        checked = hapticSettings.longPress,
                        onCheckedChange = { viewModel.setHapticsLongPress(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Scroll-edge haptics",
                        subtitle = "Vibrate when a list hits its top or bottom edge.",
                        checked = hapticSettings.scrollEdge,
                        onCheckedChange = { viewModel.setHapticsScrollEdge(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Slider haptics",
                        subtitle = "Vibrate while dragging the seek bar or the volume slider.",
                        checked = hapticSettings.slider,
                        onCheckedChange = { viewModel.setHapticsSlider(it) },
                    )
                }
                    11 ->
                SettingsSection(title = "Ambient Mode") {
                    // Ambient Mode (Echo #120–129): the landscape
                    // split-screen player. The mode itself opens from the
                    // row below; these controls shape it.
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "Ambient Mode",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "Landscape split-screen player — big artwork on one side, live lyrics on the other.",
                    )
                    SettingsNavRow(
                        title = "Open Ambient Mode",
                        subtitle = "Needs a song playing — otherwise it says so honestly",
                        onClick = onAmbientClick,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SliderRow(
                        title = "Ambient art size",
                        subtitle = "Album-art scale in Ambient Mode.",
                        value = ambientSettings.artSize,
                        valueRange = 0.5f..1.5f,
                        steps = 19,
                        valueLabel = { "%.2f×".format(it) },
                        onCommit = { viewModel.setAmbientArtSize(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Show song name",
                        subtitle = "Current title on the ambient screen.",
                        checked = ambientSettings.showSongName,
                        onCheckedChange = { viewModel.setAmbientShowSongName(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Show artist name",
                        subtitle = "Current artist on the ambient screen.",
                        checked = ambientSettings.showArtistName,
                        onCheckedChange = { viewModel.setAmbientShowArtistName(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Show lyrics",
                        subtitle = "Synced lyrics on the ambient screen.",
                        checked = ambientSettings.showLyrics,
                        onCheckedChange = { viewModel.setAmbientShowLyrics(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Show album art",
                        subtitle = "Artwork on the ambient screen.",
                        checked = ambientSettings.showArt,
                        onCheckedChange = { viewModel.setAmbientShowArt(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Full-screen art",
                        subtitle = "Artwork fills the whole ambient screen, with lyrics over it.",
                        checked = ambientSettings.fullScreenArt,
                        onCheckedChange = { viewModel.setAmbientFullScreenArt(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SliderRow(
                        title = "Spacing between art and lyrics",
                        subtitle = "Gap between the artwork and the lyrics in Ambient Mode.",
                        value = ambientSettings.artLyricsSpacingDp.toFloat(),
                        valueRange = 0f..64f,
                        steps = 15,
                        valueLabel = { "${it.toInt()} dp" },
                        onCommit = { viewModel.setAmbientArtLyricsSpacing(it.toInt()) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SliderRow(
                        title = "Ambient lyrics font size",
                        subtitle = "Lyrics size in Ambient Mode.",
                        value = ambientSettings.lyricsFontSizeSp.toFloat(),
                        valueRange = 16f..40f,
                        steps = 11,
                        valueLabel = { "${it.toInt()} sp" },
                        onCommit = { viewModel.setAmbientLyricsFontSize(it.toInt()) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SliderRow(
                        title = "Ambient lyrics line spacing",
                        subtitle = "Lyrics spacing in Ambient Mode.",
                        value = ambientSettings.lyricsLineSpacing,
                        valueRange = 1.0f..4.0f,
                        steps = 29,
                        valueLabel = { "%.1f×".format(it) },
                        onCommit = { viewModel.setAmbientLyricsLineSpacing(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "Ambient lyrics animation style",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LyricsAnimationStyle.entries.forEach { style ->
                        AudioQualityRow(
                            title = style.key.replaceFirstChar { it.uppercase() },
                            subtitle = when (style) {
                                LyricsAnimationStyle.NONE -> "Instant highlight"
                                LyricsAnimationStyle.FADE -> "Inactive lines dim, active line fades in"
                                LyricsAnimationStyle.SLIDE -> "Active line slides in from the side"
                                LyricsAnimationStyle.GLOW -> "Active line glows"
                                LyricsAnimationStyle.SCALE -> "Active line grows"
                                LyricsAnimationStyle.CONSTELLATION -> "Words float as a star map"
                                LyricsAnimationStyle.NEEDLE -> "One word per line, largest at the bottom"
                            },
                            selected = ambientSettings.lyricsAnimation == style,
                            onClick = { viewModel.setAmbientLyricsAnimation(style) },
                        )
                    }
                }
                    12 ->
                SettingsSection(title = "Auto-playlists") {
                    // Auto-playlist visibility (Echo #79–85): each shelf
                    // can be hidden for real — the Library drops it from
                    // the pills and the bottom rows. Exported / Uploaded
                    // have no backing data yet (no export feature, no
                    // local-file scan), so their toggles persist and gate
                    // the shelf, but there is no shelf to hide today.
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "Auto-playlists",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "Which auto-playlist shelves the Library shows.",
                    )
                    SwitchRow(
                        title = "Show Liked playlist",
                        subtitle = "The Liked shelf in the Library.",
                        checked = autoVisibility.showLiked,
                        onCheckedChange = { viewModel.setShowLikedPlaylist(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Show Downloaded playlist",
                        subtitle = "The Downloaded shelf in the Library.",
                        checked = autoVisibility.showDownloaded,
                        onCheckedChange = { viewModel.setShowDownloadedPlaylist(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Show Exported playlist",
                        subtitle = "No export feature yet — nothing to show until there is.",
                        checked = autoVisibility.showExported,
                        onCheckedChange = { viewModel.setShowExportedPlaylist(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Show Top playlist",
                        subtitle = "The My top 50 shelf in the Library.",
                        checked = autoVisibility.showTop,
                        onCheckedChange = { viewModel.setShowTopPlaylist(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Show Bottom playlist",
                        subtitle = "The My bottom 50 shelf in the Library.",
                        checked = autoVisibility.showBottom,
                        onCheckedChange = { viewModel.setShowBottomPlaylist(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Show Cached playlist",
                        subtitle = "The Cached shelf in the Library.",
                        checked = autoVisibility.showCached,
                        onCheckedChange = { viewModel.setShowCachedPlaylist(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Show Uploaded playlist",
                        subtitle = "No local-file scan yet — nothing to show until there is.",
                        checked = autoVisibility.showUploaded,
                        onCheckedChange = { viewModel.setShowUploadedPlaylist(it) },
                    )
                }
                    13 ->
                SettingsSection(title = "Widgets & car") {
                    SettingsNavRow(
                        title = "Add player widget",
                        subtitle = "Put the Verieon player widget on your home screen — artwork, song and play controls, live from the player.",
                        onClick = {
                            runCatching {
                                AppWidgetManager.getInstance(settingsContext)
                                    .requestPinAppWidget(
                                        ComponentName(
                                            settingsContext,
                                            PlayerWidgetProvider::class.java,
                                        ),
                                        null,
                                        null,
                                    )
                            }
                        },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Android Auto is on: connect your car and Verieon appears in the car's media apps — browse Downloads, Liked Songs, Recently Played and Now Playing, and control playback from the car. Without a car, the same browse tree works in any media-browser app.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                    }
                }
            }
        }
    }

    if (showMiniPlayerStylePicker) {
        AlertDialog(
            onDismissRequest = { showMiniPlayerStylePicker = false },
            title = {
                Text("Mini player style", style = MaterialTheme.typography.titleMedium)
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                ) {
                    for (option in MiniPlayerStyle.allOptions) {
                        AudioQualityRow(
                            title = option.displayName,
                            subtitle = if (option.key == MiniPlayerStyle.SKIN_DEFAULT) {
                                "Follows the current skin's own mini-player design."
                            } else {
                                SkinRegistry.forKey(option.key).description
                            },
                            selected = miniPlayerStyle == option.key ||
                                (
                                    miniPlayerStyle.isBlank() &&
                                        option.key == MiniPlayerStyle.SKIN_DEFAULT
                                    ),
                            onClick = {
                                viewModel.setMiniPlayerStyle(option.key)
                                showMiniPlayerStylePicker = false
                            },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMiniPlayerStylePicker = false }) {
                    Text("Done")
                }
            },
        )
    }
}

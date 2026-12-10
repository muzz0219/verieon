package com.mozammil.octave.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.mozammil.octave.domain.lyrics.TranslationTone
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.octave.BuildConfig
import com.mozammil.octave.R
import com.mozammil.octave.model.ArtworkCornerRadius
import com.mozammil.octave.model.ArtworkSize
import com.mozammil.octave.model.AudioQuality
import com.mozammil.octave.model.LiquidGlassIntensity
import com.mozammil.octave.model.PlayerBackground
import com.mozammil.octave.model.PlayerStyle
import com.mozammil.octave.model.ProxyType
import com.mozammil.octave.model.StreamSource
import com.mozammil.octave.ui.theme.AccentOptions

/**
 * Settings (Slice 2.1, minimal but functional — ARCHITECTURE.md §5/§9):
 * data saver, accent colour, About. Every row does something; nothing
 * here is a dead toggle. The full surface (themes, player styles,
 * layouts, gestures) lands in Stage 3.
 *
 * Slice 2.3b polish (phone verdict): grouped sections in cards with
 * headers and proper spacing — no more bare text dump. Presentation
 * only: every setting keeps its key and behaviour.
 */
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
    onDiagnosticsClick: () -> Unit = {},
    onUpdatesClick: () -> Unit = {},
    onDownloadsClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val dataSaver by viewModel.dataSaver.collectAsState()
    val audioQuality by viewModel.audioQuality.collectAsState()
    val streamSource by viewModel.streamSource.collectAsState()
    val downloadOnWifiOnly by viewModel.downloadOnWifiOnly.collectAsState()
    val smartDownloads by viewModel.smartDownloads.collectAsState()
    val proxySettings by viewModel.proxySettings.collectAsState()
    val proxyTestResult by viewModel.proxyTestResult.collectAsState()
    val accentKey by viewModel.accentColor.collectAsState()
    val pauseListenHistory by viewModel.pauseListenHistory.collectAsState()
    val pauseSearchHistory by viewModel.pauseSearchHistory.collectAsState()
    val ambientMode by viewModel.ambientMode.collectAsState()
    val showCodec by viewModel.showCodec.collectAsState()
    val liquidGlass by viewModel.liquidGlass.collectAsState()
    val liquidGlassIntensity by viewModel.liquidGlassIntensity.collectAsState()
    val liquidGlassTintFromArtwork by viewModel.liquidGlassTintFromArtwork.collectAsState()
    val playerStyle by viewModel.playerStyle.collectAsState()
    val playerBackground by viewModel.playerBackground.collectAsState()
    val artworkSize by viewModel.artworkSize.collectAsState()
    val hideThumbnail by viewModel.hideThumbnail.collectAsState()
    val cropArtwork by viewModel.cropArtwork.collectAsState()
    val artworkCornerRadius by viewModel.artworkCornerRadius.collectAsState()
    val showVolumeSlider by viewModel.showVolumeSlider.collectAsState()
    val lyricsTranslation by viewModel.lyricsTranslation.collectAsState()
    val lyricsTextSize by viewModel.lyricsTextSize.collectAsState()
    val lyricsAutoScroll by viewModel.lyricsAutoScroll.collectAsState()
    val lyricsTapToSeek by viewModel.lyricsTapToSeek.collectAsState()
    val translationTone by viewModel.translationTone.collectAsState()
    val translationDisclosureShown by viewModel.translationDisclosureShown.collectAsState()
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsState()

    // First translation enable shows the disclosure (Rule 0.5).
    var showTranslationDisclosure by remember { mutableStateOf(false) }

    // Push notifications (Android 13+): the runtime permission is
    // asked only when the user turns notifications on. If they deny
    // it, the toggle stays off — a switch that silently does nothing
    // is worse than no switch.
    val context = LocalContext.current
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted -> viewModel.setNotificationsEnabled(granted) },
    )
    fun enableNotifications() {
        if (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            viewModel.setNotificationsEnabled(true)
        } else {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        // 30 Nov: 28 dp between sections (was 20) — each card must
        // read as its own group, not one continuous wall of text.
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        Text(text = "Settings", style = MaterialTheme.typography.titleLarge)

        SettingsSection(title = "Playback") {
            SwitchRow(
                title = "Data saver",
                subtitle = "Lower stream quality to save mobile data",
                checked = dataSaver,
                onCheckedChange = { viewModel.setDataSaver(it) },
            )
        }

        SettingsSection(title = "Notifications") {
            SwitchRow(
                title = "Notifications",
                subtitle = "Up to five nudges a day — new music, streaks, seasons " +
                    "and the odd reminder. Never more than five a day, and never after 11 PM.",
                checked = notificationsEnabled,
                onCheckedChange = { enabled ->
                    if (enabled) enableNotifications() else viewModel.setNotificationsEnabled(false)
                },
            )
        }

        SettingsSection(title = "Audio & downloads") {
            SwitchRow(
                title = "Show stream info",
                subtitle = "Show the stream under the seek bar in Now Playing",
                checked = showCodec,
                onCheckedChange = { viewModel.setShowCodec(it) },
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "Audio quality",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                "High always plays the best quality YouTube serves. " +
                    "Auto plays the best too — unless Data saver is on, " +
                    "then it plays the lowest.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            AudioQualityRow(
                title = "High (best quality)",
                // Slice 2.3b: honest ceiling — free accounts top out
                // around ~160 kbps Opus; 141 is Premium-only.
                subtitle = "Highest-bitrate audio, up to ~160 kbps Opus",
                selected = audioQuality == AudioQuality.HIGH,
                onClick = { viewModel.setAudioQuality(AudioQuality.HIGH) },
            )
            AudioQualityRow(
                title = "Auto",
                subtitle = "Best quality, or lowest when Data saver is on",
                selected = audioQuality == AudioQuality.AUTO,
                onClick = { viewModel.setAudioQuality(AudioQuality.AUTO) },
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "YouTube Music tops out around ~160 kbps Opus for " +
                    "free accounts — there is no lossless stream.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(16.dp))
            // Stream source (Slice F, R-STREAM): which stream the
            // resolver is allowed to take. Auto is the verified default.
            Text(
                "Stream source",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                "Auto tries the best audio first. Best quality plays " +
                    "Opus only. Compatibility plays combined video+audio " +
                    "first, for weak networks.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            AudioQualityRow(
                title = "Auto (best first)",
                subtitle = "Audio-only first, combined only as a fallback",
                selected = streamSource == StreamSource.AUTO,
                onClick = { viewModel.setStreamSource(StreamSource.AUTO) },
            )
            AudioQualityRow(
                title = "Best quality (Opus only)",
                subtitle = "Fails honestly if no Opus stream exists",
                selected = streamSource == StreamSource.BEST_QUALITY,
                onClick = { viewModel.setStreamSource(StreamSource.BEST_QUALITY) },
            )
            AudioQualityRow(
                title = "Compatibility",
                subtitle = "Combined itag 18 first, for weak networks",
                selected = streamSource == StreamSource.COMPATIBILITY,
                onClick = { viewModel.setStreamSource(StreamSource.COMPATIBILITY) },
            )
            Spacer(modifier = Modifier.height(16.dp))
            // Downloads (Slice 2.3): the two §9.1 download keys, plus a
            // row into the Downloads screen for the queue + storage.
            SettingsNavRow(
                title = "Downloads",
                subtitle = "Offline songs, download queue and storage",
                onClick = onDownloadsClick,
            )
            Spacer(modifier = Modifier.height(16.dp))
            SwitchRow(
                title = "Download on Wi-Fi only",
                subtitle = "Downloads wait for Wi-Fi instead of using mobile data.",
                checked = downloadOnWifiOnly,
                onCheckedChange = { viewModel.setDownloadOnWifiOnly(it) },
            )
            Spacer(modifier = Modifier.height(16.dp))
            SwitchRow(
                title = "Smart downloads",
                subtitle = "Songs you finish 3+ times download themselves on Wi-Fi.",
                checked = smartDownloads,
                onCheckedChange = { viewModel.setSmartDownloads(it) },
            )
        }

        SettingsSection(title = "Player") {
            Text(
                "Player style",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                "Three Now Playing layouts. You can also switch from " +
                    "the palette button in the player itself.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            AudioQualityRow(
                title = "Full-art",
                subtitle = "Artwork fills the whole screen",
                selected = playerStyle == PlayerStyle.FULL_ART,
                onClick = { viewModel.setPlayerStyle(PlayerStyle.FULL_ART) },
            )
            AudioQualityRow(
                title = "Material",
                subtitle = "The current look — Liquid Glass and artwork colours",
                selected = playerStyle == PlayerStyle.MATERIAL,
                onClick = { viewModel.setPlayerStyle(PlayerStyle.MATERIAL) },
            )
            AudioQualityRow(
                title = "Apple-style",
                subtitle = "Clean layout — big artwork card, controls below",
                selected = playerStyle == PlayerStyle.APPLE,
                onClick = { viewModel.setPlayerStyle(PlayerStyle.APPLE) },
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "Background",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                "Full-art always uses the artwork. Applies to Material " +
                    "and Apple-style.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            AudioQualityRow(
                title = "Blurred artwork",
                subtitle = "Blurred album art behind the player",
                selected = playerBackground == PlayerBackground.BLURRED_ARTWORK,
                onClick = { viewModel.setPlayerBackground(PlayerBackground.BLURRED_ARTWORK) },
            )
            AudioQualityRow(
                title = "Gradient",
                subtitle = "Artwork colours fading into the dark theme",
                selected = playerBackground == PlayerBackground.GRADIENT,
                onClick = { viewModel.setPlayerBackground(PlayerBackground.GRADIENT) },
            )
            AudioQualityRow(
                title = "Minimal",
                subtitle = "Plain dark background, no artwork tint",
                selected = playerBackground == PlayerBackground.MINIMAL,
                onClick = { viewModel.setPlayerBackground(PlayerBackground.MINIMAL) },
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "Artwork size",
                style = MaterialTheme.typography.titleSmall,
            )
            Spacer(modifier = Modifier.height(8.dp))
            AudioQualityRow(
                title = "Large",
                subtitle = "Near full-width card",
                selected = artworkSize == ArtworkSize.LARGE,
                onClick = { viewModel.setArtworkSize(ArtworkSize.LARGE) },
            )
            AudioQualityRow(
                title = "Small",
                subtitle = "Compact card",
                selected = artworkSize == ArtworkSize.SMALL,
                onClick = { viewModel.setArtworkSize(ArtworkSize.SMALL) },
            )
            Spacer(modifier = Modifier.height(16.dp))
            SwitchRow(
                title = "Hide thumbnail",
                subtitle = "Text and controls only — no artwork. Full-art still shows the artwork.",
                checked = hideThumbnail,
                onCheckedChange = { viewModel.setHideThumbnail(it) },
            )
            Spacer(modifier = Modifier.height(16.dp))
            SwitchRow(
                title = "Crop artwork to fill",
                subtitle = "Off fits the whole image inside the card.",
                checked = cropArtwork,
                onCheckedChange = { viewModel.setCropArtwork(it) },
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "Artwork corner radius",
                style = MaterialTheme.typography.titleSmall,
            )
            Spacer(modifier = Modifier.height(8.dp))
            AudioQualityRow(
                title = "Small",
                subtitle = "8 dp corners",
                selected = artworkCornerRadius == ArtworkCornerRadius.SMALL,
                onClick = { viewModel.setArtworkCornerRadius(ArtworkCornerRadius.SMALL) },
            )
            AudioQualityRow(
                title = "Medium",
                subtitle = "20 dp corners",
                selected = artworkCornerRadius == ArtworkCornerRadius.MEDIUM,
                onClick = { viewModel.setArtworkCornerRadius(ArtworkCornerRadius.MEDIUM) },
            )
            AudioQualityRow(
                title = "Large",
                subtitle = "28 dp corners",
                selected = artworkCornerRadius == ArtworkCornerRadius.LARGE,
                onClick = { viewModel.setArtworkCornerRadius(ArtworkCornerRadius.LARGE) },
            )
            Spacer(modifier = Modifier.height(16.dp))
            SwitchRow(
                title = "Show volume slider",
                subtitle = "In-player volume. Apple-style never shows one.",
                checked = showVolumeSlider,
                onCheckedChange = { viewModel.setShowVolumeSlider(it) },
            )
        }

        SettingsSection(title = "Lyrics") {
            SwitchRow(
                title = "Auto-scroll lyrics",
                subtitle = "Follow the song — the active line stays in view.",
                checked = lyricsAutoScroll,
                onCheckedChange = { viewModel.setLyricsAutoScroll(it) },
            )
            Spacer(modifier = Modifier.height(16.dp))
            SwitchRow(
                title = "Tap a line to seek",
                subtitle = "Tap any synced line to jump to that part of the song.",
                checked = lyricsTapToSeek,
                onCheckedChange = { viewModel.setLyricsTapToSeek(it) },
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "Lyrics text size",
                style = MaterialTheme.typography.titleSmall,
            )
            Spacer(modifier = Modifier.height(8.dp))
            AudioQualityRow(
                title = "Small",
                subtitle = "18 sp",
                selected = lyricsTextSize == 18,
                onClick = { viewModel.setLyricsTextSize(18) },
            )
            AudioQualityRow(
                title = "Default",
                subtitle = "24 sp",
                selected = lyricsTextSize == 24,
                onClick = { viewModel.setLyricsTextSize(24) },
            )
            AudioQualityRow(
                title = "Large",
                subtitle = "30 sp",
                selected = lyricsTextSize == 30,
                onClick = { viewModel.setLyricsTextSize(30) },
            )
            Spacer(modifier = Modifier.height(16.dp))
            SwitchRow(
                title = "Translate lyrics",
                subtitle = "Show Hindi/English translations under the original. " +
                    "Lyrics text is sent to a translation service.",
                checked = lyricsTranslation,
                onCheckedChange = { enabled ->
                    if (enabled && !translationDisclosureShown) {
                        showTranslationDisclosure = true
                    } else {
                        viewModel.setLyricsTranslation(enabled)
                    }
                },
            )
            if (lyricsTranslation) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    "Translation tone",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    "One tone for every translation — Neutral as written, " +
                        "Formal, or Casual.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                TranslationTone.entries.forEach { tone ->
                    AudioQualityRow(
                        title = tone.key.replaceFirstChar { it.uppercase() },
                        subtitle = when (tone) {
                            TranslationTone.NEUTRAL -> "As translated, unchanged"
                            TranslationTone.FORMAL -> "Full forms — do not, cannot, I am"
                            TranslationTone.CASUAL -> "Contracted — don't, can't, I'm"
                        },
                        selected = translationTone == tone.key,
                        onClick = { viewModel.setTranslationTone(tone) },
                    )
                }
            }
        }

        SettingsSection(title = "Appearance") {
            SwitchRow(
                title = "Ambient mode",
                subtitle = "Colour the player from the album art. Off means the plain dark theme.",
                checked = ambientMode,
                onCheckedChange = { viewModel.setAmbientMode(it) },
            )
            Spacer(modifier = Modifier.height(16.dp))
            // Liquid Glass (Slice 2.1e): Octave's own glass player look.
            // Own small set — NOT Echo's 13 Liquid Glass settings.
            SwitchRow(
                title = "Liquid Glass",
                subtitle = "Glassy player background with real blur from the album art.",
                checked = liquidGlass,
                onCheckedChange = { viewModel.setLiquidGlass(it) },
            )
            if (liquidGlass) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    "Glass intensity",
                    style = MaterialTheme.typography.titleSmall,
                )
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
                Spacer(modifier = Modifier.height(16.dp))
                SwitchRow(
                    title = "Tint glass from artwork",
                    subtitle = "Colour the glass from the album art. Off means neutral dark glass.",
                    checked = liquidGlassTintFromArtwork,
                    onCheckedChange = { viewModel.setLiquidGlassTintFromArtwork(it) },
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "Accent colour",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                "Applies across the whole app, immediately",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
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
        }

        SettingsSection(title = "Privacy") {
            SwitchRow(
                title = "Pause listen history",
                subtitle = "Stop recording songs you play — history stays empty while this is on",
                checked = pauseListenHistory,
                onCheckedChange = { viewModel.setPauseListenHistory(it) },
            )
            Spacer(modifier = Modifier.height(16.dp))
            SwitchRow(
                title = "Pause search history",
                subtitle = "Stop saving your searches — recent searches stay empty while this is on",
                checked = pauseSearchHistory,
                onCheckedChange = { viewModel.setPauseSearchHistory(it) },
            )
        }

        SettingsSection(title = "Network") {
            // Proxy (Slice F, R-PROXY): enable, type, host, port,
            // username, password + "Test connection" (T17). Text fields
            // commit when they lose focus, so typing does not write to
            // DataStore on every keystroke.
            SwitchRow(
                title = "Use a proxy",
                subtitle = "Route all Octave traffic through a proxy. Leave off unless you know you need one.",
                checked = proxySettings.enabled,
                onCheckedChange = {
                    viewModel.setProxySettings(proxySettings.copy(enabled = it))
                },
            )
            if (proxySettings.enabled) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    "Proxy type",
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(modifier = Modifier.height(8.dp))
                AudioQualityRow(
                    title = "HTTP",
                    subtitle = "Standard web proxy",
                    selected = proxySettings.type == ProxyType.HTTP,
                    onClick = {
                        viewModel.setProxySettings(proxySettings.copy(type = ProxyType.HTTP))
                    },
                )
                AudioQualityRow(
                    title = "SOCKS",
                    subtitle = "SOCKS5 proxy",
                    selected = proxySettings.type == ProxyType.SOCKS,
                    onClick = {
                        viewModel.setProxySettings(proxySettings.copy(type = ProxyType.SOCKS))
                    },
                )
                Spacer(modifier = Modifier.height(8.dp))
                var host by remember(proxySettings.host) {
                    mutableStateOf(proxySettings.host)
                }
                var port by remember(proxySettings.port) {
                    mutableStateOf(proxySettings.port.toString())
                }
                var username by remember(proxySettings.username) {
                    mutableStateOf(proxySettings.username)
                }
                var password by remember(proxySettings.password) {
                    mutableStateOf(proxySettings.password)
                }
                fun commitProxy() {
                    viewModel.setProxySettings(
                        proxySettings.copy(
                            host = host.trim(),
                            port = port.toIntOrNull() ?: 8080,
                            username = username,
                            password = password,
                        ),
                    )
                }
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text("Host") },
                    placeholder = { Text("proxy.example.com") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { if (!it.hasFocus) commitProxy() },
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = port,
                    onValueChange = { port = it.filter { c -> c.isDigit() }.take(5) },
                    label = { Text("Port") },
                    placeholder = { Text("8080") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { if (!it.hasFocus) commitProxy() },
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username (optional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { if (!it.hasFocus) commitProxy() },
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password (optional)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { if (!it.hasFocus) commitProxy() },
                )
                Text(
                    text = "The password is stored in the app-private settings " +
                        "file, not encrypted. Only fill it in if you trust the proxy.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = {
                    commitProxy()
                    viewModel.testProxyConnection()
                }) { Text("Test connection") }
                proxyTestResult?.let { result ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = result,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        SettingsSection(title = "Support") {
            SettingsNavRow(
                title = "Diagnostics",
                subtitle = "Crash log & app info — service status, resolutions, signing key",
                onClick = onDiagnosticsClick,
            )
            SettingsNavRow(
                title = "Updates",
                subtitle = "Check for a new build, and what is coming next",
                onClick = onUpdatesClick,
            )
        }

        SettingsSection(title = "About") {
            // Slice 2.3c: the v2 full lockup (note + "Octave" wordmark),
            // shown whole — NOT circle-clipped, or the clip would cut
            // the wordmark off. The launcher icon is the note-only
            // crop; the splash uses the note + wordmark as layers.
            Image(
                painter = painterResource(id = R.drawable.octave_logo),
                contentDescription = "Octave logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(128.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                "Octave ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                // R-BUILD (§9.5): commit hash, build date, slice name —
                // know exactly which build you are running.
                "Commit ${BuildConfig.GIT_COMMIT} · ${BuildConfig.BUILD_DATE} " +
                    "· slice ${BuildConfig.SLICE_NAME}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Tuned by Mozammil Siddiqui",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "Octave is ad-free — no ads, no tracking. It streams songs " +
                    "from YouTube Music and hosts no music itself.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showTranslationDisclosure) {
        AlertDialog(
            onDismissRequest = { showTranslationDisclosure = false },
            title = { Text("Translation sends lyrics away", style = MaterialTheme.typography.titleMedium) },
            text = {
                Text("Lyrics text is sent to a translation service.")
            },
            confirmButton = {
                TextButton(onClick = {
                    showTranslationDisclosure = false
                    viewModel.setTranslationDisclosureShown(true)
                    viewModel.setLyricsTranslation(true)
                }) { Text("Turn on") }
            },
            dismissButton = {
                TextButton(onClick = { showTranslationDisclosure = false }) {
                    Text("Not now")
                }
            },
        )
    }
}

/** One grouped section (Slice 2.3b, reworked 30 Nov): the header is now
 * unmistakable — serif display font (titleMedium), one step larger,
 * in the accent (primary) colour, with a short accent rule under it —
 * so a heading can never blend into the card body below it. */
@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 21.sp),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
        )
        Box(
            modifier = Modifier
                .padding(start = 4.dp, bottom = 10.dp)
                .size(width = 32.dp, height = 3.dp)
                .background(
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(2.dp),
                ),
        )
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
            ),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                content()
            }
        }
    }
}

/** One switch setting: title + one-line explanation + switch. */
@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

/** One selectable audio-quality row (Slice 2.1b). */
@Composable
private fun AudioQualityRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        RadioButton(selected = selected, onClick = onClick)
    }
}

/** One navigation row (Slice F): Diagnostics / Updates. The title is
 * SemiBold (titleSmall) so a destination reads as a heading, not as
 * another body line. */
@Composable
private fun SettingsNavRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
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

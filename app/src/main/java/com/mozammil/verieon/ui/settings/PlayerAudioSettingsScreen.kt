package com.mozammil.verieon.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DataSaverOn
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.HideImage
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Nightlight
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.SpatialAudio
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.R
import com.mozammil.verieon.model.ArtworkCornerRadius
import com.mozammil.verieon.model.ArtworkSize
import com.mozammil.verieon.model.AudioQuality
import com.mozammil.verieon.model.HistoryRetention
import com.mozammil.verieon.domain.platform.WeatherState
import com.mozammil.verieon.domain.platform.WeatherViewModel
import com.mozammil.verieon.model.IpVersion
import com.mozammil.verieon.model.LoudnessPreset
import com.mozammil.verieon.model.PlayerBackground
import com.mozammil.verieon.model.ProxyType
import com.mozammil.verieon.model.QualityCeiling
import com.mozammil.verieon.model.StreamSource
import com.mozammil.verieon.model.UsbDacVolumeMode
import com.mozammil.verieon.ui.haptics.LocalVerieonHaptics
import com.mozammil.verieon.ui.haptics.rememberVerieonHaptics
import com.mozammil.verieon.ui.theme.DesignTokens
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.IconButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * Player & audio settings (settings-hub reorg, 1 Dec 2026): the
 * Playback, Music Flow, Audio & downloads, Player & audio, Player,
 * Weather, Network and Integrations sections — moved verbatim out
 * of the old single-scroll Settings screen. No setting removed.
 */
@Composable
fun PlayerAudioSettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
    weatherViewModel: WeatherViewModel = hiltViewModel(),
    onDownloadsClick: () -> Unit = {},
    onListenBrainzClick: () -> Unit = {},
    onExtensionsClick: () -> Unit = {},
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val dataSaver by viewModel.dataSaver.collectAsState()
    val audioQuality by viewModel.audioQuality.collectAsState()
    val streamSource by viewModel.streamSource.collectAsState()
    val proxySettings by viewModel.proxySettings.collectAsState()
    val proxyTestResult by viewModel.proxyTestResult.collectAsState()
    val showCodec by viewModel.showCodec.collectAsState()
    val playerBackground by viewModel.playerBackground.collectAsState()
    val artworkSize by viewModel.artworkSize.collectAsState()
    val hideThumbnail by viewModel.hideThumbnail.collectAsState()
    val cropArtwork by viewModel.cropArtwork.collectAsState()
    val artworkCornerRadius by viewModel.artworkCornerRadius.collectAsState()
    val showVolumeSlider by viewModel.showVolumeSlider.collectAsState()
    val weatherOverlay by viewModel.weatherOverlay.collectAsState()
    val weatherApiKey by viewModel.weatherApiKey.collectAsState()
    val weatherState by weatherViewModel.state.collectAsState()
    val hapticSettings by viewModel.hapticSettings.collectAsState()
    val haptics = rememberVerieonHaptics(hapticSettings)
    val eqEnabled by viewModel.eqEnabled.collectAsState()
    val nightMode by viewModel.nightMode.collectAsState()
    val skipSilence by viewModel.skipSilence.collectAsState()
    val persistentQueue by viewModel.persistentQueue.collectAsState()
    val smartQueueEnabled by viewModel.smartQueueEnabled.collectAsState()
    val musicFlowEnabled by viewModel.musicFlowEnabled.collectAsState()
    val musicFlowAutoplay by viewModel.musicFlowAutoplay.collectAsState()
    val musicFlowAutoNext by viewModel.musicFlowAutoNext.collectAsState()
    val musicFlowAnimatedBg by viewModel.musicFlowAnimatedBg.collectAsState()
    val musicFlowLyrics by viewModel.musicFlowLyrics.collectAsState()
    val musicFlowCellularPrefetch by viewModel.musicFlowCellularPrefetch.collectAsState()
    val musicFlowHideRecent by viewModel.musicFlowHideRecent.collectAsState()
    val fadeOutSeconds by viewModel.fadeOutSeconds.collectAsState()
    val shakeToExtendTimer by viewModel.shakeToExtendTimer.collectAsState()
    val resumeOnBluetooth by viewModel.resumeOnBluetooth.collectAsState()
    val spatialAudio by viewModel.spatialAudio.collectAsState()
    val wifiQualityCeiling by viewModel.wifiQualityCeiling.collectAsState()
    val cellularQualityCeiling by viewModel.cellularQualityCeiling.collectAsState()
    val crossfadeEnabled by viewModel.crossfadeEnabled.collectAsState()
    val crossfadeDurationSeconds by viewModel.crossfadeDurationSeconds.collectAsState()
    val crossfadeGapless by viewModel.crossfadeGapless.collectAsState()
    val automixEnabled by viewModel.automixEnabled.collectAsState()
    val automixDebugOverlay by viewModel.automixDebugOverlay.collectAsState()
    val persistentShuffle by viewModel.persistentShuffle.collectAsState()
    val rememberShuffleRepeat by viewModel.rememberShuffleRepeat.collectAsState()
    val audioNormalization by viewModel.audioNormalization.collectAsState()
    val loudnessPreset by viewModel.loudnessPreset.collectAsState()
    val audioOffload by viewModel.audioOffload.collectAsState()
    val usbDacBitPerfect by viewModel.usbDacBitPerfect.collectAsState()
    val usbDacVolumeMode by viewModel.usbDacVolumeMode.collectAsState()
    val usbDacConnected by viewModel.usbDacConnected.collectAsState()
    val usbDacName by viewModel.usbDacName.collectAsState()
    val preloadNext by viewModel.preloadNext.collectAsState()
    val preloadLimit by viewModel.preloadLimit.collectAsState()
    val preloadLyrics by viewModel.preloadLyrics.collectAsState()
    val showSeekButtons by viewModel.showSeekButtons.collectAsState()
    val seekAddUp by viewModel.seekAddUp.collectAsState()
    val disableLoadMoreRepeatAll by viewModel.disableLoadMoreRepeatAll.collectAsState()
    val autoDownloadOnLike by viewModel.autoDownloadOnLike.collectAsState()
    val downloadWithMetadata by viewModel.downloadWithMetadata.collectAsState()
    val autoSkipOnError by viewModel.autoSkipOnError.collectAsState()
    val shufflePlaylistFirst by viewModel.shufflePlaylistFirst.collectAsState()
    val stopOnTaskClear by viewModel.stopOnTaskClear.collectAsState()
    val pauseOnMute by viewModel.pauseOnMute.collectAsState()
    val autoplayOnAutomotive by viewModel.autoplayOnAutomotive.collectAsState()
    val keepScreenOn by viewModel.keepScreenOn.collectAsState()
    val historyRetention by viewModel.historyRetention.collectAsState()
    val audioFallbackToast by viewModel.audioFallbackToast.collectAsState()
    val remoteClientConfigEnabled by viewModel.remoteClientConfigEnabled.collectAsState()
    val ipVersion by viewModel.ipVersion.collectAsState()
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsState()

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

    val tabLabels = listOf("Playback", "Wave", "Audio & downloads", "Player & audio", "Player", "Weather", "Network", "Integrations")
    val (selectedTab, setSelectedTab) = remember { mutableStateOf(0) }

    CompositionLocalProvider(LocalVerieonHaptics provides haptics) {
        Box(modifier = modifier.fillMaxSize()) {
            SettingsBackground()
        Column(modifier = Modifier.fillMaxSize()) {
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
                        text = "Player & audio",
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Playback, audio quality, downloads, network and integrations.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = DesignTokens.ScreenPadding,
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
                    0 -> SettingsSection(title = "Playback") {
                    SwitchRow(
                        title = "Data saver",
                        icon = Icons.Filled.DataSaverOn,
                        subtitle = "Lower stream quality to save mobile data",
                        checked = dataSaver,
                        onCheckedChange = { viewModel.setDataSaver(it) },
                    )
                    HubDivider()
                    SwitchRow(
                        title = "Smart Queue",
                        icon = Icons.Filled.QueueMusic,
                        subtitle = "When your queue ends, keep playing songs that match " +
                            "the mood and your taste. Your own queue order never changes.",
                        checked = smartQueueEnabled,
                        onCheckedChange = { viewModel.setSmartQueueEnabled(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    // Advanced playback (Stage 1, fix #1): real
                    // PreferencesStore keys that had behaviour but no
                    // Settings UI. Each one is wired to the feature it
                    // controls — no dead switches.
                    HubDivider()
                    SwitchRow(
                        title = "Equalizer",
                        icon = Icons.Filled.Equalizer,
                        subtitle = "Turn the equalizer on or off. Bands and presets live in the player.",
                        checked = eqEnabled,
                        onCheckedChange = { viewModel.setEqEnabled(it) },
                    )
                    HubDivider()
                    SwitchRow(
                        title = "Night mode",
                        icon = Icons.Filled.Nightlight,
                        subtitle = "Gentle compression so quiet parts stay audible late at night.",
                        checked = nightMode,
                        onCheckedChange = { viewModel.setNightMode(it) },
                    )
                    HubDivider()
                    SwitchRow(
                        title = "Skip silence",
                        icon = Icons.Filled.VolumeOff,
                        subtitle = "Skip the silent gaps at the start and end of songs.",
                        checked = skipSilence,
                        onCheckedChange = { viewModel.setSkipSilence(it) },
                    )
                    HubDivider()
                    SwitchRow(
                        title = "Remember queue",
                        icon = Icons.Filled.History,
                        subtitle = "Keep your queue and position when the app restarts.",
                        checked = persistentQueue,
                        onCheckedChange = { viewModel.setPersistentQueue(it) },
                    )
                    HubDivider()
                    SwitchRow(
                        title = "Shake to extend timer",
                        icon = Icons.Filled.Timer,
                        subtitle = "Shake the phone to add more time to the sleep timer.",
                        checked = shakeToExtendTimer,
                        onCheckedChange = { viewModel.setShakeToExtendTimer(it) },
                    )
                    HubDivider()
                    SwitchRow(
                        title = "Resume on Bluetooth",
                        icon = Icons.Filled.Bluetooth,
                        subtitle = "Start playing again when a Bluetooth device connects.",
                        checked = resumeOnBluetooth,
                        onCheckedChange = { viewModel.setResumeOnBluetooth(it) },
                    )
                    HubDivider()
                    SwitchRow(
                        title = "Spatial audio",
                        icon = Icons.Filled.SpatialAudio,
                        subtitle = "Widen the stereo image for a more spacious sound.",
                        checked = spatialAudio,
                        onCheckedChange = { viewModel.setSpatialAudio(it) },
                    )
                    HubDivider()
                    HubSubheader("Sleep timer fade-out")
                    Text(
                        "How long the music fades out when the sleep timer ends.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    listOf(5, 15, 30, 60, 120).forEach { seconds ->
                        AudioQualityRow(
                            title = "$seconds seconds",
                            subtitle = if (seconds == 30) "Default" else "",
                            selected = fadeOutSeconds == seconds,
                            onClick = { viewModel.setFadeOutSeconds(seconds) },
                        )
                    }
                    HubDivider()
                    // Push notifications (10 Dec 2026, boss order):
                    // up to five local nudges a day, never after 11 PM.
                    SwitchRow(
                        title = "Notifications",
                        icon = Icons.Filled.Notifications,
                        subtitle = "Up to five nudges a day — new music, streaks, seasons " +
                            "and the odd reminder. Never more than five a day, and never after 11 PM.",
                        checked = notificationsEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) enableNotifications() else viewModel.setNotificationsEnabled(false)
                        },
                    )
                }
                    1 -> SettingsSection(title = "Wave") {
                    SwitchRow(
                        title = "Wave",
                        subtitle = "The full-screen swipe-through reel.",
                        checked = musicFlowEnabled,
                        onCheckedChange = { viewModel.setMusicFlowEnabled(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Autoplay",
                        subtitle = "Start playing as soon as Wave opens.",
                        checked = musicFlowAutoplay,
                        onCheckedChange = { viewModel.setMusicFlowAutoplay(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Auto-next",
                        subtitle = "Move to the next track automatically when one ends.",
                        checked = musicFlowAutoNext,
                        onCheckedChange = { viewModel.setMusicFlowAutoNext(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Animated background",
                        subtitle = "Slowly zoom the artwork behind each reel track.",
                        checked = musicFlowAnimatedBg,
                        onCheckedChange = { viewModel.setMusicFlowAnimatedBg(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Lyrics",
                        subtitle = "Show the synced lyrics inside the reel.",
                        checked = musicFlowLyrics,
                        onCheckedChange = { viewModel.setMusicFlowLyrics(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Cellular prefetch",
                        subtitle = "Warm up the next reel track's stream on mobile data. Wi-Fi always prefetches.",
                        checked = musicFlowCellularPrefetch,
                        onCheckedChange = { viewModel.setMusicFlowCellularPrefetch(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Hide recent",
                        subtitle = "Keep songs you played recently out of the reel.",
                        checked = musicFlowHideRecent,
                        onCheckedChange = { viewModel.setMusicFlowHideRecent(it) },
                    )
                }
                    2 -> SettingsSection(title = "Audio & downloads") {
                    SwitchRow(
                        title = "Show stream info",
                        icon = Icons.Filled.Info,
                        subtitle = "Show the stream under the seek bar in Now Playing",
                        checked = showCodec,
                        onCheckedChange = { viewModel.setShowCodec(it) },
                    )
                    HubDivider()
                    HubSubheader("Audio quality")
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
                    AudioQualityRow(
                        title = "Best available (up to ~256 kbps)",
                        // Integrations leftover (1 Dec 2026): the real
                        // YouTube-side outcome of the 320 kbps extension
                        // setting — every player is tried, the
                        // highest-bitrate stream served wins. Data saver
                        // does not lower it.
                        subtitle = "Checks every player; takes the highest-bitrate stream served",
                        selected = audioQuality == AudioQuality.BEST,
                        onClick = { viewModel.setAudioQuality(AudioQuality.BEST) },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "YouTube Music tops out around ~160 kbps Opus for " +
                            "free accounts — there is no lossless stream. " +
                            "Best available can reach ~256 kbps AAC where " +
                            "YouTube serves it; true 320 kbps and lossless " +
                            "need your own audio server — see Extensions " +
                            "under Integrations.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HubDivider()
                    // Stream source (Slice F, R-STREAM): which stream the
                    // resolver is allowed to take. Auto is the verified default.
                    HubSubheader("Stream source")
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
                    HubDivider()
                    // Downloads (Slice 2.3): a row into the Downloads
                    // screen for the queue + storage. The download
                    // keys themselves moved to Settings → Downloads
                    // (v1.1).
                    SettingsNavRow(
                        title = "Downloads",
                        icon = Icons.Filled.Download,
                        subtitle = "Offline songs, download queue and storage",
                        onClick = onDownloadsClick,
                    )
                    // The stream-cache size + alerts used to live here under
                    // Advanced (Stage 1, fix #1). They moved to the Storage
                    // section (fix/privacy-backup, Echo §9.11) — same keys,
                    // same behaviour, now where users look for them.
                }
                    3 -> SettingsSection(title = "Player & audio") {
                    // Quality ceilings (Echo #131/#132): a ceiling caps the
                    // bitrate the picker may take — it never raises quality,
                    // only lowers it. Lossless is no cap (the best YouTube
                    // serves is ~160 kbps Opus for free accounts).
                    Text(
                        "Audio quality on Wi-Fi",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "Highest quality allowed on Wi-Fi.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    listOf(
                        QualityCeiling.LOSSLESS to "Lossless (no cap)",
                        QualityCeiling.HIGH to "High · up to ~160 kbps",
                        QualityCeiling.MEDIUM to "Medium · up to ~128 kbps",
                        QualityCeiling.LOW to "Low · up to ~64 kbps",
                    ).forEach { (ceiling, label) ->
                        AudioQualityRow(
                            title = label,
                            subtitle = ceiling.dataPerHourLabel,
                            selected = wifiQualityCeiling == ceiling,
                            onClick = { viewModel.setWifiQualityCeiling(ceiling) },
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "Audio quality on mobile data",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "Highest quality allowed on mobile data.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    listOf(
                        QualityCeiling.LOSSLESS to "Lossless (no cap)",
                        QualityCeiling.HIGH to "High · up to ~160 kbps",
                        QualityCeiling.MEDIUM to "Medium · up to ~128 kbps",
                        QualityCeiling.LOW to "Low · up to ~64 kbps",
                    ).forEach { (ceiling, label) ->
                        AudioQualityRow(
                            title = label,
                            subtitle = ceiling.dataPerHourLabel,
                            selected = cellularQualityCeiling == ceiling,
                            onClick = { viewModel.setCellularQualityCeiling(ceiling) },
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Crossfade",
                        subtitle = "Fade the ending song out and the next one in " +
                            "instead of a hard cut. No sample overlap — one " +
                            "player, one fade.",
                        checked = crossfadeEnabled,
                        onCheckedChange = { viewModel.setCrossfadeEnabled(it) },
                    )
                    if (crossfadeEnabled || automixEnabled) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            "Crossfade duration",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            "How long the fade lasts.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        listOf(2, 3, 5, 8, 12).forEach { seconds ->
                            AudioQualityRow(
                                title = "$seconds seconds",
                                subtitle = if (seconds == 5) "Default" else "",
                                selected = crossfadeDurationSeconds == seconds,
                                onClick = { viewModel.setCrossfadeDurationSeconds(seconds) },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Gapless playback",
                        subtitle = "No silence between tracks. Off leaves a short gap.",
                        checked = crossfadeGapless,
                        onCheckedChange = { viewModel.setCrossfadeGapless(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "AutoMix",
                        subtitle = "Automatic crossfades with an auto-picked length.",
                        checked = automixEnabled,
                        onCheckedChange = { viewModel.setAutomixEnabled(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Remember shuffle & repeat",
                        subtitle = "Restore shuffle and repeat mode when the app restarts.",
                        checked = rememberShuffleRepeat,
                        onCheckedChange = { viewModel.setRememberShuffleRepeat(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Persistent shuffle",
                        subtitle = "Keep shuffle on when you start a different queue.",
                        checked = persistentShuffle,
                        onCheckedChange = { viewModel.setPersistentShuffle(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Audio normalisation",
                        subtitle = "Even out the volume between tracks.",
                        checked = audioNormalization,
                        onCheckedChange = { viewModel.setAudioNormalization(it) },
                    )
                    if (audioNormalization) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            "Loudness preset",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            "Target loudness for normalisation.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        listOf(
                            LoudnessPreset.QUIET to "Quiet (−600 mB)",
                            LoudnessPreset.NORMAL to "Normal (0 mB)",
                            LoudnessPreset.LOUD to "Loud (+300 mB)",
                            LoudnessPreset.AGGRESSIVE to "Aggressive (+700 mB)",
                        ).forEach { (preset, label) ->
                            AudioQualityRow(
                                title = label,
                                subtitle = if (preset == LoudnessPreset.NORMAL) "Default" else "",
                                selected = loudnessPreset == preset,
                                onClick = { viewModel.setLoudnessPreset(preset) },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Prefetch upcoming songs",
                        subtitle = "Load the next songs and videos ahead so they start instantly — audio, video and Flow.",
                        checked = preloadNext,
                        onCheckedChange = { viewModel.setPreloadNext(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "10-second seek buttons",
                        subtitle = "Rewind and forward 10 seconds in the player.",
                        checked = showSeekButtons,
                        onCheckedChange = { viewModel.setShowSeekButtons(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Auto-download on like",
                        subtitle = "Liking a song downloads it for offline listening.",
                        checked = autoDownloadOnLike,
                        onCheckedChange = { viewModel.setAutoDownloadOnLike(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Download with lyrics",
                        subtitle = "Save the lyrics next to each download as an .lrc file.",
                        checked = downloadWithMetadata,
                        onCheckedChange = { viewModel.setDownloadWithMetadata(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Skip to next on error",
                        subtitle = "When a song fails to play, jump to the next one. " +
                            "Off pauses on the failed song instead.",
                        checked = autoSkipOnError,
                        onCheckedChange = { viewModel.setAutoSkipOnError(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Shuffle playlist first",
                        subtitle = "Shuffle a playlist before it starts playing.",
                        checked = shufflePlaylistFirst,
                        onCheckedChange = { viewModel.setShufflePlaylistFirst(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Stop music on task clear",
                        subtitle = "Stop playback when the app is swiped away from recents.",
                        checked = stopOnTaskClear,
                        onCheckedChange = { viewModel.setStopOnTaskClear(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Pause on mute",
                        subtitle = "Pause automatically when the device is muted.",
                        checked = pauseOnMute,
                        onCheckedChange = { viewModel.setPauseOnMute(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Keep screen on",
                        subtitle = "Prevent the screen sleeping while the full player is open.",
                        checked = keepScreenOn,
                        onCheckedChange = { viewModel.setKeepScreenOn(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "History duration",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "How long listening history is kept.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    listOf(
                        HistoryRetention.DAYS_7 to "7 days",
                        HistoryRetention.DAYS_30 to "30 days",
                        HistoryRetention.DAYS_90 to "90 days",
                        HistoryRetention.DAYS_365 to "1 year",
                        HistoryRetention.FOREVER to "Forever",
                    ).forEach { (retention, label) ->
                        AudioQualityRow(
                            title = label,
                            subtitle = if (retention == HistoryRetention.DAYS_30) "Default" else "",
                            selected = historyRetention == retention,
                            onClick = { viewModel.setHistoryRetention(retention) },
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "AutoMix debug overlay",
                        subtitle = "Show AutoMix analysis info on the player.",
                        checked = automixDebugOverlay,
                        onCheckedChange = { viewModel.setAutomixDebugOverlay(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Audio offload",
                        subtitle = "Hand decoding to hardware for better battery. " +
                            "Turned off automatically while crossfade is on.",
                        checked = audioOffload,
                        onCheckedChange = { viewModel.setAudioOffload(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Bit-perfect USB-DAC output",
                        subtitle = if (usbDacConnected) {
                            "USB DAC connected: ${usbDacName ?: "USB audio device"}. " +
                                "All processing is bypassed while it plays. " +
                                "Note: the native USB driver bypass is not in " +
                                "this build — the Android mixer still sits " +
                                "between the app and the DAC."
                        } else {
                            "When a USB DAC is connected, bypass all processing " +
                                "for the cleanest signal. No DAC connected right now. " +
                                "Note: the native USB driver bypass is not in " +
                                "this build."
                        },
                        checked = usbDacBitPerfect,
                        onCheckedChange = { viewModel.setUsbDacBitPerfect(it) },
                    )
                    if (usbDacBitPerfect) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            "USB DAC volume mode",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            "How volume is handled on the DAC.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        AudioQualityRow(
                            title = "Pure bit-perfect",
                            subtitle = "App volume locked at 100% — DAC control only",
                            selected = usbDacVolumeMode == UsbDacVolumeMode.PURE_BIT_PERFECT,
                            onClick = {
                                viewModel.setUsbDacVolumeMode(UsbDacVolumeMode.PURE_BIT_PERFECT)
                            },
                        )
                        AudioQualityRow(
                            title = "Hardware",
                            subtitle = "Volume keys drive the device volume",
                            selected = usbDacVolumeMode == UsbDacVolumeMode.HARDWARE,
                            onClick = {
                                viewModel.setUsbDacVolumeMode(UsbDacVolumeMode.HARDWARE)
                            },
                        )
                        AudioQualityRow(
                            title = "Software",
                            subtitle = "In-player volume slider",
                            selected = usbDacVolumeMode == UsbDacVolumeMode.SOFTWARE,
                            onClick = {
                                viewModel.setUsbDacVolumeMode(UsbDacVolumeMode.SOFTWARE)
                            },
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "Preload limit",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "How many upcoming songs are preloaded.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    listOf(1, 3, 5, 10, 25).forEach { limit ->
                        AudioQualityRow(
                            title = "$limit song${if (limit == 1) "" else "s"}",
                            subtitle = if (limit == 5) "Default" else "",
                            selected = preloadLimit == limit,
                            onClick = { viewModel.setPreloadLimit(limit) },
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Preload lyrics",
                        subtitle = "Also cache lyrics for preloaded songs.",
                        checked = preloadLyrics,
                        onCheckedChange = { viewModel.setPreloadLyrics(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Seek taps add up",
                        subtitle = "Quick repeated 10-second taps keep adding " +
                            "instead of starting from the current position.",
                        checked = seekAddUp,
                        onCheckedChange = { viewModel.setSeekAddUp(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "No load-more on Repeat All",
                        subtitle = "Stop loading more songs when Repeat All is on.",
                        checked = disableLoadMoreRepeatAll,
                        onCheckedChange = { viewModel.setDisableLoadMoreRepeatAll(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Autoplay on car connect",
                        subtitle = "Resume the queue when Android Auto or car mode connects.",
                        checked = autoplayOnAutomotive,
                        onCheckedChange = { viewModel.setAutoplayOnAutomotive(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Audio-fallback toast",
                        subtitle = "Show a toast when playback falls back to a " +
                            "different stream source.",
                        checked = audioFallbackToast,
                        onCheckedChange = { viewModel.setAudioFallbackToast(it) },
                    )
                }
                    4 -> SettingsSection(title = "Player") {
                    // The Now Playing layout follows the active skin
                    // (user order, 30 Nov 2026) — the old "Player style"
                    // picker (Full-art / Material / Apple-style) is removed.
                    HubSubheader("Background")
                    Text(
                        "Artwork colours behind the player. The layout " +
                            "itself follows the active skin.",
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
                    HubDivider()
                    HubSubheader("Artwork size")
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
                    HubDivider()
                    SwitchRow(
                        title = "Hide thumbnail",
                        icon = Icons.Filled.HideImage,
                        subtitle = "Text and controls only — no artwork. Full-art still shows the artwork.",
                        checked = hideThumbnail,
                        onCheckedChange = { viewModel.setHideThumbnail(it) },
                    )
                    HubDivider()
                    SwitchRow(
                        title = "Crop artwork to fill",
                        icon = Icons.Filled.Crop,
                        subtitle = "Off fits the whole image inside the card.",
                        checked = cropArtwork,
                        onCheckedChange = { viewModel.setCropArtwork(it) },
                    )
                    HubDivider()
                    HubSubheader("Artwork corner radius")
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
                    HubDivider()
                    SwitchRow(
                        title = "Show volume slider",
                        icon = Icons.Filled.VolumeUp,
                        subtitle = "In-player volume. Apple-style never shows one.",
                        checked = showVolumeSlider,
                        onCheckedChange = { viewModel.setShowVolumeSlider(it) },
                    )
                }
                    5 -> SettingsSection(title = "Weather") {
                    SwitchRow(
                        title = "Weather overlay",
                        subtitle = "Show the real current temperature and condition over the player artwork. Uses your approximate IP location — no GPS, nothing is tracked.",
                        checked = weatherOverlay,
                        onCheckedChange = { viewModel.setWeatherOverlay(it) },
                    )
                    if (weatherOverlay) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = when (val state = weatherState) {
                                is WeatherState.Available ->
                                    "Now: ${state.data.temperatureCelsius.toInt()}°C · ${state.data.condition}" +
                                        (if (state.data.city.isNotBlank()) " · ${state.data.city}" else "") +
                                        " (${state.data.provider})"
                                is WeatherState.Unavailable -> state.reason
                                WeatherState.Loading -> "Fetching the weather…"
                                WeatherState.Idle -> "Weather will fetch when the player opens."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        // Optional OpenWeatherMap key (blank = Open-Meteo,
                        // which needs no key). Stored on-device only.
                        var apiKeyText by remember(weatherApiKey) {
                            mutableStateOf(weatherApiKey)
                        }
                        fun commitApiKey() {
                            viewModel.setWeatherApiKey(apiKeyText)
                            if (weatherOverlay) weatherViewModel.refreshNow()
                        }
                        OutlinedTextField(
                            value = apiKeyText,
                            onValueChange = { apiKeyText = it },
                            label = { Text("OpenWeatherMap API key (optional)") },
                            placeholder = { Text("Leave blank to use Open-Meteo (no key)") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { if (!it.hasFocus) commitApiKey() },
                        )
                        Text(
                            "Without a key the overlay uses Open-Meteo, which is free and needs no account. With your own OpenWeatherMap key it uses that instead.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                    6 -> SettingsSection(title = "Network") {
                    // Proxy (Slice F, R-PROXY): enable, type, host, port,
                    // username, password + "Test connection" (T17). Text fields
                    // commit when they lose focus, so typing does not write to
                    // DataStore on every keystroke.
                    SwitchRow(
                        title = "Use a proxy",
                        icon = Icons.Filled.VpnLock,
                        subtitle = "Route all Verieon traffic through a proxy. Leave off unless you know you need one.",
                        checked = proxySettings.enabled,
                        onCheckedChange = {
                            viewModel.setProxySettings(proxySettings.copy(enabled = it))
                        },
                    )
                    if (proxySettings.enabled) {
                        HubDivider()
                        HubSubheader("Proxy type")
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
                    HubDivider()
                    HubSubheader("IP version")
                    Text(
                        "Force IPv4 when a broken IPv6 network blocks playback, " +
                            "or leave on Auto.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    IpVersion.entries.forEach { version ->
                        AudioQualityRow(
                            title = when (version) {
                                IpVersion.AUTO -> "Auto"
                                IpVersion.IPV4 -> "IPv4 only"
                                IpVersion.IPV6 -> "IPv6 only"
                            },
                            subtitle = when (version) {
                                IpVersion.AUTO -> "The system default DNS behaviour"
                                IpVersion.IPV4 -> "Use IPv4 only"
                                IpVersion.IPV6 -> "Use IPv6 only"
                            },
                            selected = ipVersion == version,
                            onClick = { viewModel.setIpVersion(version) },
                        )
                    }
                    HubDivider()
                    SwitchRow(
                        title = "Remote client config",
                        icon = Icons.Filled.Sync,
                        subtitle = "Let Verieon fetch updated player settings when the apps break.",
                        checked = remoteClientConfigEnabled,
                        onCheckedChange = { viewModel.setRemoteClientConfigEnabled(it) },
                    )
                }
                    7 -> SettingsSection(title = "Integrations") {
                    SettingsNavRow(
                        title = "ListenBrainz",
                        subtitle = "Scrobble what you play to your ListenBrainz account",
                        onClick = onListenBrainzClick,
                    )
                    SettingsNavRow(
                        title = "Extensions",
                        subtitle = "Your own audio servers, and high-quality audio",
                        onClick = onExtensionsClick,
                    )
                }
                }
            }
        }
        }
    }
}

package com.mozammil.verieon.ui.settings

import android.provider.OpenableColumns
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DataSaverOn
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.HideImage
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Nightlight
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SpatialAudio
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.mozammil.verieon.data.lyrics.LyricsProviders
import com.mozammil.verieon.domain.lyrics.TranslationTone
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.BuildConfig
import com.mozammil.verieon.R
import com.mozammil.verieon.model.AppFont
import com.mozammil.verieon.model.AppIcon
import com.mozammil.verieon.model.ArtworkCornerRadius
import com.mozammil.verieon.model.ArtworkSize
import com.mozammil.verieon.model.AudioQuality
import com.mozammil.verieon.model.DefaultLibraryChip
import com.mozammil.verieon.model.DefaultOpenTab
import com.mozammil.verieon.model.HistoryRetention
import com.mozammil.verieon.model.CanvasStyle
import com.mozammil.verieon.domain.platform.WeatherState
import com.mozammil.verieon.domain.platform.WeatherViewModel
import com.mozammil.verieon.ui.platform.widget.PlayerWidgetProvider
import com.mozammil.verieon.model.IpVersion
import com.mozammil.verieon.model.LiquidGlassIntensity
import com.mozammil.verieon.model.LoudnessPreset
import com.mozammil.verieon.model.HapticIntensity
import com.mozammil.verieon.model.LyricsAnimationStyle
import com.mozammil.verieon.model.LyricsPosition
import com.mozammil.verieon.model.PlayerBackground
import com.mozammil.verieon.model.PlayerButtonsStyle
import com.mozammil.verieon.model.PlayerSliderStyle
import com.mozammil.verieon.model.PlayerStyle
import com.mozammil.verieon.model.ProxyType
import com.mozammil.verieon.model.QualityCeiling
import com.mozammil.verieon.model.StreamSource
import com.mozammil.verieon.model.ThemeMode
import com.mozammil.verieon.ui.appearance.CustomFontStore
import com.mozammil.verieon.ui.appearance.displaySubtitle
import com.mozammil.verieon.ui.appearance.displayTitle
import com.mozammil.verieon.ui.appearance.previewRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import com.mozammil.verieon.model.UsbDacVolumeMode
import com.mozammil.verieon.ui.aurora.AuroraScreenBackground
import com.mozammil.verieon.ui.aurora.AuroraTokens
import com.mozammil.verieon.ui.aurora.auroraGlass
import com.mozammil.verieon.ui.avatar.Avatar
import com.mozammil.verieon.ui.avatar.AvatarPickerDialog
import com.mozammil.verieon.ui.avatar.AvatarView
import com.mozammil.verieon.ui.cassette.CassetteSettingsDeck
import com.mozammil.verieon.ui.cassette.CassetteSettingsResultRow
import com.mozammil.verieon.ui.cassette.CassetteTokens
import com.mozammil.verieon.ui.haptics.LocalVerieonHaptics
import com.mozammil.verieon.ui.haptics.rememberVerieonHaptics
import com.mozammil.verieon.ui.concert.ConcertSettingsResultRow
import com.mozammil.verieon.ui.concert.ConcertSettingsStage
import com.mozammil.verieon.ui.concert.ConcertTokens
import com.mozammil.verieon.ui.cleanlight.CleanLightSettingsList
import com.mozammil.verieon.ui.cleanlight.CleanLightSettingsResultRow
import com.mozammil.verieon.ui.cleanlight.CleanLightTokens
import com.mozammil.verieon.ui.deck.DeckSettingsDeck
import com.mozammil.verieon.ui.deck.DeckSettingsResultRow
import com.mozammil.verieon.ui.deck.DeckTokens
import com.mozammil.verieon.ui.neon.NeonSettingsCircuits
import com.mozammil.verieon.ui.neon.NeonSettingsResultRow
import com.mozammil.verieon.ui.neon.NeonTokens
import com.mozammil.verieon.ui.frost.FrostSettingsDeck
import com.mozammil.verieon.ui.frost.FrostSettingsResultRow
import com.mozammil.verieon.ui.frost.FrostTokens
import com.mozammil.verieon.ui.orbit.OrbitSettingsPlanets
import com.mozammil.verieon.ui.orbit.OrbitTokens
import com.mozammil.verieon.ui.waveform.WaveformSettingsResultRow
import com.mozammil.verieon.ui.waveform.WaveformSettingsSections
import com.mozammil.verieon.ui.waveform.WaveformTokens
import com.mozammil.verieon.ui.player.MiniPlayerStyle
import com.mozammil.verieon.ui.skin.LocalSkin
import com.mozammil.verieon.ui.skin.Skin
import com.mozammil.verieon.ui.vinyl.VinylSettingsDeck
import com.mozammil.verieon.ui.vinyl.VinylSettingsResultRow
import com.mozammil.verieon.ui.vinyl.VinylTokens
import com.mozammil.verieon.ui.skin.SkinPreviews.SkinPreviewHost
import com.mozammil.verieon.ui.skin.SkinRegistry
import com.mozammil.verieon.ui.theme.AccentOptions
import com.mozammil.verieon.ui.theme.DesignTokens
import com.mozammil.verieon.ui.theme.DisplayFont
import kotlinx.coroutines.delay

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
    privacyBackupViewModel: PrivacyBackupViewModel = hiltViewModel(),
    weatherViewModel: WeatherViewModel = hiltViewModel(),
    onDiagnosticsClick: () -> Unit = {},
    onUpdatesClick: () -> Unit = {},
    onAboutClick: () -> Unit = {},
    onListenTogetherClick: () -> Unit = {},
    onEchoConnectClick: () -> Unit = {},
    onListenTogetherSettingsClick: () -> Unit = {},
    onAdminClick: () -> Unit = {},
    onDownloadsClick: () -> Unit = {},
    onAccountClick: () -> Unit = {},
    onAiHubClick: () -> Unit = {},
    onListeningSummaryClick: () -> Unit = {},
    onWrappedClick: () -> Unit = {},
    onListenBrainzClick: () -> Unit = {},
    onExtensionsClick: () -> Unit = {},
    onDiscoverClick: () -> Unit = {},
    onAmbientClick: () -> Unit = {},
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
    // Pause-history toggles moved into PrivacyRows (fix/privacy-backup);
    // they read the same SettingsViewModel flows directly.
    val showCodec by viewModel.showCodec.collectAsState()
    val liquidGlass by viewModel.liquidGlass.collectAsState()
    val liquidGlassIntensity by viewModel.liquidGlassIntensity.collectAsState()
    val liquidGlassTintFromArtwork by viewModel.liquidGlassTintFromArtwork.collectAsState()
    val playerBackground by viewModel.playerBackground.collectAsState()
    val artworkSize by viewModel.artworkSize.collectAsState()
    val hideThumbnail by viewModel.hideThumbnail.collectAsState()
    val cropArtwork by viewModel.cropArtwork.collectAsState()
    val artworkCornerRadius by viewModel.artworkCornerRadius.collectAsState()
    val showVolumeSlider by viewModel.showVolumeSlider.collectAsState()
    // Appearance core (Echo §9.5, Dec 2026).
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
    val lyricsTranslation by viewModel.lyricsTranslation.collectAsState()
    val lyricsTextSize by viewModel.lyricsTextSize.collectAsState()
    val lyricsAutoScroll by viewModel.lyricsAutoScroll.collectAsState()
    val lyricsTapToSeek by viewModel.lyricsTapToSeek.collectAsState()
    val translationTone by viewModel.translationTone.collectAsState()
    val translationDisclosureShown by viewModel.translationDisclosureShown.collectAsState()
    val lyricsProvidersEnabled by viewModel.lyricsProvidersEnabled.collectAsState()
    val lyricsProviderOrder by viewModel.lyricsProviderOrder.collectAsState()
    val lyricsFetchFaster by viewModel.lyricsFetchFaster.collectAsState()
    val betterLyricsApiKey by viewModel.betterLyricsApiKey.collectAsState()
    val romanizationSettings by viewModel.romanizationSettings.collectAsState()

    // fix/features-platform — Platform section state.
    val canvasAnimation by viewModel.canvasAnimation.collectAsState()
    val canvasStyle by viewModel.canvasStyle.collectAsState()
    val weatherOverlay by viewModel.weatherOverlay.collectAsState()
    val weatherApiKey by viewModel.weatherApiKey.collectAsState()
    val dynamicIsland by viewModel.dynamicIsland.collectAsState()
    val weatherState by weatherViewModel.state.collectAsState()
    val settingsContext = LocalContext.current
    // Appearance secondary settings (Echo §9.5.5–§9.5.7, §9.5.9).
    val autoVisibility by viewModel.autoPlaylistVisibility.collectAsState()
    val lyricsDisplay by viewModel.lyricsDisplay.collectAsState()
    val hapticSettings by viewModel.hapticSettings.collectAsState()
    val ambientSettings by viewModel.ambientSettings.collectAsState()
    // Haptics engine for this screen: every SwitchRow tick goes
    // through it (Echo #103 click haptics, gated by the settings).
    val haptics = rememberVerieonHaptics(hapticSettings)

    // Redesign Stage 1 — skin + Advanced settings.
    val currentSkin by viewModel.skin.collectAsState()
    val eqEnabled by viewModel.eqEnabled.collectAsState()
    val nightMode by viewModel.nightMode.collectAsState()
    val skipSilence by viewModel.skipSilence.collectAsState()
    val persistentQueue by viewModel.persistentQueue.collectAsState()
    val smartQueueEnabled by viewModel.smartQueueEnabled.collectAsState()
    val miniPlayerStyle by viewModel.miniPlayerStyle.collectAsState()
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

    // Player & Audio (fix/player-audio, Echo §9.6 #130–178).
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
    // The stream-cache size + alerts moved to the Storage section
    // (fix/privacy-backup) and are read by PrivacyBackupViewModel.
    val remoteClientConfigEnabled by viewModel.remoteClientConfigEnabled.collectAsState()
    val ipVersion by viewModel.ipVersion.collectAsState()
    // Update-available badge (#287): persisted last-check outcome.
    val updateAvailable by viewModel.updateAvailable.collectAsState()
    val updateAvailableVersion by viewModel.updateAvailableVersion.collectAsState()

    // Mini-player style picker dialog (1 Dec 2026): "Skin default"
    // follows the current skin; any other row pins that style for
    // every skin. The choice applies immediately via MainViewModel.
    var showMiniPlayerStylePicker by remember { mutableStateOf(false) }
    // Account system (fix/account-system, Echo §9.2): the signed-in
    // account summary shown in the hub's first section.
    val accountSummary by viewModel.accountSummary.collectAsState()

    // First translation enable shows the disclosure (Rule 0.5).
    var showTranslationDisclosure by remember { mutableStateOf(false) }

    // Choosable avatar (organisation pass, 30 Nov 2026): the same
    // picker as the first-run popup, opened from the Profile row.
    val avatarId by viewModel.avatarId.collectAsState()
    val userName by viewModel.userName.collectAsState()
    var showAvatarPicker by remember { mutableStateOf(false) }

    // Appearance core — custom font import (Echo §9.5.2 #44, Dec
    // 2026): pick a .ttf/.otf file; it is copied into private
    // storage and validated before it becomes the app font. A bad
    // file shows an error and keeps the current font.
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

    // Redesign Stage 1, fix #1 — registry-backed search + the
    // Simple / Advanced split (ARCHITECTURE.md §9). Simple is the
    // default: the essentials. Advanced adds the Network section
    // plus the extra real settings inside Playback / Audio.
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var advanced by rememberSaveable { mutableStateOf(false) }
    // Search-result jump: tapping a result clears the query, flips
    // to Advanced when the setting lives there, then scrolls to
    // its section and highlights it in the accent colour.
    val scrollState = rememberScrollState()
    val sectionOffsets = remember { mutableStateMapOf<String, Int>() }
    var highlightedSection by remember { mutableStateOf<String?>(null) }
    var jumpTarget by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(jumpTarget) {
        val target = jumpTarget ?: return@LaunchedEffect
        // One frame for the sections to re-render after the query
        // clears, then scroll to the measured section offset.
        delay(120)
        scrollState.animateScrollTo(sectionOffsets[target] ?: 0)
        highlightedSection = target
        jumpTarget = null
    }
    // The jump highlight is a momentary marker, not a permanent
    // border — it clears itself after a few seconds.
    LaunchedEffect(highlightedSection) {
        if (highlightedSection != null) {
            delay(4000)
            highlightedSection = null
        }
    }

    // Redesign Stage 2, Aurora: the whole screen sits on the living
    // aurora. Settings content is unchanged.
    // Stage 3: Orbit adds the planet grid; Deck adds the section
    // deck; both sit above the full sections and jump to them.
    // Stage 4: Clean Light adds the clean section list; Frost adds
    // the frosted section deck.
    // Organisation pass (30 Nov 2026): the wash used to fade to
    // transparent at 0.35 of the height, so everything below the
    // fold sat on the flat theme background and Settings looked
    // skin-less once scrolled. The wash now runs the FULL height —
    // accent at the top, a low tint at the bottom, never fully
    // transparent — so the whole screen carries the active skin.
    val isAurora = LocalSkin.current.key == "aurora"
    val isOrbit = LocalSkin.current.key == "orbit"
    val isDeck = LocalSkin.current.key == "deck"
    val isVinyl = LocalSkin.current.key == "vinyl_flow"
    val isCassette = LocalSkin.current.key == "retro_cassette"
    val isConcert = LocalSkin.current.key == "concert_stage"
    val isNeon = LocalSkin.current.key == "neon_grid"
    val isWaveform = LocalSkin.current.key == "waveform_live"
    val isCleanLight = LocalSkin.current.key == "clean_light"
    val isFrost = LocalSkin.current.key == "frost"
    // The whole screen runs under the haptics provider, so every
    // SwitchRow tick goes through the haptics settings.
    CompositionLocalProvider(LocalVerieonHaptics provides haptics) {
    Box(modifier = modifier.fillMaxSize()) {
        if (isAurora) AuroraScreenBackground()
        if (isOrbit) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to OrbitTokens.Violet.copy(alpha = 0.14f),
                            1f to OrbitTokens.Violet.copy(alpha = 0.05f),
                        ),
                    ),
            )
        }
        if (isDeck) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to DeckTokens.Gold.copy(alpha = 0.08f),
                            1f to DeckTokens.Gold.copy(alpha = 0.03f),
                        ),
                    ),
            )
        }
        if (isVinyl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to VinylTokens.Amber.copy(alpha = 0.10f),
                            1f to VinylTokens.Amber.copy(alpha = 0.04f),
                        ),
                    ),
            )
        }
        if (isCassette) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to CassetteTokens.Orange.copy(alpha = 0.10f),
                            1f to CassetteTokens.Orange.copy(alpha = 0.04f),
                        ),
                    ),
            )
        }
        if (isConcert) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to ConcertTokens.Red.copy(alpha = 0.12f),
                            1f to ConcertTokens.Red.copy(alpha = 0.04f),
                        ),
                    ),
            )
        }
        if (isNeon) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to NeonTokens.Cyan.copy(alpha = 0.10f),
                            1f to NeonTokens.Cyan.copy(alpha = 0.04f),
                        ),
                    ),
            )
        }
        if (isWaveform) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to WaveformTokens.Green.copy(alpha = 0.10f),
                            1f to WaveformTokens.Green.copy(alpha = 0.04f),
                        ),
                    ),
            )
        }
        if (isCleanLight) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to CleanLightTokens.Accent.copy(alpha = 0.10f),
                            1f to CleanLightTokens.Accent.copy(alpha = 0.04f),
                        ),
                    ),
            )
        }
        if (isFrost) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to FrostTokens.Ice.copy(alpha = 0.12f),
                            1f to FrostTokens.Ice.copy(alpha = 0.04f),
                        ),
                    ),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = DesignTokens.ScreenPadding, vertical = 16.dp),
        // Design token (Stage 1, fix #5): 24 dp between sections —
        // each card reads as its own group, not one continuous wall.
        verticalArrangement = Arrangement.spacedBy(DesignTokens.SectionGap),
    ) {
        Text(text = "Settings", style = MaterialTheme.typography.titleLarge)

        // Registry-backed search (Stage 1, fix #1): searches every
        // shipped setting in both views; tapping a result jumps to
        // its section and highlights it.
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search settings") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = !advanced,
                onClick = { advanced = false },
                label = { Text("Simple (${SettingsRegistry.simpleEntries.size})") },
            )
            FilterChip(
                selected = advanced,
                onClick = { advanced = true },
                label = { Text("Advanced (${SettingsRegistry.all.size})") },
            )
        }
        Text(
            if (advanced) {
                "All ${SettingsRegistry.all.size} settings — including network and advanced playback."
            } else {
                "The essentials. Advanced reveals every setting."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // Stage 3: Orbit's five planets and Deck's section deck sit
        // above the full sections; tapping one jumps to that section
        // with the gold highlight. Stage 4: Clean Light's section
        // list and Frost's frosted deck do the same. Stage 4:
        // Neon's circuits, Waveform's sections and Concert's
        // stage bill do the same.
        if (searchQuery.isBlank() && isOrbit) {
            OrbitSettingsPlanets(
                onJumpToSection = { jumpTarget = it },
            )
        }
        if (searchQuery.isBlank() && isDeck) {
            DeckSettingsDeck(
                onJumpToSection = { jumpTarget = it },
            )
        }
        if (searchQuery.isBlank() && isVinyl) {
            VinylSettingsDeck(
                onJumpToSection = { jumpTarget = it },
            )
        }
        if (searchQuery.isBlank() && isCassette) {
            CassetteSettingsDeck(
                onJumpToSection = { jumpTarget = it },
            )
        }
        if (searchQuery.isBlank() && isConcert) {
            ConcertSettingsStage(
                onJumpToSection = { jumpTarget = it },
            )
        }
        if (searchQuery.isBlank() && isNeon) {
            NeonSettingsCircuits(
                onJumpToSection = { jumpTarget = it },
            )
        }
        if (searchQuery.isBlank() && isWaveform) {
            WaveformSettingsSections(
                onJumpToSection = { jumpTarget = it },
            )
        }
        if (searchQuery.isBlank() && isCleanLight) {
            CleanLightSettingsList(
                onJumpToSection = { jumpTarget = it },
            )
        }
        if (searchQuery.isBlank() && isFrost) {
            FrostSettingsDeck(
                onJumpToSection = { jumpTarget = it },
            )
        }

        if (searchQuery.isBlank()) {
        // Account (fix/account-system, Echo §9.2 — first hub entry,
        // Echo's own hub order): sign-in state + the way in.
        SettingsSection(
            title = "Account",
            highlighted = highlightedSection == "Account",
            modifier = Modifier.onGloballyPositioned {
                sectionOffsets["Account"] = it.positionInParent().y.toInt()
            },
        ) {
            SettingsNavRow(
                title = "Account",
                subtitle = accountSummary,
                onClick = onAccountClick,
            )
        }

        // Profile (organisation pass, 30 Nov 2026): the choosable
        // avatar — the face shown in the bottom navigation. Tapping
        // the row opens the same picker as the first-run popup.
        SettingsSection(
            title = "Profile",
            highlighted = highlightedSection == "Profile",
            modifier = Modifier.onGloballyPositioned {
                sectionOffsets["Profile"] = it.positionInParent().y.toInt()
            },
        ) {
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

        // Integrations hub (1 Dec 2026): the Account screen —
        // YouTube Music sync, Spotify connect, Last.fm. Echo's
        // Account screen, grouped the same way (§9.2).
        SettingsSection(
            title = "Account",
            highlighted = highlightedSection == "Account",
            modifier = Modifier.onGloballyPositioned {
                sectionOffsets["Account"] = it.positionInParent().y.toInt()
            },
        ) {
            SettingsNavRow(
                title = "Account",
                subtitle = "YouTube Music sync · Spotify · Last.fm",
                onClick = onAccountClick,
            )
        }

        SettingsSection(
            title = "Playback",
            highlighted = highlightedSection == "Playback",
            modifier = Modifier.onGloballyPositioned {
                sectionOffsets["Playback"] = it.positionInParent().y.toInt()
            },
        ) {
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
            // Mini-player style (1 Dec 2026): opens the picker
            // dialog — Skin default follows the current skin, or pin
            // one style for every skin. Applies immediately.
            SettingsNavRow(
                title = "Mini player style",
                subtitle = MiniPlayerStyle.displayName(miniPlayerStyle) +
                    " — tap to change the mini-player design",
                onClick = { showMiniPlayerStylePicker = true },
            )
            // Advanced playback (Stage 1, fix #1): real
            // PreferencesStore keys that had behaviour but no
            // Settings UI. Each one is wired to the feature it
            // controls — no dead switches.
            if (advanced) {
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
            }
        }

        // Music Flow (Dec 2026, Echo §9.7): the swipe reel's
        // settings. The master switch hides the reel everywhere
        // (player tab + App sheet) when off. The two data/history
        // rows are Advanced, like the other Advanced playback rows.
        SettingsSection(
            title = "Music Flow",
            highlighted = highlightedSection == "Music Flow",
            modifier = Modifier.onGloballyPositioned {
                sectionOffsets["Music Flow"] = it.positionInParent().y.toInt()
            },
        ) {
            SwitchRow(
                title = "Music Flow",
                subtitle = "The full-screen swipe-through reel.",
                checked = musicFlowEnabled,
                onCheckedChange = { viewModel.setMusicFlowEnabled(it) },
            )
            Spacer(modifier = Modifier.height(16.dp))
            SwitchRow(
                title = "Autoplay",
                subtitle = "Start playing as soon as Music Flow opens.",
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
            if (advanced) {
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
        }

        SettingsSection(
            title = "Audio & downloads",
            highlighted = highlightedSection == "Audio & downloads",
            modifier = Modifier.onGloballyPositioned {
                sectionOffsets["Audio & downloads"] = it.positionInParent().y.toInt()
            },
        ) {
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
            // Downloads (Slice 2.3): the two §9.1 download keys, plus a
            // row into the Downloads screen for the queue + storage.
            SettingsNavRow(
                title = "Downloads",
                icon = Icons.Filled.Download,
                subtitle = "Offline songs, download queue and storage",
                onClick = onDownloadsClick,
            )
            HubDivider()
            SwitchRow(
                title = "Download on Wi-Fi only",
                icon = Icons.Filled.Wifi,
                subtitle = "Downloads wait for Wi-Fi instead of using mobile data.",
                checked = downloadOnWifiOnly,
                onCheckedChange = { viewModel.setDownloadOnWifiOnly(it) },
            )
            HubDivider()
            SwitchRow(
                title = "Smart downloads",
                icon = Icons.Filled.DownloadDone,
                subtitle = "Songs you finish 3+ times download themselves on Wi-Fi.",
                checked = smartDownloads,
                onCheckedChange = { viewModel.setSmartDownloads(it) },
            )
            // The stream-cache size + alerts used to live here under
            // Advanced (Stage 1, fix #1). They moved to the Storage
            // section (fix/privacy-backup, Echo §9.11) — same keys,
            // same behaviour, now where users look for them.
        }

        SettingsSection(
            title = "Player & audio",
            highlighted = highlightedSection == "Player & audio",
            modifier = Modifier.onGloballyPositioned {
                sectionOffsets["Player & audio"] = it.positionInParent().y.toInt()
            },
        ) {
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
                subtitle = "DJ-style crossfades with an auto-picked length. " +
                    "Beat-matched mixing is not available in this build, " +
                    "so it falls back to the regular crossfade.",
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
                title = "Preload next song",
                subtitle = "Cache the next tracks so they start instantly.",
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
            if (advanced) {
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
                        subtitle = if (limit == 10) "Default" else "",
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
        }

        SettingsSection(
            title = "Player",
            highlighted = highlightedSection == "Player",
            modifier = Modifier.onGloballyPositioned {
                sectionOffsets["Player"] = it.positionInParent().y.toInt()
            },
        ) {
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

        SettingsSection(
            title = "Lyrics",
            highlighted = highlightedSection == "Lyrics",
            modifier = Modifier.onGloballyPositioned {
                sectionOffsets["Lyrics"] = it.positionInParent().y.toInt()
            },
        ) {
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
            SwitchRow(
                title = "Auto-scroll lyrics",
                icon = Icons.Filled.Lyrics,
                subtitle = "Follow the song — the active line stays in view.",
                checked = lyricsAutoScroll,
                onCheckedChange = { viewModel.setLyricsAutoScroll(it) },
            )
            HubDivider()
            SwitchRow(
                title = "Tap a line to seek",
                icon = Icons.Filled.TouchApp,
                subtitle = "Tap any synced line to jump to that part of the song.",
                checked = lyricsTapToSeek,
                onCheckedChange = { viewModel.setLyricsTapToSeek(it) },
            )
            HubDivider()
            HubSubheader("Lyrics text size")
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
            HubDivider()
            SwitchRow(
                title = "Translate lyrics",
                icon = Icons.Filled.Translate,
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
                HubDivider()
                HubSubheader("Translation tone")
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
            Spacer(modifier = Modifier.height(16.dp))
            // Lyrics providers (Echo §9.9 #228–237): the fetch chain.
            // Each toggle really enables/disables that provider; the
            // ↑ ↓ buttons reorder the chain and the fetch honours
            // the new order on the next song.
            Text(
                "Lyrics providers",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                "Tried in order — the first provider with lyrics wins. " +
                    "Turn one off to skip it entirely.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            lyricsProviderOrder.forEachIndexed { index, providerId ->
                val info = LyricsProviders.info(providerId) ?: return@forEachIndexed
                val enabled = lyricsProvidersEnabled[providerId] ?: info.defaultEnabled
                ProviderOrderRow(
                    title = info.displayName,
                    subtitle = info.note,
                    checked = enabled,
                    onCheckedChange = { viewModel.setLyricsProviderEnabled(providerId, it) },
                    canMoveUp = index > 0,
                    canMoveDown = index < lyricsProviderOrder.lastIndex,
                    onMoveUp = { viewModel.moveLyricsProvider(providerId, -1) },
                    onMoveDown = { viewModel.moveLyricsProvider(providerId, 1) },
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            Spacer(modifier = Modifier.height(8.dp))
            SwitchRow(
                title = "Fetch faster lyrics",
                subtitle = "Ask all providers at once and take whichever " +
                    "answers first, ignoring the order above.",
                checked = lyricsFetchFaster,
                onCheckedChange = { viewModel.setLyricsFetchFaster(it) },
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "BetterLyrics API key (optional)",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                "Only needed when BetterLyrics has no cached copy of a " +
                    "song — cached lyrics need no key. Stored on this phone only.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            // Local state, committed on focus loss (proxy pattern) —
            // no DataStore write per keystroke.
            var apiKey by remember(betterLyricsApiKey) {
                mutableStateOf(betterLyricsApiKey)
            }
            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text("BetterLyrics API key") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged {
                        if (!it.hasFocus) viewModel.setBetterLyricsApiKey(apiKey.trim())
                    },
            )
            Spacer(modifier = Modifier.height(16.dp))
            // Romanization (Echo §9.9 #100 + #238–251).
            Text(
                "Romanization",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                "Show non-Latin lyrics in Latin letters. Done on this " +
                    "phone, nothing is sent anywhere.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            SwitchRow(
                title = "Romanize lyrics",
                subtitle = "Master switch — romanization only shows when this is on.",
                checked = romanizationSettings.masterEnabled,
                onCheckedChange = { viewModel.setRomanizeMaster(it) },
            )
            Spacer(modifier = Modifier.height(8.dp))
            listOf(
                "japanese" to "Japanese",
                "korean" to "Korean",
                "chinese" to "Chinese",
                "hindi" to "Hindi",
                "punjabi" to "Punjabi",
                "russian" to "Russian",
                "ukrainian" to "Ukrainian",
                "serbian" to "Serbian",
                "bulgarian" to "Bulgarian",
                "belarusian" to "Belarusian",
                "kyrgyz" to "Kyrgyz",
                "macedonian" to "Macedonian",
            ).forEach { (key, label) ->
                val enabled = when (key) {
                    "japanese" -> romanizationSettings.japanese
                    "korean" -> romanizationSettings.korean
                    "chinese" -> romanizationSettings.chinese
                    "hindi" -> romanizationSettings.hindi
                    "punjabi" -> romanizationSettings.punjabi
                    "russian" -> romanizationSettings.russian
                    "ukrainian" -> romanizationSettings.ukrainian
                    "serbian" -> romanizationSettings.serbian
                    "bulgarian" -> romanizationSettings.bulgarian
                    "belarusian" -> romanizationSettings.belarusian
                    "kyrgyz" -> romanizationSettings.kyrgyz
                    else -> romanizationSettings.macedonian
                }
                SwitchRow(
                    title = "Romanize: $label",
                    subtitle = "Romanize $label lyrics when the master switch is on.",
                    checked = enabled,
                    onCheckedChange = { viewModel.setRomanizeLanguage(key, it) },
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            SwitchRow(
                title = "Romanize as main",
                subtitle = "Show the romanized lyrics as the main text, " +
                    "with the original script underneath.",
                checked = romanizationSettings.asMain,
                onCheckedChange = { viewModel.setRomanizeAsMain(it) },
            )
            Spacer(modifier = Modifier.height(16.dp))
            SwitchRow(
                title = "Romanize Cyrillic by line",
                subtitle = "Transliterate each Cyrillic line on its own " +
                    "instead of the whole block at once.",
                checked = romanizationSettings.cyrillicByLine,
                onCheckedChange = { viewModel.setRomanizeCyrillicByLine(it) },
            )
        }

        SettingsSection(
            title = "AI & stats",
            highlighted = highlightedSection == "AI & stats",
            modifier = Modifier.onGloballyPositioned {
                sectionOffsets["AI & stats"] = it.positionInParent().y.toInt()
            },
        ) {
            // AI Hub track (Echo REA §9.4 / §9.16): the AI Hub plus
            // the two stats screens live here, next to Lyrics —
            // the feature they power.
            SettingsNavRow(
                title = "AI Hub",
                subtitle = "AI-powered lyrics and translations",
                onClick = onAiHubClick,
            )
            SettingsNavRow(
                title = "Listening Summary",
                subtitle = "View your music listening stats",
                onClick = onListeningSummaryClick,
            )
            SettingsNavRow(
                title = "Verieon Wrapped",
                subtitle = "Your year in sound & personal music recap",
                onClick = onWrappedClick,
            )
        }

        SettingsSection(
            title = "Appearance",
            highlighted = highlightedSection == "Appearance",
            modifier = Modifier.onGloballyPositioned {
                sectionOffsets["Appearance"] = it.positionInParent().y.toInt()
            },
        ) {
            // Skin switcher (redesign Stage 1, real previews in
            // Stage 2b): all ten skins, each with a name, one line,
            // and a real miniature preview. Tapping one applies it immediately across Home /
            // Player / Search / Library / Settings and persists it.
            HubSubheader("Skin")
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
            // Ambient Mode is retired (30 Nov 2026): the player's
            // colours always follow the playing song's album art.
            HubDivider()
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
            HubDivider()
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

        // Platform (fix/features-platform, 1 Dec 2026 — Echo §1.5/§1.6
        // parity): canvas animations, weather overlay, Dynamic
        // Island, home-screen widgets, Android Auto. Every row here
        // is real behaviour — no dead switches.
        SettingsSection(
            title = "Platform",
            highlighted = highlightedSection == "Platform",
            modifier = Modifier.onGloballyPositioned {
                sectionOffsets["Platform"] = it.positionInParent().y.toInt()
            },
        ) {
            SwitchRow(
                title = "Canvas animation",
                subtitle = "Animated waves, orbs or bars over the player while a song plays — settles when paused. Follows the song's colours, not the waveform.",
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
                    title = "Waves",
                    subtitle = "Flowing sine waves, top and bottom",
                    selected = canvasStyle == CanvasStyle.WAVES,
                    onClick = { viewModel.setCanvasStyle(CanvasStyle.WAVES) },
                )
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
            }
            Spacer(modifier = Modifier.height(16.dp))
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
            Spacer(modifier = Modifier.height(16.dp))
            SwitchRow(
                title = "Dynamic Island",
                subtitle = "Show the now-playing pill at the top of the screen instead of the mini-player at the bottom. Same song, same controls — only the pill moves.",
                checked = dynamicIsland,
                onCheckedChange = { viewModel.setDynamicIsland(it) },
            )
            Spacer(modifier = Modifier.height(16.dp))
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
                    },
                    selected = ambientSettings.lyricsAnimation == style,
                    onClick = { viewModel.setAmbientLyricsAnimation(style) },
                )
            }
        }

        SettingsSection(
            title = "Haptics",
            highlighted = highlightedSection == "Haptics",
            modifier = Modifier.onGloballyPositioned {
                sectionOffsets["Haptics"] = it.positionInParent().y.toInt()
            },
        ) {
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

        SettingsSection(
            title = "Privacy",
            highlighted = highlightedSection == "Privacy",
            modifier = Modifier.onGloballyPositioned {
                sectionOffsets["Privacy"] = it.positionInParent().y.toInt()
            },
        ) {
            // Echo §9.10 (fix/privacy-backup): pause toggles (already
            // here) + real clears + screenshot blocking. No podcast
            // toggle — Verieon has no podcasts, so it would be fake.
            PrivacyRows(viewModel, privacyBackupViewModel)
        }

        SettingsSection(
            title = "Storage",
            highlighted = highlightedSection == "Storage",
            modifier = Modifier.onGloballyPositioned {
                sectionOffsets["Storage"] = it.positionInParent().y.toInt()
            },
        ) {
            // Echo §9.11 (fix/privacy-backup): live sizes, both cache
            // caps (+ the size warning), all three clears, downloaded
            // songs, export directory. The stream-cache cap + alerts
            // moved here from Audio & downloads — same keys.
            StorageRows(privacyBackupViewModel, onDownloadsClick)
        }

        SettingsSection(
            title = "Backup & Restore",
            highlighted = highlightedSection == "Backup & Restore",
            modifier = Modifier.onGloballyPositioned {
                sectionOffsets["Backup & Restore"] = it.positionInParent().y.toInt()
            },
        ) {
            // Echo §9.12 (fix/privacy-backup): local backup + restore,
            // Spotify import, file import, Google Drive backup.
            BackupRestoreRows(privacyBackupViewModel)
        }

        // Network is Advanced-only (Stage 1, fix #1): proxy, IP
        // version and remote config are power-user settings.
        if (advanced) {
        SettingsSection(
            title = "Network",
            highlighted = highlightedSection == "Network",
            modifier = Modifier.onGloballyPositioned {
                sectionOffsets["Network"] = it.positionInParent().y.toInt()
            },
        ) {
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
        }

        // Integrations leftover (1 Dec 2026): ListenBrainz
        // scrobbling + Extensions (custom audio servers,
        // high-quality audio). The two screens hold the settings;
        // these rows just navigate to them.
        SettingsSection(
            title = "Integrations",
            highlighted = highlightedSection == "Integrations",
            modifier = Modifier.onGloballyPositioned {
                sectionOffsets["Integrations"] = it.positionInParent().y.toInt()
            },
        ) {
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

        SettingsSection(
            title = "Support",
            highlighted = highlightedSection == "Support",
            modifier = Modifier.onGloballyPositioned {
                sectionOffsets["Support"] = it.positionInParent().y.toInt()
            },
        ) {
            SettingsNavRow(
                title = "Diagnostics",
                icon = Icons.Filled.BugReport,
                subtitle = "Crash log & app info — service status, resolutions, signing key",
                onClick = onDiagnosticsClick,
            )
            HubDivider()
            SettingsNavRow(
                title = "Updates",
                icon = Icons.Filled.SystemUpdate,
                subtitle = if (updateAvailable) {
                    "Update available: $updateAvailableVersion — tap to download"
                } else {
                    "Check for a new build, and what is coming next"
                },
                badgeText = if (updateAvailable) "New" else null,
                onClick = onUpdatesClick,
            )
            HubDivider()
            SettingsNavRow(
                title = "Listen Together",
                icon = Icons.Filled.People,
                subtitle = "Listen in sync with friends — rooms, chat, shared queue",
                onClick = onListenTogetherClick,
            )
            HubDivider()
            SettingsNavRow(
                title = "Echo Connect",
                subtitle = "Pair with a desktop or another phone on this Wi-Fi — sync playlists and liked songs",
                onClick = onEchoConnectClick,
            )
            SettingsNavRow(
                title = "Listen Together settings",
                subtitle = "Server, join approval, volume sync, blocked users, logs",
                onClick = onListenTogetherSettingsClick,
            )
            SettingsNavRow(
                title = "Discover",
                subtitle = "Echo Find, Music DNA, AI playlists, local media",
                onClick = onDiscoverClick,
            )
            SettingsNavRow(
                title = "Admin panel",
                icon = Icons.Filled.AdminPanelSettings,
                subtitle = "Stats, content and settings — owner sign-in",
                onClick = onAdminClick,
            )
        }

        SettingsSection(
            title = "About",
            highlighted = highlightedSection == "About",
            modifier = Modifier.onGloballyPositioned {
                sectionOffsets["About"] = it.positionInParent().y.toInt()
            },
        ) {
            // Rebrand (Verieon, 30 Nov): the baked full lockup carried
            // the old "Octave" wordmark, so About now shows the same
            // lockup as the splash — the note crop plus the rendered
            // gold serif wordmark — never a stale baked name.
            Image(
                painter = painterResource(id = R.drawable.verieon_logo_note),
                contentDescription = "Verieon logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(96.dp),
            )
            Text(
                "Verieon",
                fontFamily = DisplayFont,
                fontSize = 22.sp,
                color = Color(0xFFECD292),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                "Verieon ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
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
                "Verieon is ad-free — no ads, no tracking. It streams songs " +
                    "from YouTube Music, connects to Spotify for " +
                    "recommendations and imports (Settings → Account), " +
                    "and hosts no music itself.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            SettingsNavRow(
                title = "About Verieon",
                subtitle = "Changelog, commits, contributors, links",
                onClick = onAboutClick,
            )
        }
        } else {
            // Search results (Stage 1, fix #1): grouped by section,
            // in screen order. Tapping one jumps straight to its
            // section — flipping to Advanced first when the setting
            // lives there — and highlights the section. No remember:
            // the search is a cheap pure function over ~40 rows.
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
                                        if (!entry.simple) advanced = true
                                        searchQuery = ""
                                        jumpTarget = entry.group
                                    },
                                )
                            } else if (isVinyl) {
                                VinylSettingsResultRow(
                                    title = entry.title,
                                    subtitle = entry.description,
                                    onClick = {
                                        if (!entry.simple) advanced = true
                                        searchQuery = ""
                                        jumpTarget = entry.group
                                    },
                                )
                            } else if (isCassette) {
                                CassetteSettingsResultRow(
                                    title = entry.title,
                                    subtitle = entry.description,
                                    onClick = {
                                        if (!entry.simple) advanced = true
                                        searchQuery = ""
                                        jumpTarget = entry.group
                                    },
                                )
                            } else if (isConcert) {
                                ConcertSettingsResultRow(
                                    title = entry.title,
                                    subtitle = entry.description,
                                    onClick = {
                                        if (!entry.simple) advanced = true
                                        searchQuery = ""
                                        jumpTarget = entry.group
                                    },
                                )
                            } else if (isNeon) {
                                NeonSettingsResultRow(
                                    title = entry.title,
                                    subtitle = entry.description,
                                    onClick = {
                                        if (!entry.simple) advanced = true
                                        searchQuery = ""
                                        jumpTarget = entry.group
                                    },
                                )
                            } else if (isWaveform) {
                                WaveformSettingsResultRow(
                                    title = entry.title,
                                    subtitle = entry.description,
                                    onClick = {
                                        if (!entry.simple) advanced = true
                                        searchQuery = ""
                                        jumpTarget = entry.group
                                    },
                                )
                            } else if (isCleanLight) {
                                CleanLightSettingsResultRow(
                                    title = entry.title,
                                    subtitle = entry.description,
                                    onClick = {
                                        if (!entry.simple) advanced = true
                                        searchQuery = ""
                                        jumpTarget = entry.group
                                    },
                                )
                            } else if (isFrost) {
                                FrostSettingsResultRow(
                                    title = entry.title,
                                    subtitle = entry.description,
                                    onClick = {
                                        if (!entry.simple) advanced = true
                                        searchQuery = ""
                                        jumpTarget = entry.group
                                    },
                                )
                            } else {
                                SettingsNavRow(
                                    title = entry.title,
                                    subtitle = entry.description,
                                    onClick = {
                                        if (!entry.simple) advanced = true
                                        searchQuery = ""
                                        jumpTarget = entry.group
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

    // Mini-player style picker (1 Dec 2026): one radio row per
    // style, in the same AudioQualityRow language as the rest of
    // Settings. "Skin default" follows the current skin's own
    // design; picking a style pins it for every skin, immediately.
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
}

/** One grouped section — Echo-style hub (Dec 2026): a small
 * uppercase label above the card, rows inside separated by
 * hairline dividers, no floating gaps. The header is unmistakable
 * without shouting: caps label in the muted colour (gold serif
 * under Aurora), the card itself carries the content.
 *
 * Redesign Stage 1, fix #1: [highlighted] draws the accent border
 * a search-result jump leaves behind; [modifier] carries the
 * section's measured offset for the jump scroll. Card padding is
 * horizontal 16 dp; rows carry their own 12 dp vertical padding
 * and [HubDivider]s separate them, so the card reads as one
 * organised group, not a stack of floating rows. */
@Composable
internal fun SettingsSection(
    title: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    // Brand mark shown next to the title (Connected services cards:
    // fix/spotify-normal-logos). Null keeps the plain label.
    labelIcon: @Composable (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    // Redesign Stage 2b, item 6: under Aurora a section is a frosted
    // glass panel with a gold serif title — not a flat surface card.
    val isAurora = LocalSkin.current.key == "aurora"
    Column(modifier = modifier) {
        HubSectionLabel(title, trailingIcon = labelIcon)
        if (isAurora) {
            Box(
                modifier = Modifier.auroraGlass(),
            ) {
                Column(
                    modifier = Modifier.padding(
                        horizontal = DesignTokens.CardPadding,
                        vertical = 4.dp,
                    ),
                ) {
                    content()
                }
            }
        } else {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
                shape = RoundedCornerShape(16.dp),
                border = if (highlighted) {
                    androidx.compose.foundation.BorderStroke(
                        width = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    null
                },
            ) {
                Column(
                    modifier = Modifier.padding(
                        horizontal = DesignTokens.CardPadding,
                        vertical = 4.dp,
                    ),
                ) {
                    content()
                }
            }
        }
    }
}

/** Echo-style group label: small uppercase caps, muted (gold under
 * Aurora), sitting above the card — the same label the search
 * results use for their groups. */
@Composable
private fun HubSectionLabel(
    text: String,
    trailingIcon: @Composable (() -> Unit)? = null,
) {
    val isAurora = LocalSkin.current.key == "aurora"
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
    ) {
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelLarge.copy(
                letterSpacing = 1.5.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = if (isAurora) {
                AuroraTokens.GoldText
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.weight(1f, fill = false),
        )
        if (trailingIcon != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier.size(26.dp),
                contentAlignment = Alignment.Center,
            ) {
                trailingIcon()
            }
        }
    }
}

/** Hairline divider between two rows inside a group card, inset to
 * the text column (past the 24 dp icon + 12 dp gap) — the Echo hub
 * look. Replaces the old 16 dp floating gaps. */
@Composable
private fun HubDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 36.dp),
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f),
    )
}

/** Compact sub-label inside a group card ("Audio quality",
 * "Stream source", ...): small caps, muted, tight — a signpost,
 * not another heading competing with the section label. */
@Composable
private fun HubSubheader(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium.copy(
            letterSpacing = 1.2.sp,
            fontWeight = FontWeight.SemiBold,
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
    )
}

/**
 * One skin row in the Appearance switcher (redesign Stage 2b, item
 * 7): name + one-line description + a REAL miniature preview of the
 * skin (Aurora's miniature hero card; a neutral placeholder for the
 * skins whose stages have not built theirs yet). The three-dot
 * colour swatches are gone — a skin change must change everything,
 * and the switcher must show it. Tapping applies the skin
 * immediately. 12 dp vertical padding and a 48 dp minimum height
 * keep it a proper touch target.
 */
@Composable
private fun SkinRow(
    skin: Skin,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = DesignTokens.RowVerticalPadding)
            .heightIn(min = DesignTokens.MinTouchTarget),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SkinPreviewHost(
                skin = skin,
                modifier = Modifier.size(width = 64.dp, height = 84.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(skin.name, style = MaterialTheme.typography.bodyLarge)
                Text(
                    skin.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        RadioButton(selected = selected, onClick = onClick)
    }
}

/** One provider row in the Lyrics providers list: toggle + move up/down. */
@Composable
private fun ProviderOrderRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    // Click haptics (Echo #103): every settings toggle ticks once,
    // gated by the haptics settings through LocalVerieonHaptics.
    val haptics = LocalVerieonHaptics.current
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onMoveUp, enabled = canMoveUp) { Text("↑") }
            TextButton(onClick = onMoveDown, enabled = canMoveDown) { Text("↓") }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
            )
        }
    }
}

/** One switch setting: title + one-line explanation + switch. */

/** One switch setting — Echo hub row: icon + title + one-line
 * explanation + switch on the right. The icon is the row's visual
 * anchor; without it every row was bare text. */
@Composable
internal fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector? = null,
) {
    val haptics = LocalVerieonHaptics.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = DesignTokens.RowVerticalPadding),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
        }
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
            onCheckedChange = { value ->
                haptics.click()
                onCheckedChange(value)
            },
        )
    }
}

/**
 * One slider setting: title + subtitle + current value + slider.
 * The slider moves a local value while dragging and commits to
 * DataStore only on release, so a drag does not write on every tick.
 */
@Composable
private fun SliderRow(
    title: String,
    subtitle: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    valueLabel: (Float) -> String,
    onCommit: (Float) -> Unit,
) {
    var local by remember(value) { mutableStateOf(value) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                valueLabel(local),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(
            value = local,
            onValueChange = { local = it },
            valueRange = valueRange,
            steps = steps,
            onValueChangeFinished = { onCommit(local) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** One selectable audio-quality row (Slice 2.1b). Option rows carry
 * no icon — the radio on the right is the marker, and the rows sit
 * under a [HubSubheader], so an icon per option would be noise. */
@Composable
fun AudioQualityRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = DesignTokens.RowVerticalPadding),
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

/** One app-icon picker row (Appearance core, Echo §9.5.3, Dec
 *  2026): a live preview of the launcher icon, its name and a
 *  note, with a radio button. The preview is a plain raster copy
 *  in res/drawable/ ([previewRes]) — NOT the mipmap alias asset:
 *  on API 26+ the alias names resolve to adaptive-icon XML and
 *  painterResource() throws on those (hotfix 2, crash log 1 Dec
 *  2026). Same pixels as the alias, so what you see is what the
 *  home screen gets. */
@Composable
private fun AppIconRow(
    previewRes: Int,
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
        Image(
            painter = painterResource(id = previewRes),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp)),
        )
        Spacer(modifier = Modifier.width(12.dp))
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
 * another body line. [badgeText] shows a small pill before the
 * chevron — the "New" badge on the Updates row when a newer build
 * exists (Echo §9.13 #287). */
@Composable
internal fun SettingsNavRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    badgeText: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = DesignTokens.RowVerticalPadding),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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

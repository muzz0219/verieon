package com.mozammil.verieon.ui.settings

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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.mozammil.verieon.domain.lyrics.TranslationTone
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.BuildConfig
import com.mozammil.verieon.R
import com.mozammil.verieon.model.ArtworkCornerRadius
import com.mozammil.verieon.model.ArtworkSize
import com.mozammil.verieon.model.AudioQuality
import com.mozammil.verieon.model.HistoryRetention
import com.mozammil.verieon.model.IpVersion
import com.mozammil.verieon.model.LiquidGlassIntensity
import com.mozammil.verieon.model.LoudnessPreset
import com.mozammil.verieon.model.PlayerBackground
import com.mozammil.verieon.model.PlayerStyle
import com.mozammil.verieon.model.ProxyType
import com.mozammil.verieon.model.QualityCeiling
import com.mozammil.verieon.model.StreamSource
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
    onDiagnosticsClick: () -> Unit = {},
    onUpdatesClick: () -> Unit = {},
    onListenTogetherClick: () -> Unit = {},
    onAdminClick: () -> Unit = {},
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
    val lyricsTranslation by viewModel.lyricsTranslation.collectAsState()
    val lyricsTextSize by viewModel.lyricsTextSize.collectAsState()
    val lyricsAutoScroll by viewModel.lyricsAutoScroll.collectAsState()
    val lyricsTapToSeek by viewModel.lyricsTapToSeek.collectAsState()
    val translationTone by viewModel.translationTone.collectAsState()
    val translationDisclosureShown by viewModel.translationDisclosureShown.collectAsState()

    // Redesign Stage 1 — skin + Advanced settings.
    val currentSkin by viewModel.skin.collectAsState()
    val eqEnabled by viewModel.eqEnabled.collectAsState()
    val nightMode by viewModel.nightMode.collectAsState()
    val skipSilence by viewModel.skipSilence.collectAsState()
    val persistentQueue by viewModel.persistentQueue.collectAsState()
    val smartQueueEnabled by viewModel.smartQueueEnabled.collectAsState()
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
    val cacheSizeMb by viewModel.cacheSizeMb.collectAsState()
    val cacheAlertEnabled by viewModel.cacheAlertEnabled.collectAsState()
    val remoteClientConfigEnabled by viewModel.remoteClientConfigEnabled.collectAsState()
    val ipVersion by viewModel.ipVersion.collectAsState()

    // First translation enable shows the disclosure (Rule 0.5).
    var showTranslationDisclosure by remember { mutableStateOf(false) }

    // Choosable avatar (organisation pass, 30 Nov 2026): the same
    // picker as the first-run popup, opened from the Profile row.
    val avatarId by viewModel.avatarId.collectAsState()
    val userName by viewModel.userName.collectAsState()
    var showAvatarPicker by remember { mutableStateOf(false) }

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
                    .padding(vertical = 4.dp),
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
            // Name (Style B, 30 Nov 2026): the user types their own
            // name freely — no preset names. Editable here anytime;
            // opens the same picker, prefilled with the current name.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAvatarPicker = true }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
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

        SettingsSection(
            title = "Playback",
            highlighted = highlightedSection == "Playback",
            modifier = Modifier.onGloballyPositioned {
                sectionOffsets["Playback"] = it.positionInParent().y.toInt()
            },
        ) {
            SwitchRow(
                title = "Data saver",
                subtitle = "Lower stream quality to save mobile data",
                checked = dataSaver,
                onCheckedChange = { viewModel.setDataSaver(it) },
            )
            Spacer(modifier = Modifier.height(16.dp))
            SwitchRow(
                title = "Smart Queue",
                subtitle = "When your queue ends, keep playing songs that match " +
                    "the mood and your taste. Your own queue order never changes.",
                checked = smartQueueEnabled,
                onCheckedChange = { viewModel.setSmartQueueEnabled(it) },
            )
            // Advanced playback (Stage 1, fix #1): real
            // PreferencesStore keys that had behaviour but no
            // Settings UI. Each one is wired to the feature it
            // controls — no dead switches.
            if (advanced) {
                Spacer(modifier = Modifier.height(16.dp))
                SwitchRow(
                    title = "Equalizer",
                    subtitle = "Turn the equalizer on or off. Bands and presets live in the player.",
                    checked = eqEnabled,
                    onCheckedChange = { viewModel.setEqEnabled(it) },
                )
                Spacer(modifier = Modifier.height(16.dp))
                SwitchRow(
                    title = "Night mode",
                    subtitle = "Gentle compression so quiet parts stay audible late at night.",
                    checked = nightMode,
                    onCheckedChange = { viewModel.setNightMode(it) },
                )
                Spacer(modifier = Modifier.height(16.dp))
                SwitchRow(
                    title = "Skip silence",
                    subtitle = "Skip the silent gaps at the start and end of songs.",
                    checked = skipSilence,
                    onCheckedChange = { viewModel.setSkipSilence(it) },
                )
                Spacer(modifier = Modifier.height(16.dp))
                SwitchRow(
                    title = "Remember queue",
                    subtitle = "Keep your queue and position when the app restarts.",
                    checked = persistentQueue,
                    onCheckedChange = { viewModel.setPersistentQueue(it) },
                )
                Spacer(modifier = Modifier.height(16.dp))
                SwitchRow(
                    title = "Shake to extend timer",
                    subtitle = "Shake the phone to add more time to the sleep timer.",
                    checked = shakeToExtendTimer,
                    onCheckedChange = { viewModel.setShakeToExtendTimer(it) },
                )
                Spacer(modifier = Modifier.height(16.dp))
                SwitchRow(
                    title = "Resume on Bluetooth",
                    subtitle = "Start playing again when a Bluetooth device connects.",
                    checked = resumeOnBluetooth,
                    onCheckedChange = { viewModel.setResumeOnBluetooth(it) },
                )
                Spacer(modifier = Modifier.height(16.dp))
                SwitchRow(
                    title = "Spatial audio",
                    subtitle = "Widen the stereo image for a more spacious sound.",
                    checked = spatialAudio,
                    onCheckedChange = { viewModel.setSpatialAudio(it) },
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    "Sleep timer fade-out",
                    style = MaterialTheme.typography.titleSmall,
                )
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

        SettingsSection(
            title = "Audio & downloads",
            highlighted = highlightedSection == "Audio & downloads",
            modifier = Modifier.onGloballyPositioned {
                sectionOffsets["Audio & downloads"] = it.positionInParent().y.toInt()
            },
        ) {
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
            // Advanced storage (Stage 1, fix #1): real cache keys
            // that had behaviour but no Settings UI.
            if (advanced) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    "Cache size",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    "How much space the stream cache may use.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                listOf(256, 512, 1024, 2048).forEach { mb ->
                    AudioQualityRow(
                        title = if (mb >= 1024) "${mb / 1024} GB" else "$mb MB",
                        subtitle = if (mb == 1024) "Default" else "",
                        selected = cacheSizeMb == mb.toLong(),
                        onClick = { viewModel.setCacheSizeMb(mb) },
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                SwitchRow(
                    title = "Cache alerts",
                    subtitle = "Tell me when the stream cache grows past its limit.",
                    checked = cacheAlertEnabled,
                    onCheckedChange = { viewModel.setCacheAlertEnabled(it) },
                )
            }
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
            Text(
                "Background",
                style = MaterialTheme.typography.titleSmall,
            )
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

        SettingsSection(
            title = "Lyrics",
            highlighted = highlightedSection == "Lyrics",
            modifier = Modifier.onGloballyPositioned {
                sectionOffsets["Lyrics"] = it.positionInParent().y.toInt()
            },
        ) {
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
            Text(
                "Skin",
                style = MaterialTheme.typography.titleSmall,
            )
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
            Spacer(modifier = Modifier.height(16.dp))
            // Liquid Glass (Slice 2.1e): Verieon's own glass player look.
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
        }

        SettingsSection(
            title = "Privacy",
            highlighted = highlightedSection == "Privacy",
            modifier = Modifier.onGloballyPositioned {
                sectionOffsets["Privacy"] = it.positionInParent().y.toInt()
            },
        ) {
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
                subtitle = "Route all Verieon traffic through a proxy. Leave off unless you know you need one.",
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
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "IP version",
                style = MaterialTheme.typography.titleSmall,
            )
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
            Spacer(modifier = Modifier.height(16.dp))
            SwitchRow(
                title = "Remote client config",
                subtitle = "Let Verieon fetch updated player settings when the apps break.",
                checked = remoteClientConfigEnabled,
                onCheckedChange = { viewModel.setRemoteClientConfigEnabled(it) },
            )
        }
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
                subtitle = "Crash log & app info — service status, resolutions, signing key",
                onClick = onDiagnosticsClick,
            )
            SettingsNavRow(
                title = "Updates",
                subtitle = "Check for a new build, and what is coming next",
                onClick = onUpdatesClick,
            )
            SettingsNavRow(
                title = "Listen Together",
                subtitle = "Listen in sync with friends — rooms, chat, shared queue",
                onClick = onListenTogetherClick,
            )
            SettingsNavRow(
                title = "Admin panel",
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
                    "from YouTube Music (Spotify support coming soon) and hosts " +
                    "no music itself.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        Text(
                            text = group,
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 21.sp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                        )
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
 * so a heading can never blend into the card body below it.
 *
 * Redesign Stage 1, fix #1: [highlighted] draws the accent border
 * a search-result jump leaves behind; [modifier] carries the
 * section's measured offset for the jump scroll. Card padding is
 * the 16 dp design token (fix #5). */
@Composable
private fun SettingsSection(
    title: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    content: @Composable () -> Unit,
) {
    // Redesign Stage 2b, item 6: under Aurora a section is a frosted
    // glass panel with a gold serif title — not a flat surface card.
    val isAurora = LocalSkin.current.key == "aurora"
    Column(modifier = modifier) {
        Text(
            text = title,
            style = if (isAurora) {
                MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp)
            } else {
                MaterialTheme.typography.titleMedium.copy(fontSize = 21.sp)
            },
            color = if (isAurora) {
                AuroraTokens.GoldText
            } else {
                MaterialTheme.colorScheme.primary
            },
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
        )
        Box(
            modifier = Modifier
                .padding(start = 4.dp, bottom = 10.dp)
                .size(width = 32.dp, height = 3.dp)
                .background(
                    color = if (isAurora) {
                        AuroraTokens.Gold
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    shape = RoundedCornerShape(2.dp),
                ),
        )
        if (isAurora) {
            Box(
                modifier = Modifier.auroraGlass(),
            ) {
                Column(modifier = Modifier.padding(DesignTokens.CardPadding)) {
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
                Column(modifier = Modifier.padding(DesignTokens.CardPadding)) {
                    content()
                }
            }
        }
    }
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

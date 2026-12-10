package com.mozammil.verieon.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.account.AccountRepository
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.lyrics.LyricsProviders
import com.mozammil.verieon.domain.lyrics.RomanizationSettings
import com.mozammil.verieon.domain.lyrics.TranslationTone
import com.mozammil.verieon.model.AppFont
import com.mozammil.verieon.model.AppIcon
import com.mozammil.verieon.model.ArtworkCornerRadius
import com.mozammil.verieon.model.ArtworkSize
import com.mozammil.verieon.model.AudioQuality
import com.mozammil.verieon.model.DefaultLibraryChip
import com.mozammil.verieon.model.DefaultOpenTab
import com.mozammil.verieon.domain.notifications.NotificationScheduler
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.model.HistoryRetention
import com.mozammil.verieon.model.CanvasStyle
import com.mozammil.verieon.model.IpVersion
import com.mozammil.verieon.model.LiquidGlassIntensity
import com.mozammil.verieon.model.LoudnessPreset
import com.mozammil.verieon.model.PlayerBackground
import com.mozammil.verieon.model.PlayerButtonsStyle
import com.mozammil.verieon.model.PlayerSliderStyle
import com.mozammil.verieon.model.ProxySettings
import com.mozammil.verieon.model.QualityCeiling
import com.mozammil.verieon.model.StreamSource
import com.mozammil.verieon.model.ThemeMode
import com.mozammil.verieon.model.UsbDacVolumeMode
import com.mozammil.verieon.ui.skin.Skin
import com.mozammil.verieon.ui.skin.SkinRegistry
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Settings (Slice 2.1, minimal but functional): data saver + accent
 * colour, both backed by DataStore via [PreferencesStore]. Every change
 * applies live — the accent re-themes the whole app at once. The full
 * settings surface (themes, player styles, layouts, gestures) lands in
 * Stage 3 (ARCHITECTURE.md §9).
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesStore: PreferencesStore,
    private val okHttpClient: okhttp3.OkHttpClient,
    accountRepository: AccountRepository,
    private val playerManager: PlayerManager,
    private val notificationScheduler: NotificationScheduler,
) : ViewModel() {

    /** Account hub summary (fix/account-system): "Not signed in" or "Signed in as <name>". */
    val accountSummary: StateFlow<String> = accountRepository.state.map { state ->
        val active = state.activeAccount
        if (active == null) {
            "Not signed in — tap to sign in with Google or a token"
        } else {
            "Signed in as ${active.displayName}"
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "Not signed in — tap to sign in with Google or a token",
    )

    val dataSaver: StateFlow<Boolean> = preferencesStore.dataSaver.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    /** Stream quality (Slice 2.1b): High by default. */
    val audioQuality: StateFlow<AudioQuality> = preferencesStore.audioQuality.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AudioQuality.HIGH,
    )

    val accentColor: StateFlow<String> = preferencesStore.accentColor.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "deep_purple",
    )

    val pauseListenHistory: StateFlow<Boolean> = preferencesStore.pauseListenHistory.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    val pauseSearchHistory: StateFlow<Boolean> = preferencesStore.pauseSearchHistory.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    /** Show the itag/codec/bitrate line in Now Playing, default ON. */
    val showCodec: StateFlow<Boolean> = preferencesStore.showCodec.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    /** Liquid Glass player look (Slice 2.1e), default ON. */
    val liquidGlass: StateFlow<Boolean> = preferencesStore.liquidGlass.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    /** Liquid Glass intensity (Slice 2.1e), default MEDIUM. */
    val liquidGlassIntensity: StateFlow<LiquidGlassIntensity> =
        preferencesStore.liquidGlassIntensity.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = LiquidGlassIntensity.MEDIUM,
        )

    /** Tint the glass from the artwork (Slice 2.1e), default ON. */
    val liquidGlassTintFromArtwork: StateFlow<Boolean> =
        preferencesStore.liquidGlassTintFromArtwork.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = true,
        )

    // ------------------------------------------------------------------
    // Player styles (ARCHITECTURE.md §9.1 Player, user-ordered
    // 30 Nov 2026 — Full-art / Material / Apple picker + volume
    // slider + background picker)
    // ------------------------------------------------------------------

    /** Now Playing layout (default MATERIAL — the current look). */
    /** Backdrop for Material + Apple (default BLURRED_ARTWORK). */
    val playerBackground: StateFlow<PlayerBackground> =
        preferencesStore.playerBackground.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = PlayerBackground.BLURRED_ARTWORK,
        )

    /** Artwork card size on Material + Apple (default LARGE). */
    val artworkSize: StateFlow<ArtworkSize> = preferencesStore.artworkSize.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ArtworkSize.LARGE,
    )

    /** Hide-thumbnail minimal mode (default OFF). */
    val hideThumbnail: StateFlow<Boolean> = preferencesStore.hideThumbnail.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    /** Crop the artwork to fill its card (default ON). */
    val cropArtwork: StateFlow<Boolean> = preferencesStore.cropArtwork.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    /** Artwork card corner radius (default MEDIUM, 20 dp). */
    val artworkCornerRadius: StateFlow<ArtworkCornerRadius> =
        preferencesStore.artworkCornerRadius.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ArtworkCornerRadius.MEDIUM,
        )

    /** In-player volume slider (default ON; Apple-style never shows one). */
    val showVolumeSlider: StateFlow<Boolean> =
        preferencesStore.showVolumeSlider.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = true,
        )

    /** Stream source (Slice F, R-STREAM): Auto by default. */
    val streamSource: StateFlow<StreamSource> = preferencesStore.streamSource.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StreamSource.AUTO,
    )

    /** Slice 2.3: downloads wait for Wi-Fi (default ON). */
    val downloadOnWifiOnly: StateFlow<Boolean> =
        preferencesStore.downloadOnWifiOnly.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = true,
        )

    /** Slice 2.3: songs finished 3+ times download on Wi-Fi (default OFF). */
    val smartDownloads: StateFlow<Boolean> = preferencesStore.smartDownloads.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    // ------------------------------------------------------------------
    // Slice 2.4 lyrics settings (ARCHITECTURE.md §9.1 Lyrics)
    // ------------------------------------------------------------------

    /** Lyric translation (default OFF — lyric text leaves the phone). */
    val lyricsTranslation: StateFlow<Boolean> =
        preferencesStore.lyricsTranslation.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    /** Lyrics text size in sp (default 24). */
    val lyricsTextSize: StateFlow<Int> =
        preferencesStore.lyricsTextSize.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 24,
        )

    /** Auto-scroll synced lyrics with playback (default ON). */
    val lyricsAutoScroll: StateFlow<Boolean> =
        preferencesStore.lyricsAutoScroll.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = true,
        )

    /** Tap a lyric line to seek to it (default ON). */
    val lyricsTapToSeek: StateFlow<Boolean> =
        preferencesStore.lyricsTapToSeek.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = true,
        )

    /** Translation tone (R-TONE): Neutral / Formal / Casual. */
    val translationTone: StateFlow<String> =
        preferencesStore.translationTone.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = TranslationTone.NEUTRAL.key,
        )

    /** Whether the translation disclosure has been shown once. */
    val translationDisclosureShown: StateFlow<Boolean> =
        preferencesStore.translationDisclosureShown.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    // ------------------------------------------------------------------
    // Lyrics providers + romanization (Echo §9.9 #228–251)
    // ------------------------------------------------------------------

    /** Enabled state per provider id. */
    val lyricsProvidersEnabled: StateFlow<Map<String, Boolean>> =
        preferencesStore.lyricsProvidersEnabled.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = LyricsProviders.ALL.associate { it.id to it.defaultEnabled },
        )

    /** Provider priority order (user-reorderable, honoured by the fetch chain). */
    val lyricsProviderOrder: StateFlow<List<String>> =
        preferencesStore.lyricsProviderOrder
            .map { LyricsProviders.parseOrder(it) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = LyricsProviders.DEFAULT_ORDER,
            )

    /** Fetch faster: all providers in parallel, first answer wins (default OFF). */
    val lyricsFetchFaster: StateFlow<Boolean> =
        preferencesStore.lyricsFetchFaster.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    /** The user's own BetterLyrics API key (optional). */
    val betterLyricsApiKey: StateFlow<String> =
        preferencesStore.betterLyricsApiKey.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = "",
        )

    /** All romanization settings (master + 12 languages + as-main + Cyrillic-by-line). */
    val romanizationSettings: StateFlow<RomanizationSettings> =
        preferencesStore.romanizationSettings.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = RomanizationSettings(),
        )

    /** Proxy group (Slice F, R-PROXY). */
    val proxySettings: StateFlow<ProxySettings> =
        preferencesStore.proxySettings.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ProxySettings(),
        )

    /** Result of the last "Test connection" tap (plain words, T17). */
    private val _proxyTestResult = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    val proxyTestResult: StateFlow<String?> = _proxyTestResult

    // ------------------------------------------------------------------
    // Redesign Stage 1 — skin + Advanced settings
    // ------------------------------------------------------------------

    /**
     * Current skin (redesign Stage 1). The Appearance switcher
     * writes through [setSkin]; the theme reads the same DataStore
     * key via MainViewModel, so a tap re-themes the whole app at
     * once. Unknown stored keys resolve to Aurora.
     */
    val skin: StateFlow<Skin> = preferencesStore.skinKey
        .map { SkinRegistry.forKey(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SkinRegistry.DEFAULT,
        )

    /**
     * Advanced playback settings (redesign Stage 1, fix #1): real
     * PreferencesStore keys that had behaviour but no Settings UI.
     * Each one is wired to the feature it controls — no dead
     * switches. Shown only in the Advanced view.
     */
    val eqEnabled: StateFlow<Boolean> = preferencesStore.eqEnabled.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )
    val nightMode: StateFlow<Boolean> = preferencesStore.nightMode.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )
    val skipSilence: StateFlow<Boolean> = preferencesStore.skipSilence.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )
    val persistentQueue: StateFlow<Boolean> = preferencesStore.persistentQueue.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )
    /** Smart Queue (organisation pass): keep playing after the queue ends. Default ON. */
    val smartQueueEnabled: StateFlow<Boolean> = preferencesStore.smartQueueEnabled.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )
    /** Mini-player style (1 Dec 2026): "skin" = follow the current skin. Default "skin". */
    val miniPlayerStyle: StateFlow<String> = preferencesStore.miniPlayerStyle.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "skin",
    )
    /** Music Flow (Dec 2026): the swipe reel's seven settings. */
    val musicFlowEnabled: StateFlow<Boolean> = preferencesStore.musicFlowEnabled.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )
    val musicFlowAutoplay: StateFlow<Boolean> = preferencesStore.musicFlowAutoplay.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )
    val musicFlowAutoNext: StateFlow<Boolean> = preferencesStore.musicFlowAutoNext.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )
    val musicFlowAnimatedBg: StateFlow<Boolean> = preferencesStore.musicFlowAnimatedBg.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )
    val musicFlowLyrics: StateFlow<Boolean> = preferencesStore.musicFlowLyrics.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )
    val musicFlowCellularPrefetch: StateFlow<Boolean> =
        preferencesStore.musicFlowCellularPrefetch.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )
    val musicFlowHideRecent: StateFlow<Boolean> = preferencesStore.musicFlowHideRecent.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )
    val fadeOutSeconds: StateFlow<Int> = preferencesStore.fadeOutSeconds.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 30,
    )
    val shakeToExtendTimer: StateFlow<Boolean> = preferencesStore.shakeToExtendTimer.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )
    val resumeOnBluetooth: StateFlow<Boolean> = preferencesStore.resumeOnBluetooth.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )
    val spatialAudio: StateFlow<Boolean> = preferencesStore.spatialAudio.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    // ------------------------------------------------------------------
    // Player & Audio (fix/player-audio, Echo §9.6 #130–178).
    // Defaults match PreferencesStore (Echo inventory, except
    // normalisation OFF and the fallback toast OFF — current
    // behaviour — see PreferencesStore).
    // ------------------------------------------------------------------

    /** #131 — stream-quality ceiling on Wi-Fi. Default LOSSLESS. */
    val wifiQualityCeiling: StateFlow<QualityCeiling> =
        preferencesStore.wifiQualityCeiling.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = QualityCeiling.LOSSLESS,
        )

    /** #132 — stream-quality ceiling on mobile data. Default MEDIUM. */
    val cellularQualityCeiling: StateFlow<QualityCeiling> =
        preferencesStore.cellularQualityCeiling.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = QualityCeiling.MEDIUM,
        )

    /** #136 — crossfade (fade-out + fade-in). Default OFF. */
    val crossfadeEnabled: StateFlow<Boolean> = preferencesStore.crossfadeEnabled.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    /** #137 — crossfade duration in seconds. Default 5. */
    val crossfadeDurationSeconds: StateFlow<Int> =
        preferencesStore.crossfadeDurationSeconds.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 5,
        )

    /** #138 — gapless handoff. Default ON. */
    val crossfadeGapless: StateFlow<Boolean> = preferencesStore.crossfadeGapless.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    /** #139 — AutoMix. Default OFF. */
    val automixEnabled: StateFlow<Boolean> = preferencesStore.automixEnabled.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    /** #140 — AutoMix debug overlay. Default OFF. */
    val automixDebugOverlay: StateFlow<Boolean> =
        preferencesStore.automixDebugOverlay.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    /** #142 — persistent shuffle across queues. Default OFF. */
    val persistentShuffle: StateFlow<Boolean> = preferencesStore.persistentShuffle.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    /** #143 — remember shuffle & repeat. Default ON. */
    val rememberShuffleRepeat: StateFlow<Boolean> =
        preferencesStore.rememberShuffleRepeat.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = true,
        )

    /** #148 — audio normalisation. Default OFF. */
    val audioNormalization: StateFlow<Boolean> =
        preferencesStore.audioNormalization.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    /** #149 — loudness preset. Default NORMAL. */
    val loudnessPreset: StateFlow<LoudnessPreset> = preferencesStore.loudnessPreset.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LoudnessPreset.NORMAL,
    )

    /** #151 — hardware audio offload. Default OFF. */
    val audioOffload: StateFlow<Boolean> = preferencesStore.audioOffload.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    /** #152 — bit-perfect USB-DAC output. Default OFF. */
    val usbDacBitPerfect: StateFlow<Boolean> = preferencesStore.usbDacBitPerfect.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    /** #153 — USB DAC volume mode. Default PURE_BIT_PERFECT. */
    val usbDacVolumeMode: StateFlow<UsbDacVolumeMode> =
        preferencesStore.usbDacVolumeMode.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UsbDacVolumeMode.PURE_BIT_PERFECT,
        )

    /** #152 — live USB DAC connection state (from the player). */
    val usbDacConnected: StateFlow<Boolean> = playerManager.usbDacConnected
    val usbDacName: StateFlow<String?> = playerManager.usbDacName

    /** #154 — preload the next song. Default ON. */
    val preloadNext: StateFlow<Boolean> = preferencesStore.preloadNext.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    /** #155 — preload limit. Default 10. */
    val preloadLimit: StateFlow<Int> = preferencesStore.preloadLimit.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 10,
    )

    /** #156 — preload lyrics. Default ON. */
    val preloadLyrics: StateFlow<Boolean> = preferencesStore.preloadLyrics.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    /** #159 — 10-second seek buttons. Default OFF. */
    val showSeekButtons: StateFlow<Boolean> = preferencesStore.showSeekButtons.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    /** #160 — seek add-up. Default OFF. */
    val seekAddUp: StateFlow<Boolean> = preferencesStore.seekAddUp.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    /** #162 — disable load-more on Repeat All. Default OFF. */
    val disableLoadMoreRepeatAll: StateFlow<Boolean> =
        preferencesStore.disableLoadMoreRepeatAll.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    /** #163 — auto-download on like. Default OFF. */
    val autoDownloadOnLike: StateFlow<Boolean> =
        preferencesStore.autoDownloadOnLike.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    /** #165 — download with metadata (lyrics sidecar). Default ON. */
    val downloadWithMetadata: StateFlow<Boolean> =
        preferencesStore.downloadWithMetadata.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = true,
        )

    /** #167 — auto-skip next on error. Default OFF (pause on error). */
    val autoSkipOnError: StateFlow<Boolean> = preferencesStore.autoSkipOnError.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    /** #168 — shuffle playlist first. Default OFF. */
    val shufflePlaylistFirst: StateFlow<Boolean> =
        preferencesStore.shufflePlaylistFirst.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    /** #170 — stop music on task clear. Default ON. */
    val stopOnTaskClear: StateFlow<Boolean> = preferencesStore.stopOnTaskClear.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    /** #171 — pause on mute. Default OFF. */
    val pauseOnMute: StateFlow<Boolean> = preferencesStore.pauseOnMute.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    /** #173 — autoplay on automotive connect. Default OFF. */
    val autoplayOnAutomotive: StateFlow<Boolean> =
        preferencesStore.autoplayOnAutomotive.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    /** #174 — keep screen on when the player is open. Default OFF. */
    val keepScreenOn: StateFlow<Boolean> = preferencesStore.keepScreenOn.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    /** #175 — history retention. Default 30 days. */
    val historyRetention: StateFlow<HistoryRetention> =
        preferencesStore.historyRetention.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = HistoryRetention.DAYS_30,
        )

    /** #178 — audio-fallback toast. Default OFF. */
    val audioFallbackToast: StateFlow<Boolean> =
        preferencesStore.audioFallbackToast.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    /** Advanced storage / network settings (redesign Stage 1, fix #1). */
    val cacheSizeMb: StateFlow<Long> = preferencesStore.cacheSizeMb.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 1024L,
    )
    val cacheAlertEnabled: StateFlow<Boolean> = preferencesStore.cacheAlertEnabled.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )
    val remoteClientConfigEnabled: StateFlow<Boolean> =
        preferencesStore.remoteClientConfigEnabled.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = true,
        )

    /**
     * Update-available badge (#287): the persisted outcome of the
     * last update check (manual or the daily scheduled one). The
     * Settings "Updates" row shows the badge from this — the
     * indicator appears without opening the Updates screen first.
     */
    val updateAvailable: StateFlow<Boolean> = preferencesStore.updateAvailable.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )
    val updateAvailableVersion: StateFlow<String> =
        preferencesStore.updateAvailableVersion.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = "",
        )
    val ipVersion: StateFlow<IpVersion> = preferencesStore.ipVersion.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = IpVersion.AUTO,
    )

    /** Test the proxy with a short-timeout request (T17). */
    fun testProxyConnection() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val settings = preferencesStore.proxySettings.first()
            _proxyTestResult.value = "Testing…"
            _proxyTestResult.value =
                com.mozammil.verieon.data.network.ProxyTester.testConnection(
                    okHttpClient, settings,
                )
        }
    }

    fun setStreamSource(source: StreamSource) {
        viewModelScope.launch { preferencesStore.setStreamSource(source) }
    }

    fun setProxySettings(settings: ProxySettings) {
        viewModelScope.launch { preferencesStore.setProxySettings(settings) }
    }

    fun setDataSaver(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setDataSaver(enabled) }
    }

    fun setDownloadOnWifiOnly(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setDownloadOnWifiOnly(enabled) }
    }

    fun setSmartDownloads(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setSmartDownloads(enabled) }
    }

    fun setAudioQuality(quality: AudioQuality) {
        viewModelScope.launch { preferencesStore.setAudioQuality(quality) }
    }

    fun setAccentColor(accentKey: String) {
        viewModelScope.launch { preferencesStore.setAccentColor(accentKey) }
    }

    fun setPauseListenHistory(paused: Boolean) {
        viewModelScope.launch { preferencesStore.setPauseListenHistory(paused) }
    }

    fun setPauseSearchHistory(paused: Boolean) {
        viewModelScope.launch { preferencesStore.setPauseSearchHistory(paused) }
    }

    fun setShowCodec(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setShowCodec(enabled) }
    }

    // --- Platform (fix/features-platform, 1 Dec 2026) ---------------
    // Canvas animations, weather overlay, Dynamic Island. Android
    // Auto needs no setting (always on); widgets are pinned from
    // the Settings screen row, not a toggle.

    /** Animated canvas visuals in the player (default ON). */
    val canvasAnimation: StateFlow<Boolean> = preferencesStore.canvasAnimation.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    fun setCanvasAnimation(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setCanvasAnimation(enabled) }
    }

    /** Canvas visual style (default ORBS). */
    val canvasStyle: StateFlow<CanvasStyle> = preferencesStore.canvasStyle.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CanvasStyle.ORBS,
    )

    fun setCanvasStyle(style: CanvasStyle) {
        viewModelScope.launch { preferencesStore.setCanvasStyle(style) }
    }

    /** Weather overlay on the player (default OFF). */
    val weatherOverlay: StateFlow<Boolean> = preferencesStore.weatherOverlay.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    fun setWeatherOverlay(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setWeatherOverlay(enabled) }
    }

    /** Optional OpenWeatherMap API key (blank = Open-Meteo, keyless). */
    val weatherApiKey: StateFlow<String> = preferencesStore.weatherApiKey.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "",
    )

    fun setWeatherApiKey(key: String) {
        viewModelScope.launch { preferencesStore.setWeatherApiKey(key) }
    }

    /** Dynamic Island top pill instead of the mini-player (default OFF). */
    val dynamicIsland: StateFlow<Boolean> = preferencesStore.dynamicIsland.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    fun setDynamicIsland(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setDynamicIsland(enabled) }
    }

    fun setLiquidGlass(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setLiquidGlass(enabled) }
    }

    fun setLiquidGlassIntensity(intensity: LiquidGlassIntensity) {
        viewModelScope.launch { preferencesStore.setLiquidGlassIntensity(intensity) }
    }

    fun setLiquidGlassTintFromArtwork(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setLiquidGlassTintFromArtwork(enabled) }
    }

    // Player styles setters (ARCHITECTURE.md §9.1 Player).
    fun setPlayerBackground(background: PlayerBackground) {
        viewModelScope.launch { preferencesStore.setPlayerBackground(background) }
    }

    fun setArtworkSize(size: ArtworkSize) {
        viewModelScope.launch { preferencesStore.setArtworkSize(size) }
    }

    fun setHideThumbnail(hide: Boolean) {
        viewModelScope.launch { preferencesStore.setHideThumbnail(hide) }
    }

    fun setCropArtwork(crop: Boolean) {
        viewModelScope.launch { preferencesStore.setCropArtwork(crop) }
    }

    fun setArtworkCornerRadius(radius: ArtworkCornerRadius) {
        viewModelScope.launch { preferencesStore.setArtworkCornerRadius(radius) }
    }

    fun setShowVolumeSlider(show: Boolean) {
        viewModelScope.launch { preferencesStore.setShowVolumeSlider(show) }
    }

    // Slice 2.4 lyrics setters (ARCHITECTURE.md §9.1 Lyrics).
    fun setLyricsTranslation(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setLyricsTranslation(enabled) }
    }

    fun setLyricsTextSize(sp: Int) {
        viewModelScope.launch { preferencesStore.setLyricsTextSize(sp) }
    }

    fun setLyricsAutoScroll(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setLyricsAutoScroll(enabled) }
    }

    fun setLyricsTapToSeek(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setLyricsTapToSeek(enabled) }
    }

    fun setTranslationTone(tone: TranslationTone) {
        viewModelScope.launch { preferencesStore.setTranslationTone(tone) }
    }

    fun setTranslationDisclosureShown(shown: Boolean) {
        viewModelScope.launch { preferencesStore.setTranslationDisclosureShown(shown) }
    }

    /** Push notifications master switch (default ON). */
    val notificationsEnabled: StateFlow<Boolean> =
        preferencesStore.notificationsEnabled.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = true,
        )

    /**
     * Flip the notifications switch. Turning it on arms the five daily
     * slots; turning it off cancels them, so no stale alarm can ever
     * outlive the toggle.
     */
    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setNotificationsEnabled(enabled)
            if (enabled) {
                notificationScheduler.scheduleDaily()
            } else {
                notificationScheduler.cancel()
            }
        }
    }

    // ------------------------------------------------------------------
    // Appearance core (Echo §9.5 #34–78, coordinator track Dec 2026)
    // ------------------------------------------------------------------

    private fun <T> appearanceFlow(
        flow: kotlinx.coroutines.flow.Flow<T>,
        initialValue: T,
    ): StateFlow<T> = flow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = initialValue,
    )

    val themeMode: StateFlow<ThemeMode> =
        appearanceFlow(preferencesStore.themeMode, ThemeMode.SYSTEM)
    val followSystemTheme: StateFlow<Boolean> =
        appearanceFlow(preferencesStore.followSystemTheme, true)
    val pureBlack: StateFlow<Boolean> =
        appearanceFlow(preferencesStore.pureBlack, false)
    val pureBlackMiniPlayer: StateFlow<Boolean> =
        appearanceFlow(preferencesStore.pureBlackMiniPlayer, false)
    val dynamicColor: StateFlow<Boolean> =
        appearanceFlow(preferencesStore.dynamicColor, false)
    val monochromeTheme: StateFlow<Boolean> =
        appearanceFlow(preferencesStore.monochromeTheme, false)
    val appFont: StateFlow<AppFont> =
        appearanceFlow(preferencesStore.appFont, AppFont.VERIEON)
    val customFontName: StateFlow<String?> =
        appearanceFlow(preferencesStore.customFontName, null)
    val appIcon: StateFlow<AppIcon> =
        appearanceFlow(preferencesStore.appIcon, AppIcon.MARK_GREEN)
    val dynamicIcon: StateFlow<Boolean> =
        appearanceFlow(preferencesStore.dynamicIcon, false)
    val playerButtonsStyle: StateFlow<PlayerButtonsStyle> =
        appearanceFlow(preferencesStore.playerButtonsStyle, PlayerButtonsStyle.DEFAULT)
    val playerSliderStyle: StateFlow<PlayerSliderStyle> =
        appearanceFlow(preferencesStore.playerSliderStyle, PlayerSliderStyle.DEFAULT)
    val squigglySlider: StateFlow<Boolean> =
        appearanceFlow(preferencesStore.squigglySlider, false)
    val wavyPlayPause: StateFlow<Boolean> =
        appearanceFlow(preferencesStore.wavyPlayPause, true)
    val hidePlayerSlider: StateFlow<Boolean> =
        appearanceFlow(preferencesStore.hidePlayerSlider, false)
    val swipeThumbnail: StateFlow<Boolean> =
        appearanceFlow(preferencesStore.swipeThumbnail, true)
    val swipeSensitivity: StateFlow<Float> =
        appearanceFlow(preferencesStore.swipeSensitivity, 0.73f)
    val canvasThumbnail: StateFlow<Boolean> =
        appearanceFlow(preferencesStore.canvasThumbnail, false)
    val albumCanvas: StateFlow<Boolean> =
        appearanceFlow(preferencesStore.albumCanvas, false)
    val slimNavBar: StateFlow<Boolean> =
        appearanceFlow(preferencesStore.slimNavBar, false)
    val showCommentButton: StateFlow<Boolean> =
        appearanceFlow(preferencesStore.showCommentButton, false)
    val defaultOpenTab: StateFlow<DefaultOpenTab> =
        appearanceFlow(preferencesStore.defaultOpenTab, DefaultOpenTab.HOME)
    val defaultLibraryChip: StateFlow<DefaultLibraryChip> =
        appearanceFlow(preferencesStore.defaultLibraryChip, DefaultLibraryChip.ALL)
    val densityScale: StateFlow<String> =
        appearanceFlow(preferencesStore.densityScale, "100")
    val highRefreshRate: StateFlow<Boolean> =
        appearanceFlow(preferencesStore.highRefreshRate, true)
    val playerSwipe: StateFlow<Boolean> =
        appearanceFlow(preferencesStore.playerSwipe, true)

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesStore.setThemeMode(mode) }
    }

    fun setFollowSystemTheme(follow: Boolean) {
        viewModelScope.launch { preferencesStore.setFollowSystemTheme(follow) }
    }

    fun setPureBlack(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setPureBlack(enabled) }
    }

    fun setPureBlackMiniPlayer(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setPureBlackMiniPlayer(enabled) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setDynamicColor(enabled) }
    }

    fun setMonochromeTheme(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setMonochromeTheme(enabled) }
    }

    fun setAppFont(font: AppFont) {
        viewModelScope.launch { preferencesStore.setAppFont(font) }
    }

    fun setCustomFontName(name: String?) {
        viewModelScope.launch { preferencesStore.setCustomFontName(name) }
    }

    fun setAppIcon(icon: AppIcon) {
        viewModelScope.launch { preferencesStore.setAppIcon(icon) }
    }

    fun setDynamicIcon(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setDynamicIcon(enabled) }
    }

    fun setPlayerButtonsStyle(style: PlayerButtonsStyle) {
        viewModelScope.launch { preferencesStore.setPlayerButtonsStyle(style) }
    }

    fun setPlayerSliderStyle(style: PlayerSliderStyle) {
        viewModelScope.launch { preferencesStore.setPlayerSliderStyle(style) }
    }

    fun setSquigglySlider(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setSquigglySlider(enabled) }
    }

    fun setWavyPlayPause(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setWavyPlayPause(enabled) }
    }

    fun setHidePlayerSlider(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setHidePlayerSlider(enabled) }
    }

    fun setSwipeThumbnail(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setSwipeThumbnail(enabled) }
    }

    fun setSwipeSensitivity(sensitivity: Float) {
        viewModelScope.launch { preferencesStore.setSwipeSensitivity(sensitivity) }
    }

    fun setCanvasThumbnail(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setCanvasThumbnail(enabled) }
    }

    fun setAlbumCanvas(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setAlbumCanvas(enabled) }
    }

    fun setSlimNavBar(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setSlimNavBar(enabled) }
    }

    fun setShowCommentButton(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setShowCommentButton(enabled) }
    }

    fun setDefaultOpenTab(tab: DefaultOpenTab) {
        viewModelScope.launch { preferencesStore.setDefaultOpenTab(tab) }
    }

    fun setDefaultLibraryChip(chip: DefaultLibraryChip) {
        viewModelScope.launch { preferencesStore.setDefaultLibraryChip(chip) }
    }

    fun setDensityScale(scaleKey: String) {
        viewModelScope.launch { preferencesStore.setDensityScale(scaleKey) }
    }

    fun setHighRefreshRate(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setHighRefreshRate(enabled) }
    }

    fun setPlayerSwipe(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setPlayerSwipe(enabled) }
    }

    // Lyrics providers + romanization setters (Echo §9.9 #228–251).
    fun setLyricsProviderEnabled(providerId: String, enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setLyricsProviderEnabled(providerId, enabled) }
    }

    fun moveLyricsProvider(providerId: String, delta: Int) {
        viewModelScope.launch {
            val order = preferencesStore.lyricsProviderOrder.first()
            preferencesStore.setLyricsProviderOrder(
                LyricsProviders.move(LyricsProviders.parseOrder(order), providerId, delta),
            )
        }
    }

    fun setLyricsFetchFaster(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setLyricsFetchFaster(enabled) }
    }

    fun setBetterLyricsApiKey(apiKey: String) {
        viewModelScope.launch { preferencesStore.setBetterLyricsApiKey(apiKey) }
    }

    fun setRomanizeMaster(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setRomanizeMaster(enabled) }
    }

    fun setRomanizeLanguage(language: String, enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setRomanizeLanguage(language, enabled) }
    }

    fun setRomanizeAsMain(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setRomanizeAsMain(enabled) }
    }

    fun setRomanizeCyrillicByLine(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setRomanizeCyrillicByLine(enabled) }
    }

    // Redesign Stage 1 — skin + Advanced setters.
    fun setSkin(skin: Skin) {
        viewModelScope.launch { preferencesStore.setSkin(skin.key) }
    }

    /** Choosable avatar (organisation pass, 30 Nov 2026) — Settings → Profile. */
    val avatarId: StateFlow<String> = preferencesStore.avatarId.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "m1",
    )

    /** The name the user typed when picking their avatar ("" = not set yet). */
    val userName: StateFlow<String> = preferencesStore.userName.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "",
    )

    fun setAvatar(id: String) {
        viewModelScope.launch { preferencesStore.setAvatar(id) }
    }

    /** Pick an avatar AND the user's own freely-typed name, together. */
    fun setAvatarAndName(id: String, name: String) {
        viewModelScope.launch { preferencesStore.setAvatarAndName(id, name) }
    }

    /** Change only the user's name (Settings → Profile). */
    fun setUserName(name: String) {
        viewModelScope.launch { preferencesStore.setUserName(name) }
    }

    fun setEqEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setEqEnabled(enabled) }
    }

    fun setNightMode(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setNightMode(enabled) }
    }

    fun setSkipSilence(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setSkipSilence(enabled) }
    }

    fun setPersistentQueue(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setPersistentQueue(enabled) }
    }

    fun setSmartQueueEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setSmartQueueEnabled(enabled) }
    }

    fun setMiniPlayerStyle(style: String) {
        viewModelScope.launch { preferencesStore.setMiniPlayerStyle(style) }
    }

    fun setMusicFlowEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setMusicFlowEnabled(enabled) }
    }

    fun setMusicFlowAutoplay(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setMusicFlowAutoplay(enabled) }
    }

    fun setMusicFlowAutoNext(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setMusicFlowAutoNext(enabled) }
    }

    fun setMusicFlowAnimatedBg(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setMusicFlowAnimatedBg(enabled) }
    }

    fun setMusicFlowLyrics(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setMusicFlowLyrics(enabled) }
    }

    fun setMusicFlowCellularPrefetch(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setMusicFlowCellularPrefetch(enabled) }
    }

    fun setMusicFlowHideRecent(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setMusicFlowHideRecent(enabled) }
    }

    fun setFadeOutSeconds(seconds: Int) {
        viewModelScope.launch { preferencesStore.setFadeOutSeconds(seconds) }
    }

    fun setShakeToExtendTimer(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setShakeToExtendTimer(enabled) }
    }

    fun setResumeOnBluetooth(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setResumeOnBluetooth(enabled) }
    }

    fun setSpatialAudio(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setSpatialAudio(enabled) }
    }

    fun setCacheSizeMb(mb: Int) {
        viewModelScope.launch { preferencesStore.setCacheSizeMb(mb) }
    }

    fun setCacheAlertEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setCacheAlertEnabled(enabled) }
    }

    fun setRemoteClientConfigEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setRemoteClientConfigEnabled(enabled) }
    }

    fun setIpVersion(version: IpVersion) {
        viewModelScope.launch { preferencesStore.setIpVersion(version) }
    }

    // Player & Audio setters (fix/player-audio, Echo §9.6 #130–178).
    fun setWifiQualityCeiling(ceiling: QualityCeiling) {
        viewModelScope.launch { preferencesStore.setWifiQualityCeiling(ceiling) }
    }

    fun setCellularQualityCeiling(ceiling: QualityCeiling) {
        viewModelScope.launch { preferencesStore.setCellularQualityCeiling(ceiling) }
    }

    fun setCrossfadeEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setCrossfadeEnabled(enabled) }
    }

    fun setCrossfadeDurationSeconds(seconds: Int) {
        viewModelScope.launch { preferencesStore.setCrossfadeDurationSeconds(seconds) }
    }

    fun setCrossfadeGapless(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setCrossfadeGapless(enabled) }
    }

    fun setAutomixEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setAutomixEnabled(enabled) }
    }

    fun setAutomixDebugOverlay(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setAutomixDebugOverlay(enabled) }
    }

    fun setPersistentShuffle(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setPersistentShuffle(enabled) }
    }

    fun setRememberShuffleRepeat(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setRememberShuffleRepeat(enabled) }
    }

    fun setAudioNormalization(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setAudioNormalization(enabled) }
    }

    fun setLoudnessPreset(preset: LoudnessPreset) {
        viewModelScope.launch { preferencesStore.setLoudnessPreset(preset) }
    }

    fun setAudioOffload(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setAudioOffload(enabled) }
    }

    fun setUsbDacBitPerfect(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setUsbDacBitPerfect(enabled) }
    }

    fun setUsbDacVolumeMode(mode: UsbDacVolumeMode) {
        viewModelScope.launch { preferencesStore.setUsbDacVolumeMode(mode) }
    }

    fun setPreloadNext(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setPreloadNext(enabled) }
    }

    fun setPreloadLimit(limit: Int) {
        viewModelScope.launch { preferencesStore.setPreloadLimit(limit) }
    }

    fun setPreloadLyrics(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setPreloadLyrics(enabled) }
    }

    fun setShowSeekButtons(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setShowSeekButtons(enabled) }
    }

    fun setSeekAddUp(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setSeekAddUp(enabled) }
    }

    fun setDisableLoadMoreRepeatAll(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setDisableLoadMoreRepeatAll(enabled) }
    }

    fun setAutoDownloadOnLike(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setAutoDownloadOnLike(enabled) }
    }

    fun setDownloadWithMetadata(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setDownloadWithMetadata(enabled) }
    }

    fun setAutoSkipOnError(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setAutoSkipOnError(enabled) }
    }

    fun setShufflePlaylistFirst(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setShufflePlaylistFirst(enabled) }
    }

    fun setStopOnTaskClear(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setStopOnTaskClear(enabled) }
    }

    fun setPauseOnMute(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setPauseOnMute(enabled) }
    }

    fun setAutoplayOnAutomotive(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setAutoplayOnAutomotive(enabled) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setKeepScreenOn(enabled) }
    }

    fun setHistoryRetention(retention: HistoryRetention) {
        viewModelScope.launch { preferencesStore.setHistoryRetention(retention) }
    }

    fun setAudioFallbackToast(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setAudioFallbackToast(enabled) }
    }

    // ------------------------------------------------------------------
    // Appearance secondary settings (Echo §9.5.5–§9.5.7, §9.5.9)
    // ------------------------------------------------------------------

    /** Auto-playlist visibility (Echo #79–85). All default ON. */
    val autoPlaylistVisibility: StateFlow<com.mozammil.verieon.model.AutoPlaylistVisibility> =
        preferencesStore.autoPlaylistVisibility.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = com.mozammil.verieon.model.AutoPlaylistVisibility(),
        )

    fun setShowLikedPlaylist(show: Boolean) {
        viewModelScope.launch { preferencesStore.setShowLikedPlaylist(show) }
    }

    fun setShowDownloadedPlaylist(show: Boolean) {
        viewModelScope.launch { preferencesStore.setShowDownloadedPlaylist(show) }
    }

    fun setShowExportedPlaylist(show: Boolean) {
        viewModelScope.launch { preferencesStore.setShowExportedPlaylist(show) }
    }

    fun setShowTopPlaylist(show: Boolean) {
        viewModelScope.launch { preferencesStore.setShowTopPlaylist(show) }
    }

    fun setShowBottomPlaylist(show: Boolean) {
        viewModelScope.launch { preferencesStore.setShowBottomPlaylist(show) }
    }

    fun setShowCachedPlaylist(show: Boolean) {
        viewModelScope.launch { preferencesStore.setShowCachedPlaylist(show) }
    }

    fun setShowUploadedPlaylist(show: Boolean) {
        viewModelScope.launch { preferencesStore.setShowUploadedPlaylist(show) }
    }

    /** Lyrics display (Echo #86–99; #100 romanization is a separate agent's). */
    val lyricsDisplay: StateFlow<com.mozammil.verieon.model.LyricsDisplaySettings> =
        preferencesStore.lyricsDisplay.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = com.mozammil.verieon.model.LyricsDisplaySettings(),
        )

    fun setLyricsShow(show: Boolean) {
        viewModelScope.launch { preferencesStore.setLyricsShow(show) }
    }

    fun setLyricsShowOnPlayer(show: Boolean) {
        viewModelScope.launch { preferencesStore.setLyricsShowOnPlayer(show) }
    }

    fun setLyricsAnimation(animation: com.mozammil.verieon.model.LyricsAnimationStyle) {
        viewModelScope.launch { preferencesStore.setLyricsAnimation(animation) }
    }

    fun setLyricsPosition(position: com.mozammil.verieon.model.LyricsPosition) {
        viewModelScope.launch { preferencesStore.setLyricsPosition(position) }
    }

    fun setLyricsLineSpacing(spacing: Float) {
        viewModelScope.launch { preferencesStore.setLyricsLineSpacing(spacing) }
    }

    fun setLyricsGlow(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setLyricsGlow(enabled) }
    }

    fun setLyricsBlurApple(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setLyricsBlurApple(enabled) }
    }

    fun setLyricsBlurStandard(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setLyricsBlurStandard(enabled) }
    }

    fun setLyricsSwipeToChange(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setLyricsSwipeToChange(enabled) }
    }

    fun setLyricsThumbnailPlayPause(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setLyricsThumbnailPlayPause(enabled) }
    }

    fun setLyricsHideStatusBar(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setLyricsHideStatusBar(enabled) }
    }

    /** Haptics (Echo #101–106). */
    val hapticSettings: StateFlow<com.mozammil.verieon.model.HapticSettings> =
        preferencesStore.hapticSettings.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = com.mozammil.verieon.model.HapticSettings(),
        )

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setHapticsEnabled(enabled) }
    }

    fun setHapticIntensity(intensity: com.mozammil.verieon.model.HapticIntensity) {
        viewModelScope.launch { preferencesStore.setHapticIntensity(intensity) }
    }

    fun setHapticsClick(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setHapticsClick(enabled) }
    }

    fun setHapticsLongPress(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setHapticsLongPress(enabled) }
    }

    fun setHapticsScrollEdge(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setHapticsScrollEdge(enabled) }
    }

    fun setHapticsSlider(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setHapticsSlider(enabled) }
    }

    /** Ambient Mode (Echo #120–129). */
    val ambientSettings: StateFlow<com.mozammil.verieon.model.AmbientSettings> =
        preferencesStore.ambientSettings.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = com.mozammil.verieon.model.AmbientSettings(),
        )

    fun setAmbientArtSize(size: Float) {
        viewModelScope.launch { preferencesStore.setAmbientArtSize(size) }
    }

    fun setAmbientShowSongName(show: Boolean) {
        viewModelScope.launch { preferencesStore.setAmbientShowSongName(show) }
    }

    fun setAmbientShowArtistName(show: Boolean) {
        viewModelScope.launch { preferencesStore.setAmbientShowArtistName(show) }
    }

    fun setAmbientShowLyrics(show: Boolean) {
        viewModelScope.launch { preferencesStore.setAmbientShowLyrics(show) }
    }

    fun setAmbientShowArt(show: Boolean) {
        viewModelScope.launch { preferencesStore.setAmbientShowArt(show) }
    }

    fun setAmbientFullScreenArt(fullScreen: Boolean) {
        viewModelScope.launch { preferencesStore.setAmbientFullScreenArt(fullScreen) }
    }

    fun setAmbientArtLyricsSpacing(dp: Int) {
        viewModelScope.launch { preferencesStore.setAmbientArtLyricsSpacing(dp) }
    }

    fun setAmbientLyricsFontSize(sp: Int) {
        viewModelScope.launch { preferencesStore.setAmbientLyricsFontSize(sp) }
    }

    fun setAmbientLyricsLineSpacing(spacing: Float) {
        viewModelScope.launch { preferencesStore.setAmbientLyricsLineSpacing(spacing) }
    }

    fun setAmbientLyricsAnimation(animation: com.mozammil.verieon.model.LyricsAnimationStyle) {
        viewModelScope.launch { preferencesStore.setAmbientLyricsAnimation(animation) }
    }
}

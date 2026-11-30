package com.mozammil.verieon.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.domain.discovery.RecommendationSourceProvider
import com.mozammil.verieon.domain.lyrics.TranslationTone
import com.mozammil.verieon.model.ArtworkCornerRadius
import com.mozammil.verieon.model.ArtworkSize
import com.mozammil.verieon.model.AudioQuality
import com.mozammil.verieon.model.CanvasStyle
import com.mozammil.verieon.model.ContentLanguage
import com.mozammil.verieon.model.ContentRegion
import com.mozammil.verieon.model.IpVersion
import com.mozammil.verieon.model.LiquidGlassIntensity
import com.mozammil.verieon.model.LocalFolderFilterMode
import com.mozammil.verieon.model.PlayerBackground
import com.mozammil.verieon.model.ProxySettings
import com.mozammil.verieon.model.QuickPicksSource
import com.mozammil.verieon.model.RecommendationSource
import com.mozammil.verieon.model.StreamSource
import com.mozammil.verieon.ui.skin.Skin
import com.mozammil.verieon.ui.skin.SkinRegistry
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    private val recommendationSourceProvider: RecommendationSourceProvider,
) : ViewModel() {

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
    val ipVersion: StateFlow<IpVersion> = preferencesStore.ipVersion.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = IpVersion.AUTO,
    )

    /** #201 — true when a Spotify account is connected (the merge
     *  wires the real check; this branch has no Spotify auth). */
    private val _spotifyConnected = MutableStateFlow(false)
    val spotifyConnected: StateFlow<Boolean> = _spotifyConnected.asStateFlow()

    init {
        viewModelScope.launch {
            _spotifyConnected.value =
                recommendationSourceProvider.isSpotifyConnected()
        }
    }

    // --- Content (Echo #197-261) --------------------------------------
    //
    // All Content rows live in the "Content" section of SettingsScreen.
    // Defaults match Echo unless noted (force Opus and the artist
    // background video default OFF here — the app's current behaviour
    // is Auto resolution and a static banner).

    val appLanguage: StateFlow<String> = preferencesStore.appLanguage.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "system",
    )

    val contentLanguage: StateFlow<String> = preferencesStore.contentLanguage.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "system",
    )

    val contentRegion: StateFlow<String> = preferencesStore.contentRegion.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "system",
    )

    val suggestionsRegion: StateFlow<String> = preferencesStore.suggestionsRegion.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "system",
    )

    val recommendationSource: StateFlow<RecommendationSource> =
        preferencesStore.recommendationSource.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = RecommendationSource.YOUTUBE,
        )

    val quickPicksSource: StateFlow<QuickPicksSource> =
        preferencesStore.quickPicksSource.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = QuickPicksSource.QUICK_PICKS,
        )

    val randomizeHomeOrder: StateFlow<Boolean> = preferencesStore.randomizeHomeOrder.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    val showHomeHero: StateFlow<Boolean> = preferencesStore.showHomeHero.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    val showMoodsGenres: StateFlow<Boolean> = preferencesStore.showMoodsGenres.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    val hideExplicit: StateFlow<Boolean> = preferencesStore.hideExplicit.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    val hideVideoSongs: StateFlow<Boolean> = preferencesStore.hideVideoSongs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    val hideShorts: StateFlow<Boolean> = preferencesStore.hideShorts.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    val sponsorBlockEnabled: StateFlow<Boolean> = preferencesStore.sponsorBlockEnabled.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    val showSubscriberCount: StateFlow<Boolean> = preferencesStore.showSubscriberCount.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    val showArtistVideos: StateFlow<Boolean> = preferencesStore.showArtistVideos.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    val showArtistBackgroundVideo: StateFlow<Boolean> =
        preferencesStore.showArtistBackgroundVideo.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    val albumCanvas: StateFlow<Boolean> = preferencesStore.albumCanvas.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    val canvasStyle: StateFlow<CanvasStyle> = preferencesStore.canvasStyle.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CanvasStyle.WAVES,
    )

    val forceOpus: StateFlow<Boolean> = preferencesStore.forceOpus.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    val statsTopSize: StateFlow<Int> = preferencesStore.statsTopSize.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 10,
    )

    val localMinDurationMs: StateFlow<Int> = preferencesStore.localMinDurationMs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 30000,
    )

    val localIncludedFolders: StateFlow<String> = preferencesStore.localIncludedFolders.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "",
    )

    val localExcludedFolders: StateFlow<String> = preferencesStore.localExcludedFolders.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "",
    )

    val localFolderFilterMode: StateFlow<LocalFolderFilterMode> =
        preferencesStore.localFolderFilterMode.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = LocalFolderFilterMode.EXCLUDE,
        )

    val localStorageDirs: StateFlow<String> = preferencesStore.localStorageDirs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "",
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

    fun setAvatar(id: String) {
        viewModelScope.launch { preferencesStore.setAvatar(id) }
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

    // --- Content setters ----------------------------------------------

    fun setAppLanguage(code: String) {
        viewModelScope.launch { preferencesStore.setAppLanguage(code) }
    }

    fun setContentLanguage(code: String) {
        viewModelScope.launch { preferencesStore.setContentLanguage(code) }
    }

    fun setContentRegion(code: String) {
        viewModelScope.launch { preferencesStore.setContentRegion(code) }
    }

    fun setSuggestionsRegion(code: String) {
        viewModelScope.launch { preferencesStore.setSuggestionsRegion(code) }
    }

    fun setRecommendationSource(source: RecommendationSource) {
        viewModelScope.launch { preferencesStore.setRecommendationSource(source) }
    }

    fun setQuickPicksSource(source: QuickPicksSource) {
        viewModelScope.launch { preferencesStore.setQuickPicksSource(source) }
    }

    fun setRandomizeHomeOrder(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setRandomizeHomeOrder(enabled) }
    }

    fun setShowHomeHero(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setShowHomeHero(enabled) }
    }

    fun setShowMoodsGenres(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setShowMoodsGenres(enabled) }
    }

    fun setHideExplicit(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setHideExplicit(enabled) }
    }

    fun setHideVideoSongs(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setHideVideoSongs(enabled) }
    }

    fun setHideShorts(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setHideShorts(enabled) }
    }

    fun setSponsorBlockEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setSponsorBlockEnabled(enabled) }
    }

    fun setShowSubscriberCount(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setShowSubscriberCount(enabled) }
    }

    fun setShowArtistVideos(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setShowArtistVideos(enabled) }
    }

    fun setShowArtistBackgroundVideo(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setShowArtistBackgroundVideo(enabled) }
    }

    fun setAlbumCanvas(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setAlbumCanvas(enabled) }
    }

    fun setCanvasStyle(style: CanvasStyle) {
        viewModelScope.launch { preferencesStore.setCanvasStyle(style) }
    }

    fun setForceOpus(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setForceOpus(enabled) }
    }

    fun setStatsTopSize(size: Int) {
        viewModelScope.launch { preferencesStore.setStatsTopSize(size) }
    }

    fun setLocalMinDurationMs(ms: Int) {
        viewModelScope.launch { preferencesStore.setLocalMinDurationMs(ms) }
    }

    fun setLocalIncludedFolders(value: String) {
        viewModelScope.launch { preferencesStore.setLocalIncludedFolders(value) }
    }

    fun setLocalExcludedFolders(value: String) {
        viewModelScope.launch { preferencesStore.setLocalExcludedFolders(value) }
    }

    fun setLocalFolderFilterMode(mode: LocalFolderFilterMode) {
        viewModelScope.launch { preferencesStore.setLocalFolderFilterMode(mode) }
    }

    fun setLocalStorageDirs(value: String) {
        viewModelScope.launch { preferencesStore.setLocalStorageDirs(value) }
    }
}

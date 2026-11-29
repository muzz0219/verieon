package com.mozammil.octave.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.octave.data.local.PreferencesStore
import com.mozammil.octave.domain.lyrics.TranslationTone
import com.mozammil.octave.model.AudioQuality
import com.mozammil.octave.model.LiquidGlassIntensity
import com.mozammil.octave.model.ProxySettings
import com.mozammil.octave.model.StreamSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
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

    /** Ambient Mode (Slice 2.1c): artwork-driven colours, default ON. */
    val ambientMode: StateFlow<Boolean> = preferencesStore.ambientMode.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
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

    /** Hinglish romanization for Devanagari lyrics (default ON). Offline. */
    val lyricsRomanize: StateFlow<Boolean> =
        preferencesStore.lyricsRomanize.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = true,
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

    /** Test the proxy with a short-timeout request (T17). */
    fun testProxyConnection() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val settings = preferencesStore.proxySettings.first()
            _proxyTestResult.value = "Testing…"
            _proxyTestResult.value =
                com.mozammil.octave.data.network.ProxyTester.testConnection(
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

    fun setAmbientMode(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setAmbientMode(enabled) }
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

    // Slice 2.4 lyrics setters (ARCHITECTURE.md §9.1 Lyrics).
    fun setLyricsTranslation(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setLyricsTranslation(enabled) }
    }

    fun setLyricsRomanize(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setLyricsRomanize(enabled) }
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
}

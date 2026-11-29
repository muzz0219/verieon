package com.mozammil.octave.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import com.mozammil.octave.domain.lyrics.TranslationTone
import com.mozammil.octave.model.AudioQuality
import com.mozammil.octave.model.IpVersion
import com.mozammil.octave.model.LiquidGlassIntensity
import com.mozammil.octave.model.ProxySettings
import com.mozammil.octave.model.ProxyType
import com.mozammil.octave.model.StreamSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "octave_prefs",
)

@Singleton
class PreferencesStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val dataSaverKey = booleanPreferencesKey("data_saver")
    private val audioQualityKey = stringPreferencesKey("audio_quality")
    private val accentColorKey = stringPreferencesKey("accent_color")
    private val pauseListenHistoryKey = booleanPreferencesKey("pause_listen_history")
    private val pauseSearchHistoryKey = booleanPreferencesKey("pause_search_history")
    private val ambientModeKey = booleanPreferencesKey("ambient_mode")
    private val showCodecKey = booleanPreferencesKey("show_codec")
    private val liquidGlassKey = booleanPreferencesKey("liquid_glass")
    private val liquidGlassIntensityKey = stringPreferencesKey("liquid_glass_intensity")
    private val liquidGlassTintKey = booleanPreferencesKey("liquid_glass_tint_from_artwork")

    // --- Slice F (ARCHITECTURE.md §9.5 / §6.1.1) -------------------
    private val streamSourceKey = stringPreferencesKey("stream_source")
    private val ipVersionKey = stringPreferencesKey("ip_version")
    private val proxyEnabledKey = booleanPreferencesKey("proxy_enabled")
    private val proxyTypeKey = stringPreferencesKey("proxy_type")
    private val proxyHostKey = stringPreferencesKey("proxy_host")
    private val proxyPortKey = stringPreferencesKey("proxy_port")
    private val proxyUsernameKey = stringPreferencesKey("proxy_username")
    private val proxyPasswordKey = stringPreferencesKey("proxy_password")
    private val remoteClientConfigKey = booleanPreferencesKey("remote_client_config")
    private val remoteClientsJsonKey = stringPreferencesKey("remote_clients_json")
    private val remoteConfigFetchedAtKey = stringPreferencesKey("remote_config_fetched_at")

    // --- Slice 2.4 (ARCHITECTURE.md §9.1 Lyrics) -------------------
    private val lyricsTranslationKey = booleanPreferencesKey("lyrics_translation")
    private val lyricsRomanizeKey = booleanPreferencesKey("lyrics_romanize")
    private val lyricsTextSizeKey = intPreferencesKey("lyrics_text_size")
    private val lyricsAutoScrollKey = booleanPreferencesKey("lyrics_auto_scroll")
    private val lyricsTapToSeekKey = booleanPreferencesKey("lyrics_tap_to_seek")
    private val translationToneKey = stringPreferencesKey("translation_tone")
    private val translationDisclosureShownKey =
        booleanPreferencesKey("translation_disclosure_shown")

    // --- Slice 2.3 (ARCHITECTURE.md §9.1 / §9.5 R-CACHE) -----------
    private val downloadOnWifiOnlyKey = booleanPreferencesKey("download_on_wifi_only")
    private val smartDownloadsKey = booleanPreferencesKey("smart_downloads")
    private val cacheSizeMbKey = intPreferencesKey("cache_size_mb")
    private val cacheAlertEnabledKey = booleanPreferencesKey("cache_alert_enabled")
    private val cacheAlertThresholdMbKey = intPreferencesKey("cache_alert_threshold_mb")
    private val batteryOptimisationPromptedKey =
        booleanPreferencesKey("battery_optimisation_prompted")

    val dataSaver: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[dataSaverKey] ?: false
    }

    suspend fun setDataSaver(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[dataSaverKey] = enabled
        }
    }

    /**
     * Stream quality (ARCHITECTURE.md §6.1/§9.1, Slice 2.1b).
     * Default [AudioQuality.HIGH] — always the best audio-only
     * format YouTube serves (up to ~160 kbps Opus for free
     * accounts; itag 141 ~256 kbps AAC is probably Premium-only
     * and unverified — no lossless).
     * AUTO takes the best unless Data Saver is on, then the lowest.
     */
    val audioQuality: Flow<AudioQuality> = context.dataStore.data.map { prefs ->
        AudioQuality.fromKey(prefs[audioQualityKey])
    }

    suspend fun setAudioQuality(quality: AudioQuality) {
        context.dataStore.edit { prefs ->
            prefs[audioQualityKey] = quality.key
        }
    }

    /** Accent colour key (ARCHITECTURE.md §6.4, Slice 2.1 plumbing).
     *  One of: deep_purple, teal, amber, rose, green, blue. */
    val accentColor: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[accentColorKey] ?: "deep_purple"
    }

    suspend fun setAccentColor(accentKey: String) {
        context.dataStore.edit { prefs ->
            prefs[accentColorKey] = accentKey
        }
    }

    /** Pause listening history (ARCHITECTURE.md §6.4, Slice 2.2).
     *  Default false — history is recorded. When on, no play, complete
     *  or skip is written to history or ai_events. */
    val pauseListenHistory: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[pauseListenHistoryKey] ?: false
    }

    suspend fun setPauseListenHistory(paused: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[pauseListenHistoryKey] = paused
        }
    }

    /** Pause search history (ARCHITECTURE.md §6.4, Slice 2.2).
     *  Default false — searches are recorded. When on, no query is
     *  written to recent_searches. */
    val pauseSearchHistory: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[pauseSearchHistoryKey] ?: false
    }

    suspend fun setPauseSearchHistory(paused: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[pauseSearchHistoryKey] = paused
        }
    }

    /**
     * Ambient Mode (ARCHITECTURE.md §9.1/§11, Slice 2.1b/2.1c).
     * Default ON: Now Playing takes its colours and glow from the
     * current song's album art. When OFF, the player uses the
     * default dark-theme colours with no artwork tint or glow.
     */
    val ambientMode: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[ambientModeKey] ?: true
    }

    suspend fun setAmbientMode(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[ambientModeKey] = enabled
        }
    }

    /**
     * Show codec info (ARCHITECTURE.md §9.1, Slice 2.1c). Default
     * ON: Now Playing shows the resolved stream as a small line,
     * e.g. "Opus 251 · ~160 kbps".
     */
    val showCodec: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[showCodecKey] ?: true
    }

    suspend fun setShowCodec(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[showCodecKey] = enabled
        }
    }

    /**
     * Liquid Glass (ARCHITECTURE.md §11, Slice 2.1e). Octave's own
     * small set — NOT Echo's 13 Liquid Glass settings (superseded).
     * Default ON: Now Playing gets the glassy translucent player
     * background with real blur. When OFF, the existing player
     * background (gradient/blur/minimal) applies instead.
     */
    val liquidGlass: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[liquidGlassKey] ?: true
    }

    suspend fun setLiquidGlass(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[liquidGlassKey] = enabled
        }
    }

    /**
     * Liquid Glass intensity (Slice 2.1e). Default MEDIUM — blur
     * radius + gloss strength both scale with it.
     */
    val liquidGlassIntensity: Flow<LiquidGlassIntensity> =
        context.dataStore.data.map { prefs ->
            LiquidGlassIntensity.fromKey(prefs[liquidGlassIntensityKey])
        }

    suspend fun setLiquidGlassIntensity(intensity: LiquidGlassIntensity) {
        context.dataStore.edit { prefs ->
            prefs[liquidGlassIntensityKey] = intensity.key
        }
    }

    /**
     * Tint the glass from the artwork (Slice 2.1e). Default ON.
     * When OFF the glass is neutral dark; when ON the glass takes
     * its tint from the artwork colours (Ambient Mode supplies them).
     */
    val liquidGlassTintFromArtwork: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[liquidGlassTintKey] ?: true
    }

    suspend fun setLiquidGlassTintFromArtwork(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[liquidGlassTintKey] = enabled
        }
    }

    // ------------------------------------------------------------------
    // Slice F settings (ARCHITECTURE.md §9.5 / §6.1.1)
    // ------------------------------------------------------------------

    /**
     * Stream source (R-STREAM). Default AUTO — the verified two-pass
     * resolve. BEST_QUALITY is Opus-only and fails honestly when no
     * Opus stream exists; COMPATIBILITY takes combined itag 18 first.
     */
    val streamSource: Flow<StreamSource> = context.dataStore.data.map { prefs ->
        StreamSource.fromKey(prefs[streamSourceKey])
    }

    suspend fun setStreamSource(source: StreamSource) {
        context.dataStore.edit { prefs ->
            prefs[streamSourceKey] = source.key
        }
    }

    /**
     * Network IP version (R-NET). Default AUTO — the system default.
     * Force IPv4 when a broken IPv6 network blocks playback.
     */
    val ipVersion: Flow<IpVersion> = context.dataStore.data.map { prefs ->
        IpVersion.fromKey(prefs[ipVersionKey])
    }

    suspend fun setIpVersion(version: IpVersion) {
        context.dataStore.edit { prefs ->
            prefs[ipVersionKey] = version.key
        }
    }

    /** Proxy group (R-PROXY): one settings object, kept in sync by the UI. */
    val proxySettings: Flow<ProxySettings> = context.dataStore.data.map { prefs ->
        ProxySettings(
            enabled = prefs[proxyEnabledKey] ?: false,
            type = ProxyType.fromKey(prefs[proxyTypeKey]),
            host = prefs[proxyHostKey].orEmpty(),
            port = prefs[proxyPortKey]?.toIntOrNull() ?: 8080,
            username = prefs[proxyUsernameKey].orEmpty(),
            password = prefs[proxyPasswordKey].orEmpty(),
        )
    }

    suspend fun setProxySettings(settings: ProxySettings) {
        context.dataStore.edit { prefs ->
            prefs[proxyEnabledKey] = settings.enabled
            prefs[proxyTypeKey] = settings.type.key
            prefs[proxyHostKey] = settings.host
            prefs[proxyPortKey] = settings.port.toString()
            prefs[proxyUsernameKey] = settings.username
            prefs[proxyPasswordKey] = settings.password
        }
    }

    /**
     * Remote client config toggle (§6.1.1). Default ON — the app may
     * fetch a signed remote `clients.json`. Off means bundled only.
     * One-line disclosure: the fetch sends nothing but the request
     * itself (§6.5).
     */
    val remoteClientConfigEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[remoteClientConfigKey] ?: true
    }

    suspend fun setRemoteClientConfigEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[remoteClientConfigKey] = enabled
        }
    }

    /** Last good remote config JSON (verified when fetched). */
    val remoteClientsJson: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[remoteClientsJsonKey].orEmpty()
    }

    suspend fun setRemoteClientsJson(json: String) {
        context.dataStore.edit { prefs ->
            prefs[remoteClientsJsonKey] = json
        }
    }

    /** When the remote config was last fetched (epoch ms, as text). */
    val remoteConfigFetchedAt: Flow<Long?> = context.dataStore.data.map { prefs ->
        prefs[remoteConfigFetchedAtKey]?.toLongOrNull()
    }

    suspend fun setRemoteConfigFetchedAt(epochMs: Long) {
        context.dataStore.edit { prefs ->
            prefs[remoteConfigFetchedAtKey] = epochMs.toString()
        }
    }

    // ------------------------------------------------------------------
    // Slice 2.3 download + cache settings (ARCHITECTURE.md §9.1)
    // ------------------------------------------------------------------

    /**
     * Download on Wi-Fi only (default ON — §9.1). When on, downloads
     * wait for Wi-Fi instead of using mobile data. Data Saver also
     * blocks mobile downloads (§7.2).
     */
    val downloadOnWifiOnly: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[downloadOnWifiOnlyKey] ?: true
    }

    suspend fun setDownloadOnWifiOnly(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[downloadOnWifiOnlyKey] = enabled
        }
    }

    /**
     * Smart downloads (default OFF): songs finished 3+ times quietly
     * download themselves on Wi-Fi (§7.3 auto-promote). The daily-mix
     * variant of this ships with Octave Mind in 3.1.
     */
    val smartDownloads: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[smartDownloadsKey] ?: false
    }

    suspend fun setSmartDownloads(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[smartDownloadsKey] = enabled
        }
    }

    /**
     * Stream-cache cap in MB (default 1024 — §9.1). The LRU evictor
     * reads it when the cache is first created; a change applies on
     * the next app start.
     */
    val cacheSizeMb: Flow<Long> = context.dataStore.data.map { prefs ->
        (prefs[cacheSizeMbKey] ?: 1024).toLong()
    }

    suspend fun setCacheSizeMb(mb: Int) {
        context.dataStore.edit { prefs ->
            prefs[cacheSizeMbKey] = mb
        }
    }

    /**
     * Cache alerts, R-CACHE (§9.5): notify when the stream cache
     * grows past [cacheAlertThresholdMb]. Default OFF — an alert the
     * user never asked for is spam.
     */
    val cacheAlertEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[cacheAlertEnabledKey] ?: false
    }

    suspend fun setCacheAlertEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[cacheAlertEnabledKey] = enabled
        }
    }

    /** Cache-alert threshold in MB (default 1024). */
    val cacheAlertThresholdMb: Flow<Long> = context.dataStore.data.map { prefs ->
        (prefs[cacheAlertThresholdMbKey] ?: 1024).toLong()
    }

    suspend fun setCacheAlertThresholdMb(mb: Long) {
        context.dataStore.edit { prefs ->
            prefs[cacheAlertThresholdMbKey] = mb.toInt()
        }
    }

    // ------------------------------------------------------------------
    // Slice 2.4 lyrics settings (ARCHITECTURE.md §9.1 Lyrics)
    // ------------------------------------------------------------------

    /**
     * Lyric translation (default OFF — Rule 0.5): the lyric text
     * leaves the phone when this is on, so the first enable shows
     * the disclosure "Lyrics text is sent to a translation service."
     */
    val lyricsTranslation: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[lyricsTranslationKey] ?: false
    }

    suspend fun setLyricsTranslation(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[lyricsTranslationKey] = enabled
        }
    }

    /**
     * Hinglish romanization (default ON for Devanagari lyrics):
     * show the Roman-Hindi line under the original. Offline —
     * ICU + our own post-rules, nothing leaves the phone.
     */
    val lyricsRomanize: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[lyricsRomanizeKey] ?: true
    }

    suspend fun setLyricsRomanize(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[lyricsRomanizeKey] = enabled
        }
    }

    /** Lyrics text size in sp (default 24 — §9.1). */
    val lyricsTextSize: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[lyricsTextSizeKey] ?: 24
    }

    suspend fun setLyricsTextSize(sp: Int) {
        context.dataStore.edit { prefs ->
            prefs[lyricsTextSizeKey] = sp.coerceIn(14, 32)
        }
    }

    /** Auto-scroll the synced lyrics with the playback position (default ON). */
    val lyricsAutoScroll: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[lyricsAutoScrollKey] ?: true
    }

    suspend fun setLyricsAutoScroll(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[lyricsAutoScrollKey] = enabled
        }
    }

    /** Tap a lyric line to seek to it (default ON). */
    val lyricsTapToSeek: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[lyricsTapToSeekKey] ?: true
    }

    suspend fun setLyricsTapToSeek(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[lyricsTapToSeekKey] = enabled
        }
    }

    /** Translation tone (R-TONE, §7.4): Neutral / Formal / Casual, one tone for all providers. */
    val translationTone: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[translationToneKey] ?: TranslationTone.NEUTRAL.key
    }

    suspend fun setTranslationTone(tone: TranslationTone) {
        context.dataStore.edit { prefs ->
            prefs[translationToneKey] = tone.key
        }
    }

    /**
     * Internal state, not a Settings row (§6.4): whether the
     * translation disclosure has been shown once.
     */
    val translationDisclosureShown: Flow<Boolean> =
        context.dataStore.data.map { prefs ->
            prefs[translationDisclosureShownKey] ?: false
        }

    suspend fun setTranslationDisclosureShown(shown: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[translationDisclosureShownKey] = shown
        }
    }

    /**
     * Internal state, not a Settings row (§6.4): whether the
     * battery-optimisation onboarding has been shown once.
     */
    val batteryOptimisationPrompted: Flow<Boolean> =
        context.dataStore.data.map { prefs ->
            prefs[batteryOptimisationPromptedKey] ?: false
        }

    suspend fun setBatteryOptimisationPrompted(prompted: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[batteryOptimisationPromptedKey] = prompted
        }
    }
}

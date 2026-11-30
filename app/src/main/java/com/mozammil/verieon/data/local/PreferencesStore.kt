package com.mozammil.verieon.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import com.mozammil.verieon.domain.discovery.HomeShortcuts
import com.mozammil.verieon.domain.lyrics.TranslationTone
import com.mozammil.verieon.model.AmbientSettings
import com.mozammil.verieon.model.ArtworkCornerRadius
import com.mozammil.verieon.model.ArtworkSize
import com.mozammil.verieon.model.AudioQuality
import com.mozammil.verieon.model.AutoPlaylistVisibility
import com.mozammil.verieon.model.HapticIntensity
import com.mozammil.verieon.model.HapticSettings
import com.mozammil.verieon.model.HomeShortcut
import com.mozammil.verieon.model.IpVersion
import com.mozammil.verieon.model.LiquidGlassIntensity
import com.mozammil.verieon.model.LyricsAnimationStyle
import com.mozammil.verieon.model.LyricsDisplaySettings
import com.mozammil.verieon.model.LyricsPosition
import com.mozammil.verieon.model.PlayerBackground
import com.mozammil.verieon.model.ProxySettings
import com.mozammil.verieon.model.ProxyType
import com.mozammil.verieon.model.StreamSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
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

    /**
     * Hotfix 2.2 — every read goes through this flow. A corrupt
     * prefs file (half-written by a crash, or left by the older
     * install) makes DataStore's `data` throw on collection, and
     * the app collects these flows in unguarded `scope.launch`
     * blocks (PlayerManager, EqualizerManager, SleepTimer) — an
     * uncaught throw there is a process death on first play after
     * an update, while a fresh install (no old file) plays fine.
     * With the catch, a corrupt file degrades to defaults instead
     * of crashing; the next successful edit rewrites the file.
     */
    private val safeData: Flow<Preferences> =
        context.dataStore.data.catch { emit(emptyPreferences()) }

    private val dataSaverKey = booleanPreferencesKey("data_saver")
    private val audioQualityKey = stringPreferencesKey("audio_quality")
    private val accentColorKey = stringPreferencesKey("accent_color")
    private val pauseListenHistoryKey = booleanPreferencesKey("pause_listen_history")
    private val libraryGridSizeKey = stringPreferencesKey("library_grid_size")
    private val librarySongsSortDescKey = booleanPreferencesKey("library_songs_sort_desc")
    private val libraryAlbumsSortDescKey = booleanPreferencesKey("library_albums_sort_desc")
    private val libraryArtistsSortDescKey = booleanPreferencesKey("library_artists_sort_desc")
    private val libraryPlaylistsSortDescKey =
        booleanPreferencesKey("library_playlists_sort_desc")
    private val pauseSearchHistoryKey = booleanPreferencesKey("pause_search_history")
    private val skinKeyPref = stringPreferencesKey("skin")

    // --- Redesign Stage 2, Aurora Mood Dial -------------------------
    // One palette offset per mood tag (Focus / Workout / Night):
    // the app learns "your Night is deep violet, your Workout is
    // ember gold" from the user's drags. Offset in [-1, 1], 0 =
    // "From artwork". The current tag is remembered too.
    private val moodDialTagKey = stringPreferencesKey("mood_dial_tag")
    private val moodDialOffsetFocusKey = floatPreferencesKey("mood_dial_offset_focus")
    private val moodDialOffsetWorkoutKey = floatPreferencesKey("mood_dial_offset_workout")
    private val moodDialOffsetNightKey = floatPreferencesKey("mood_dial_offset_night")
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
    private val lyricsTextSizeKey = intPreferencesKey("lyrics_text_size")
    private val lyricsAutoScrollKey = booleanPreferencesKey("lyrics_auto_scroll")
    private val lyricsTapToSeekKey = booleanPreferencesKey("lyrics_tap_to_seek")
    private val translationToneKey = stringPreferencesKey("translation_tone")
    private val translationDisclosureShownKey =
        booleanPreferencesKey("translation_disclosure_shown")

    // --- Slice 2.5 (ARCHITECTURE.md §9.1 Playback) -----------------
    private val eqEnabledKey = booleanPreferencesKey("eq_enabled")
    private val eqPresetKey = stringPreferencesKey("eq_preset")
    private val nightModeKey = booleanPreferencesKey("night_mode")
    private val skipSilenceKey = booleanPreferencesKey("skip_silence")
    private val skipSilenceModeKey = stringPreferencesKey("skip_silence_mode")
    private val persistentQueueKey = booleanPreferencesKey("persistent_queue")
    private val smartQueueEnabledKey = booleanPreferencesKey("smart_queue_enabled")
    private val fadeOutSecondsKey = intPreferencesKey("fade_out_seconds")
    private val shakeToExtendTimerKey = booleanPreferencesKey("shake_to_extend_timer")
    private val resumeOnBluetoothKey = booleanPreferencesKey("resume_on_bluetooth")
    private val spatialAudioKey = booleanPreferencesKey("spatial_audio")
    private val spatialWidthKey = intPreferencesKey("spatial_width")
    // Wake-up alarm config (Slice 2.5, §7.2) — internal state, not a
    // Settings row (§6.4): the alarm time the user set.
    private val alarmEnabledKey = booleanPreferencesKey("alarm_enabled")
    private val alarmHourKey = intPreferencesKey("alarm_hour")
    private val alarmMinuteKey = intPreferencesKey("alarm_minute")
    private val alarmRepeatDailyKey = booleanPreferencesKey("alarm_repeat_daily")

    // --- Slice 2.3 (ARCHITECTURE.md §9.1 / §9.5 R-CACHE) -----------
    private val downloadOnWifiOnlyKey = booleanPreferencesKey("download_on_wifi_only")
    private val smartDownloadsKey = booleanPreferencesKey("smart_downloads")
    private val cacheSizeMbKey = intPreferencesKey("cache_size_mb")
    private val cacheAlertEnabledKey = booleanPreferencesKey("cache_alert_enabled")
    private val cacheAlertThresholdMbKey = intPreferencesKey("cache_alert_threshold_mb")
    private val batteryOptimisationPromptedKey =
        booleanPreferencesKey("battery_optimisation_prompted")

    // --- Slice 2.6 (R-SHORTCUTS) ------------------------------------
    // Home shortcuts: up to 6 destinations, one JSON array string
    // (see HomeShortcuts for the codec + cap/dedupe rules).
    private val homeShortcutsKey = stringPreferencesKey("home_shortcuts")

    val homeShortcuts: Flow<List<HomeShortcut>> =
        safeData.map { prefs ->
            HomeShortcuts.decode(prefs[homeShortcutsKey])
        }

    suspend fun setHomeShortcuts(shortcuts: List<HomeShortcut>) {
        context.dataStore.edit { prefs ->
            prefs[homeShortcutsKey] = HomeShortcuts.encode(shortcuts)
        }
    }

    val dataSaver: Flow<Boolean> = safeData.map { prefs ->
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
    val audioQuality: Flow<AudioQuality> = safeData.map { prefs ->
        AudioQuality.fromKey(prefs[audioQualityKey])
    }

    suspend fun setAudioQuality(quality: AudioQuality) {
        context.dataStore.edit { prefs ->
            prefs[audioQualityKey] = quality.key
        }
    }

    /** Accent colour key (ARCHITECTURE.md §6.4, Slice 2.1 plumbing).
     *  One of: deep_purple, teal, amber, rose, green, blue. */
    val accentColor: Flow<String> = safeData.map { prefs ->
        prefs[accentColorKey] ?: "deep_purple"
    }

    suspend fun setAccentColor(accentKey: String) {
        context.dataStore.edit { prefs ->
            prefs[accentColorKey] = accentKey
        }
    }

    /**
     * Skin key (redesign Stage 1 — directions-spec.md). One of the
     * ten [com.mozammil.verieon.ui.skin.SkinRegistry] keys, default
     * "aurora". Unknown stored values are resolved to Aurora by
     * SkinRegistry.forKey, so a bad value can never leave the app
     * skinless. Persists across restarts.
     */
    val skinKey: Flow<String> = safeData.map { prefs ->
        prefs[skinKeyPref] ?: "aurora"
    }

    suspend fun setSkin(key: String) {
        context.dataStore.edit { prefs ->
            prefs[skinKeyPref] = key
        }
    }

    // --- Style B avatars (3D), 30 Nov 2026 ----------------------
    // The plain profile icon in the bottom nav becomes one of ten
    // 3D avatar images (ui/avatar, drawables avatar_b_*). Three
    // keys, one hard rule: once [avatarChosen] is true it is NEVER
    // set back to false anywhere in the app — the first-run popup
    // can appear exactly once. Picking sets the id AND the flag
    // together; dismissing the popup without a pick assigns the
    // default id AND the flag. There is no code path that writes an
    // avatar without the flag.
    //
    // The avatars are NAMELESS (user's rule): [userName] is the name
    // the user typed freely when picking the avatar. It is stored
    // separately, never assigned by the app, and editable in
    // Settings → Profile.
    private val avatarIdKey = stringPreferencesKey("avatar_id")
    private val avatarChosenKey = booleanPreferencesKey("avatar_chosen")
    private val userNameKey = stringPreferencesKey("user_name")

    /** Stored avatar id (default "m1" until the user picks). */
    val avatarId: Flow<String> = safeData.map { prefs ->
        prefs[avatarIdKey] ?: "m1"
    }

    /** True once the user has picked, or dismissed the first-run popup. */
    val avatarChosen: Flow<Boolean> = safeData.map { prefs ->
        prefs[avatarChosenKey] ?: false
    }

    /** The name the user typed when picking their avatar ("" = not set yet). */
    val userName: Flow<String> = safeData.map { prefs ->
        prefs[userNameKey] ?: ""
    }

    /** Pick an avatar: stores the id and marks the choice done, together. */
    suspend fun setAvatar(id: String) {
        context.dataStore.edit { prefs ->
            prefs[avatarIdKey] = id
            prefs[avatarChosenKey] = true
        }
    }

    /** Pick an avatar AND the user's own name, stored together. */
    suspend fun setAvatarAndName(id: String, name: String) {
        context.dataStore.edit { prefs ->
            prefs[avatarIdKey] = id
            prefs[avatarChosenKey] = true
            prefs[userNameKey] = name.trim()
        }
    }

    /** Change only the user's name (Settings → Profile). */
    suspend fun setUserName(name: String) {
        context.dataStore.edit { prefs ->
            prefs[userNameKey] = name.trim()
        }
    }

    /** First-run popup dismissed without a pick: default avatar + done flag. */
    suspend fun dismissAvatarPicker() {
        context.dataStore.edit { prefs ->
            if (prefs[avatarIdKey] == null) prefs[avatarIdKey] = "m1"
            prefs[avatarChosenKey] = true
        }
    }

    // Verieon backend (integrations, 30 Nov 2026): the anonymous
    // analytics device id, the admin session cookie, and Listen
    // Together rejoin tokens. The device id is a random UUID made
    // once on first launch — no account, no personal data. The
    // admin cookie is the owner's own session on their own device
    // (7-day TTL, server-side). A room token is a rejoin credential:
    // anyone holding one can connect as that member, so tokens
    // never leave the device and are never shown to other members.
    private val analyticsDeviceIdKey = stringPreferencesKey("analytics_device_id")
    private val adminSessionCookieKey = stringPreferencesKey("admin_session_cookie")

    /** Anonymous analytics device id (null until first generated). */
    val analyticsDeviceId: Flow<String?> = safeData.map { prefs ->
        prefs[analyticsDeviceIdKey]
    }

    suspend fun setAnalyticsDeviceId(id: String) {
        context.dataStore.edit { prefs ->
            prefs[analyticsDeviceIdKey] = id
        }
    }

    /** Admin session cookie value (null = not signed in). */
    val adminSessionCookie: Flow<String?> = safeData.map { prefs ->
        prefs[adminSessionCookieKey]
    }

    suspend fun setAdminSessionCookie(cookie: String?) {
        context.dataStore.edit { prefs ->
            if (cookie == null) prefs.remove(adminSessionCookieKey)
            else prefs[adminSessionCookieKey] = cookie
        }
    }

    /** Rejoin token for one room code (null = never joined / left). */
    fun roomToken(code: String): Flow<String?> = safeData.map { prefs ->
        prefs[stringPreferencesKey("listen_token_$code")]
    }

    suspend fun setRoomToken(code: String, token: String) {
        context.dataStore.edit { prefs ->
            prefs[stringPreferencesKey("listen_token_$code")] = token
        }
    }

    suspend fun clearRoomToken(code: String) {
        context.dataStore.edit { prefs ->
            prefs.remove(stringPreferencesKey("listen_token_$code"))
        }
    }

    /**
     * Mood Dial (redesign Stage 2, Aurora): the tag the dial is
     * currently remembering for (Focus / Workout / Night), default
     * Focus. Stored as the tag key; unknown values resolve to Focus.
     */
    val moodDialTag: Flow<String> = safeData.map { prefs ->
        prefs[moodDialTagKey] ?: "focus"
    }

    suspend fun setMoodDialTag(tagKey: String) {
        context.dataStore.edit { prefs ->
            prefs[moodDialTagKey] = tagKey
        }
    }

    /**
     * The dial offset remembered for one mood tag, in [-1, 1]
     * (0 = "From artwork"). Each tag has its own key, so dragging
     * the dial on Night never moves the offset learned for Workout.
     * A corrupt or out-of-range stored value clamps back into range.
     */
    fun moodDialOffset(tagKey: String): Flow<Float> = safeData.map { prefs ->
        val key = when (tagKey) {
            "workout" -> moodDialOffsetWorkoutKey
            "night" -> moodDialOffsetNightKey
            else -> moodDialOffsetFocusKey
        }
        (prefs[key] ?: 0f).coerceIn(-1f, 1f)
    }

    suspend fun setMoodDialOffset(tagKey: String, offset: Float) {
        val key = when (tagKey) {
            "workout" -> moodDialOffsetWorkoutKey
            "night" -> moodDialOffsetNightKey
            else -> moodDialOffsetFocusKey
        }
        context.dataStore.edit { prefs ->
            prefs[key] = offset.coerceIn(-1f, 1f)
        }
    }

    /** Pause listening history (ARCHITECTURE.md §6.4, Slice 2.2).
     *  Default false — history is recorded. When on, no play, complete
     *  or skip is written to history or ai_events. */
    val pauseListenHistory: Flow<Boolean> = safeData.map { prefs ->
        prefs[pauseListenHistoryKey] ?: false
    }

    suspend fun setPauseListenHistory(paused: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[pauseListenHistoryKey] = paused
        }
    }

    /**
     * Library grid size (organisation pass, §13.3 item 3). "big" =
     * 2 columns, "small" = 3 columns. Default "big". Any unknown
     * stored value resolves to "big" in the ViewModel.
     */
    val libraryGridSize: Flow<String> = safeData.map { prefs ->
        prefs[libraryGridSizeKey] ?: "big"
    }

    suspend fun setLibraryGridSize(size: String) {
        context.dataStore.edit { prefs ->
            prefs[libraryGridSizeKey] = size
        }
    }

    /**
     * Library sort direction, one flag per tab (organisation pass,
     * §13.3 item 2/3). Defaults match each tab's natural sort order:
     * Songs (Recently added) and Playlists (Recently updated) are
     * newest-first, Albums/Artists (A–Z) are ascending.
     */
    val librarySongsSortDescending: Flow<Boolean> = safeData.map { prefs ->
        prefs[librarySongsSortDescKey] ?: true
    }

    suspend fun setLibrarySongsSortDescending(descending: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[librarySongsSortDescKey] = descending
        }
    }

    val libraryAlbumsSortDescending: Flow<Boolean> = safeData.map { prefs ->
        prefs[libraryAlbumsSortDescKey] ?: false
    }

    suspend fun setLibraryAlbumsSortDescending(descending: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[libraryAlbumsSortDescKey] = descending
        }
    }

    val libraryArtistsSortDescending: Flow<Boolean> = safeData.map { prefs ->
        prefs[libraryArtistsSortDescKey] ?: false
    }

    suspend fun setLibraryArtistsSortDescending(descending: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[libraryArtistsSortDescKey] = descending
        }
    }

    val libraryPlaylistsSortDescending: Flow<Boolean> = safeData.map { prefs ->
        prefs[libraryPlaylistsSortDescKey] ?: true
    }

    suspend fun setLibraryPlaylistsSortDescending(descending: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[libraryPlaylistsSortDescKey] = descending
        }
    }

    /** Pause search history (ARCHITECTURE.md §6.4, Slice 2.2).
     *  Default false — searches are recorded. When on, no query is
     *  written to recent_searches. */
    val pauseSearchHistory: Flow<Boolean> = safeData.map { prefs ->
        prefs[pauseSearchHistoryKey] ?: false
    }

    suspend fun setPauseSearchHistory(paused: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[pauseSearchHistoryKey] = paused
        }
    }

    /**
     * Show codec info (ARCHITECTURE.md §9.1, Slice 2.1c). Default
     * ON: Now Playing shows the resolved stream as a small line,
     * e.g. "Opus 251 · ~160 kbps".
     */
    val showCodec: Flow<Boolean> = safeData.map { prefs ->
        prefs[showCodecKey] ?: true
    }

    suspend fun setShowCodec(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[showCodecKey] = enabled
        }
    }

    /**
     * Liquid Glass (ARCHITECTURE.md §11, Slice 2.1e). Verieon's own
     * small set — NOT Echo's 13 Liquid Glass settings (superseded).
     * Default ON: Now Playing gets the glassy translucent player
     * background with real blur. When OFF, the existing player
     * background (gradient/blur/minimal) applies instead.
     */
    val liquidGlass: Flow<Boolean> = safeData.map { prefs ->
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
        safeData.map { prefs ->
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
    val liquidGlassTintFromArtwork: Flow<Boolean> = safeData.map { prefs ->
        prefs[liquidGlassTintKey] ?: true
    }

    suspend fun setLiquidGlassTintFromArtwork(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[liquidGlassTintKey] = enabled
        }
    }

    // ------------------------------------------------------------------
    // Player styles (ARCHITECTURE.md §9.1 Player, user-ordered
    // 30 Nov 2026 — Full-art / Material / Apple picker + volume
    // slider + background picker). Defaults preserve the current
    // look: Material style, blurred-artwork backdrop, large artwork.
    // ------------------------------------------------------------------

    private val playerBackgroundKey = stringPreferencesKey("player_background")
    private val artworkSizeKey = stringPreferencesKey("artwork_size")
    private val hideThumbnailKey = booleanPreferencesKey("hide_thumbnail")
    private val cropArtworkKey = booleanPreferencesKey("crop_artwork")
    private val artworkCornerRadiusKey = stringPreferencesKey("artwork_corner_radius")
    private val showVolumeSliderKey = booleanPreferencesKey("show_volume_slider")

    /**
     * Backdrop for Material + Apple (default BLURRED_ARTWORK — the
     * blurred-art backdrop the app already had). Full-art ignores
     * this: it always uses the artwork.
     */
    val playerBackground: Flow<PlayerBackground> = safeData.map { prefs ->
        PlayerBackground.fromKey(prefs[playerBackgroundKey])
    }

    suspend fun setPlayerBackground(background: PlayerBackground) {
        context.dataStore.edit { prefs ->
            prefs[playerBackgroundKey] = background.key
        }
    }

    /** Artwork card size on Material + Apple (default LARGE). */
    val artworkSize: Flow<ArtworkSize> = safeData.map { prefs ->
        ArtworkSize.fromKey(prefs[artworkSizeKey])
    }

    suspend fun setArtworkSize(size: ArtworkSize) {
        context.dataStore.edit { prefs -> prefs[artworkSizeKey] = size.key }
    }

    /**
     * Hide-thumbnail minimal mode (default OFF): text + controls
     * only, no artwork — on Material + Apple. Full-art still shows
     * the artwork (it IS the background there).
     */
    val hideThumbnail: Flow<Boolean> = safeData.map { prefs ->
        prefs[hideThumbnailKey] ?: false
    }

    suspend fun setHideThumbnail(hide: Boolean) {
        context.dataStore.edit { prefs -> prefs[hideThumbnailKey] = hide }
    }

    /** Crop the artwork to fill its card (default ON). */
    val cropArtwork: Flow<Boolean> = safeData.map { prefs ->
        prefs[cropArtworkKey] ?: true
    }

    suspend fun setCropArtwork(crop: Boolean) {
        context.dataStore.edit { prefs -> prefs[cropArtworkKey] = crop }
    }

    /** Artwork card corner radius (default MEDIUM, 20 dp). */
    val artworkCornerRadius: Flow<ArtworkCornerRadius> =
        safeData.map { prefs ->
            ArtworkCornerRadius.fromKey(prefs[artworkCornerRadiusKey])
        }

    suspend fun setArtworkCornerRadius(radius: ArtworkCornerRadius) {
        context.dataStore.edit { prefs ->
            prefs[artworkCornerRadiusKey] = radius.key
        }
    }

    /**
     * In-player volume slider (default ON). Applies to Full-art +
     * Material; Apple-style never shows one (Echo parity).
     */
    val showVolumeSlider: Flow<Boolean> = safeData.map { prefs ->
        prefs[showVolumeSliderKey] ?: true
    }

    suspend fun setShowVolumeSlider(show: Boolean) {
        context.dataStore.edit { prefs -> prefs[showVolumeSliderKey] = show }
    }

    // ------------------------------------------------------------------
    // Slice 2.5 playback settings (ARCHITECTURE.md §9.1 Playback)
    // ------------------------------------------------------------------

    /**
     * Equalizer master switch (default OFF — §9.1). When off, no
     * audio effect is attached and playback is byte-identical to
     * the pre-2.5 path, so the EQ can never break normal playback.
     */
    val eqEnabled: Flow<Boolean> = safeData.map { prefs ->
        prefs[eqEnabledKey] ?: false
    }

    suspend fun setEqEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[eqEnabledKey] = enabled }
    }

    /** Last-used EQ preset name (default "flat" — §9.1). */
    val eqPreset: Flow<String> = safeData.map { prefs ->
        prefs[eqPresetKey] ?: "flat"
    }

    suspend fun setEqPreset(preset: String) {
        context.dataStore.edit { prefs -> prefs[eqPresetKey] = preset }
    }

    /** Night mode (default OFF — §9.1): compress loud peaks for quiet hours. */
    val nightMode: Flow<Boolean> = safeData.map { prefs ->
        prefs[nightModeKey] ?: false
    }

    suspend fun setNightMode(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[nightModeKey] = enabled }
    }

    /** Skip-silence master switch (default OFF — §9.1). */
    val skipSilence: Flow<Boolean> = safeData.map { prefs ->
        prefs[skipSilenceKey] ?: false
    }

    suspend fun setSkipSilence(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[skipSilenceKey] = enabled }
    }

    /**
     * Skip-silence mode (R-SILENCE, §9.5): "fade" or "instant".
     * Default "fade" (beat-echo A6 — Instant can clip a quiet
     * intro, so Fade is the safe default when the feature is on).
     */
    val skipSilenceMode: Flow<String> = safeData.map { prefs ->
        prefs[skipSilenceModeKey] ?: "fade"
    }

    suspend fun setSkipSilenceMode(mode: String) {
        context.dataStore.edit { prefs ->
            prefs[skipSilenceModeKey] = if (mode == "instant") "instant" else "fade"
        }
    }

    /** Persistent queue + resume (default ON — §9.1). */
    val persistentQueue: Flow<Boolean> = safeData.map { prefs ->
        prefs[persistentQueueKey] ?: true
    }

    suspend fun setPersistentQueue(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[persistentQueueKey] = enabled }
    }

    /**
     * Smart Queue (organisation pass): when the manual queue runs
     * out, keep playing songs that match the mood and the user's
     * taste. Default ON. Off means playback simply stops at the
     * end of the queue, as before — the toggle never touches the
     * manual queue itself.
     */
    val smartQueueEnabled: Flow<Boolean> = safeData.map { prefs ->
        prefs[smartQueueEnabledKey] ?: true
    }

    suspend fun setSmartQueueEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[smartQueueEnabledKey] = enabled }
    }

    /** Sleep-timer fade-out length in seconds (default 30 — §9.1). */
    val fadeOutSeconds: Flow<Int> = safeData.map { prefs ->
        prefs[fadeOutSecondsKey] ?: 30
    }

    suspend fun setFadeOutSeconds(seconds: Int) {
        context.dataStore.edit { prefs ->
            prefs[fadeOutSecondsKey] = seconds.coerceIn(5, 120)
        }
    }

    /** Shake to extend the sleep timer (default ON — §9.1, opt-in toggle). */
    val shakeToExtendTimer: Flow<Boolean> = safeData.map { prefs ->
        prefs[shakeToExtendTimerKey] ?: true
    }

    suspend fun setShakeToExtendTimer(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[shakeToExtendTimerKey] = enabled }
    }

    /** Auto-resume on Bluetooth reconnect (default OFF — §7.2 P9). */
    val resumeOnBluetooth: Flow<Boolean> = safeData.map { prefs ->
        prefs[resumeOnBluetoothKey] ?: false
    }

    suspend fun setResumeOnBluetooth(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[resumeOnBluetoothKey] = enabled }
    }

    /** Spatial audio (R-SPATIAL, §9.5): stereo widening, default OFF. */
    val spatialAudio: Flow<Boolean> = safeData.map { prefs ->
        prefs[spatialAudioKey] ?: false
    }

    suspend fun setSpatialAudio(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[spatialAudioKey] = enabled }
    }

    /** Spatial width 0–100 (default 50). Wide settings can collapse on a phone speaker (mono). */
    val spatialWidth: Flow<Int> = safeData.map { prefs ->
        prefs[spatialWidthKey] ?: 50
    }

    suspend fun setSpatialWidth(width: Int) {
        context.dataStore.edit { prefs -> prefs[spatialWidthKey] = width.coerceIn(0, 100) }
    }

    // ------------------------------------------------------------------
    // Wake-up alarm config (Slice 2.5, §7.2) — internal state, not a
    // Settings row (§6.4).
    // ------------------------------------------------------------------

    /** Whether a wake-up alarm is armed. */
    val alarmEnabled: Flow<Boolean> = safeData.map { prefs ->
        prefs[alarmEnabledKey] ?: false
    }

    /** Alarm hour (0–23) and minute, in the device's local time. */
    val alarmHour: Flow<Int> = safeData.map { prefs ->
        prefs[alarmHourKey] ?: 7
    }

    val alarmMinute: Flow<Int> = safeData.map { prefs ->
        prefs[alarmMinuteKey] ?: 0
    }

    /** Repeat the alarm every day (default false — one-time alarm). */
    val alarmRepeatDaily: Flow<Boolean> = safeData.map { prefs ->
        prefs[alarmRepeatDailyKey] ?: false
    }

    suspend fun setAlarm(enabled: Boolean, hour: Int, minute: Int, repeatDaily: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[alarmEnabledKey] = enabled
            prefs[alarmHourKey] = hour.coerceIn(0, 23)
            prefs[alarmMinuteKey] = minute.coerceIn(0, 59)
            prefs[alarmRepeatDailyKey] = repeatDaily
        }
    }

    suspend fun setAlarmEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[alarmEnabledKey] = enabled }
    }

    // ------------------------------------------------------------------
    // Slice F settings (ARCHITECTURE.md §9.5 / §6.1.1)
    // ------------------------------------------------------------------

    /**
     * Stream source (R-STREAM). Default AUTO — the verified two-pass
     * resolve. BEST_QUALITY is Opus-only and fails honestly when no
     * Opus stream exists; COMPATIBILITY takes combined itag 18 first.
     */
    val streamSource: Flow<StreamSource> = safeData.map { prefs ->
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
    val ipVersion: Flow<IpVersion> = safeData.map { prefs ->
        IpVersion.fromKey(prefs[ipVersionKey])
    }

    suspend fun setIpVersion(version: IpVersion) {
        context.dataStore.edit { prefs ->
            prefs[ipVersionKey] = version.key
        }
    }

    /** Proxy group (R-PROXY): one settings object, kept in sync by the UI. */
    val proxySettings: Flow<ProxySettings> = safeData.map { prefs ->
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
    val remoteClientConfigEnabled: Flow<Boolean> = safeData.map { prefs ->
        prefs[remoteClientConfigKey] ?: true
    }

    suspend fun setRemoteClientConfigEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[remoteClientConfigKey] = enabled
        }
    }

    /** Last good remote config JSON (verified when fetched). */
    val remoteClientsJson: Flow<String> = safeData.map { prefs ->
        prefs[remoteClientsJsonKey].orEmpty()
    }

    suspend fun setRemoteClientsJson(json: String) {
        context.dataStore.edit { prefs ->
            prefs[remoteClientsJsonKey] = json
        }
    }

    /** When the remote config was last fetched (epoch ms, as text). */
    val remoteConfigFetchedAt: Flow<Long?> = safeData.map { prefs ->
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
    val downloadOnWifiOnly: Flow<Boolean> = safeData.map { prefs ->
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
     * variant of this ships with Verieon Mind in 3.1.
     */
    val smartDownloads: Flow<Boolean> = safeData.map { prefs ->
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
    val cacheSizeMb: Flow<Long> = safeData.map { prefs ->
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
    val cacheAlertEnabled: Flow<Boolean> = safeData.map { prefs ->
        prefs[cacheAlertEnabledKey] ?: false
    }

    suspend fun setCacheAlertEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[cacheAlertEnabledKey] = enabled
        }
    }

    /** Cache-alert threshold in MB (default 1024). */
    val cacheAlertThresholdMb: Flow<Long> = safeData.map { prefs ->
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
    val lyricsTranslation: Flow<Boolean> = safeData.map { prefs ->
        prefs[lyricsTranslationKey] ?: false
    }

    suspend fun setLyricsTranslation(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[lyricsTranslationKey] = enabled
        }
    }

    /** Lyrics text size in sp (default 24 — §9.1). */
    val lyricsTextSize: Flow<Int> = safeData.map { prefs ->
        prefs[lyricsTextSizeKey] ?: 24
    }

    suspend fun setLyricsTextSize(sp: Int) {
        context.dataStore.edit { prefs ->
            prefs[lyricsTextSizeKey] = sp.coerceIn(14, 32)
        }
    }

    /** Auto-scroll the synced lyrics with the playback position (default ON). */
    val lyricsAutoScroll: Flow<Boolean> = safeData.map { prefs ->
        prefs[lyricsAutoScrollKey] ?: true
    }

    suspend fun setLyricsAutoScroll(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[lyricsAutoScrollKey] = enabled
        }
    }

    /** Tap a lyric line to seek to it (default ON). */
    val lyricsTapToSeek: Flow<Boolean> = safeData.map { prefs ->
        prefs[lyricsTapToSeekKey] ?: true
    }

    suspend fun setLyricsTapToSeek(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[lyricsTapToSeekKey] = enabled
        }
    }

    /** Translation tone (R-TONE, §7.4): Neutral / Formal / Casual, one tone for all providers. */
    val translationTone: Flow<String> = safeData.map { prefs ->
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
        safeData.map { prefs ->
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
        safeData.map { prefs ->
            prefs[batteryOptimisationPromptedKey] ?: false
        }

    suspend fun setBatteryOptimisationPrompted(prompted: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[batteryOptimisationPromptedKey] = prompted
        }
    }

    // ------------------------------------------------------------------
    // Appearance secondary settings (Echo §9.5.5–§9.5.7, §9.5.9).
    // Own keys, own defaults — the inventory numbers are in the
    // comments so the audit can trace each row back to Echo.
    // ------------------------------------------------------------------

    // --- Auto-playlist visibility (Echo #79–85, all default ON) ---
    private val showLikedPlaylistKey = booleanPreferencesKey("show_liked_playlist")
    private val showDownloadedPlaylistKey = booleanPreferencesKey("show_downloaded_playlist")
    private val showExportedPlaylistKey = booleanPreferencesKey("show_exported_playlist")
    private val showTopPlaylistKey = booleanPreferencesKey("show_top_playlist")
    private val showBottomPlaylistKey = booleanPreferencesKey("show_bottom_playlist")
    private val showCachedPlaylistKey = booleanPreferencesKey("show_cached_playlist")
    private val showUploadedPlaylistKey = booleanPreferencesKey("show_uploaded_playlist")

    /** One flow for the whole visibility set (Library + Settings read this). */
    val autoPlaylistVisibility: Flow<AutoPlaylistVisibility> = combine(
        safeData.map { it[showLikedPlaylistKey] ?: true },
        safeData.map { it[showDownloadedPlaylistKey] ?: true },
        safeData.map { it[showExportedPlaylistKey] ?: true },
        safeData.map { it[showTopPlaylistKey] ?: true },
        safeData.map { it[showBottomPlaylistKey] ?: true },
        safeData.map { it[showCachedPlaylistKey] ?: true },
        safeData.map { it[showUploadedPlaylistKey] ?: true },
    ) { values ->
        AutoPlaylistVisibility(
            showLiked = values[0] as Boolean,
            showDownloaded = values[1] as Boolean,
            showExported = values[2] as Boolean,
            showTop = values[3] as Boolean,
            showBottom = values[4] as Boolean,
            showCached = values[5] as Boolean,
            showUploaded = values[6] as Boolean,
        )
    }

    suspend fun setShowLikedPlaylist(show: Boolean) {
        context.dataStore.edit { prefs -> prefs[showLikedPlaylistKey] = show }
    }

    suspend fun setShowDownloadedPlaylist(show: Boolean) {
        context.dataStore.edit { prefs -> prefs[showDownloadedPlaylistKey] = show }
    }

    suspend fun setShowExportedPlaylist(show: Boolean) {
        context.dataStore.edit { prefs -> prefs[showExportedPlaylistKey] = show }
    }

    suspend fun setShowTopPlaylist(show: Boolean) {
        context.dataStore.edit { prefs -> prefs[showTopPlaylistKey] = show }
    }

    suspend fun setShowBottomPlaylist(show: Boolean) {
        context.dataStore.edit { prefs -> prefs[showBottomPlaylistKey] = show }
    }

    suspend fun setShowCachedPlaylist(show: Boolean) {
        context.dataStore.edit { prefs -> prefs[showCachedPlaylistKey] = show }
    }

    suspend fun setShowUploadedPlaylist(show: Boolean) {
        context.dataStore.edit { prefs -> prefs[showUploadedPlaylistKey] = show }
    }

    // --- Lyrics display (Echo #86–99; #100 romanization is a separate agent's) ---
    private val lyricsShowKey = booleanPreferencesKey("lyrics_show")
    private val lyricsShowOnPlayerKey = booleanPreferencesKey("lyrics_show_on_player")
    private val lyricsAnimationKey = stringPreferencesKey("lyrics_animation")
    private val lyricsPositionKey = stringPreferencesKey("lyrics_position")
    private val lyricsLineSpacingKey = floatPreferencesKey("lyrics_line_spacing")
    private val lyricsGlowKey = booleanPreferencesKey("lyrics_glow")
    private val lyricsBlurAppleKey = booleanPreferencesKey("lyrics_blur_apple")
    private val lyricsBlurStandardKey = booleanPreferencesKey("lyrics_blur_standard")
    private val lyricsSwipeToChangeKey = booleanPreferencesKey("lyrics_swipe_to_change")
    private val lyricsThumbnailPlayPauseKey = booleanPreferencesKey("lyrics_thumbnail_play_pause")
    private val lyricsHideStatusBarKey = booleanPreferencesKey("lyrics_hide_status_bar")

    /** One flow for the whole lyrics-display set (player + Settings read this). */
    val lyricsDisplay: Flow<LyricsDisplaySettings> = combine(
        safeData.map { it[lyricsShowKey] ?: true },
        safeData.map { it[lyricsShowOnPlayerKey] ?: true },
        safeData.map { LyricsAnimationStyle.fromKey(it[lyricsAnimationKey]) },
        safeData.map { LyricsPosition.fromKey(it[lyricsPositionKey]) },
        safeData.map { (it[lyricsLineSpacingKey] ?: 1.3f).coerceIn(1.0f, 4.0f) },
        safeData.map { it[lyricsGlowKey] ?: false },
        safeData.map { it[lyricsBlurAppleKey] ?: true },
        safeData.map { it[lyricsBlurStandardKey] ?: false },
        safeData.map { it[lyricsSwipeToChangeKey] ?: false },
        safeData.map { it[lyricsThumbnailPlayPauseKey] ?: false },
        safeData.map { it[lyricsHideStatusBarKey] ?: false },
    ) { values ->
        LyricsDisplaySettings(
            showLyrics = values[0] as Boolean,
            showOnPlayer = values[1] as Boolean,
            animation = values[2] as LyricsAnimationStyle,
            position = values[3] as LyricsPosition,
            lineSpacing = values[4] as Float,
            glow = values[5] as Boolean,
            blurApple = values[6] as Boolean,
            blurStandard = values[7] as Boolean,
            swipeToChange = values[8] as Boolean,
            thumbnailPlayPause = values[9] as Boolean,
            hideStatusBar = values[10] as Boolean,
        )
    }

    suspend fun setLyricsShow(show: Boolean) {
        context.dataStore.edit { prefs -> prefs[lyricsShowKey] = show }
    }

    suspend fun setLyricsShowOnPlayer(show: Boolean) {
        context.dataStore.edit { prefs -> prefs[lyricsShowOnPlayerKey] = show }
    }

    suspend fun setLyricsAnimation(animation: LyricsAnimationStyle) {
        context.dataStore.edit { prefs -> prefs[lyricsAnimationKey] = animation.key }
    }

    suspend fun setLyricsPosition(position: LyricsPosition) {
        context.dataStore.edit { prefs -> prefs[lyricsPositionKey] = position.key }
    }

    suspend fun setLyricsLineSpacing(spacing: Float) {
        context.dataStore.edit { prefs ->
            prefs[lyricsLineSpacingKey] = spacing.coerceIn(1.0f, 4.0f)
        }
    }

    suspend fun setLyricsGlow(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[lyricsGlowKey] = enabled }
    }

    suspend fun setLyricsBlurApple(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[lyricsBlurAppleKey] = enabled }
    }

    suspend fun setLyricsBlurStandard(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[lyricsBlurStandardKey] = enabled }
    }

    suspend fun setLyricsSwipeToChange(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[lyricsSwipeToChangeKey] = enabled }
    }

    suspend fun setLyricsThumbnailPlayPause(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[lyricsThumbnailPlayPauseKey] = enabled }
    }

    suspend fun setLyricsHideStatusBar(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[lyricsHideStatusBarKey] = enabled }
    }

    // --- Haptics (Echo #101–106) ---
    private val hapticsEnabledKey = booleanPreferencesKey("haptics_enabled")
    private val hapticIntensityKey = stringPreferencesKey("haptic_intensity")
    private val hapticsClickKey = booleanPreferencesKey("haptics_click")
    private val hapticsLongPressKey = booleanPreferencesKey("haptics_long_press")
    private val hapticsScrollEdgeKey = booleanPreferencesKey("haptics_scroll_edge")
    private val hapticsSliderKey = booleanPreferencesKey("haptics_slider")

    /** One flow for the whole haptics set (every haptics host reads this). */
    val hapticSettings: Flow<HapticSettings> = combine(
        safeData.map { it[hapticsEnabledKey] ?: true },
        safeData.map { HapticIntensity.fromKey(it[hapticIntensityKey]) },
        safeData.map { it[hapticsClickKey] ?: true },
        safeData.map { it[hapticsLongPressKey] ?: true },
        safeData.map { it[hapticsScrollEdgeKey] ?: true },
        safeData.map { it[hapticsSliderKey] ?: true },
    ) { values ->
        HapticSettings(
            enabled = values[0] as Boolean,
            intensity = values[1] as HapticIntensity,
            click = values[2] as Boolean,
            longPress = values[3] as Boolean,
            scrollEdge = values[4] as Boolean,
            slider = values[5] as Boolean,
        )
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[hapticsEnabledKey] = enabled }
    }

    suspend fun setHapticIntensity(intensity: HapticIntensity) {
        context.dataStore.edit { prefs -> prefs[hapticIntensityKey] = intensity.key }
    }

    suspend fun setHapticsClick(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[hapticsClickKey] = enabled }
    }

    suspend fun setHapticsLongPress(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[hapticsLongPressKey] = enabled }
    }

    suspend fun setHapticsScrollEdge(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[hapticsScrollEdgeKey] = enabled }
    }

    suspend fun setHapticsSlider(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[hapticsSliderKey] = enabled }
    }

    // --- Ambient Mode (Echo #120–129) ---
    private val ambientArtSizeKey = floatPreferencesKey("ambient_art_size")
    private val ambientShowSongNameKey = booleanPreferencesKey("ambient_show_song_name")
    private val ambientShowArtistNameKey = booleanPreferencesKey("ambient_show_artist_name")
    private val ambientShowLyricsKey = booleanPreferencesKey("ambient_show_lyrics")
    private val ambientShowArtKey = booleanPreferencesKey("ambient_show_art")
    private val ambientFullScreenArtKey = booleanPreferencesKey("ambient_full_screen_art")
    private val ambientArtLyricsSpacingKey = intPreferencesKey("ambient_art_lyrics_spacing")
    private val ambientLyricsFontSizeKey = intPreferencesKey("ambient_lyrics_font_size")
    private val ambientLyricsLineSpacingKey = floatPreferencesKey("ambient_lyrics_line_spacing")
    private val ambientLyricsAnimationKey = stringPreferencesKey("ambient_lyrics_animation")

    /** One flow for the whole Ambient Mode set (Ambient screen + Settings read this). */
    val ambientSettings: Flow<AmbientSettings> = combine(
        safeData.map { (it[ambientArtSizeKey] ?: 1.0f).coerceIn(0.5f, 1.5f) },
        safeData.map { it[ambientShowSongNameKey] ?: true },
        safeData.map { it[ambientShowArtistNameKey] ?: true },
        safeData.map { it[ambientShowLyricsKey] ?: true },
        safeData.map { it[ambientShowArtKey] ?: true },
        safeData.map { it[ambientFullScreenArtKey] ?: false },
        safeData.map { (it[ambientArtLyricsSpacingKey] ?: 16).coerceIn(0, 64) },
        safeData.map { (it[ambientLyricsFontSizeKey] ?: 24).coerceIn(16, 40) },
        safeData.map { (it[ambientLyricsLineSpacingKey] ?: 1.3f).coerceIn(1.0f, 4.0f) },
        safeData.map { LyricsAnimationStyle.fromKey(it[ambientLyricsAnimationKey]) },
    ) { values ->
        AmbientSettings(
            artSize = values[0] as Float,
            showSongName = values[1] as Boolean,
            showArtistName = values[2] as Boolean,
            showLyrics = values[3] as Boolean,
            showArt = values[4] as Boolean,
            fullScreenArt = values[5] as Boolean,
            artLyricsSpacingDp = values[6] as Int,
            lyricsFontSizeSp = values[7] as Int,
            lyricsLineSpacing = values[8] as Float,
            lyricsAnimation = values[9] as LyricsAnimationStyle,
        )
    }

    suspend fun setAmbientArtSize(size: Float) {
        context.dataStore.edit { prefs ->
            prefs[ambientArtSizeKey] = size.coerceIn(0.5f, 1.5f)
        }
    }

    suspend fun setAmbientShowSongName(show: Boolean) {
        context.dataStore.edit { prefs -> prefs[ambientShowSongNameKey] = show }
    }

    suspend fun setAmbientShowArtistName(show: Boolean) {
        context.dataStore.edit { prefs -> prefs[ambientShowArtistNameKey] = show }
    }

    suspend fun setAmbientShowLyrics(show: Boolean) {
        context.dataStore.edit { prefs -> prefs[ambientShowLyricsKey] = show }
    }

    suspend fun setAmbientShowArt(show: Boolean) {
        context.dataStore.edit { prefs -> prefs[ambientShowArtKey] = show }
    }

    suspend fun setAmbientFullScreenArt(fullScreen: Boolean) {
        context.dataStore.edit { prefs -> prefs[ambientFullScreenArtKey] = fullScreen }
    }

    suspend fun setAmbientArtLyricsSpacing(dp: Int) {
        context.dataStore.edit { prefs ->
            prefs[ambientArtLyricsSpacingKey] = dp.coerceIn(0, 64)
        }
    }

    suspend fun setAmbientLyricsFontSize(sp: Int) {
        context.dataStore.edit { prefs ->
            prefs[ambientLyricsFontSizeKey] = sp.coerceIn(16, 40)
        }
    }

    suspend fun setAmbientLyricsLineSpacing(spacing: Float) {
        context.dataStore.edit { prefs ->
            prefs[ambientLyricsLineSpacingKey] = spacing.coerceIn(1.0f, 4.0f)
        }
    }

    suspend fun setAmbientLyricsAnimation(animation: LyricsAnimationStyle) {
        context.dataStore.edit { prefs ->
            prefs[ambientLyricsAnimationKey] = animation.key
        }
    }
}

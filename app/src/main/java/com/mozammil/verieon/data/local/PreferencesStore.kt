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
import com.mozammil.verieon.model.ArtworkCornerRadius
import com.mozammil.verieon.model.ArtworkSize
import com.mozammil.verieon.model.AudioQuality
import com.mozammil.verieon.model.HomeShortcut
import com.mozammil.verieon.model.IpVersion
import com.mozammil.verieon.model.LiquidGlassIntensity
import com.mozammil.verieon.model.PlayerBackground
import com.mozammil.verieon.model.CanvasStyle
import com.mozammil.verieon.model.ContentLanguage
import com.mozammil.verieon.model.ContentRegion
import com.mozammil.verieon.model.LocalFolderFilterMode
import com.mozammil.verieon.model.ProxySettings
import com.mozammil.verieon.model.ProxyType
import com.mozammil.verieon.model.QuickPicksSource
import com.mozammil.verieon.model.RecommendationSource
import com.mozammil.verieon.model.StreamSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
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

    // --- Organisation pass, 30 Nov 2026: choosable avatar --------
    // The plain profile icon in the bottom nav becomes one of ten
    // Compose-drawn avatars (ui/avatar). Two keys, one hard rule:
    // once [avatarChosen] is true it is NEVER set back to false
    // anywhere in the app — the first-run popup can appear exactly
    // once. Picking sets the id AND the flag together; dismissing
    // the popup without a pick assigns the default id AND the flag.
    // There is no code path that writes an avatar without the flag.
    private val avatarIdKey = stringPreferencesKey("avatar_id")
    private val avatarChosenKey = booleanPreferencesKey("avatar_chosen")

    /** Stored avatar id (default "m1" — Arjun — until the user picks). */
    val avatarId: Flow<String> = safeData.map { prefs ->
        prefs[avatarIdKey] ?: "m1"
    }

    /** True once the user has picked, or dismissed the first-run popup. */
    val avatarChosen: Flow<Boolean> = safeData.map { prefs ->
        prefs[avatarChosenKey] ?: false
    }

    /** Pick an avatar: stores the id and marks the choice done, together. */
    suspend fun setAvatar(id: String) {
        context.dataStore.edit { prefs ->
            prefs[avatarIdKey] = id
            prefs[avatarChosenKey] = true
        }
    }

    /** First-run popup dismissed without a pick: default avatar + done flag. */
    suspend fun dismissAvatarPicker() {
        context.dataStore.edit { prefs ->
            if (prefs[avatarIdKey] == null) prefs[avatarIdKey] = "m1"
            prefs[avatarChosenKey] = true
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

    // ------------------------------------------------------------------
    // Content settings (fix/content-settings, 1 Dec 2026 — Echo §9
    // Content #197–#260, own code). Key names match the sibling
    // tracks where they own the same key (features-discovery owns
    // the local-media scan that reads local_*; integrations-hub owns
    // the Spotify tokens behind recommendation_source) so the merge
    // keeps one copy of each.
    // ------------------------------------------------------------------

    private val appLanguageKey = stringPreferencesKey("app_language")
    private val contentLanguageKey = stringPreferencesKey("content_language")
    private val contentRegionKey = stringPreferencesKey("content_region")
    private val suggestionsRegionKey = stringPreferencesKey("suggestions_region")
    private val recommendationSourceKey = stringPreferencesKey("recommendation_source")
    private val quickPicksSourceKey = stringPreferencesKey("quick_picks_source")
    private val pinnedQuickPicksKey = stringPreferencesKey("pinned_quick_picks")
    private val randomizeHomeOrderKey = booleanPreferencesKey("randomize_home_order")
    private val showHomeHeroKey = booleanPreferencesKey("show_home_hero")
    private val showMoodsGenresKey = booleanPreferencesKey("show_moods_genres")
    private val hideExplicitKey = booleanPreferencesKey("hide_explicit")
    private val hideVideoSongsKey = booleanPreferencesKey("hide_video_songs")
    private val hideShortsKey = booleanPreferencesKey("hide_shorts")
    private val sponsorBlockEnabledKey = booleanPreferencesKey("sponsorblock_enabled")
    private val showSubscriberCountKey = booleanPreferencesKey("show_subscriber_count")
    private val showArtistVideosKey = booleanPreferencesKey("show_artist_videos")
    private val showArtistBackgroundVideoKey =
        booleanPreferencesKey("show_artist_background_video")
    private val albumCanvasKey = booleanPreferencesKey("album_canvas")
    private val canvasStyleKey = stringPreferencesKey("canvas_style")
    private val forceOpusKey = booleanPreferencesKey("force_opus")
    private val statsTopSizeKey = intPreferencesKey("stats_top_size")
    private val localMinDurationMsKey = intPreferencesKey("local_min_duration_ms")
    private val localIncludedFoldersKey = stringPreferencesKey("local_included_folders")
    private val localExcludedFoldersKey = stringPreferencesKey("local_excluded_folders")
    private val localFolderFilterModeKey = stringPreferencesKey("local_folder_filter_mode")
    private val localStorageDirsKey = stringPreferencesKey("local_storage_dirs")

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
    // Content settings (fix/content-settings, 1 Dec 2026 — Echo §9
    // Content #197–#260). Every default preserves the behaviour the
    // app already had: filters OFF, hero/moods/subscribers ON,
    // Opus forced OFF (the resolver keeps its Auto behaviour).
    // ------------------------------------------------------------------

    /**
     * App language (#197): the OS locale for the app. The UI strings
     * are English-only, so this changes locale-sensitive formatting
     * (dates, numbers) and the YTM `hl` via #198, not translated
     * strings — the Settings row says so.
     */
    val appLanguage: Flow<String> = safeData.map { prefs ->
        prefs[appLanguageKey] ?: ContentLanguage.SYSTEM.key
    }

    suspend fun setAppLanguage(code: String) {
        context.dataStore.edit { prefs -> prefs[appLanguageKey] = code }
    }

    /** Content language (#198): the YTM `hl` parameter. Default system. */
    val contentLanguage: Flow<String> = safeData.map { prefs ->
        prefs[contentLanguageKey] ?: ContentLanguage.SYSTEM.key
    }

    suspend fun setContentLanguage(code: String) {
        context.dataStore.edit { prefs -> prefs[contentLanguageKey] = code }
    }

    /** Content country (#199): the YTM `gl` parameter. Default system. */
    val contentRegion: Flow<String> = safeData.map { prefs ->
        prefs[contentRegionKey] ?: ContentRegion.SYSTEM.key
    }

    suspend fun setContentRegion(code: String) {
        context.dataStore.edit { prefs -> prefs[contentRegionKey] = code }
    }

    /** Suggestions region (#200): the `gl` for the suggestions call. */
    val suggestionsRegion: Flow<String> = safeData.map { prefs ->
        prefs[suggestionsRegionKey] ?: ContentRegion.SYSTEM.key
    }

    suspend fun setSuggestionsRegion(code: String) {
        context.dataStore.edit { prefs -> prefs[suggestionsRegionKey] = code }
    }

    /** Recommendation source (#201): YouTube (default) or Spotify. */
    val recommendationSource: Flow<RecommendationSource> = safeData.map { prefs ->
        RecommendationSource.fromKey(prefs[recommendationSourceKey])
    }

    suspend fun setRecommendationSource(source: RecommendationSource) {
        context.dataStore.edit { prefs ->
            prefs[recommendationSourceKey] = source.key
        }
    }

    /** Quick-picks source (#202): automatic picks or last-listen order. */
    val quickPicksSource: Flow<QuickPicksSource> = safeData.map { prefs ->
        QuickPicksSource.fromKey(prefs[quickPicksSourceKey])
    }

    suspend fun setQuickPicksSource(source: QuickPicksSource) {
        context.dataStore.edit { prefs -> prefs[quickPicksSourceKey] = source.key }
    }

    /** Pinned quick picks (#203): JSON array, see [PinnedQuickPicks]. */
    val pinnedQuickPicks: Flow<String> = safeData.map { prefs ->
        prefs[pinnedQuickPicksKey].orEmpty()
    }

    suspend fun setPinnedQuickPicks(json: String) {
        context.dataStore.edit { prefs -> prefs[pinnedQuickPicksKey] = json }
    }

    /** Randomize home order (#204): shuffle the home sections per load. */
    val randomizeHomeOrder: Flow<Boolean> = safeData.map { prefs ->
        prefs[randomizeHomeOrderKey] ?: false
    }

    suspend fun setRandomizeHomeOrder(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[randomizeHomeOrderKey] = enabled }
    }

    /** Show home hero carousel (#205). Default ON. */
    val showHomeHero: Flow<Boolean> = safeData.map { prefs ->
        prefs[showHomeHeroKey] ?: true
    }

    suspend fun setShowHomeHero(show: Boolean) {
        context.dataStore.edit { prefs -> prefs[showHomeHeroKey] = show }
    }

    /** Show moods & genres chips (#207). Default ON. */
    val showMoodsGenres: Flow<Boolean> = safeData.map { prefs ->
        prefs[showMoodsGenresKey] ?: true
    }

    suspend fun setShowMoodsGenres(show: Boolean) {
        context.dataStore.edit { prefs -> prefs[showMoodsGenresKey] = show }
    }

    /** Hide explicit tracks (#210). Default OFF — nothing hidden. */
    val hideExplicit: Flow<Boolean> = safeData.map { prefs ->
        prefs[hideExplicitKey] ?: false
    }

    suspend fun setHideExplicit(hide: Boolean) {
        context.dataStore.edit { prefs -> prefs[hideExplicitKey] = hide }
    }

    /** Hide video songs (#211). Default OFF. */
    val hideVideoSongs: Flow<Boolean> = safeData.map { prefs ->
        prefs[hideVideoSongsKey] ?: false
    }

    suspend fun setHideVideoSongs(hide: Boolean) {
        context.dataStore.edit { prefs -> prefs[hideVideoSongsKey] = hide }
    }

    /** Hide YouTube Shorts (#212). Default OFF. */
    val hideShorts: Flow<Boolean> = safeData.map { prefs ->
        prefs[hideShortsKey] ?: false
    }

    suspend fun setHideShorts(hide: Boolean) {
        context.dataStore.edit { prefs -> prefs[hideShortsKey] = hide }
    }

    /** SponsorBlock (#213): skip crowd-sourced sponsor/intro/outro segments. */
    val sponsorBlockEnabled: Flow<Boolean> = safeData.map { prefs ->
        prefs[sponsorBlockEnabledKey] ?: false
    }

    suspend fun setSponsorBlockEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[sponsorBlockEnabledKey] = enabled }
    }

    /** Show artist subscriber count (#215). Default ON. */
    val showSubscriberCount: Flow<Boolean> = safeData.map { prefs ->
        prefs[showSubscriberCountKey] ?: true
    }

    suspend fun setShowSubscriberCount(show: Boolean) {
        context.dataStore.edit { prefs -> prefs[showSubscriberCountKey] = show }
    }

    /** Show artist videos shelf (#217). Default ON. */
    val showArtistVideos: Flow<Boolean> = safeData.map { prefs ->
        prefs[showArtistVideosKey] ?: true
    }

    suspend fun setShowArtistVideos(show: Boolean) {
        context.dataStore.edit { prefs -> prefs[showArtistVideosKey] = show }
    }

    /** Artist background video (#218): muted looping video behind the header. */
    val showArtistBackgroundVideo: Flow<Boolean> = safeData.map { prefs ->
        prefs[showArtistBackgroundVideoKey] ?: false
    }

    suspend fun setShowArtistBackgroundVideo(show: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[showArtistBackgroundVideoKey] = show
        }
    }

    /** Album canvas (#219): animated canvas behind the album header. */
    val albumCanvas: Flow<Boolean> = safeData.map { prefs ->
        prefs[albumCanvasKey] ?: true
    }

    suspend fun setAlbumCanvas(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[albumCanvasKey] = enabled }
    }

    /** Canvas animation style (#219): waves / orbs / bars. */
    val canvasStyle: Flow<CanvasStyle> = safeData.map { prefs ->
        CanvasStyle.fromKey(prefs[canvasStyleKey])
    }

    suspend fun setCanvasStyle(style: CanvasStyle) {
        context.dataStore.edit { prefs -> prefs[canvasStyleKey] = style.key }
    }

    /**
     * Force Opus audio (#220): resolve Opus-only (BEST_QUALITY).
     * Default OFF — the resolver keeps its Auto behaviour, so no
     * track that played before can newly fail. ON fails honestly
     * when a track has no Opus stream.
     */
    val forceOpus: Flow<Boolean> = safeData.map { prefs ->
        prefs[forceOpusKey] ?: false
    }

    suspend fun setForceOpus(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[forceOpusKey] = enabled }
    }

    /** Stats top-list length (#252): 5 / 10 / 20 / 50, default 10. */
    val statsTopSize: Flow<Int> = safeData.map { prefs ->
        prefs[statsTopSizeKey] ?: 10
    }

    suspend fun setStatsTopSize(count: Int) {
        context.dataStore.edit { prefs -> prefs[statsTopSizeKey] = count }
    }

    // --- Local songs scan settings (#255–#259, SETTINGS ONLY) --------
    // The scan itself is the features-discovery track's code; these
    // flows are what it reads. Folder lists are newline-separated
    // paths/URIs (same codec as the sibling track).

    /** Minimum track duration for the local scan (#255), ms. Default 30 s. */
    val localMinDurationMs: Flow<Int> = safeData.map { prefs ->
        prefs[localMinDurationMsKey] ?: 30_000
    }

    suspend fun setLocalMinDurationMs(ms: Int) {
        context.dataStore.edit { prefs -> prefs[localMinDurationMsKey] = ms }
    }

    /** Included folders (#256), one path/URI per line. */
    val localIncludedFolders: Flow<String> = safeData.map { prefs ->
        prefs[localIncludedFoldersKey].orEmpty()
    }

    suspend fun setLocalIncludedFolders(folders: String) {
        context.dataStore.edit { prefs -> prefs[localIncludedFoldersKey] = folders }
    }

    /** Excluded folders (#257), one path/URI per line. */
    val localExcludedFolders: Flow<String> = safeData.map { prefs ->
        prefs[localExcludedFoldersKey].orEmpty()
    }

    suspend fun setLocalExcludedFolders(folders: String) {
        context.dataStore.edit { prefs -> prefs[localExcludedFoldersKey] = folders }
    }

    /** Folder filter mode (#258): exclude listed / include only / all. */
    val localFolderFilterMode: Flow<LocalFolderFilterMode> = safeData.map { prefs ->
        LocalFolderFilterMode.fromKey(prefs[localFolderFilterModeKey])
    }

    suspend fun setLocalFolderFilterMode(mode: LocalFolderFilterMode) {
        context.dataStore.edit { prefs ->
            prefs[localFolderFilterModeKey] = mode.key
        }
    }

    /** Storage directories (#259), one path/URI per line. */
    val localStorageDirs: Flow<String> = safeData.map { prefs ->
        prefs[localStorageDirsKey].orEmpty()
    }

    suspend fun setLocalStorageDirs(dirs: String) {
        context.dataStore.edit { prefs -> prefs[localStorageDirsKey] = dirs }
    }
}

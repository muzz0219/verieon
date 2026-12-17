package com.mozammil.verieon.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import com.mozammil.verieon.domain.discovery.HomeShortcuts
import com.mozammil.verieon.domain.lyrics.TranslationTone
import com.mozammil.verieon.model.AppFont
import com.mozammil.verieon.model.AppIcon
import com.mozammil.verieon.model.ArtworkCornerRadius
import com.mozammil.verieon.model.ArtworkSize
import com.mozammil.verieon.model.AudioQuality
import com.mozammil.verieon.model.DefaultLibraryChip
import com.mozammil.verieon.model.DefaultOpenTab
import com.mozammil.verieon.model.PlayerButtonsStyle
import com.mozammil.verieon.model.PlayerSliderStyle
import com.mozammil.verieon.model.ThemeMode
import com.mozammil.verieon.model.HistoryRetention
import com.mozammil.verieon.model.LoudnessPreset
import com.mozammil.verieon.model.QualityCeiling
import com.mozammil.verieon.model.UsbDacVolumeMode
import com.mozammil.verieon.model.CanvasStyle
import com.mozammil.verieon.model.AmbientSettings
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.UUID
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
    private val spotifyDefaultSkinAppliedKey =
        booleanPreferencesKey("spotify_default_skin_applied")
    private val skinChosenKey = booleanPreferencesKey("skin_chosen")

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

    // --- Update / About (Echo §9.13–9.14) ---------------------------
    // Auto update check: the daily scheduled check (AlarmManager) +
    // the Settings badge behind it. Default ON.
    private val autoUpdateCheckKey = booleanPreferencesKey("auto_update_check")
    // Last update-check outcome, persisted so the Settings "Updates"
    // row can show the "Update available" badge without re-checking.
    private val updateAvailableKey = booleanPreferencesKey("update_available")
    private val updateAvailableVersionKey = stringPreferencesKey("update_available_version")
    private val updateLastCheckedAtKey = stringPreferencesKey("update_last_checked_at")

    // --- Slice 2.4 (ARCHITECTURE.md §9.1 Lyrics) -------------------
    private val lyricsTranslationKey = booleanPreferencesKey("lyrics_translation")
    private val lyricsTextSizeKey = intPreferencesKey("lyrics_text_size")
    private val lyricsAutoScrollKey = booleanPreferencesKey("lyrics_auto_scroll")
    private val lyricsTapToSeekKey = booleanPreferencesKey("lyrics_tap_to_seek")
    private val translationToneKey = stringPreferencesKey("translation_tone")
    private val translationDisclosureShownKey =
        booleanPreferencesKey("translation_disclosure_shown")

    // --- Lyrics providers + romanization (Echo §9.9 #228–251,
    // 1 Dec 2026) -------------------------------------------------
    // One enabled-toggle per provider (key suffix = provider id).
    private val lyricsProviderEnabledKeys =
        com.mozammil.verieon.data.lyrics.LyricsProviders.ALL.associate { info ->
            info.id to booleanPreferencesKey("lyrics_provider_enabled_${info.id}")
        }
    private val lyricsProviderOrderKey = stringPreferencesKey("lyrics_provider_order")
    private val lyricsFetchFasterKey = booleanPreferencesKey("lyrics_fetch_faster")
    private val betterLyricsApiKeyKey = stringPreferencesKey("better_lyrics_api_key")
    private val romanizeMasterKey = booleanPreferencesKey("romanize_master")
    private val romanizeJapaneseKey = booleanPreferencesKey("romanize_japanese")
    private val romanizeKoreanKey = booleanPreferencesKey("romanize_korean")
    private val romanizeChineseKey = booleanPreferencesKey("romanize_chinese")
    private val romanizeHindiKey = booleanPreferencesKey("romanize_hindi")
    private val romanizePunjabiKey = booleanPreferencesKey("romanize_punjabi")
    private val romanizeRussianKey = booleanPreferencesKey("romanize_russian")
    private val romanizeUkrainianKey = booleanPreferencesKey("romanize_ukrainian")
    private val romanizeSerbianKey = booleanPreferencesKey("romanize_serbian")
    private val romanizeBulgarianKey = booleanPreferencesKey("romanize_bulgarian")
    private val romanizeBelarusianKey = booleanPreferencesKey("romanize_belarusian")
    private val romanizeKyrgyzKey = booleanPreferencesKey("romanize_kyrgyz")
    private val romanizeMacedonianKey = booleanPreferencesKey("romanize_macedonian")
    private val romanizeAsMainKey = booleanPreferencesKey("romanize_as_main")
    private val romanizeCyrillicByLineKey = booleanPreferencesKey("romanize_cyrillic_by_line")

    // --- Slice 2.5 (ARCHITECTURE.md §9.1 Playback) -----------------
    private val eqEnabledKey = booleanPreferencesKey("eq_enabled")
    private val eqPresetKey = stringPreferencesKey("eq_preset")
    private val nightModeKey = booleanPreferencesKey("night_mode")
    private val skipSilenceKey = booleanPreferencesKey("skip_silence")
    private val skipSilenceModeKey = stringPreferencesKey("skip_silence_mode")
    private val persistentQueueKey = booleanPreferencesKey("persistent_queue")
    private val smartQueueEnabledKey = booleanPreferencesKey("smart_queue_enabled")
    private val miniPlayerStyleKey = stringPreferencesKey("mini_player_style")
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

    // --- AI Hub (Echo REA §9.4, items 18–32) ----------------------
    // Backend-proxy edition: no API key ever lives on the phone —
    // the key lives on Verieon's server and the app calls the
    // backend. The only AI identity stored here is one anonymous
    // random device UUID, so the backend can enforce its per-device
    // daily cap. Any keys stored by older builds (ai_key_*) are
    // simply never read again — inert, never deleted silently.
    // Empty model = the backend default model.
    private val aiDeviceIdKey = stringPreferencesKey("ai_device_id")
    private val aiModelKey = stringPreferencesKey("ai_model")
    private val aiTargetLanguageKey = stringPreferencesKey("ai_target_language")
    private val aiTranslationModeKey = stringPreferencesKey("ai_translation_mode")
    private val aiAutoTranslateKey = booleanPreferencesKey("ai_auto_translate")
    private val aiRecommendationsKey = booleanPreferencesKey("ai_recommendations")
    private val aiCreateFromTasteKey = booleanPreferencesKey("ai_create_from_taste")
    // Daily refresh tracking (Echo §8.4): last day each daily
    // playlist was rebuilt, "yyyy-MM-dd", plus the playlist ids so
    // a rebuild updates the same playlist instead of duplicating it.
    private val aiRecommendationsLastDayKey = stringPreferencesKey("ai_recommendations_last_day")
    private val aiTasteLastDayKey = stringPreferencesKey("ai_taste_last_day")
    private val aiRecommendationsPlaylistIdKey = longPreferencesKey("ai_recommendations_playlist_id")
    private val aiTastePlaylistIdKey = longPreferencesKey("ai_taste_playlist_id")

    // --- Slice 2.6 (R-SHORTCUTS) ------------------------------------
    // Home shortcuts: up to 6 destinations, one JSON array string
    // (see HomeShortcuts for the codec + cap/dedupe rules).
    private val homeShortcutsKey = stringPreferencesKey("home_shortcuts")

    // --- Account system (fix/account-system, 1 Dec 2026) -----------
    // "Use login for browse" (Echo §9.2 #6): when on AND an account
    // is signed in, browse/search use that account's login. Default
    // OFF — anonymous browsing is the default, login is opt-in.
    private val useLoginForBrowseKey = booleanPreferencesKey("use_login_for_browse")
    // Selected YTM playlists (Echo §9.2 #7): which of the account's
    // YouTube Music playlists are synced into the library, as a JSON
    // array of playlist browseIds (["VLLM", "VLPL…", …]).
    private val selectedYtmPlaylistsKey = stringPreferencesKey("selected_ytm_playlists")

    val useLoginForBrowse: Flow<Boolean> = safeData.map { prefs ->
        prefs[useLoginForBrowseKey] ?: false
    }

    suspend fun setUseLoginForBrowse(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[useLoginForBrowseKey] = enabled
        }
    }

    val selectedYtmPlaylists: Flow<Set<String>> = safeData.map { prefs ->
        runCatching {
            val raw = prefs[selectedYtmPlaylistsKey] ?: return@map emptySet<String>()
            val array = org.json.JSONArray(raw)
            (0 until array.length()).mapTo(mutableSetOf()) { array.optString(it) }
                .filter { it.isNotBlank() }.toSet()
        }.getOrDefault(emptySet())
    }

    suspend fun setSelectedYtmPlaylists(ids: Set<String>) {
        context.dataStore.edit { prefs ->
            prefs[selectedYtmPlaylistsKey] = org.json.JSONArray(ids.toList()).toString()
        }
    }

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

    // --- Echo Connect (1 Dec 2026) --------------------------------------
    // LAN sync (Echo §9.3 #17) — default ON, exactly like Echo's.
    // The device id is a random UUID generated once and kept forever:
    // it is how a paired peer recognises this phone across DHCP
    // address changes. It is not an account and never leaves the LAN.
    private val echoConnectLanSyncKey = booleanPreferencesKey("echo_connect_lan_sync")
    private val echoConnectDeviceIdKey = stringPreferencesKey("echo_connect_device_id")

    val echoConnectLanSync: Flow<Boolean> = safeData.map { prefs ->
        prefs[echoConnectLanSyncKey] ?: true
    }

    suspend fun setEchoConnectLanSync(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[echoConnectLanSyncKey] = enabled
        }
    }

    val echoConnectDeviceId: Flow<String?> = safeData.map { prefs ->
        prefs[echoConnectDeviceIdKey]
    }

    suspend fun setEchoConnectDeviceId(id: String) {
        context.dataStore.edit { prefs ->
            prefs[echoConnectDeviceIdKey] = id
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
     * [com.mozammil.verieon.ui.skin.SkinRegistry] keys, default
     * "spotify_minimal" (2 Dec 2026, his order: Spotify is the main
     * default from v11). Unknown stored values are resolved to the
     * default by SkinRegistry.forKey, so a bad value can never leave
     * the app skinless. Persists across restarts. NOTE: this changes
     * the default for fresh installs and users with no stored skin;
     * an existing stored skin is untouched.
     */
    val skinKey: Flow<String> = safeData.map { prefs ->
        prefs[skinKeyPref] ?: "spotify_minimal"
    }

    /**
     * First-time mandatory chooser (boss order, 17 Dec 2026): the
     * app does not proceed until the user picks Spotify Minimal or
     * YouTube Music. Any explicit skin pick (chooser, Settings,
     * backup restore) marks the choice made; the one-time Spotify
     * default migration writes prefs directly and does NOT mark it,
     * so the chooser still shows once. Never written back to false.
     */
    val skinChosen: Flow<Boolean> = safeData.map { prefs ->
        prefs[skinChosenKey] ?: false
    }

    suspend fun setSkin(key: String) {
        context.dataStore.edit { prefs ->
            prefs[skinKeyPref] = key
            prefs[skinChosenKey] = true
        }
    }

    /**
     * One-time migration (boss order, 17 Dec 2026): Spotify Minimal
     * is the default skin, but an existing install keeps its stored
     * skin, so the default never reached boss's phone. Apply it
     * exactly once; after that, whatever skin the user picks in
     * Settings stays — this never overrides a later choice.
     */
    suspend fun applySpotifyDefaultSkinOnce() {
        context.dataStore.edit { prefs ->
            if (prefs[spotifyDefaultSkinAppliedKey] != true) {
                prefs[skinKeyPref] = "spotify_minimal"
                prefs[spotifyDefaultSkinAppliedKey] = true
            }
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

    // --- Listen Together extras (1 Dec 2026, Echo §9.8 #188–192, #196) ---
    // Server URL override (blank = the Verieon backend — the default
    // never changes unless the user types something here), join
    // auto-approval, host volume sync, smart resync, and the host's
    // persistent block list (names, lower-cased on compare). All of
    // these are plain device preferences; the room server enforces
    // approval / blocking / volume / buffering (protocol v2), and
    // the app detects a v1 server and gates those toggles honestly
    // instead of pretending they work.
    private val listenServerUrlKey = stringPreferencesKey("listen_server_url")
    private val listenAutoApproveKey = booleanPreferencesKey("listen_auto_approve")
    private val listenHostVolumeSyncKey = booleanPreferencesKey("listen_host_volume_sync")
    private val listenSmartResyncKey = booleanPreferencesKey("listen_smart_resync")
    private val listenBlockedNamesKey = stringSetPreferencesKey("listen_blocked_names")

    /** Custom Listen Together server URL ("" = the Verieon backend). */
    val listenServerUrl: Flow<String> = safeData.map { prefs ->
        prefs[listenServerUrlKey].orEmpty()
    }

    suspend fun setListenServerUrl(url: String) {
        context.dataStore.edit { prefs -> prefs[listenServerUrlKey] = url.trim() }
    }

    /** Host auto-approves join requests (default true = today's instant join). */
    val listenAutoApprove: Flow<Boolean> = safeData.map { prefs ->
        prefs[listenAutoApproveKey] ?: true
    }

    suspend fun setListenAutoApprove(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[listenAutoApproveKey] = enabled }
    }

    /** Host shares media volume with guests; guests follow it (default off). */
    val listenHostVolumeSync: Flow<Boolean> = safeData.map { prefs ->
        prefs[listenHostVolumeSyncKey] ?: false
    }

    suspend fun setListenHostVolumeSync(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[listenHostVolumeSyncKey] = enabled }
    }

    /** Smart resync: a guest parks a track change until its own player has buffered (default on). */
    val listenSmartResync: Flow<Boolean> = safeData.map { prefs ->
        prefs[listenSmartResyncKey] ?: true
    }

    suspend fun setListenSmartResync(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[listenSmartResyncKey] = enabled }
    }

    /** The host's persistent block list (display names, as typed). */
    val listenBlockedNames: Flow<Set<String>> = safeData.map { prefs ->
        prefs[listenBlockedNamesKey].orEmpty()
    }

    suspend fun addListenBlockedName(name: String) {
        val clean = name.trim().take(40)
        if (clean.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = prefs[listenBlockedNamesKey].orEmpty()
                .filterNot { it.equals(clean, ignoreCase = true) }
            prefs[listenBlockedNamesKey] = (listOf(clean) + current).take(100).toSet()
        }
    }

    suspend fun removeListenBlockedName(name: String) {
        context.dataStore.edit { prefs ->
            prefs[listenBlockedNamesKey] = prefs[listenBlockedNamesKey].orEmpty()
                .filterNot { it.equals(name, ignoreCase = true) }.toSet()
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

    // ------------------------------------------------------------------
    // Platform features (fix/features-platform, 1 Dec 2026 — Echo
    // §1.5/§1.6 parity, own code): canvas animations, weather
    // overlay, Dynamic Island. Android Auto + home-screen widgets
    // need no preference (Auto is always on via the manifest; the
    // widget is added from the home screen / Settings pin row).
    // ------------------------------------------------------------------

    private val canvasAnimationKey = booleanPreferencesKey("canvas_animation")
    private val canvasStyleKey = stringPreferencesKey("canvas_style")
    private val weatherOverlayKey = booleanPreferencesKey("weather_overlay")
    private val weatherApiKeyKey = stringPreferencesKey("weather_api_key")
    private val dynamicIslandKey = booleanPreferencesKey("dynamic_island")

    /**
     * Animated canvas visuals in the player (default ON): flowing
     * waves + drifting orbs drawn on a Canvas over the player, in
     * the song's colour. The animation runs while playing and
     * settles when paused; reduced-motion shows one still frame.
     */
    val canvasAnimation: Flow<Boolean> = safeData.map { prefs ->
        // OFF by default (2 Dec 2026, his order) — anyone can turn
        // it on in Settings → Appearance → Canvas.
        prefs[canvasAnimationKey] ?: false
    }

    suspend fun setCanvasAnimation(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[canvasAnimationKey] = enabled }
    }

    /** Canvas visual style (default ORBS — WAVES removed 2 Dec 2026, its lines cut across the player). */
    val canvasStyle: Flow<CanvasStyle> = safeData.map { prefs ->
        CanvasStyle.fromKey(prefs[canvasStyleKey])
    }

    suspend fun setCanvasStyle(style: CanvasStyle) {
        context.dataStore.edit { prefs -> prefs[canvasStyleKey] = style.key }
    }

    /**
     * Weather overlay on the player (default OFF): a small pill
     * over the artwork showing the real current temperature +
     * condition for the user's approximate (IP-based) location.
     * No GPS is used. Off = no weather is fetched at all.
     */
    val weatherOverlay: Flow<Boolean> = safeData.map { prefs ->
        prefs[weatherOverlayKey] ?: false
    }

    suspend fun setWeatherOverlay(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[weatherOverlayKey] = enabled }
    }

    /**
     * Optional OpenWeatherMap API key (blank = not set). The
     * weather overlay works WITHOUT a key (Open-Meteo, keyless);
     * when a key is set, OpenWeatherMap is used instead. The key
     * is stored in DataStore only, never hardcoded, never sent
     * anywhere except api.openweathermap.org.
     */
    val weatherApiKey: Flow<String> = safeData.map { prefs ->
        prefs[weatherApiKeyKey].orEmpty()
    }

    suspend fun setWeatherApiKey(key: String) {
        context.dataStore.edit { prefs ->
            prefs[weatherApiKeyKey] = key.trim()
        }
    }

    /**
     * Dynamic Island (default OFF): the now-playing pill moves to
     * the top of the screen (artwork dot + title + play/pause +
     * next) and REPLACES the bottom mini-player while it is on.
     * Same player underneath — only the chrome moves.
     */
    val dynamicIsland: Flow<Boolean> = safeData.map { prefs ->
        prefs[dynamicIslandKey] ?: false
    }

    suspend fun setDynamicIsland(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[dynamicIslandKey] = enabled }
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

    /**
     * Mini-player style (1 Dec 2026): "skin" (default) means the
     * mini-player follows the current skin's own design; any skin
     * key pins that style for every skin. Read by MainViewModel and
     * applied immediately by MiniPlayer — see MiniPlayerStyle.
     */
    val miniPlayerStyle: Flow<String> = safeData.map { prefs ->
        prefs[miniPlayerStyleKey] ?: "skin"
    }

    suspend fun setMiniPlayerStyle(style: String) {
        context.dataStore.edit { prefs -> prefs[miniPlayerStyleKey] = style }
    }

    // --- Music Flow (Dec 2026) — Echo §9.7 settings, own behaviour --
    // Full-screen swipe reel. Enabled is the master switch (the
    // player tab + App-sheet row hide when it is off). Autoplay
    // starts playback when Flow opens; auto-next advances the reel
    // when a track ends; animated background slowly zooms the
    // artwork; lyrics shows the synced lines in the reel; cellular
    // prefetch resolves the next reel track's stream on mobile
    // data (Wi-Fi always prefetches); hide recent keeps recently
    // played songs out of the reel.
    private val musicFlowEnabledKey = booleanPreferencesKey("music_flow_enabled")
    private val musicFlowAutoplayKey = booleanPreferencesKey("music_flow_autoplay")
    private val musicFlowAutoNextKey = booleanPreferencesKey("music_flow_auto_next")
    private val musicFlowAnimatedBgKey = booleanPreferencesKey("music_flow_animated_bg")
    private val musicFlowLyricsKey = booleanPreferencesKey("music_flow_lyrics")
    private val musicFlowCellularPrefetchKey =
        booleanPreferencesKey("music_flow_cellular_prefetch")
    private val musicFlowHideRecentKey = booleanPreferencesKey("music_flow_hide_recent")

    val musicFlowEnabled: Flow<Boolean> = safeData.map { prefs ->
        prefs[musicFlowEnabledKey] ?: true
    }

    suspend fun setMusicFlowEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[musicFlowEnabledKey] = enabled }
    }

    val musicFlowAutoplay: Flow<Boolean> = safeData.map { prefs ->
        prefs[musicFlowAutoplayKey] ?: true
    }

    suspend fun setMusicFlowAutoplay(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[musicFlowAutoplayKey] = enabled }
    }

    val musicFlowAutoNext: Flow<Boolean> = safeData.map { prefs ->
        prefs[musicFlowAutoNextKey] ?: true
    }

    suspend fun setMusicFlowAutoNext(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[musicFlowAutoNextKey] = enabled }
    }

    val musicFlowAnimatedBg: Flow<Boolean> = safeData.map { prefs ->
        prefs[musicFlowAnimatedBgKey] ?: true
    }

    suspend fun setMusicFlowAnimatedBg(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[musicFlowAnimatedBgKey] = enabled }
    }

    val musicFlowLyrics: Flow<Boolean> = safeData.map { prefs ->
        prefs[musicFlowLyricsKey] ?: true
    }

    suspend fun setMusicFlowLyrics(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[musicFlowLyricsKey] = enabled }
    }

    val musicFlowCellularPrefetch: Flow<Boolean> = safeData.map { prefs ->
        prefs[musicFlowCellularPrefetchKey] ?: false
    }

    suspend fun setMusicFlowCellularPrefetch(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[musicFlowCellularPrefetchKey] = enabled }
    }

    val musicFlowHideRecent: Flow<Boolean> = safeData.map { prefs ->
        prefs[musicFlowHideRecentKey] ?: false
    }

    suspend fun setMusicFlowHideRecent(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[musicFlowHideRecentKey] = enabled }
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
    // Update / About (Echo §9.13–9.14): auto update check + the
    // persisted last-check outcome behind the Settings badge (#287).
    // ------------------------------------------------------------------

    /** Auto update check (default ON): a daily scheduled check that notifies. */
    val autoUpdateCheck: Flow<Boolean> = safeData.map { prefs ->
        prefs[autoUpdateCheckKey] ?: true
    }

    suspend fun setAutoUpdateCheck(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[autoUpdateCheckKey] = enabled
        }
    }

    /** True when the last check found a newer build than this one. */
    val updateAvailable: Flow<Boolean> = safeData.map { prefs ->
        prefs[updateAvailableKey] ?: false
    }

    /** Version name of the newer build, when [updateAvailable] is true. */
    val updateAvailableVersion: Flow<String> = safeData.map { prefs ->
        prefs[updateAvailableVersionKey].orEmpty()
    }

    /** When the last update check ran (epoch ms, as text). */
    val updateLastCheckedAt: Flow<Long?> = safeData.map { prefs ->
        prefs[updateLastCheckedAtKey]?.toLongOrNull()
    }

    /** Record one check's outcome (available + version + timestamp). */
    suspend fun setUpdateCheckResult(available: Boolean, versionName: String) {
        context.dataStore.edit { prefs ->
            prefs[updateAvailableKey] = available
            prefs[updateAvailableVersionKey] = versionName
            prefs[updateLastCheckedAtKey] = System.currentTimeMillis().toString()
        }
    }

    // ------------------------------------------------------------------
    // Slice 2.3 download + cache settings (ARCHITECTURE.md §9.1)
    // ------------------------------------------------------------------

    /**
     * Download on Wi-Fi only (default OFF — user order 2 Dec 2026:
     * downloads use mobile data by default, not Wi-Fi). When on,
     * downloads wait for Wi-Fi instead of using mobile data. Data
     * Saver also blocks mobile downloads (§7.2).
     */
    val downloadOnWifiOnly: Flow<Boolean> = safeData.map { prefs ->
        prefs[downloadOnWifiOnlyKey] ?: false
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

    // ------------------------------------------------------------------
    // Lyrics providers (Echo §9.9 #228–237) — per-provider toggles,
    // priority order, fetch-faster, BetterLyrics key
    // ------------------------------------------------------------------

    /** Enabled state per provider id (defaults from [LyricsProviders]). */
    val lyricsProvidersEnabled: Flow<Map<String, Boolean>> = safeData.map { prefs ->
        com.mozammil.verieon.data.lyrics.LyricsProviders.ALL.associate { info ->
            val key = lyricsProviderEnabledKeys[info.id]
            info.id to (key?.let { prefs[it] } ?: info.defaultEnabled)
        }
    }

    suspend fun setLyricsProviderEnabled(providerId: String, enabled: Boolean) {
        val key = lyricsProviderEnabledKeys[providerId] ?: return
        context.dataStore.edit { prefs ->
            prefs[key] = enabled
        }
    }

    /** Priority order, comma-separated provider ids (Echo #236). */
    val lyricsProviderOrder: Flow<String> = safeData.map { prefs ->
        prefs[lyricsProviderOrderKey]
            ?: com.mozammil.verieon.data.lyrics.LyricsProviders.DEFAULT_ORDER.joinToString(",")
    }

    suspend fun setLyricsProviderOrder(order: List<String>) {
        context.dataStore.edit { prefs ->
            prefs[lyricsProviderOrderKey] =
                com.mozammil.verieon.data.lyrics.LyricsProviders.encodeOrder(order)
        }
    }

    /** Fetch faster (Echo #237): all providers in parallel, first answer wins. Default OFF. */
    val lyricsFetchFaster: Flow<Boolean> = safeData.map { prefs ->
        prefs[lyricsFetchFasterKey] ?: false
    }

    suspend fun setLyricsFetchFaster(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[lyricsFetchFasterKey] = enabled
        }
    }

    /** The user's own BetterLyrics API key (optional, stored locally, never shipped). */
    val betterLyricsApiKey: Flow<String> = safeData.map { prefs ->
        prefs[betterLyricsApiKeyKey].orEmpty()
    }

    suspend fun setBetterLyricsApiKey(apiKey: String) {
        context.dataStore.edit { prefs ->
            prefs[betterLyricsApiKeyKey] = apiKey.trim()
        }
    }

    // ------------------------------------------------------------------
    // Romanization (Echo §9.9 #100 + #238–251) — master switch,
    // per-language toggles, as-main, Cyrillic-by-line
    // ------------------------------------------------------------------

    /** All romanization settings as one value (defaults: master OFF, every language ON). */
    val romanizationSettings: Flow<com.mozammil.verieon.domain.lyrics.RomanizationSettings> =
        safeData.map { prefs ->
            com.mozammil.verieon.domain.lyrics.RomanizationSettings(
                masterEnabled = prefs[romanizeMasterKey] ?: false,
                japanese = prefs[romanizeJapaneseKey] ?: true,
                korean = prefs[romanizeKoreanKey] ?: true,
                chinese = prefs[romanizeChineseKey] ?: true,
                hindi = prefs[romanizeHindiKey] ?: true,
                punjabi = prefs[romanizePunjabiKey] ?: true,
                russian = prefs[romanizeRussianKey] ?: true,
                ukrainian = prefs[romanizeUkrainianKey] ?: true,
                serbian = prefs[romanizeSerbianKey] ?: true,
                bulgarian = prefs[romanizeBulgarianKey] ?: true,
                belarusian = prefs[romanizeBelarusianKey] ?: true,
                kyrgyz = prefs[romanizeKyrgyzKey] ?: true,
                macedonian = prefs[romanizeMacedonianKey] ?: true,
                asMain = prefs[romanizeAsMainKey] ?: false,
                cyrillicByLine = prefs[romanizeCyrillicByLineKey] ?: false,
            )
        }

    suspend fun setRomanizeMaster(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[romanizeMasterKey] = enabled }
    }

    suspend fun setRomanizeLanguage(language: String, enabled: Boolean) {
        val key = when (language) {
            "japanese" -> romanizeJapaneseKey
            "korean" -> romanizeKoreanKey
            "chinese" -> romanizeChineseKey
            "hindi" -> romanizeHindiKey
            "punjabi" -> romanizePunjabiKey
            "russian" -> romanizeRussianKey
            "ukrainian" -> romanizeUkrainianKey
            "serbian" -> romanizeSerbianKey
            "bulgarian" -> romanizeBulgarianKey
            "belarusian" -> romanizeBelarusianKey
            "kyrgyz" -> romanizeKyrgyzKey
            "macedonian" -> romanizeMacedonianKey
            else -> return
        }
        context.dataStore.edit { prefs -> prefs[key] = enabled }
    }

    suspend fun setRomanizeAsMain(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[romanizeAsMainKey] = enabled }
    }

    suspend fun setRomanizeCyrillicByLine(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[romanizeCyrillicByLineKey] = enabled }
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

    // ------------------------------------------------------------------
    // Appearance core (Echo §9.5 #34–78, coordinator track Dec 2026)
    // Own keys, own defaults — every default preserves the current
    // look, so an existing install changes nothing until the user
    // touches a setting.
    // ------------------------------------------------------------------

    private val themeModeKey = stringPreferencesKey("theme_mode")
    private val followSystemThemeKey = booleanPreferencesKey("follow_system_theme")
    private val pureBlackKey = booleanPreferencesKey("pure_black")
    private val pureBlackMiniPlayerKey = booleanPreferencesKey("pure_black_mini_player")
    private val dynamicColorKey = booleanPreferencesKey("dynamic_color")
    private val monochromeThemeKey = booleanPreferencesKey("monochrome_theme")
    private val appFontKey = stringPreferencesKey("app_font")
    private val customFontNameKey = stringPreferencesKey("custom_font_name")
    private val appIconKey = stringPreferencesKey("app_icon")
    private val dynamicIconKey = booleanPreferencesKey("dynamic_icon")
    private val playerButtonsStyleKey = stringPreferencesKey("player_buttons_style")
    private val playerSliderStyleKey = stringPreferencesKey("player_slider_style")
    private val squigglySliderKey = booleanPreferencesKey("squiggly_slider")
    private val wavyPlayPauseKey = booleanPreferencesKey("wavy_play_pause")
    private val hidePlayerSliderKey = booleanPreferencesKey("hide_player_slider")
    private val swipeThumbnailKey = booleanPreferencesKey("swipe_thumbnail")
    private val swipeSensitivityKey = floatPreferencesKey("swipe_sensitivity")
    private val canvasThumbnailKey = booleanPreferencesKey("canvas_thumbnail")
    private val albumCanvasKey = booleanPreferencesKey("album_canvas")
    private val slimNavBarKey = booleanPreferencesKey("slim_nav_bar")
    private val showCommentButtonKey = booleanPreferencesKey("show_comment_button")
    private val defaultOpenTabKey = stringPreferencesKey("default_open_tab")
    private val defaultLibraryChipKey = stringPreferencesKey("default_library_chip")
    private val densityScaleKey = stringPreferencesKey("density_scale")
    private val highRefreshRateKey = booleanPreferencesKey("high_refresh_rate")
    private val playerSwipeKey = booleanPreferencesKey("player_swipe")

    /** Theme mode (default SYSTEM — the app follows the device). */
    val themeMode: Flow<ThemeMode> = safeData.map { prefs ->
        ThemeMode.fromKey(prefs[themeModeKey])
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { prefs -> prefs[themeModeKey] = mode.key }
    }

    /**
     * Dark theme follows the system (default ON). While on, the
     * Theme mode choice is ignored — the app is dark when the
     * system is dark, light when it is light.
     */
    val followSystemTheme: Flow<Boolean> = safeData.map { prefs ->
        prefs[followSystemThemeKey] ?: true
    }

    suspend fun setFollowSystemTheme(follow: Boolean) {
        context.dataStore.edit { prefs -> prefs[followSystemThemeKey] = follow }
    }

    /** Pure black / AMOLED backgrounds (default OFF). */
    val pureBlack: Flow<Boolean> = safeData.map { prefs ->
        prefs[pureBlackKey] ?: false
    }

    suspend fun setPureBlack(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[pureBlackKey] = enabled }
    }

    /** Pure-black mini-player pill only (default OFF). */
    val pureBlackMiniPlayer: Flow<Boolean> = safeData.map { prefs ->
        prefs[pureBlackMiniPlayerKey] ?: false
    }

    suspend fun setPureBlackMiniPlayer(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[pureBlackMiniPlayerKey] = enabled }
    }

    /** Material You dynamic colour from the wallpaper (default OFF). */
    val dynamicColor: Flow<Boolean> = safeData.map { prefs ->
        prefs[dynamicColorKey] ?: false
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[dynamicColorKey] = enabled }
    }

    /** Monochrome theme — strict black/white/grey, no colour tints (default OFF). */
    val monochromeTheme: Flow<Boolean> = safeData.map { prefs ->
        prefs[monochromeThemeKey] ?: false
    }

    suspend fun setMonochromeTheme(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[monochromeThemeKey] = enabled }
    }

    /** App font (default VERIEON — the current Cormorant-headings look). */
    val appFont: Flow<AppFont> = safeData.map { prefs ->
        AppFont.fromKey(prefs[appFontKey])
    }

    suspend fun setAppFont(font: AppFont) {
        context.dataStore.edit { prefs -> prefs[appFontKey] = font.key }
    }

    /** Display name of the imported custom font file, if any. */
    val customFontName: Flow<String?> = safeData.map { prefs ->
        prefs[customFontNameKey]
    }

    suspend fun setCustomFontName(name: String?) {
        context.dataStore.edit { prefs ->
            if (name == null) prefs.remove(customFontNameKey) else prefs[customFontNameKey] = name
        }
    }

    /** Launcher icon (default DEFAULT). Applied via activity-alias switching. */
    val appIcon: Flow<AppIcon> = safeData.map { prefs ->
        AppIcon.fromKey(prefs[appIconKey])
    }

    suspend fun setAppIcon(icon: AppIcon) {
        context.dataStore.edit { prefs -> prefs[appIconKey] = icon.key }
    }

    /**
     * Dynamic icon (default OFF): while on, the launcher icon
     * follows the active skin (see AppIconManager.skinIcon) and
     * the manual pick is ignored until this is off again.
     */
    val dynamicIcon: Flow<Boolean> = safeData.map { prefs ->
        prefs[dynamicIconKey] ?: false
    }

    suspend fun setDynamicIcon(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[dynamicIconKey] = enabled }
    }

    /** Player control-button colour treatment (default DEFAULT). */
    val playerButtonsStyle: Flow<PlayerButtonsStyle> = safeData.map { prefs ->
        PlayerButtonsStyle.fromKey(prefs[playerButtonsStyleKey])
    }

    suspend fun setPlayerButtonsStyle(style: PlayerButtonsStyle) {
        context.dataStore.edit { prefs -> prefs[playerButtonsStyleKey] = style.key }
    }

    /** Player seek-bar style (default DEFAULT — the Material slider). */
    val playerSliderStyle: Flow<PlayerSliderStyle> = safeData.map { prefs ->
        PlayerSliderStyle.fromKey(prefs[playerSliderStyleKey])
    }

    suspend fun setPlayerSliderStyle(style: PlayerSliderStyle) {
        context.dataStore.edit { prefs -> prefs[playerSliderStyleKey] = style.key }
    }

    /** Squiggly / wavy seek-bar track (default OFF). */
    val squigglySlider: Flow<Boolean> = safeData.map { prefs ->
        prefs[squigglySliderKey] ?: false
    }

    suspend fun setSquigglySlider(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[squigglySliderKey] = enabled }
    }

    /** Animated wavy play/pause icon (default ON, Echo parity). */
    val wavyPlayPause: Flow<Boolean> = safeData.map { prefs ->
        prefs[wavyPlayPauseKey] ?: true
    }

    suspend fun setWavyPlayPause(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[wavyPlayPauseKey] = enabled }
    }

    /** Hide the seek bar in the full player (default OFF). */
    val hidePlayerSlider: Flow<Boolean> = safeData.map { prefs ->
        prefs[hidePlayerSliderKey] ?: false
    }

    suspend fun setHidePlayerSlider(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[hidePlayerSliderKey] = enabled }
    }

    /** Swipe the artwork left/right to skip tracks (default ON). */
    val swipeThumbnail: Flow<Boolean> = safeData.map { prefs ->
        prefs[swipeThumbnailKey] ?: true
    }

    suspend fun setSwipeThumbnail(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[swipeThumbnailKey] = enabled }
    }

    /** Swipe sensitivity 0.30–1.00 (default 0.73, Echo parity). */
    val swipeSensitivity: Flow<Float> = safeData.map { prefs ->
        (prefs[swipeSensitivityKey] ?: 0.73f).coerceIn(0.3f, 1.0f)
    }

    suspend fun setSwipeSensitivity(sensitivity: Float) {
        context.dataStore.edit { prefs ->
            prefs[swipeSensitivityKey] = sensitivity.coerceIn(0.3f, 1.0f)
        }
    }

    /** Animated canvas behind the player artwork (default OFF). */
    val canvasThumbnail: Flow<Boolean> = safeData.map { prefs ->
        prefs[canvasThumbnailKey] ?: false
    }

    suspend fun setCanvasThumbnail(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[canvasThumbnailKey] = enabled }
    }

    /** Canvas animations on album pages (default OFF). */
    val albumCanvas: Flow<Boolean> = safeData.map { prefs ->
        prefs[albumCanvasKey] ?: false
    }

    suspend fun setAlbumCanvas(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[albumCanvasKey] = enabled }
    }

    /** Slimmer bottom nav bar (default OFF). */
    val slimNavBar: Flow<Boolean> = safeData.map { prefs ->
        prefs[slimNavBarKey] ?: false
    }

    suspend fun setSlimNavBar(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[slimNavBarKey] = enabled }
    }

    /** Show the Comments action in the player (default OFF). */
    val showCommentButton: Flow<Boolean> = safeData.map { prefs ->
        prefs[showCommentButtonKey] ?: false
    }

    suspend fun setShowCommentButton(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[showCommentButtonKey] = enabled }
    }

    /** Which tab the app opens on (default HOME). */
    val defaultOpenTab: Flow<DefaultOpenTab> = safeData.map { prefs ->
        DefaultOpenTab.fromKey(prefs[defaultOpenTabKey])
    }

    suspend fun setDefaultOpenTab(tab: DefaultOpenTab) {
        context.dataStore.edit { prefs -> prefs[defaultOpenTabKey] = tab.key }
    }

    /** Default Library Songs-tab filter chip (default ALL = Library). */
    val defaultLibraryChip: Flow<DefaultLibraryChip> = safeData.map { prefs ->
        DefaultLibraryChip.fromKey(prefs[defaultLibraryChipKey])
    }

    suspend fun setDefaultLibraryChip(chip: DefaultLibraryChip) {
        context.dataStore.edit { prefs -> prefs[defaultLibraryChipKey] = chip.key }
    }

    /** UI density scale key ("100" / "85" / "75" / "65" / "55", default "100"). */
    val densityScale: Flow<String> = safeData.map { prefs ->
        prefs[densityScaleKey] ?: "100"
    }

    suspend fun setDensityScale(scaleKey: String) {
        context.dataStore.edit { prefs ->
            prefs[densityScaleKey] = when (scaleKey) {
                "85", "75", "65", "55" -> scaleKey
                else -> "100"
            }
        }
    }

    /** High refresh rate — prefer the display's fastest mode (default ON). */
    val highRefreshRate: Flow<Boolean> = safeData.map { prefs ->
        prefs[highRefreshRateKey] ?: true
    }

    suspend fun setHighRefreshRate(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[highRefreshRateKey] = enabled }
    }

    /** Swipe gestures on the player screen (default ON). */
    val playerSwipe: Flow<Boolean> = safeData.map { prefs ->
        prefs[playerSwipeKey] ?: true
    }

    suspend fun setPlayerSwipe(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[playerSwipeKey] = enabled }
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

    // --- Integrations hub (1 Dec 2026) — Account screen -----------
    // YouTube Music, Spotify and Last.fm connection state. All
    // tokens/cookies live ONLY in this app's private preferences
    // (same as the existing proxy password) and are never logged.
    // A missing value always means "not connected" — the UI never
    // shows a connected state it cannot prove.

    // YouTube Music: the account cookie pasted by the user
    // (advanced sign-in, Echo §9.2 item 2) or captured by the
    // in-app WebView sign-in (fix/ytm-webview-login). The cookie
    // is sent as a `Cookie` header on InnerTube requests (see
    // InnerTubeClient) and nowhere else. It is stored AES-256-GCM
    // encrypted with the Keystore-held key (KeystoreAesGcm, the
    // same store the account system uses) whenever the device
    // keystore works; a plain cookie stored by an older build is
    // still read (decrypt fails → the raw value is the cookie) and
    // re-encrypted on the next save.
    private val ytmCookieKey = stringPreferencesKey("ytm_cookie")
    private val ytmSyncLikedKey = booleanPreferencesKey("ytm_sync_liked")
    private val ytmSyncPlaylistsKey = booleanPreferencesKey("ytm_sync_playlists")
    private val ytmUseLoginForBrowseKey =
        booleanPreferencesKey("ytm_use_login_for_browse")
    private val ytmLastSyncAtKey = longPreferencesKey("ytm_last_sync_at")

    /**
     * False only when Keystore encryption failed and plain storage
     * is in use — same probe as [com.mozammil.verieon.data.account.AccountStore].
     * The Account screen shows an honest warning then instead of
     * pretending the session is encrypted.
     */
    val ytmCookieEncrypted: Boolean = runCatching {
        com.mozammil.verieon.data.account.KeystoreAesGcm.decrypt(
            com.mozammil.verieon.data.account.KeystoreAesGcm.encrypt("verieon-ytm-probe"),
        ) == "verieon-ytm-probe"
    }.getOrDefault(false)

    /** Null = signed out. The value itself is never displayed. */
    val ytmCookie: Flow<String?> = safeData.map { prefs ->
        prefs[ytmCookieKey]?.takeIf { it.isNotBlank() }?.let { stored ->
            runCatching {
                com.mozammil.verieon.data.account.KeystoreAesGcm.decrypt(stored)
            }.getOrNull() ?: stored
        }
    }

    suspend fun setYtmCookie(cookie: String?) {
        context.dataStore.edit { prefs ->
            if (cookie.isNullOrBlank()) {
                prefs.remove(ytmCookieKey)
            } else {
                val stored = if (ytmCookieEncrypted) {
                    runCatching {
                        com.mozammil.verieon.data.account.KeystoreAesGcm.encrypt(cookie)
                    }.getOrNull() ?: cookie
                } else {
                    cookie
                }
                prefs[ytmCookieKey] = stored
            }
        }
    }

    /** Sync liked songs from the account (default ON). */
    val ytmSyncLiked: Flow<Boolean> = safeData.map { prefs ->
        prefs[ytmSyncLikedKey] ?: true
    }

    suspend fun setYtmSyncLiked(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[ytmSyncLikedKey] = enabled
        }
    }

    /** Sync account playlists (default ON). */
    val ytmSyncPlaylists: Flow<Boolean> = safeData.map { prefs ->
        prefs[ytmSyncPlaylistsKey] ?: true
    }

    suspend fun setYtmSyncPlaylists(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[ytmSyncPlaylistsKey] = enabled
        }
    }

    /** Use the signed-in session for browsing too (default OFF). */
    val ytmUseLoginForBrowse: Flow<Boolean> = safeData.map { prefs ->
        prefs[ytmUseLoginForBrowseKey] ?: false
    }

    suspend fun setYtmUseLoginForBrowse(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[ytmUseLoginForBrowseKey] = enabled
        }
    }

    /** Epoch millis of the last successful YTM sync, 0 = never. */
    val ytmLastSyncAt: Flow<Long> = safeData.map { prefs ->
        prefs[ytmLastSyncAtKey] ?: 0L
    }

    suspend fun setYtmLastSyncAt(epochMillis: Long) {
        context.dataStore.edit { prefs ->
            prefs[ytmLastSyncAtKey] = epochMillis
        }
    }

    suspend fun clearYtmSession() {
        context.dataStore.edit { prefs ->
            prefs.remove(ytmCookieKey)
            prefs.remove(ytmLastSyncAtKey)
        }
    }

    // Spotify (PKCE OAuth, no client secret — the client ID is
    // supplied by the user in Settings → Account → Spotify).
    private val spotifyClientIdKey = stringPreferencesKey("spotify_client_id")

    // ------------------------------------------------------------------
    // Privacy / Storage / Backup & Restore (Echo §9.10–9.12,
    // fix/privacy-backup, 1 Dec 2026) — own keys, own code.
    // ------------------------------------------------------------------

    private val disableScreenshotsKey = booleanPreferencesKey("disable_screenshots")
    private val maxImageCacheMbKey = intPreferencesKey("max_image_cache_mb")
    private val exportDirectoryUriKey = stringPreferencesKey("export_directory_uri")
    // Podcast: hide played episodes (Echo #267) is deliberately NOT
    // stored: Verieon has no podcasts — no podcast screens, episode
    // lists or episode data — so a toggle would be a fake setting.
    // The key appears here only as a record of that decision.

    /**
     * Disable screenshots (Echo #266): FLAG_SECURE on the activity
     * window — blocks screenshots and screen recording of the app.
     * Default OFF. Applied live by MainActivity.
     */
    val disableScreenshots: Flow<Boolean> = safeData.map { prefs ->
        prefs[disableScreenshotsKey] ?: false
    }

    suspend fun setDisableScreenshots(disabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[disableScreenshotsKey] = disabled
        }
    }
    // ------------------------------------------------------------------
    // Integrations leftover (1 Dec 2026): ListenBrainz (#331–332)
    // + Extensions (#333–338). Own code only — the technique (token
    // auth + scrobble rules, custom audio servers) is reimplemented
    // from the public ListenBrainz API docs, not copied from Echo.
    //
    // The ListenBrainz token is NEVER stored in plain text: the
    // vault encrypts it with an Android Keystore AES/GCM key and
    // only the ciphertext (Base64 IV + ciphertext) lives here.
    // ------------------------------------------------------------------

    private val listenBrainzEnabledKey = booleanPreferencesKey("listenbrainz_enabled")
    private val listenBrainzTokenCiphertextKey =
        stringPreferencesKey("listenbrainz_token_encrypted")
    private val listenBrainzUsernameKey = stringPreferencesKey("listenbrainz_username")
    private val listenBrainzLastScrobbleKey = stringPreferencesKey("listenbrainz_last_scrobble")
    private val listenBrainzLastErrorKey = stringPreferencesKey("listenbrainz_last_error")
    private val listenBrainzScrobbleCountKey = intPreferencesKey("listenbrainz_scrobble_count")
    private val listenBrainzPendingKey = stringPreferencesKey("listenbrainz_pending")
    private val preferExtensionAudioKey = booleanPreferencesKey("prefer_extension_audio")
    private val extensionServersJsonKey = stringPreferencesKey("extension_servers_json")
    private val extensionPreferredServerIdKey =
        stringPreferencesKey("extension_preferred_server_id")
    private val extensionLastAttemptKey = stringPreferencesKey("extension_last_attempt")

    /** ListenBrainz scrobbling on/off (Echo #331). Default OFF. */
    val listenBrainzEnabled: Flow<Boolean> = safeData.map { prefs ->
        prefs[listenBrainzEnabledKey] ?: false
    }

    suspend fun setListenBrainzEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[listenBrainzEnabledKey] = enabled
        }
    }

    /** Encrypted ListenBrainz token (Base64 IV + ciphertext, or null). */
    val listenBrainzTokenCiphertext: Flow<String?> = safeData.map { prefs ->
        prefs[listenBrainzTokenCiphertextKey]
    }

    suspend fun setListenBrainzTokenCiphertext(ciphertext: String?) {
        context.dataStore.edit { prefs ->
            if (ciphertext == null) prefs.remove(listenBrainzTokenCiphertextKey)
            else prefs[listenBrainzTokenCiphertextKey] = ciphertext
        }
    }

    /** ListenBrainz username from the last successful token check. */
    val listenBrainzUsername: Flow<String?> = safeData.map { prefs ->
        prefs[listenBrainzUsernameKey]
    }

    suspend fun setListenBrainzUsername(username: String?) {
        context.dataStore.edit { prefs ->
            if (username == null) prefs.remove(listenBrainzUsernameKey)
            else prefs[listenBrainzUsernameKey] = username
        }
    }

    /** Last scrobbled track, as shown on the ListenBrainz screen. */
    val listenBrainzLastScrobble: Flow<String> = safeData.map { prefs ->
        prefs[listenBrainzLastScrobbleKey].orEmpty()
    }

    suspend fun setListenBrainzLastScrobble(text: String) {
        context.dataStore.edit { prefs ->
            prefs[listenBrainzLastScrobbleKey] = text
        }
    }

    /** Last ListenBrainz failure, as shown on the screen (null = none). */
    val listenBrainzLastError: Flow<String?> = safeData.map { prefs ->
        prefs[listenBrainzLastErrorKey]
    }

    suspend fun setListenBrainzLastError(error: String?) {
        context.dataStore.edit { prefs ->
            if (error == null) prefs.remove(listenBrainzLastErrorKey)
            else prefs[listenBrainzLastErrorKey] = error
        }
    }

    /** Total ListenBrainz scrobbles sent from this device. */
    val listenBrainzScrobbleCount: Flow<Int> = safeData.map { prefs ->
        prefs[listenBrainzScrobbleCountKey] ?: 0
    }

    suspend fun setListenBrainzScrobbleCount(count: Int) {
        context.dataStore.edit { prefs ->
            prefs[listenBrainzScrobbleCountKey] = count.coerceAtLeast(0)
        }
    }
    // ------------------------------------------------------------------
    // Discovery (fix/features-discovery, Echo REA §1.2/§9.9 items
    // 255–259 + §1.2 Echo Find + §9.4 items 18–22).
    //
    // Local-media settings (Echo §9.9 255–259) belong to the
    // content-settings track's UI, but the KEYS live here so every
    // track reads the same values: the settings agent must reuse
    // these keys, not add its own. Defaults are Verieon's own —
    // Echo's defaults for these five are unverified — and are
    // chosen to lose nothing: scan everything (min duration 0),
    // no folder lists until the user sets them.
    //
    // ------------------------------------------------------------------

    private val localMinDurationMsKey = intPreferencesKey("local_min_duration_ms")
    private val localIncludedFoldersKey = stringPreferencesKey("local_included_folders")
    private val localExcludedFoldersKey = stringPreferencesKey("local_excluded_folders")
    private val localFolderFilterModeKey = stringPreferencesKey("local_folder_filter_mode")
    private val localStorageDirsKey = stringPreferencesKey("local_storage_dirs")
    private val auddApiKeyKey = stringPreferencesKey("audd_api_key")

    /** Echo §9.9-255: skip device tracks shorter than this (ms). Default 0 = keep all. */
    val localMinDurationMs: Flow<Int> = safeData.map { prefs ->
        (prefs[localMinDurationMsKey] ?: 0).coerceAtLeast(0)
    }

    suspend fun setLocalMinDurationMs(ms: Int) {
        context.dataStore.edit { prefs ->
            prefs[localMinDurationMsKey] = ms.coerceAtLeast(0)
        }
    }

    /**
     * Max artwork image cache size in MB (Echo #269). Default 256.
     * Read once when Coil's ImageLoader is built (app start); a
     * change applies on the next start, like the stream-cache cap.
     */
    val maxImageCacheMb: Flow<Int> = safeData.map { prefs ->
        (prefs[maxImageCacheMbKey] ?: 256).coerceIn(64, 2048)
    }

    suspend fun setMaxImageCacheMb(mb: Int) {
        context.dataStore.edit { prefs ->
            prefs[maxImageCacheMbKey] = mb.coerceIn(64, 2048)
        }
    }

    /**
     * Pending ListenBrainz listens that failed to send (JSON array,
     * max 50 — see ListenBrainzScrobbleObserver). Retried on the
     * next scrobble; a failed listen is never silently dropped
     * without a trace on the screen.
     */
    val listenBrainzPending: Flow<String> = safeData.map { prefs ->
        prefs[listenBrainzPendingKey].orEmpty()
    }

    suspend fun setListenBrainzPending(json: String) {
        context.dataStore.edit { prefs ->
            prefs[listenBrainzPendingKey] = json
        }
    }

    /**
     * Echo §9.9-256/257: folders to include / exclude when scanning
     * device audio. Stored as newline-separated absolute paths
     * ("" = unset). The scanner applies them per
     * [localFolderFilterMode].
     */
    val localIncludedFolders: Flow<List<String>> = safeData.map { prefs ->
        prefs[localIncludedFoldersKey].orEmpty()
            .split("\n").map { it.trim() }.filter { it.isNotEmpty() }
    }

    suspend fun setLocalIncludedFolders(folders: List<String>) {
        context.dataStore.edit { prefs ->
            prefs[localIncludedFoldersKey] = folders.joinToString("\n")
        }
    }

    val localExcludedFolders: Flow<List<String>> = safeData.map { prefs ->
        prefs[localExcludedFoldersKey].orEmpty()
            .split("\n").map { it.trim() }.filter { it.isNotEmpty() }
    }

    suspend fun setLocalExcludedFolders(folders: List<String>) {
        context.dataStore.edit { prefs ->
            prefs[localExcludedFoldersKey] = folders.joinToString("\n")
        }
    }

    /**
     * Export directory (Echo #275): a user-picked folder (SAF tree
     * URI) where local backups are written. Null = not set — exports
     * then ask where to save each time. The URI string is the
     * persisted SAF permission, not a raw path.
     */
    val exportDirectoryUri: Flow<String?> = safeData.map { prefs ->
        prefs[exportDirectoryUriKey]?.takeIf { it.isNotBlank() }
    }

    suspend fun setExportDirectoryUri(uri: String?) {
        context.dataStore.edit { prefs ->
            if (uri.isNullOrBlank()) prefs.remove(exportDirectoryUriKey)
            else prefs[exportDirectoryUriKey] = uri
        }
    }

    // --- Spotify token reads (Echo #279) ---------------------------
    // The Spotify CONNECT flow (OAuth + token writes) belongs to the
    // Integrations hub (fix/integrations-hub) — this branch only
    // READS the tokens it stores, so a Spotify playlist link can be
    // imported here once the account is connected there. Key names
    // match that branch exactly so the two merge cleanly. The one
    // write below ([setSpotifyAccessToken]) is the token refresh this
    // import performs itself when the stored token has expired.
    private val spotifyAccessTokenKey = stringPreferencesKey("spotify_access_token")
    private val spotifyRefreshTokenKey = stringPreferencesKey("spotify_refresh_token")
    private val spotifyTokenExpiryKey = longPreferencesKey("spotify_token_expiry")
    private val spotifyAccountNameKey = stringPreferencesKey("spotify_account_name")
    private val spotifyAccountAvatarKey =
        stringPreferencesKey("spotify_account_avatar")
    // PKCE round-trip state: stored before the auth page opens,
    // read back when the verieon:// callback lands.
    private val spotifyAuthStateKey = stringPreferencesKey("spotify_auth_state")
    private val spotifyCodeVerifierKey =
        stringPreferencesKey("spotify_code_verifier")

    val spotifyClientId: Flow<String> = safeData.map { prefs ->
        prefs[spotifyClientIdKey].orEmpty()
    }

    suspend fun setSpotifyClientId(clientId: String) {
        context.dataStore.edit { prefs ->
            if (clientId.isBlank()) prefs.remove(spotifyClientIdKey)
            else prefs[spotifyClientIdKey] = clientId.trim()
        }
    }


    val spotifyAccessToken: Flow<String?> = safeData.map { prefs ->
        prefs[spotifyAccessTokenKey]?.takeIf { it.isNotBlank() }
    }

    /** Spotify refresh token, or null when never connected. */
    val spotifyRefreshToken: Flow<String?> = safeData.map { prefs ->
        prefs[spotifyRefreshTokenKey]?.takeIf { it.isNotBlank() }
    }

    /** Spotify access-token expiry (epoch ms, 0 = unknown/expired). */
    val spotifyTokenExpiry: Flow<Long> = safeData.map { prefs ->
        prefs[spotifyTokenExpiryKey] ?: 0L
    }

    /** Name of the connected Spotify account, or null. */
    val spotifyAccountName: Flow<String?> = safeData.map { prefs ->
        prefs[spotifyAccountNameKey]?.takeIf { it.isNotBlank() }
    }

    val spotifyAccountAvatar: Flow<String?> = safeData.map { prefs ->
        prefs[spotifyAccountAvatarKey]?.takeIf { it.isNotBlank() }
    }

    suspend fun setSpotifyTokens(
        accessToken: String,
        refreshToken: String?,
        expiresInSeconds: Long,
        accountName: String?,
        accountAvatar: String?,
    ) {
        context.dataStore.edit { prefs ->
            prefs[spotifyAccessTokenKey] = accessToken
            if (refreshToken.isNullOrBlank()) prefs.remove(spotifyRefreshTokenKey)
            else prefs[spotifyRefreshTokenKey] = refreshToken
            prefs[spotifyTokenExpiryKey] =
                System.currentTimeMillis() + expiresInSeconds * 1000L
            if (accountName.isNullOrBlank()) prefs.remove(spotifyAccountNameKey)
            else prefs[spotifyAccountNameKey] = accountName
            if (accountAvatar.isNullOrBlank()) prefs.remove(spotifyAccountAvatarKey)
            else prefs[spotifyAccountAvatarKey] = accountAvatar
        }
    }

    /**
     * Store a refreshed Spotify access token (refresh flow only).
     * The refresh token, account name and client ID are untouched —
     * they belong to the connect flow.
     */
    suspend fun setSpotifyAccessToken(accessToken: String, expiresInSeconds: Long) {
        context.dataStore.edit { prefs ->
            prefs[spotifyAccessTokenKey] = accessToken
            prefs[spotifyTokenExpiryKey] =
                System.currentTimeMillis() + expiresInSeconds * 1000L
        }
    }

    val spotifyAuthState: Flow<String?> = safeData.map { prefs ->
        prefs[spotifyAuthStateKey]?.takeIf { it.isNotBlank() }
    }

    val spotifyCodeVerifier: Flow<String?> = safeData.map { prefs ->
        prefs[spotifyCodeVerifierKey]?.takeIf { it.isNotBlank() }
    }

    suspend fun setSpotifyAuthRoundTrip(state: String, codeVerifier: String) {
        context.dataStore.edit { prefs ->
            prefs[spotifyAuthStateKey] = state
            prefs[spotifyCodeVerifierKey] = codeVerifier
        }
    }

    suspend fun clearSpotifyAuthRoundTrip() {
        context.dataStore.edit { prefs ->
            prefs.remove(spotifyAuthStateKey)
            prefs.remove(spotifyCodeVerifierKey)
        }
    }

    suspend fun clearSpotifySession() {
        context.dataStore.edit { prefs ->
            prefs.remove(spotifyAccessTokenKey)
            prefs.remove(spotifyRefreshTokenKey)
            prefs.remove(spotifyTokenExpiryKey)
            prefs.remove(spotifyAccountNameKey)
            prefs.remove(spotifyAccountAvatarKey)
        }
    }

    /** Where recommendations come from: "youtube" (default) or "spotify". */
    private val recommendationSourceKey =
        stringPreferencesKey("recommendation_source")

    val recommendationSource: Flow<String> = safeData.map { prefs ->
        prefs[recommendationSourceKey] ?: "youtube"
    }

    suspend fun setRecommendationSource(source: String) {
        context.dataStore.edit { prefs ->
            prefs[recommendationSourceKey] =
                if (source == "spotify") "spotify" else "youtube"
        }
    }

    // Last.fm: the session key from auth.getMobileSession (the
    // user's own login) + the scrobbling toggles. The API key and
    // shared secret are BuildConfig fields, never stored here.
    private val lastFmSessionKey = stringPreferencesKey("lastfm_session_key")
    private val lastFmUsernameKey = stringPreferencesKey("lastfm_username")
    private val lastFmScrobbleKey = booleanPreferencesKey("lastfm_scrobble")
    private val lastFmNowPlayingKey = booleanPreferencesKey("lastfm_now_playing")
    private val lastFmSendLikesKey = booleanPreferencesKey("lastfm_send_likes")

    val lastFmSession: Flow<String?> = safeData.map { prefs ->
        prefs[lastFmSessionKey]?.takeIf { it.isNotBlank() }
    }

    val lastFmUsername: Flow<String?> = safeData.map { prefs ->
        prefs[lastFmUsernameKey]?.takeIf { it.isNotBlank() }
    }

    suspend fun setLastFmSession(sessionKey: String, username: String) {
        context.dataStore.edit { prefs ->
            prefs[lastFmSessionKey] = sessionKey
            prefs[lastFmUsernameKey] = username
        }
    }

    suspend fun clearLastFmSession() {
        context.dataStore.edit { prefs ->
            prefs.remove(lastFmSessionKey)
            prefs.remove(lastFmUsernameKey)
        }
    }

    /** Scrobble played tracks to Last.fm (default ON once logged in). */
    val lastFmScrobble: Flow<Boolean> = safeData.map { prefs ->
        prefs[lastFmScrobbleKey] ?: true
    }

    suspend fun setLastFmScrobble(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[lastFmScrobbleKey] = enabled
        }
    }

    /** Send "now playing" updates (default ON once logged in). */
    val lastFmNowPlaying: Flow<Boolean> = safeData.map { prefs ->
        prefs[lastFmNowPlayingKey] ?: true
    }

    suspend fun setLastFmNowPlaying(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[lastFmNowPlayingKey] = enabled
        }
    }

    /** Send liked tracks to Last.fm as loves (default OFF). */
    val lastFmSendLikes: Flow<Boolean> = safeData.map { prefs ->
        prefs[lastFmSendLikesKey] ?: false
    }

    suspend fun setLastFmSendLikes(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[lastFmSendLikesKey] = enabled
        }
    }
    // --- AI Hub (Echo REA §9.4) ------------------------------------
    // The model the user picked in the AI Hub (one of the backend's
    // allowlist — validated in AiConfigResolver, so a stale or
    // unknown stored value can never be sent).

    /**
     * Anonymous device id for AI calls: one random UUID, generated
     * once and reused for every AI call so the backend can enforce
     * its per-device daily cap. Never a hardware id, never account
     * data. A blank or malformed stored value is replaced with a
     * fresh UUID.
     */
    suspend fun aiDeviceId(): String {
        val stored = safeData.map { prefs -> prefs[aiDeviceIdKey] ?: "" }.first()
        if (stored.length in 8..64) return stored
        val fresh = UUID.randomUUID().toString()
        context.dataStore.edit { prefs -> prefs[aiDeviceIdKey] = fresh }
        return fresh
    }

    /** Raw stored model id — empty means "backend default". */
    val aiModel: Flow<String> = safeData.map { prefs ->
        prefs[aiModelKey] ?: ""
    }

    suspend fun setAiModel(modelId: String) {
        context.dataStore.edit { prefs -> prefs[aiModelKey] = modelId }
    }

    val aiTargetLanguage: Flow<String> = safeData.map { prefs ->
        prefs[aiTargetLanguageKey] ?: "en"
    }

    suspend fun setAiTargetLanguage(code: String) {
        context.dataStore.edit { prefs -> prefs[aiTargetLanguageKey] = code }
    }

    val aiTranslationMode: Flow<String> = safeData.map { prefs ->
        prefs[aiTranslationModeKey] ?: "literal"
    }

    suspend fun setAiTranslationMode(modeId: String) {
        context.dataStore.edit { prefs ->
            prefs[aiTranslationModeKey] = if (modeId == "transcribed") "transcribed" else "literal"
        }
    }

    val aiAutoTranslate: Flow<Boolean> = safeData.map { prefs ->
        prefs[aiAutoTranslateKey] ?: false
    }

    suspend fun setAiAutoTranslate(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[aiAutoTranslateKey] = enabled }
    }

    val aiRecommendations: Flow<Boolean> = safeData.map { prefs ->
        prefs[aiRecommendationsKey] ?: false
    }

    suspend fun setAiRecommendations(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[aiRecommendationsKey] = enabled }
    }

    val aiCreateFromTaste: Flow<Boolean> = safeData.map { prefs ->
        prefs[aiCreateFromTasteKey] ?: false
    }

    suspend fun setAiCreateFromTaste(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[aiCreateFromTasteKey] = enabled }
    }

    val aiRecommendationsLastDay: Flow<String> = safeData.map { prefs ->
        prefs[aiRecommendationsLastDayKey] ?: ""
    }

    suspend fun setAiRecommendationsLastDay(day: String) {
        context.dataStore.edit { prefs -> prefs[aiRecommendationsLastDayKey] = day }
    }

    val aiTasteLastDay: Flow<String> = safeData.map { prefs ->
        prefs[aiTasteLastDayKey] ?: ""
    }

    suspend fun setAiTasteLastDay(day: String) {
        context.dataStore.edit { prefs -> prefs[aiTasteLastDayKey] = day }
    }

    val aiRecommendationsPlaylistId: Flow<Long> = safeData.map { prefs ->
        prefs[aiRecommendationsPlaylistIdKey] ?: -1L
    }

    suspend fun setAiRecommendationsPlaylistId(playlistId: Long) {
        context.dataStore.edit { prefs -> prefs[aiRecommendationsPlaylistIdKey] = playlistId }
    }

    val aiTastePlaylistId: Flow<Long> = safeData.map { prefs ->
        prefs[aiTastePlaylistIdKey] ?: -1L
    }

    suspend fun setAiTastePlaylistId(playlistId: Long) {
        context.dataStore.edit { prefs -> prefs[aiTastePlaylistIdKey] = playlistId }
    }
    // ------------------------------------------------------------------
    // Player & Audio (fix/player-audio, Echo §9.6 #130–178).
    // Every row here has behaviour behind it — no dead switches.
    // Defaults follow Echo's inventory EXCEPT where Verieon's current
    // behaviour differs and the toggle would touch the live audio
    // path: audio normalisation defaults OFF (Verieon ships no
    // LoudnessEnhancer today; Echo's ON would add one), and the
    // audio-fallback toast defaults OFF (no toast today).
    // ------------------------------------------------------------------

    private val wifiQualityCeilingKey = stringPreferencesKey("wifi_quality_ceiling")
    private val cellularQualityCeilingKey = stringPreferencesKey("cellular_quality_ceiling")
    private val crossfadeEnabledKey = booleanPreferencesKey("crossfade_enabled")
    private val crossfadeDurationSecondsKey = intPreferencesKey("crossfade_duration_seconds")
    private val crossfadeGaplessKey = booleanPreferencesKey("crossfade_gapless")
    private val automixEnabledKey = booleanPreferencesKey("automix_enabled")
    private val automixDebugOverlayKey = booleanPreferencesKey("automix_debug_overlay")
    private val persistentShuffleKey = booleanPreferencesKey("persistent_shuffle")
    private val rememberShuffleRepeatKey = booleanPreferencesKey("remember_shuffle_repeat")
    private val shuffleEnabledStateKey = booleanPreferencesKey("shuffle_enabled_state")
    private val repeatModeStateKey = stringPreferencesKey("repeat_mode_state")
    private val queueLockedKey = booleanPreferencesKey("queue_locked")
    private val audioNormalizationKey = booleanPreferencesKey("audio_normalization")
    private val loudnessPresetKey = stringPreferencesKey("loudness_preset")
    private val audioOffloadKey = booleanPreferencesKey("audio_offload")
    private val usbDacBitPerfectKey = booleanPreferencesKey("usb_dac_bit_perfect")
    private val usbDacVolumeModeKey = stringPreferencesKey("usb_dac_volume_mode")
    private val preloadNextKey = booleanPreferencesKey("preload_next")
    private val preloadLimitKey = intPreferencesKey("preload_limit")
    private val preloadLyricsKey = booleanPreferencesKey("preload_lyrics")
    private val showSeekButtonsKey = booleanPreferencesKey("show_seek_buttons")
    private val seekAddUpKey = booleanPreferencesKey("seek_add_up")
    private val disableLoadMoreRepeatAllKey =
        booleanPreferencesKey("disable_load_more_repeat_all")
    private val autoDownloadOnLikeKey = booleanPreferencesKey("auto_download_on_like")
    private val downloadWithMetadataKey = booleanPreferencesKey("download_with_metadata")
    private val autoSkipOnErrorKey = booleanPreferencesKey("auto_skip_on_error")
    private val shufflePlaylistFirstKey = booleanPreferencesKey("shuffle_playlist_first")
    private val stopOnTaskClearKey = booleanPreferencesKey("stop_on_task_clear")
    private val pauseOnMuteKey = booleanPreferencesKey("pause_on_mute")
    private val autoplayOnAutomotiveKey = booleanPreferencesKey("autoplay_on_automotive")
    private val keepScreenOnKey = booleanPreferencesKey("keep_screen_on")
    private val historyRetentionKey = stringPreferencesKey("history_retention")
    private val audioFallbackToastKey = booleanPreferencesKey("audio_fallback_toast")

    /** #131 — stream-quality ceiling on Wi-Fi. Default LOSSLESS (no cap). */
    val wifiQualityCeiling: Flow<QualityCeiling> = safeData.map { prefs ->
        QualityCeiling.fromKey(prefs[wifiQualityCeilingKey])
    }

    suspend fun setWifiQualityCeiling(ceiling: QualityCeiling) {
        context.dataStore.edit { prefs -> prefs[wifiQualityCeilingKey] = ceiling.key }
    }

    /** #132 — stream-quality ceiling on mobile data. Default MEDIUM (~128 kbps). */
    val cellularQualityCeiling: Flow<QualityCeiling> = safeData.map { prefs ->
        prefs[cellularQualityCeilingKey]?.let { QualityCeiling.fromKey(it) } ?: QualityCeiling.MEDIUM
    }

    suspend fun setCellularQualityCeiling(ceiling: QualityCeiling) {
        context.dataStore.edit { prefs -> prefs[cellularQualityCeilingKey] = ceiling.key }
    }

    /** #136 — crossfade (fade-out + fade-in transition). Default OFF. */
    val crossfadeEnabled: Flow<Boolean> = safeData.map { prefs ->
        prefs[crossfadeEnabledKey] ?: false
    }

    suspend fun setCrossfadeEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[crossfadeEnabledKey] = enabled }
    }

    /** #137 — crossfade duration in seconds (1–12). Default 5. */
    val crossfadeDurationSeconds: Flow<Int> = safeData.map { prefs ->
        (prefs[crossfadeDurationSecondsKey] ?: 5).coerceIn(1, 12)
    }

    suspend fun setCrossfadeDurationSeconds(seconds: Int) {
        context.dataStore.edit { prefs ->
            prefs[crossfadeDurationSecondsKey] = seconds.coerceIn(1, 12)
        }
    }

    /** #138 — gapless handoff between tracks. Default ON (current behaviour). */
    val crossfadeGapless: Flow<Boolean> = safeData.map { prefs ->
        prefs[crossfadeGaplessKey] ?: true
    }

    suspend fun setCrossfadeGapless(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[crossfadeGaplessKey] = enabled }
    }

    /** #139 — AutoMix (DJ-style crossfade; beat analysis unavailable, falls back). Default OFF. */
    val automixEnabled: Flow<Boolean> = safeData.map { prefs ->
        prefs[automixEnabledKey] ?: false
    }

    suspend fun setAutomixEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[automixEnabledKey] = enabled }
    }

    /** #140 — AutoMix debug overlay on the player. Default OFF. */
    val automixDebugOverlay: Flow<Boolean> = safeData.map { prefs ->
        prefs[automixDebugOverlayKey] ?: false
    }

    suspend fun setAutomixDebugOverlay(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[automixDebugOverlayKey] = enabled }
    }

    /** #142 — shuffle state carries over when the queue changes. Default OFF. */
    val persistentShuffle: Flow<Boolean> = safeData.map { prefs ->
        prefs[persistentShuffleKey] ?: false
    }

    suspend fun setPersistentShuffle(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[persistentShuffleKey] = enabled }
    }

    /** #143 — restores shuffle/repeat mode on restart. Default ON. */
    val rememberShuffleRepeat: Flow<Boolean> = safeData.map { prefs ->
        prefs[rememberShuffleRepeatKey] ?: true
    }

    suspend fun setRememberShuffleRepeat(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[rememberShuffleRepeatKey] = enabled }
    }

    /** Internal state for #143: the saved shuffle flag. Not a Settings row. */
    val shuffleEnabledState: Flow<Boolean> = safeData.map { prefs ->
        prefs[shuffleEnabledStateKey] ?: false
    }

    suspend fun setShuffleEnabledState(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[shuffleEnabledStateKey] = enabled }
    }

    /**
     * v1.2 queue work (Dec 2026): the queue edit lock (Echo's lock
     * on its queue screen). Internal state, not a Settings row —
     * the lock lives on the queue sheet itself and survives a
     * relaunch, so a locked queue stays locked.
     */
    val queueLocked: Flow<Boolean> = safeData.map { prefs ->
        prefs[queueLockedKey] ?: false
    }

    suspend fun setQueueLocked(locked: Boolean) {
        context.dataStore.edit { prefs -> prefs[queueLockedKey] = locked }
    }

    /** Internal state for #143: the saved repeat mode ("OFF" / "ONE" / "ALL"). Not a Settings row. */
    val repeatModeState: Flow<String> = safeData.map { prefs ->
        prefs[repeatModeStateKey] ?: "OFF"
    }

    suspend fun setRepeatModeState(mode: String) {
        context.dataStore.edit { prefs ->
            prefs[repeatModeStateKey] = mode.takeIf { it in setOf("OFF", "ONE", "ALL") } ?: "OFF"
        }
    }

    /** #148 — audio normalisation (LoudnessEnhancer). Default OFF (current behaviour). */
    val audioNormalization: Flow<Boolean> = safeData.map { prefs ->
        prefs[audioNormalizationKey] ?: false
    }

    suspend fun setAudioNormalization(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[audioNormalizationKey] = enabled }
    }

    /** #149 — loudness preset (target gain). Default NORMAL (0 mB). */
    val loudnessPreset: Flow<LoudnessPreset> = safeData.map { prefs ->
        LoudnessPreset.fromKey(prefs[loudnessPresetKey])
    }

    suspend fun setLoudnessPreset(preset: LoudnessPreset) {
        context.dataStore.edit { prefs -> prefs[loudnessPresetKey] = preset.key }
    }

    /** #151 — hardware audio offload (better battery). Default OFF. Disabled while crossfade is on. */
    val audioOffload: Flow<Boolean> = safeData.map { prefs ->
        prefs[audioOffloadKey] ?: false
    }

    suspend fun setAudioOffload(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[audioOffloadKey] = enabled }
    }

    /** #152 — bit-perfect USB-DAC output (app-side: DSP bypass + volume lock). Default OFF. */
    val usbDacBitPerfect: Flow<Boolean> = safeData.map { prefs ->
        prefs[usbDacBitPerfectKey] ?: false
    }

    suspend fun setUsbDacBitPerfect(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[usbDacBitPerfectKey] = enabled }
    }

    /** #153 — how volume is handled on the DAC. Default PURE_BIT_PERFECT. */
    val usbDacVolumeMode: Flow<UsbDacVolumeMode> = safeData.map { prefs ->
        UsbDacVolumeMode.fromKey(prefs[usbDacVolumeModeKey])
    }

    suspend fun setUsbDacVolumeMode(mode: UsbDacVolumeMode) {
        context.dataStore.edit { prefs -> prefs[usbDacVolumeModeKey] = mode.key }
    }

    /** #154 — preload the next song. Default ON (current behaviour). */
    val preloadNext: Flow<Boolean> = safeData.map { prefs ->
        prefs[preloadNextKey] ?: true
    }

    suspend fun setPreloadNext(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[preloadNextKey] = enabled }
    }

    /** #155 — how many upcoming songs are preloaded (1–25). Default 5 (Dec 2026: 10 URL resolves competed with the current track's own resolve on a thin pipe). */
    val preloadLimit: Flow<Int> = safeData.map { prefs ->
        (prefs[preloadLimitKey] ?: 5).coerceIn(1, 25)
    }

    suspend fun setPreloadLimit(limit: Int) {
        context.dataStore.edit { prefs ->
            prefs[preloadLimitKey] = limit.coerceIn(1, 25)
        }
    }

    /** #156 — also cache lyrics for preloaded songs. Default ON. */
    val preloadLyrics: Flow<Boolean> = safeData.map { prefs ->
        prefs[preloadLyricsKey] ?: true
    }

    suspend fun setPreloadLyrics(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[preloadLyricsKey] = enabled }
    }

    /** #159 — 10-second seek buttons in the player. Default OFF. */
    val showSeekButtons: Flow<Boolean> = safeData.map { prefs ->
        prefs[showSeekButtonsKey] ?: false
    }

    suspend fun setShowSeekButtons(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[showSeekButtonsKey] = enabled }
    }

    /** #160 — repeated seek taps add up instead of resetting. Default OFF. */
    val seekAddUp: Flow<Boolean> = safeData.map { prefs ->
        prefs[seekAddUpKey] ?: false
    }

    suspend fun setSeekAddUp(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[seekAddUpKey] = enabled }
    }

    /** #162 — stop auto-loading more when Repeat All is on. Default OFF. */
    val disableLoadMoreRepeatAll: Flow<Boolean> = safeData.map { prefs ->
        prefs[disableLoadMoreRepeatAllKey] ?: false
    }

    suspend fun setDisableLoadMoreRepeatAll(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[disableLoadMoreRepeatAllKey] = enabled }
    }

    /** #163 — liking a song downloads it. Default OFF. */
    val autoDownloadOnLike: Flow<Boolean> = safeData.map { prefs ->
        prefs[autoDownloadOnLikeKey] ?: false
    }

    suspend fun setAutoDownloadOnLike(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[autoDownloadOnLikeKey] = enabled }
    }

    /** #165 — downloads carry the lyrics alongside the song. Default ON. */
    val downloadWithMetadata: Flow<Boolean> = safeData.map { prefs ->
        prefs[downloadWithMetadataKey] ?: true
    }

    suspend fun setDownloadWithMetadata(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[downloadWithMetadataKey] = enabled }
    }

    /**
     * #167 — jump to the next track if the current one fails to play.
     * Default OFF: Verieon deliberately pauses on error instead of
     * skipping, and this toggle preserves that as the default.
     */
    val autoSkipOnError: Flow<Boolean> = safeData.map { prefs ->
        prefs[autoSkipOnErrorKey] ?: false
    }

    suspend fun setAutoSkipOnError(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[autoSkipOnErrorKey] = enabled }
    }

    /** #168 — shuffle a playlist before starting it. Default OFF. */
    val shufflePlaylistFirst: Flow<Boolean> = safeData.map { prefs ->
        prefs[shufflePlaylistFirstKey] ?: false
    }

    suspend fun setShufflePlaylistFirst(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[shufflePlaylistFirstKey] = enabled }
    }

    /** #170 — stop playback when the app is swiped away from recents. Default ON. */
    val stopOnTaskClear: Flow<Boolean> = safeData.map { prefs ->
        prefs[stopOnTaskClearKey] ?: true
    }

    suspend fun setStopOnTaskClear(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[stopOnTaskClearKey] = enabled }
    }

    /** #171 — auto-pause when the device is muted. Default OFF. */
    val pauseOnMute: Flow<Boolean> = safeData.map { prefs ->
        prefs[pauseOnMuteKey] ?: false
    }

    suspend fun setPauseOnMute(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[pauseOnMuteKey] = enabled }
    }

    /** #173 — resume the queue on Android Auto / car-mode connect. Default OFF. */
    val autoplayOnAutomotive: Flow<Boolean> = safeData.map { prefs ->
        prefs[autoplayOnAutomotiveKey] ?: false
    }

    suspend fun setAutoplayOnAutomotive(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[autoplayOnAutomotiveKey] = enabled }
    }

    /** #174 — keep the screen on while the full player is open. Default OFF. */
    val keepScreenOn: Flow<Boolean> = safeData.map { prefs ->
        prefs[keepScreenOnKey] ?: false
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[keepScreenOnKey] = enabled }
    }

    /** #175 — how much listening history is kept. Default 30 days. */
    val historyRetention: Flow<HistoryRetention> = safeData.map { prefs ->
        HistoryRetention.fromKey(prefs[historyRetentionKey])
    }

    suspend fun setHistoryRetention(retention: HistoryRetention) {
        context.dataStore.edit { prefs -> prefs[historyRetentionKey] = retention.key }
    }

    /** #178 — toast when playback falls back to a different audio source. Default OFF. */
    val audioFallbackToast: Flow<Boolean> = safeData.map { prefs ->
        prefs[audioFallbackToastKey] ?: false
    }

    suspend fun setAudioFallbackToast(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[audioFallbackToastKey] = enabled }
    }
    // --- Google Drive backup (Echo #283) ---------------------------
    // Own OAuth client: Verieon ships NO Google OAuth client of its
    // own, so the client ID is supplied by the user (one-time setup
    // in Google Cloud Console, steps shown on the Drive screen).
    // PKCE public-client flow — no client secret anywhere in the app.
    // Tokens live in DataStore, like the Spotify tokens above.
    private val driveClientIdKey = stringPreferencesKey("drive_client_id")
    private val driveAccessTokenKey = stringPreferencesKey("drive_access_token")
    private val driveRefreshTokenKey = stringPreferencesKey("drive_refresh_token")
    private val driveTokenExpiryKey = longPreferencesKey("drive_token_expiry")
    private val driveAccountEmailKey = stringPreferencesKey("drive_account_email")

    /** Google OAuth client ID the user entered for Drive backup. */
    val driveClientId: Flow<String> = safeData.map { prefs ->
        prefs[driveClientIdKey].orEmpty()
    }

    suspend fun setDriveClientId(clientId: String) {
        context.dataStore.edit { prefs ->
            if (clientId.isBlank()) prefs.remove(driveClientIdKey)
            else prefs[driveClientIdKey] = clientId.trim()
        }
    }

    /** Drive access token, or null when never signed in. */
    val driveAccessToken: Flow<String?> = safeData.map { prefs ->
        prefs[driveAccessTokenKey]?.takeIf { it.isNotBlank() }
    }

    /** Drive refresh token, or null when never signed in. */
    val driveRefreshToken: Flow<String?> = safeData.map { prefs ->
        prefs[driveRefreshTokenKey]?.takeIf { it.isNotBlank() }
    }

    /** Drive access-token expiry (epoch ms, 0 = unknown/expired). */
    val driveTokenExpiry: Flow<Long> = safeData.map { prefs ->
        prefs[driveTokenExpiryKey] ?: 0L
    }

    /** Email of the signed-in Google account, or null. */
    val driveAccountEmail: Flow<String?> = safeData.map { prefs ->
        prefs[driveAccountEmailKey]?.takeIf { it.isNotBlank() }
    }

    /** Store Drive tokens after sign-in or refresh. */
    suspend fun setDriveTokens(
        accessToken: String,
        refreshToken: String?,
        expiresInSeconds: Long,
        accountEmail: String?,
    ) {
        context.dataStore.edit { prefs ->
            prefs[driveAccessTokenKey] = accessToken
            if (refreshToken.isNullOrBlank()) prefs.remove(driveRefreshTokenKey)
            else prefs[driveRefreshTokenKey] = refreshToken
            prefs[driveTokenExpiryKey] =
                System.currentTimeMillis() + expiresInSeconds * 1000L
            if (accountEmail.isNullOrBlank()) prefs.remove(driveAccountEmailKey)
            else prefs[driveAccountEmailKey] = accountEmail
        }
    }

    /** Store a refreshed Drive access token (refresh flow only). */
    suspend fun setDriveAccessToken(accessToken: String, expiresInSeconds: Long) {
        context.dataStore.edit { prefs ->
            prefs[driveAccessTokenKey] = accessToken
            prefs[driveTokenExpiryKey] =
                System.currentTimeMillis() + expiresInSeconds * 1000L
        }
    }

    /** Sign out of Drive: forget every Drive token + account. */
    suspend fun clearDriveTokens() {
        context.dataStore.edit { prefs ->
            prefs.remove(driveAccessTokenKey)
            prefs.remove(driveRefreshTokenKey)
            prefs.remove(driveTokenExpiryKey)
            prefs.remove(driveAccountEmailKey)
        }
    }

    // PKCE round-trip state for the Drive sign-in: stored before the
    // browser opens, read back when the verieon:// callback lands.
    // Kept in DataStore (not memory) so the exchange still works if
    // the system kills the app while the browser is in front.
    private val driveAuthStateKey = stringPreferencesKey("drive_auth_state")
    private val driveCodeVerifierKey = stringPreferencesKey("drive_code_verifier")

    suspend fun setDriveAuthRoundTrip(state: String, codeVerifier: String) {
        context.dataStore.edit { prefs ->
            prefs[driveAuthStateKey] = state
            prefs[driveCodeVerifierKey] = codeVerifier
        }
    }

    suspend fun getDriveAuthRoundTrip(): Pair<String, String>? {
        val state = safeData.map { it[driveAuthStateKey] }.first()
        val verifier = safeData.map { it[driveCodeVerifierKey] }.first()
        if (state.isNullOrBlank() || verifier.isNullOrBlank()) return null
        return state to verifier
    }

    suspend fun clearDriveAuthRoundTrip() {
        context.dataStore.edit { prefs ->
            prefs.remove(driveAuthStateKey)
            prefs.remove(driveCodeVerifierKey)
        }
    }

    /**
     * Prefer Extension Audio (Echo #333). Default OFF — playback is
     * byte-identical to today until the user turns this on AND has
     * at least one enabled extension server.
     */
    val preferExtensionAudio: Flow<Boolean> = safeData.map { prefs ->
        prefs[preferExtensionAudioKey] ?: false
    }

    suspend fun setPreferExtensionAudio(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[preferExtensionAudioKey] = enabled
        }
    }

    /** Configured extension servers (JSON array, Echo #335/#337). */
    val extensionServersJson: Flow<String> = safeData.map { prefs ->
        prefs[extensionServersJsonKey].orEmpty()
    }

    suspend fun setExtensionServersJson(json: String) {
        context.dataStore.edit { prefs ->
            prefs[extensionServersJsonKey] = json
        }
    }

    /** Preferred extension server id (Echo #334), null = first enabled. */
    val extensionPreferredServerId: Flow<String?> = safeData.map { prefs ->
        prefs[extensionPreferredServerIdKey]
    }

    suspend fun setExtensionPreferredServerId(id: String?) {
        context.dataStore.edit { prefs ->
            if (id == null) prefs.remove(extensionPreferredServerIdKey)
            else prefs[extensionPreferredServerIdKey] = id
        }
    }

    /** Last extension-audio attempt, as shown on the Extensions screen. */
    val extensionLastAttempt: Flow<String> = safeData.map { prefs ->
        prefs[extensionLastAttemptKey].orEmpty()
    }

    suspend fun setExtensionLastAttempt(text: String) {
        context.dataStore.edit { prefs ->
            prefs[extensionLastAttemptKey] = text
        }
    }

    /**
     * Echo §9.9-258: how the folder lists apply. "exclude" (default)
     * = scan everything except the excluded folders; "include" =
     * only the included folders; "both" = included minus excluded.
     * Unknown stored values resolve to "exclude".
     */
    val localFolderFilterMode: Flow<String> = safeData.map { prefs ->
        when (prefs[localFolderFilterModeKey]) {
            "include", "both" -> prefs[localFolderFilterModeKey]!!
            else -> "exclude"
        }
    }

    suspend fun setLocalFolderFilterMode(mode: String) {
        context.dataStore.edit { prefs ->
            prefs[localFolderFilterModeKey] =
                if (mode == "include" || mode == "both") mode else "exclude"
        }
    }

    /** Echo §9.9-259: storage locations for local media ("" = the default external volume). */
    val localStorageDirs: Flow<List<String>> = safeData.map { prefs ->
        prefs[localStorageDirsKey].orEmpty()
            .split("\n").map { it.trim() }.filter { it.isNotEmpty() }
    }

    suspend fun setLocalStorageDirs(dirs: List<String>) {
        context.dataStore.edit { prefs ->
            prefs[localStorageDirsKey] = dirs.joinToString("\n")
        }
    }

    /** Echo Find (AudD) API key. Empty = recognition is unconfigured, never faked. */
    val auddApiKey: Flow<String> = safeData.map { prefs ->
        prefs[auddApiKeyKey].orEmpty()
    }

    suspend fun setAuddApiKey(apiKey: String) {
        context.dataStore.edit { prefs ->
            prefs[auddApiKeyKey] = apiKey.trim()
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
        safeData.map { it[lyricsAnimationKey] },
        safeData.map { LyricsPosition.fromKey(it[lyricsPositionKey]) },
        safeData.map { (it[lyricsLineSpacingKey] ?: 1.3f).coerceIn(1.0f, 4.0f) },
        safeData.map { it[lyricsGlowKey] ?: false },
        safeData.map { it[lyricsBlurAppleKey] ?: true },
        safeData.map { it[lyricsBlurStandardKey] ?: false },
        safeData.map { it[lyricsSwipeToChangeKey] ?: false },
        safeData.map { it[lyricsThumbnailPlayPauseKey] ?: false },
        safeData.map { it[lyricsHideStatusBarKey] ?: false },
        skinKey,
    ) { values ->
        // v1.3: a stored lyrics-animation key always wins, including
        // an explicit "none"; a bogus stored key falls back to NONE
        // (fromKey). With no stored key the default is skin-aware:
        // Spotify keeps its clean FADE scrolling, every other skin
        // gets the CONSTELLATION star map. The skin is read live,
        // so switching skins moves the default with it — until the
        // user picks a style, which then wins forever.
        val storedKey = values[2] as String?
        val animation = if (storedKey != null) {
            LyricsAnimationStyle.fromKey(storedKey)
        } else if (values[11] as String == "spotify_minimal") {
            LyricsAnimationStyle.FADE
        } else {
            LyricsAnimationStyle.CONSTELLATION
        }
        LyricsDisplaySettings(
            showLyrics = values[0] as Boolean,
            showOnPlayer = values[1] as Boolean,
            animation = animation,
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

    // ------------------------------------------------------------------
    // Push notifications (10 Dec 2026, boss order) — local only.
    // The toggle is the master switch (default ON). The other keys
    // are internal state, not Settings rows: the daily send counters,
    // the last celebrated streak / discovery / seasonal / playlist
    // dates, and the kinds of the last few notifications sent — so a
    // streak is celebrated once, discovery fires at most weekly,
    // seasonal at most every 3 days, and the variety rule never sends
    // the same kind twice in a row.
    // ------------------------------------------------------------------

    private val notificationsEnabledKey = booleanPreferencesKey("notifications_enabled")
    private val notificationsLastSentDateKey =
        stringPreferencesKey("notifications_last_sent_date")
    private val notificationsSentTodayKey = intPreferencesKey("notifications_sent_today")
    private val notificationsLastStreakCelebratedKey =
        intPreferencesKey("notifications_last_streak_celebrated")
    private val notificationsLastDiscoveryDateKey =
        stringPreferencesKey("notifications_last_discovery_date")
    private val notificationsRecentKindsKey =
        stringPreferencesKey("notifications_recent_kinds")
    private val notificationsLastSeasonalDateKey =
        stringPreferencesKey("notifications_last_seasonal_date")
    private val notificationsLastPlaylistDateKey =
        stringPreferencesKey("notifications_last_playlist_date")

    /** Push notifications master switch (default ON). */
    val notificationsEnabled: Flow<Boolean> = safeData.map { prefs ->
        prefs[notificationsEnabledKey] ?: true
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[notificationsEnabledKey] = enabled
        }
    }

    /** Last day a notification was sent (yyyy-MM-dd), "" when never. */
    val notificationsLastSentDate: Flow<String> = safeData.map { prefs ->
        prefs[notificationsLastSentDateKey].orEmpty()
    }

    /** How many notifications were sent on [notificationsLastSentDate]. */
    val notificationsSentToday: Flow<Int> = safeData.map { prefs ->
        prefs[notificationsSentTodayKey] ?: 0
    }

    /** Highest streak milestone already celebrated (0 = none). */
    val notificationsLastStreakCelebrated: Flow<Int> = safeData.map { prefs ->
        prefs[notificationsLastStreakCelebratedKey] ?: 0
    }

    /** Last day a discovery notification was sent (yyyy-MM-dd), "" when never. */
    val notificationsLastDiscoveryDate: Flow<String> = safeData.map { prefs ->
        prefs[notificationsLastDiscoveryDateKey].orEmpty()
    }

    /** Kinds of the last few notifications sent, newest first. */
    val notificationsRecentKinds: Flow<List<String>> = safeData.map { prefs ->
        prefs[notificationsRecentKindsKey]
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
    }

    /** Last day a seasonal notification was sent (yyyy-MM-dd), "" when never. */
    val notificationsLastSeasonalDate: Flow<String> = safeData.map { prefs ->
        prefs[notificationsLastSeasonalDateKey].orEmpty()
    }

    /** Last day a playlist notification was sent (yyyy-MM-dd), "" when never. */
    val notificationsLastPlaylistDate: Flow<String> = safeData.map { prefs ->
        prefs[notificationsLastPlaylistDateKey].orEmpty()
    }

    /**
     * Record one sent notification. One edit for all keys, so the
     * daily count can never half-update. Pass null for the values that
     * did not change on this send. [kind] is prepended to the recent
     * kinds list (kept to the last 3) so the variety rule can avoid
     * sending the same kind twice in a row.
     */
    suspend fun recordNotificationSent(
        date: String,
        countToday: Int,
        kind: String,
        streakMilestone: Int?,
        discoveryDate: String?,
        seasonalDate: String?,
        playlistDate: String?,
    ) {
        context.dataStore.edit { prefs ->
            prefs[notificationsLastSentDateKey] = date
            prefs[notificationsSentTodayKey] = countToday
            val recent = (listOf(kind) + (
                prefs[notificationsRecentKindsKey]
                    ?.split(",")
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    .orEmpty()
                )).distinct().take(3)
            prefs[notificationsRecentKindsKey] = recent.joinToString(",")
            if (streakMilestone != null) {
                prefs[notificationsLastStreakCelebratedKey] = streakMilestone
            }
            if (discoveryDate != null) {
                prefs[notificationsLastDiscoveryDateKey] = discoveryDate
            }
            if (seasonalDate != null) {
                prefs[notificationsLastSeasonalDateKey] = seasonalDate
            }
            if (playlistDate != null) {
                prefs[notificationsLastPlaylistDateKey] = playlistDate
            }
        }
    }
}

package com.mozammil.verieon.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.backend.VerieonBackend
import com.mozammil.verieon.data.innertube.RemoteClientConfig
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.local.RecentSearch
import com.mozammil.verieon.data.local.RecentSearchDao
import com.mozammil.verieon.data.network.NetworkConfig
import com.mozammil.verieon.domain.analytics.AnalyticsTracker
import com.mozammil.verieon.domain.downloads.DownloadManager
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.model.AppFont
import com.mozammil.verieon.model.AppIcon
import com.mozammil.verieon.model.DefaultOpenTab
import com.mozammil.verieon.model.ThemeMode
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.appearance.AppIconManager
import com.mozammil.verieon.ui.player.PlayerSheetState
import com.mozammil.verieon.ui.skin.Skin
import com.mozammil.verieon.ui.skin.SkinRegistry
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Activity-scoped ViewModel: owns the shared [PlayerManager] and exposes its
 * state (plus recent searches) to [com.mozammil.verieon.MainActivity],
 * the mini player and the library screen. Also exposes the accent colour
 * so [com.mozammil.verieon.MainActivity] can theme the whole app from it.
 */
@HiltViewModel
class MainViewModel @Inject constructor(
    val playerManager: PlayerManager,
    recentSearchDao: RecentSearchDao,
    // Redesign Stage 1: a `val` so member functions (setSkin) can
    // write the skin key — a bare constructor parameter is only
    // visible to property initialisers and init.
    private val preferencesStore: PreferencesStore,
    private val remoteClientConfig: RemoteClientConfig,
    private val networkConfig: NetworkConfig,
    private val downloadManager: DownloadManager,
    private val verieonBackend: VerieonBackend,
    private val analyticsTracker: AnalyticsTracker,
    // Launch (1 Dec 2026): the mini-player like button needs the
    // same persisted liked-songs store the full player uses — the
    // mini player takes MainViewModel, not PlayerViewModel.
    private val libraryRepository: LibraryRepository,
    // Appearance core (Dec 2026): the launcher-icon sync needs a
    // Context — the application one, never an Activity.
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    /**
     * A deep-link route set by MainActivity (notification taps carry
     * `octave_route`, e.g. "downloads"). The composable navigates to
     * it once and clears it.
     */
    /**
     * Slice 2.3d: POST_NOTIFICATIONS has been asked once, on first
     * play (from the MiniPlayer). Lives here — not in a composable
     * `remember` — so navigating away from the MiniPlayer and back
     * cannot re-prompt. Plain var: it is only read at trigger time.
     */
    var notificationPermissionAsked: Boolean = false

    /**
     * Player-as-bottom-sheet state (ARCHITECTURE.md §2, Stage 2
     * follow-up). Lives here — not in a composable `remember` — so
     * a rotation never drops the sheet, and the mini-player, the
     * nav graph and the activity all open/collapse the same sheet.
     */
    val playerSheetState = PlayerSheetState()

    val pendingRoute = MutableStateFlow<String?>(null)

    init {
        // Boss order (17 Dec 2026): Spotify Minimal default skin,
        // applied once to existing installs too.
        viewModelScope.launch {
            runCatching { preferencesStore.applySpotifyDefaultSkinOnce() }
        }
        // Slice F: load the last good cached remote client config
        // (if any) and refresh it when the 6 h interval has passed.
        // With no remote URL configured yet this is a no-op and the
        // bundled config stays active.
        viewModelScope.launch {
            runCatching { remoteClientConfig.initialize() }
        }
        // Slice F (R-NET / R-PROXY): keep the live network holders
        // in sync with settings, so a change applies without an
        // app restart. Defaults (Auto IP, no proxy) are the old
        // behaviour until the first values arrive.
        viewModelScope.launch {
            preferencesStore.ipVersion.collect { networkConfig.ipVersion = it }
        }
        viewModelScope.launch {
            preferencesStore.proxySettings.collect { networkConfig.proxy = it }
        }
        // Slice 2.3: downloads cut off by the app dying come back as
        // PAUSED (resumable), and QUEUED rows re-enter the queue.
        viewModelScope.launch {
            runCatching { downloadManager.resumeInterrupted() }
        }
        // Integrations (30 Nov 2026): fetch the remote config once
        // on open (feature flags, update info, banners) and report
        // the anonymous install / app-open events the dashboard
        // counts. None of this may break launch — every step is
        // guarded, and playback never waits on the network.
        viewModelScope.launch {
            runCatching { verieonBackend.getConfig() }
            val (_, isNew) = runCatching { analyticsTracker.deviceId() }
                .getOrNull() ?: return@launch
            if (isNew) analyticsTracker.trackInstall()
            analyticsTracker.trackAppOpen()
            analyticsTracker.startPlaybackTracking(playerManager)
        }
        // Appearance core (Dec 2026): keep the real launcher icon
        // in sync with the icon pick / dynamic-icon toggle / skin.
        // AppIconManager only writes when the desired component
        // state differs, so this collect is a no-op most launches.
        viewModelScope.launch {
            combine(
                preferencesStore.appIcon,
                preferencesStore.dynamicIcon,
                preferencesStore.skinKey,
            ) { icon, dynamic, skinKey ->
                if (dynamic) AppIconManager.skinIcon(skinKey) else icon
            }.collect { icon ->
                runCatching { AppIconManager.sync(appContext, icon) }
            }
        }
    }

    val currentTrack: StateFlow<Track?> = playerManager.currentTrack
    val isPlaying: StateFlow<Boolean> = playerManager.isPlaying
    val positionMs: StateFlow<Long> = playerManager.positionMs
    val durationMs: StateFlow<Long> = playerManager.durationMs
    val queue: StateFlow<List<Track>> = playerManager.queue

    /**
     * Launch (1 Dec 2026): whether the current track is liked, from
     * the SAME persisted liked-songs store the full player uses
     * (Room, via LibraryRepository) — the mini-player heart reads
     * this, so a like survives an app restart. Mirrors
     * PlayerViewModel.isLiked / toggleLike exactly, including the
     * auto-download-on-like side effect, so the heart, the full
     * player and the Wave double-tap all share one state.
     */
    val isLiked: StateFlow<Boolean> = currentTrack
        .flatMapLatest { track ->
            if (track == null) flowOf(false)
            else libraryRepository.isLiked(track.videoId)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    /** Toggle the persisted like for the current track. */
    fun toggleLike() {
        val track = currentTrack.value ?: return
        viewModelScope.launch {
            val liked = libraryRepository.toggleLike(track)
            if (liked && preferencesStore.autoDownloadOnLike.first()) {
                downloadManager.enqueue(track)
            }
        }
    }

    /**
     * Dynamic Island (fix/features-platform): when on, the
     * now-playing pill moves to the top of the screen and replaces
     * the bottom mini-player (MainActivity gates on this flow).
     */
    val dynamicIslandEnabled: StateFlow<Boolean> =
        preferencesStore.dynamicIsland.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    val accentColor: StateFlow<String> = preferencesStore.accentColor.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "deep_purple",
    )

    /** Music Flow master switch (Dec 2026): hides the App-sheet row when off. */
    val musicFlowEnabled: StateFlow<Boolean> = preferencesStore.musicFlowEnabled.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    /**
     * Current skin (redesign Stage 1). Resolved through
     * [SkinRegistry.forKey] so an unknown stored key falls back to
     * Spotify Minimal. MainActivity themes the whole app from this flow.
     */
    val skin: StateFlow<Skin> = preferencesStore.skinKey
        .map { SkinRegistry.forKey(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SkinRegistry.DEFAULT,
        )

    /**
     * Mini-player style override (1 Dec 2026): "skin" (default) =
     * the mini-player follows the current skin's own design; a skin
     * key pins that style for every skin. MiniPlayer resolves it
     * via MiniPlayerStyle.resolve — the change applies immediately,
     * no restart, no new singleton.
     */
    val miniPlayerStyle: StateFlow<String> = preferencesStore.miniPlayerStyle.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = com.mozammil.verieon.ui.player.MiniPlayerStyle.SKIN_DEFAULT,
    )

    fun setSkin(skin: Skin) {
        viewModelScope.launch { preferencesStore.setSkin(skin.key) }
    }

    // ------------------------------------------------------------------
    // Appearance core (Echo §9.5, coordinator track Dec 2026): the
    // app-root settings MainActivity themes / lays out from. Every
    // default preserves the current look.
    // ------------------------------------------------------------------

    private fun <T> rootFlow(
        flow: kotlinx.coroutines.flow.Flow<T>,
        initialValue: T,
    ): StateFlow<T> = flow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = initialValue,
    )

    val themeMode: StateFlow<ThemeMode> =
        rootFlow(preferencesStore.themeMode, ThemeMode.SYSTEM)
    val followSystemTheme: StateFlow<Boolean> =
        rootFlow(preferencesStore.followSystemTheme, true)
    val pureBlack: StateFlow<Boolean> =
        rootFlow(preferencesStore.pureBlack, false)
    val pureBlackMiniPlayer: StateFlow<Boolean> =
        rootFlow(preferencesStore.pureBlackMiniPlayer, false)
    val dynamicColor: StateFlow<Boolean> =
        rootFlow(preferencesStore.dynamicColor, false)
    val monochromeTheme: StateFlow<Boolean> =
        rootFlow(preferencesStore.monochromeTheme, false)
    val appFont: StateFlow<AppFont> =
        rootFlow(preferencesStore.appFont, AppFont.VERIEON)
    val customFontName: StateFlow<String?> =
        rootFlow(preferencesStore.customFontName, null)
    val appIcon: StateFlow<AppIcon> =
        rootFlow(preferencesStore.appIcon, AppIcon.MARK_GREEN)
    val slimNavBar: StateFlow<Boolean> =
        rootFlow(preferencesStore.slimNavBar, false)
    val densityScale: StateFlow<String> =
        rootFlow(preferencesStore.densityScale, "100")
    val highRefreshRate: StateFlow<Boolean> =
        rootFlow(preferencesStore.highRefreshRate, true)
    val defaultOpenTab: StateFlow<DefaultOpenTab> =
        rootFlow(preferencesStore.defaultOpenTab, DefaultOpenTab.HOME)

    /**
     * Choosable avatar (organisation pass, 30 Nov 2026). [avatarChosen]
     * is false only until the first-run popup is answered once — pick
     * or dismiss — after which it stays true forever (PreferencesStore
     * never writes it back to false), so the popup can never reappear.
     */
    val avatarId: StateFlow<String> = preferencesStore.avatarId.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "m1",
    )

    /** Null = still loading; false = mandatory skin chooser must show. */
    val skinChosen: StateFlow<Boolean?> = preferencesStore.skinChosen.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null,
    )

    val avatarChosen: StateFlow<Boolean> = preferencesStore.avatarChosen.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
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

    /** First-run popup dismissed without a pick: default avatar + done flag. */
    fun dismissAvatarPicker() {
        viewModelScope.launch { preferencesStore.dismissAvatarPicker() }
    }

    val recentSearches: StateFlow<List<RecentSearch>> =
        recentSearchDao.getAll().stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    fun togglePlayPause() = playerManager.togglePlayPause()

    fun next() = playerManager.next()

    /**
     * YouTube link entry point (20 Dec 2026): a tapped/shared
     * YouTube link lands here with just a video ID. Title/artist
     * come from YouTube's public oEmbed endpoint (no key, no
     * sign-in); if that fails the song still plays with a plain
     * placeholder title — playback only needs the ID. Playback
     * itself is the untouched [PlayerManager.playTrack] path.
     */
    fun playYouTubeVideo(videoId: String) {
        if (videoId.isBlank()) return
        viewModelScope.launch {
            val track = runCatching { fetchOEmbedTrack(videoId) }.getOrNull()
                ?: Track(
                    videoId = videoId,
                    title = "YouTube song",
                    artist = "YouTube",
                    album = null,
                    durationSeconds = null,
                    thumbnailUrl =
                        "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                )
            playerManager.playTrack(track)
            playerSheetState.open()
        }
    }

    private suspend fun fetchOEmbedTrack(videoId: String): Track? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val url = java.net.URL(
                "https://www.youtube.com/oembed?url=" +
                    java.net.URLEncoder.encode(
                        "https://www.youtube.com/watch?v=$videoId",
                        "UTF-8",
                    ) + "&format=json",
            )
            val body = (url.openConnection() as java.net.HttpURLConnection)
                .apply {
                    connectTimeout = 5_000
                    readTimeout = 5_000
                }
                .inputStream.bufferedReader().use { it.readText() }
            val json = org.json.JSONObject(body)
            val title = json.optString("title").takeIf { it.isNotBlank() }
                ?: return@withContext null
            Track(
                videoId = videoId,
                title = title,
                artist = json.optString("author_name")
                    .takeIf { it.isNotBlank() } ?: "YouTube",
                album = null,
                durationSeconds = null,
                thumbnailUrl = json.optString("thumbnail_url")
                    .takeIf { it.isNotBlank() }
                    ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
            )
        }
}

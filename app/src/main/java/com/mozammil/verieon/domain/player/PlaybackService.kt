package com.mozammil.verieon.domain.player

import android.content.Intent
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.repository.DownloadsRepository
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.model.DownloadItem
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.platform.widget.HeroWidgetUpdater
import com.mozammil.verieon.ui.platform.widget.PlayerWidgetUpdater
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * MediaLibraryService exposing the [PlayerManager]'s ExoPlayer to the
 * system (notification, lock screen, Bluetooth, Assistant) — and, from
 * Slice 2.3, a browsable library tree (ARCHITECTURE.md §7.3:
 * MediaLibraryService owns downloads).
 *
 * Hotfix 2.3 — EAGER player + session (Echo's `MusicService.onCreate`,
 * `MusicService.kt:776-960`): the player is built when
 * [PlayerManager] is created, and the session is built HERE, in
 * `onCreate` — never lazily in `onGetSession`, which only hands out
 * the existing session. [MainActivity] starts this service at app
 * launch, so the service (and its foreground protection) exists
 * before the first frame renders — the old window, where nothing
 * ever called `startService` and the session only appeared after
 * playback had already started, is closed. The service is a
 * `MediaLibraryService`, so Media3 itself posts the notification
 * and moves it to the foreground when playback starts.
 *
 * The service does NOT own the player: on destroy it closes the
 * MediaSession only and leaves the player to PlayerManager.
 *
 * Browse tree (minimal but real): root "Verieon" → "Downloads" →
 * every downloaded track as a playable item (file URI). Browsing a
 * downloaded track plays the file through the same player; the
 * PlayerManager picks the track up from the media metadata even
 * though it never entered the queue.
 */
@OptIn(UnstableApi::class)
@AndroidEntryPoint
class PlaybackService : MediaLibraryService() {

    @Inject
    lateinit var playerManager: PlayerManager

    @Inject
    lateinit var downloadsRepository: DownloadsRepository

    @Inject
    lateinit var preferencesStore: PreferencesStore

    @Inject
    lateinit var libraryRepository: LibraryRepository

    private var mediaLibrarySession: MediaLibrarySession? = null

    /**
     * Widget + Auto live state (fix/features-platform). The service
     * owns a scope (cancelled in onDestroy) that:
     * - keeps in-memory Liked / Recently-played lists for the
     *   Android Auto browse tree (the browse callbacks run on the
     *   main thread and must never block on a database Flow);
     * - pushes widget updates on every track / play-state change,
     *   so the home-screen widget follows real playback.
     */
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var likedCache: List<Track> = emptyList()

    @Volatile
    private var recentCache: List<Track> = emptyList()

    override fun onCreate() {
        super.onCreate()
        // QS-player fix (12 Dec 2026, vCode 36): pin the media
        // notification to our reserved ID (never Media3's default
        // 1001, which downloads used to overwrite — see
        // PLAYBACK_NOTIFICATION_ID), and keep the notification
        // (hence the QS tile) alive while the player is idle with
        // media loaded, e.g. paused after an error/stop, instead
        // of Media3 removing it and the tile collapsing to
        // "Not playing".
        runCatching {
            setMediaNotificationProvider(
                DefaultMediaNotificationProvider.Builder(this)
                    .setNotificationId(PLAYBACK_NOTIFICATION_ID)
                    .build(),
            )
            setShowNotificationForIdlePlayer(
                SHOW_NOTIFICATION_FOR_IDLE_PLAYER_ALWAYS,
            )
        }
        // Hotfix 2.3 — build the session EAGERLY. Touching
        // playerManager builds the (eager) player; the session is
        // then built once, here. A failure leaves the session null —
        // onGetSession returns null, controllers retry later, and
        // playback itself is untouched.
        mediaLibrarySession = try {
            MediaLibrarySession.Builder(
                this,
                playerManager.player,
                librarySessionCallback,
            )
                .setId("octave_session")
                .build()
        } catch (_: Throwable) {
            null
        }
        // fix/features-platform — Auto browse caches + widget push.
        // A failure here must never break the session: the browse
        // tree falls back to Downloads-only and the widget falls
        // back to its own provider refresh.
        runCatching {
            serviceScope.launch {
                libraryRepository.likedSongs().collect { likedCache = it }
            }
            serviceScope.launch {
                libraryRepository.history().collect { recentCache = it }
            }
            serviceScope.launch {
                combine(
                    playerManager.currentTrack,
                    playerManager.isPlaying,
                ) { _, _ -> Unit }.collect {
                    PlayerWidgetUpdater.requestUpdate(this@PlaybackService)
                    HeroWidgetUpdater.requestUpdate(this@PlaybackService)
                }
            }
            // fix/widget-cover-errors: widget hearts + skin accent
            // must follow in-app likes and skin changes too, not
            // just track/play-state. distinctUntilChanged keeps
            // unrelated preference writes from spamming updates.
            // Widget push only — playback logic untouched.
            serviceScope.launch {
                libraryRepository.likedSongs()
                    .map { songs -> songs.map { it.videoId }.toSet() }
                    .distinctUntilChanged()
                    .collect {
                        PlayerWidgetUpdater.requestUpdate(this@PlaybackService)
                        HeroWidgetUpdater.requestUpdate(this@PlaybackService)
                    }
            }
            serviceScope.launch {
                preferencesStore.skinKey
                    .distinctUntilChanged()
                    .collect {
                        PlayerWidgetUpdater.requestUpdate(this@PlaybackService)
                        HeroWidgetUpdater.requestUpdate(this@PlaybackService)
                    }
            }
        }
    }

    override fun onGetSession(
        controllerInfo: MediaSession.ControllerInfo,
    ): MediaLibrarySession? = mediaLibrarySession

    override fun onDestroy() {
        serviceScope.cancel()
        mediaLibrarySession?.release()
        mediaLibrarySession = null
        // QS-player fix (12 Dec 2026): tell PlayerManager the
        // session is gone so its connect-once gate resets and the
        // next play re-registers with the system instead of the QS
        // tile staying "Not playing" until process death.
        runCatching { playerManager.onPlaybackServiceDestroyed() }
        super.onDestroy()
    }

    /**
     * Fix/player-audio (#170): stop music on task clear. When the
     * setting is on (default ON), swiping the app away from recents
     * stops playback and the service — the music does not outlive
     * the task. When it is off, the service is left alone and
     * playback keeps going in the background. The default
     * MediaSessionService behaviour is deliberately NOT called here:
     * this override owns the decision either way.
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        serviceScope.launch {
            val stop = runCatching { preferencesStore.stopOnTaskClear.first() }
                .getOrDefault(true)
            if (stop) {
                playerManager.stopPlaybackOnTaskClear()
                stopSelf()
            }
        }
    }

    private val librarySessionCallback = object : MediaLibrarySession.Callback {

        // A video owns the sound (Video tab / Wave): the shade,
        // headset and lock-screen play/pause must toggle the VIDEO,
        // never restart the service audio on top of it (double audio,
        // 2 Dec 2026). The session is built on the service ExoPlayer
        // directly, so without this the shade's play button bypasses
        // PlayerManager entirely.
        //
        // NOTE (2 Dec 2026): media3 1.7.1 has NO onPlay/onPause on
        // MediaSession.Callback — those methods do not exist (the
        // first version of this fix failed CI on exactly that). The
        // gate that still works is the (deprecated)
        // onPlayerCommandRequest: MediaSessionStub AND
        // MediaSessionLegacyStub both skip the command when it
        // returns anything but RESULT_SUCCESS ("Don't run rejected
        // command"), verified against the 1.7.1 sources. So a video
        // owned play/pause toggles the video and swallows the
        // service command with RESULT_ERROR_NOT_SUPPORTED; every
        // other command falls through to the default (allow).
        override fun onPlayerCommandRequest(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            playerCommand: Int,
        ): Int {
            // Player has no separate COMMAND_PLAY / COMMAND_PAUSE —
            // play and pause are one COMMAND_PLAY_PAUSE toggle, and
            // that is what the shade and headset send.
            if (playerCommand == Player.COMMAND_PLAY_PAUSE) {
                if (playerManager.handleVideoOwnedPlayPause()) {
                    return SessionResult.RESULT_ERROR_NOT_SUPPORTED
                }
            }
            return super.onPlayerCommandRequest(session, controller, playerCommand)
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            return rootResultFor(buildLibraryRootItem(), params)
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            // Hotfix 2.1: the browse callbacks run on the session
            // thread — a throw here (DB read, a download row whose
            // file is gone) is a process death, not a browse error.
            return try {
                val items: List<MediaItem> = when (parentId) {
                    // fix/features-platform — Android Auto tree:
                    // root → Downloads + Liked Songs + Recently
                    // Played + Now Playing (the live queue). Liked /
                    // Recent come from the in-memory caches (the
                    // callbacks must never block on a Flow); the
                    // queue is read straight off the PlayerManager.
                    ROOT_ID -> listOf(
                        buildDownloadsFolderItem(),
                        buildFolderItem(LIKED_ID, "Liked Songs"),
                        buildFolderItem(RECENT_ID, "Recently Played"),
                        buildFolderItem(QUEUE_ID, "Now Playing"),
                    )
                    DOWNLOADS_ID -> downloadsRepository.getAllSync()
                        .mapNotNull { it.toMediaItem() }
                    LIKED_ID -> likedCache.map { it.toAutoMediaItem() }
                    RECENT_ID -> recentCache.map { it.toAutoMediaItem() }
                    QUEUE_ID -> playerManager.queue.value
                        .map { it.toAutoMediaItem() }
                    else -> emptyList()
                }
                Futures.immediateFuture(
                    LibraryResult.ofItemList(ImmutableList.copyOf(items), params),
                )
            } catch (_: Throwable) {
                Futures.immediateFuture(
                    LibraryResult.ofError(LibraryResult.RESULT_ERROR_IO, params),
                )
            }
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            // Hotfix 2.1: same guard as onGetChildren — a DB failure
            // is an error result, never a throw off the callback.
            return try {
                // fix/features-platform — a browsed track is found
                // in Downloads first (plays the file), then Liked /
                // Recent / queue (plays via the seed URI, resolved
                // by the StreamResolver like any other play).
                val item = downloadsRepository.getAllSync()
                    .firstOrNull { it.track.videoId == mediaId }
                    ?.toMediaItem()
                    ?: likedCache.firstOrNull { it.videoId == mediaId }
                        ?.toAutoMediaItem()
                    ?: recentCache.firstOrNull { it.videoId == mediaId }
                        ?.toAutoMediaItem()
                    ?: playerManager.queue.value
                        .firstOrNull { it.videoId == mediaId }
                        ?.toAutoMediaItem()
                if (item != null) {
                    Futures.immediateFuture(LibraryResult.ofItem(item, null))
                } else {
                    Futures.immediateFuture(
                        LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE, null),
                    )
                }
            } catch (_: Throwable) {
                Futures.immediateFuture(
                    LibraryResult.ofError(LibraryResult.RESULT_ERROR_IO, null),
                )
            }
        }
    }

    companion object {
        /**
         * QS-player fix (12 Dec 2026, vCode 36): the media
         * notification gets its OWN reserved ID, set explicitly
         * in onCreate instead of Media3's default 1001 — the
         * download progress notification used to post on 1001
         * too, so every download tick replaced the media
         * notification and the QS player vanished within a
         * second. No other feature may post on this ID
         * (NotificationIdCollisionTest).
         */
        const val PLAYBACK_NOTIFICATION_ID = 4001

        private const val ROOT_ID = "octave_root"
        private const val DOWNLOADS_ID = "octave_downloads"

        /** fix/features-platform — Android Auto browse folders. */
        internal const val LIKED_ID = "verieon_liked"
        internal const val RECENT_ID = "verieon_recent"
        internal const val QUEUE_ID = "verieon_queue"

        /**
         * Hotfix 2.5 — every item returned through a [LibraryResult]
         * MUST specify [MediaMetadata.isPlayable] or Media3's
         * `verifyMediaItem` throws IllegalArgumentException on the
         * main thread (user's Copy report, 30 Nov: 10 crashes in
         `onGetLibraryRoot` alone). The root and the Downloads
         * folder are browsable folders, so `isPlayable = false`.
         * Internal so unit tests can pass the built items through
         * [LibraryResult.ofItem] / `ofItemList` — the same
         * verification that kills the process on the phone.
         */
        internal fun buildLibraryRootItem(): MediaItem =
            MediaItem.Builder()
                .setMediaId(ROOT_ID)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle("Verieon")
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .build(),
                )
                .build()

        /** Same isPlayable rule as the root: a browsable folder. */
        internal fun buildDownloadsFolderItem(): MediaItem =
            MediaItem.Builder()
                .setMediaId(DOWNLOADS_ID)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle("Downloads")
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .build(),
                )
                .build()

        /**
         * fix/features-platform — a browsable Auto folder (Liked /
         * Recently Played / Now Playing). Same isPlayable rule as
         * the Downloads folder: browsable, not playable.
         */
        internal fun buildFolderItem(id: String, title: String): MediaItem =
            MediaItem.Builder()
                .setMediaId(id)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(title)
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .build(),
                )
                .build()

        /**
         * Hotfix 2.5 (Claude's patch, folded in) — a browse callback
         * runs on the main thread, so a throw here is a process
         * death. Wrap the verification: any failure becomes an error
         * result, never a throw. Internal so tests can push both a
         * valid item and a deliberately broken one through it.
         */
        internal fun rootResultFor(
            item: MediaItem,
            params: MediaLibraryService.LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            return try {
                Futures.immediateFuture(LibraryResult.ofItem(item, params))
            } catch (_: Throwable) {
                Futures.immediateFuture(
                    LibraryResult.ofError(
                        LibraryResult.RESULT_ERROR_UNKNOWN,
                        params,
                    ),
                )
            }
        }
    }
}

/** A downloaded track as a browsable, playable media item (file URI). Null when the file is gone. */
internal fun DownloadItem.toMediaItem(): MediaItem? {
    val file = file ?: return null
    return MediaItem.Builder()
        .setMediaId(track.videoId)
        .setUri(Uri.fromFile(file))
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album)
                // Hotfix 2.5 — playable track, so isPlayable = true
                // and isBrowsable = false (a track is not a folder);
                // without isPlayable Media3's verifyMediaItem throws
                // the same IllegalArgumentException as the root did.
                .setIsBrowsable(false)
                .setIsPlayable(true)
                // Slice 2.3d: hi-res artwork in the browsable item's
                // metadata too, so the QS tile / lock screen render
                // art when a downloaded track starts from browsing.
                .setArtworkUri(
                    ArtworkUrls.highResArtworkUrl(
                        track.thumbnailUrl,
                        track.videoId,
                    )?.let(Uri::parse),
                )
                .build(),
        )
        .build()
}

/**
 * fix/features-platform — a library / queue track as a browsable,
 * playable media item for Android Auto. Unlike a download it has
 * no local file: the URI is the SAME seed URI PlayerManager feeds
 * the player (`music.youtube.com/watch?v=<id>`), so tapping it in
 * the car resolves and plays through the normal StreamResolver —
 * no second playback path. isPlayable = true, isBrowsable = false
 * (Hotfix 2.5 rule). PlayerManager already rebuilds the Track from
 * this metadata when the item starts outside the queue.
 */
internal fun Track.toAutoMediaItem(): MediaItem =
    MediaItem.Builder()
        .setMediaId(videoId)
        .setUri("https://music.youtube.com/watch?v=$videoId")
        .setCustomCacheKey(videoId)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .setArtworkUri(
                    ArtworkUrls.highResArtworkUrl(
                        thumbnailUrl,
                        videoId,
                    )?.let(Uri::parse),
                )
                .build(),
        )
        .build()

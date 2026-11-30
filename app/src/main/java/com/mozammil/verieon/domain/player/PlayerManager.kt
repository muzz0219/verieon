package com.mozammil.verieon.domain.player

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.FutureCallback
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.mozammil.verieon.data.cache.OctaveCache
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.data.innertube.ResolvedStream
import com.mozammil.verieon.data.innertube.SearchRepository
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.repository.DownloadsRepository
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.diagnostics.CrashLog
import com.mozammil.verieon.domain.downloads.DownloadManager
import com.mozammil.verieon.domain.downloads.NetworkStatus
import com.mozammil.verieon.domain.smartqueue.SmartQueueEngine
import com.mozammil.verieon.domain.smartqueue.SmartQueueScorer.ScoredTrack
import com.mozammil.verieon.model.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repeat mode for the queue (Slice 2.1b). OFF stops at the end of the
 * queue; ONE repeats the current track; ALL repeats the whole queue.
 */
enum class RepeatMode {
    OFF, ONE, ALL;

    /** OFF → ONE → ALL → OFF. */
    fun next(): RepeatMode = when (this) {
        OFF -> ONE
        ONE -> ALL
        ALL -> OFF
    }
}

/**
 * Owns the single Media3 ExoPlayer instance for Verieon.
 *
 * Hotfix 2.3 — playback rebuilt on Echo's proven design
 * (`rea-echo-player-core.md`, `rea-echo-queue-resolve-errors.md`):
 *
 * - STOCK Media3 in the default path. A bare `ExoPlayer.Builder`
 *   (stock renderers, stock `DefaultAudioSink` — Sonic included,
 *   so speed/pitch works) with NO custom DSP in the sink. The
 *   2.5 DSP processors (silence-skip, widener, night-mode) and
 *   `OctaveRenderersFactory` are PARKED — the classes and their
 *   tests stay, but nothing wires them into the player. The phone
 *   test is the discriminator: if the exit-on-play disappears on
 *   stock, the sink was guilty; if it persists, the sink is
 *   exonerated and the hunt moves to the handoff/session. DSP may
 *   return later only behind a proven-safe switch, default OFF.
 * - LAZY RESOLVE. The player is fed seed URIs only
 *   (`music.youtube.com/watch?v=<id>`, `customCacheKey = videoId`);
 *   the stream resolves inside [StreamResolver] at DataSource-open
 *   time, on ExoPlayer's loader thread. The resolved URL + headers
 *   + itag travel as ONE immutable [ResolvedStream] — there is no
 *   shared-mutable User-Agent field any more, and no coroutine
 *   between the tap and the first frame, so nothing can be
 *   cancelled mid-play.
 * - THE PLAYLIST IS THE QUEUE. The whole queue is fed with one
 *   `setMediaItems` call; the player advances itself (zero network,
 *   zero coroutines per boundary), shuffle/repeat are the player's
 *   own modes, and queue edits go through the player's timeline
 *   ops. The hand-driven `advanceAfterTrackEnd` re-resolve path is
 *   deleted.
 * - EAGER player. The player is built in `init` (not lazily on
 *   first play) and [PlaybackService] builds the session eagerly
 *   in `onCreate`; `onGetSession` returns the existing session.
 * - Classified errors with codes and a wired Retry
 *   ([PlaybackRecovery], [RecoveryBudget]); a failed resolve is a
 *   player error with a retry budget, never a dead end, never
 *   silent, never a crash.
 *
 * The foreground [PlaybackService] uses [player] for its MediaSession
 * but never releases it; this class owns the player's lifecycle.
 *
 * Slice 2.5 additions (ARCHITECTURE.md §7.2) that stay: the EQ is
 * attached to the player's audio session ([EqualizerManager]); the
 * sleep timer ([SleepTimer]) pauses with a fade; the A-B loop is
 * checked on the position poll; the queue + position persist
 * ([QueuePersistence]) and resume paused on relaunch.
 */
@OptIn(UnstableApi::class)
@Singleton
class PlayerManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val searchRepository: SearchRepository,
    private val libraryRepository: LibraryRepository,
    private val downloadsRepository: DownloadsRepository,
    private val downloadManager: DownloadManager,
    private val networkStatus: NetworkStatus,
    private val octaveCache: OctaveCache,
    private val preferencesStore: PreferencesStore,
    private val equalizerManager: EqualizerManager,
    private val sleepTimer: SleepTimer,
    private val queuePersistence: QueuePersistence,
    private val focusSoundPlayer: FocusSoundPlayer,
    private val shakeDetector: ShakeDetector,
    private val bluetoothAudioWatcher: BluetoothAudioWatcher,
    private val smartQueueEngine: SmartQueueEngine,
) {

    private val supervisorJob = SupervisorJob()
    private val scope = CoroutineScope(supervisorJob + Dispatchers.Main)

    private val _currentTrack = MutableStateFlow<Track?>(null)
    val currentTrack: StateFlow<Track?> = _currentTrack.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _queue = MutableStateFlow<List<Track>>(emptyList())
    val queue: StateFlow<List<Track>> = _queue.asStateFlow()

    private val _currentIndex = MutableStateFlow(0)
    val currentIndex: StateFlow<Int> = _currentIndex.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /**
     * Hotfix 2.3 — the Media3 error code behind [error] (Echo shows
     * `Code: NAME (n)` under the human sentence). Null when there is
     * no error. The player screen shows it via
     * [PlaybackRecovery.formatErrorCode].
     */
    private val _errorCode = MutableStateFlow<Int?>(null)
    val errorCode: StateFlow<Int?> = _errorCode.asStateFlow()

    private val _shuffleEnabled = MutableStateFlow(false)
    val shuffleEnabled: StateFlow<Boolean> = _shuffleEnabled.asStateFlow()

    private val _repeatMode = MutableStateFlow(RepeatMode.OFF)
    val repeatMode: StateFlow<RepeatMode> = _repeatMode.asStateFlow()

    /**
     * The resolved stream for the current track (Slice 2.1c): the
     * winning format + resolving client. Null while resolving or
     * when resolution failed. Now Playing reads this for the
     * itag/codec/bitrate line.
     */
    private val _currentStream = MutableStateFlow<ResolvedStream?>(null)
    val currentStream: StateFlow<ResolvedStream?> = _currentStream.asStateFlow()

    // --- Hotfix 2.3 state -------------------------------------------------

    /**
     * The lazy resolver (Echo's ResolvingDataSource shape): the
     * player is fed seed URIs and the stream resolves at
     * DataSource-open time. The track lookup behind a videoId is
     * for the downloaded-file bitrate line only.
     */
    private val streamResolver = StreamResolver(
        context = context,
        searchRepository = searchRepository,
        downloadsRepository = downloadsRepository,
        networkStatus = networkStatus,
        trackFor = { videoId -> _queue.value.firstOrNull { it.videoId == videoId } },
    )

    /** Classified recovery budgets (Echo: 3/song, pacing 3/6/12/24 s). */
    private val recoveryBudget = RecoveryBudget()

    /** The one pending recovery job (retry-after-delay). One owner. */
    private var recoveryJob: Job? = null

    /** The one pending prefetch job (8 s grace, one item). */
    private var prefetchJob: Job? = null

    /** Prefetch pauses while the host is pacing (until this epoch ms). */
    private var prefetchPausedUntilMs: Long = 0L

    /** Bumped on every user play action — a recovery only fires for its own play. */
    private var playGeneration = 0

    /** True once a playlist has been fed (timeline ops are only valid then). */
    private var playlistFed = false

    /** Last videoId a play was recorded for (record once per track). */
    private var lastRecordedVideoId: String? = null

    /** Last videoId a completion was recorded for (record once per track). */
    private var completeRecordedVideoId: String? = null

    /** Last sampled position/duration (premature-cutoff + completion checks). */
    private var lastPositionMs: Long = 0L
    private var lastDurationMs: Long = 0L

    /** Cutoff guard: a track is replayed from its cutoff point at most once. */
    private var cutoffGuardUsedVideoId: String? = null

    /**
     * Smart Queue guard: the auto-advance after the manual queue
     * runs out fires at most once per ended track (same shape as
     * the cutoff guard above).
     */
    private var smartAdvanceUsedVideoId: String? = null

    // --- Queue rebuild state (queue-echo-rea.md §3 + §4) -------------
    //
    // A radio queue is a lazy, paged object, not a fixed list: the
    // first /next page joins the queue, later pages arrive via the
    // continuation as the queue drains, and Brain batches inject
    // after the current track when the radio itself runs dry.
    // [radioGeneration] invalidates in-flight fetches whenever the
    // user starts a different queue — a late radio page must never
    // land in a queue it was not built for.

    /** True while the current queue is a radio queue (or a manual queue being radio-extended). */
    private var radioActive = false

    /** The /next continuation for the next radio page, or null when the radio ends here. */
    private var radioContinuation: String? = null

    /** Two-layer dedupe (video ID + normalized title+artist) for this radio queue. */
    private var radioDeduper: RadioQueueDeduper? = null

    /** Bumped on every new play action — a radio fetch only lands for its own generation. */
    private var radioGeneration = 0

    /** The one pending radio-page fetch (paging as the queue drains). */
    private var radioPagingJob: Job? = null

    /** The one pending Brain injection job. */
    private var brainInjectionJob: Job? = null

    /** Last videoId a Brain batch was injected for (one-shot per track). */
    private var brainInjectedForVideoId: String? = null

    /**
     * Video IDs of Brain-injected tracks currently in the queue
     * (Echo's AI indicator in the queue). The sheet renders a small
     * AI mark on these rows; the set is pruned whenever the queue
     * changes, so a removed track loses its mark with it.
     */
    private val _aiQueuedIds = MutableStateFlow<Set<String>>(emptySet())
    val aiQueuedIds: StateFlow<Set<String>> = _aiQueuedIds.asStateFlow()

    /**
     * Smart AI Queue Up Next suggestions for the track now playing
     * (organisation pass). Exposed for the QueueSheet to show as
     * suggestions — the sheet owns its own rendering; this flow is
     * read-only here. Empty when Smart Queue is off or nothing is
     * playing. The manual queue is never in this list.
     */
    val smartSuggestions: StateFlow<List<ScoredTrack>> get() = smartQueueEngine.suggestions

    /** Position the queue was restored at (resume on relaunch, §7.2). */
    private var pendingResumePositionMs: Long = 0L

    /** Sleep-timer fade multiplier (1.0 = full volume). */
    private var sleepFadeVolume: Float = 1.0f

    /** Audio-focus duck multiplier (1.0 = full volume). */
    private var duckFactor: Float = 1.0f

    /** Alarm ramp start (epoch ms); null when no ramp is running. */
    private var alarmRampStartMs: Long? = null

    private var lastQueuePositionSaveMs: Long = 0L

    /** Hotfix 2.2: the position poll logs its first failure only. */
    private var pollErrorLogged = false

    @Volatile
    private var playerCreated = false

    /** The single shared ExoPlayer. Built eagerly in `init` (Hotfix 2.3). */
    val player: ExoPlayer

    /**
     * Media-session visibility (Slice 2.3d, restored 1 Dec 2026).
     *
     * The system Quick Settings tile / lock screen only show a track
     * when an *active* MediaSession exists. [PlaybackService] builds
     * its session eagerly in `onCreate`, but Media3's
     * MediaSessionService only registers the session with the system
     * (and starts posting the media notification) once a controller
     * connects through `onGetSession` — and nothing in the app ever
     * connected one. Hotfix 2.3's playback rebuild deleted the
     * Slice 2.3d wiring that did exactly this, so the QS tile went
     * back to "Not playing" while a song played (user report,
     * 1 Dec 2026, realme NARZO 70 Turbo 5G).
     *
     * Fix (restored): the first time playback starts, PlayerManager
     * connects its own MediaController to the service. That
     * connection triggers `onGetSession`, the session registers with
     * the system, and Media3 posts the media notification while the
     * player plays. The controller is kept for the app lifetime (the
     * tile keeps showing the paused track with working controls) and
     * released only in [release]. [MediaSessionGate] makes the
     * connect exactly-once; a failed build (sync or async) resets
     * the gate so a later play retries. The UI keeps driving
     * PlayerManager directly — the controller exists only to make
     * the session real for the system. If the connection fails,
     * playback is unaffected.
     */
    private val mediaSessionGate = MediaSessionGate()
    private var mediaControllerFuture: ListenableFuture<MediaController>? = null

    private fun ensureMediaSession() {
        if (!mediaSessionGate.onPlayingChanged(true)) return
        try {
            val token = SessionToken(
                context,
                ComponentName(context, PlaybackService::class.java),
            )
            val future = MediaController.Builder(context, token).buildAsync()
            mediaControllerFuture = future
            // Async failure (service died, binding refused) must
            // reset the gate so a later play retries instead of
            // silently giving up forever.
            Futures.addCallback(
                future,
                object : FutureCallback<MediaController> {
                    override fun onSuccess(result: MediaController?) = Unit
                    override fun onFailure(t: Throwable) {
                        mediaSessionGate.onSessionReleased()
                    }
                },
                ContextCompat.getMainExecutor(context),
            )
        } catch (_: Exception) {
            // Session visibility is a nicety; playback must never
            // fail because the controller could not connect.
            mediaSessionGate.onSessionReleased()
        }
    }

    private val audioManager: AudioManager? =
        context.getSystemService(AudioManager::class.java)
    private var audioFocusRequest: AudioFocusRequest? = null

    // --- Slice 2.5 state (kept) ------------------------------------------

    private val _abLoop = MutableStateFlow(AbLoopState())
    /** A-B loop points; empty when no loop is set. Clears on track change. */
    val abLoop: StateFlow<AbLoopState> = _abLoop.asStateFlow()

    /** The sleep timer — the UI reads its state, PlayerManager owns its callbacks. */
    val sleepTimerState: StateFlow<SleepTimerState> get() = sleepTimer.state

    /**
     * Hotfix 2.3 — ONE stock ExoPlayer build (Echo's
     * `createExoPlayer()`, `MusicService.kt:1849-1914`, values only,
     * own code). A bare `ExoPlayer.Builder(context)`: stock
     * renderers, stock `DefaultAudioSink` (Sonic included, so
     * speed/pitch works through the sink), no custom DSP anywhere.
     * Explicit `DefaultLoadControl` (6-min buffers, 150 ms start),
     * `WAKE_MODE_NETWORK`, offload explicitly OFF, `handleAudioFocus
     * = false` with our own `AudioFocusRequest` (see
     * [ensureAudioFocus]), 5 s seek increments, device volume
     * control on. The media source resolves lazily via
     * [StreamResolver] — the player only ever sees seed URIs.
     */
    private fun buildStockPlayer(): ExoPlayer {
        // Hotfix 2.5 (Claude's patch, folded in) — a wake lock
        // needs android.permission.WAKE_LOCK (now in the manifest).
        // Belt and braces: if it is ever missing, run without a
        // wake lock instead of letting the player thread die with a
        // SecurityException on first play.
        val wakeMode = wakeModeFor(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WAKE_LOCK,
            ) == PackageManager.PERMISSION_GRANTED,
        )
        val built = ExoPlayer.Builder(context)
            .setHandleAudioBecomingNoisy(true)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus= */ false,
            )
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(360_000, 360_000, 150, 500)
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build(),
            )
            .setWakeMode(wakeMode)
            .setSeekBackIncrementMs(5000)
            .setSeekForwardIncrementMs(5000)
            .setDeviceVolumeControlEnabled(true)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(
                    streamResolver.mediaSourceFactory(octaveCache),
                ),
            )
            .build()
        // Audio offload is explicitly OFF by default (Echo: the
        // AudioOffload preference defaults false). With no DSP in
        // the chain offload would be available — but an offloaded
        // track cannot be ducked or faded, and the sleep-timer fade
        // + alarm ramp need the volume path, so it stays off.
        built.trackSelectionParameters = built.trackSelectionParameters
            .buildUpon()
            .setAudioOffloadPreferences(
                AudioOffloadPreferences.Builder()
                    .setAudioOffloadMode(
                        AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED,
                    )
                    .build(),
            )
            .build()
        return built
    }

    /**
     * Hotfix 2.3 — Echo's audio focus (`handleAudioFocus = false` +
     * its own `AudioFocusRequest`, `MusicService.kt:1916-1925`).
     * Requested on the first play; a denied request is logged and
     * playback starts anyway — focus must never block music.
     */
    private fun ensureAudioFocus() {
        if (audioFocusRequest != null) return
        val manager = audioManager ?: return
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAcceptsDelayedFocusGain(true)
            .setOnAudioFocusChangeListener(
                { focusChange -> onAudioFocusChange(focusChange) },
                Handler(Looper.getMainLooper()),
            )
            .build()
        val result = runCatching { manager.requestAudioFocus(request) }.getOrNull()
        if (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED ||
            result == AudioManager.AUDIOFOCUS_REQUEST_DELAYED
        ) {
            audioFocusRequest = request
        } else {
            logPlaybackFailure("audioFocus", "request denied (result=$result)", null)
        }
    }

    private fun onAudioFocusChange(focusChange: Int) {
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> pause()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                duckFactor = 0.2f
                updateEffectiveVolume()
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                duckFactor = 1.0f
                updateEffectiveVolume()
            }
        }
    }

    /**
     * Hotfix 2.3 — a queue item as a MediaItem (Echo's
     * `Song.toMediaItem()` / `playbackSeedUri`, behaviour only).
     * The URI is a SEED, never a stream URL; the videoId is the
     * custom cache key (Echo: `customCacheKey = videoId`) and the
     * full metadata rides along for the notification / lock screen.
     */
    private fun seedMediaItem(track: Track): MediaItem =
        MediaItem.Builder()
            .setMediaId(track.videoId)
            .setUri("https://music.youtube.com/watch?v=${track.videoId}")
            .setCustomCacheKey(track.videoId)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    // Slice 2.3d: the session metadata carries the
                    // HI-RES artwork (ArtworkUrls) so the QS tile
                    // and lock screen render art, not a blank tile
                    // — Echo's tile is the acceptance bar.
                    .setArtworkUri(
                        ArtworkUrls.highResArtworkUrl(
                            track.thumbnailUrl,
                            track.videoId,
                        )?.let(Uri::parse),
                    )
                    .build(),
            )
            .build()

    /**
     * Hotfix 2.3 — feed the WHOLE queue to the player in one call
     * (Echo's `setMediaItems(items, index, position)`). The player
     * owns the playlist from here: it advances itself, shuffle and
     * repeat are its own modes, and the app never re-feeds on a
     * track boundary.
     *
     * Synchronous, on the calling (main) thread: there is no
     * coroutine between the tap and the first frame any more, so
     * nothing can be cancelled mid-play. A failure here (player
     * construction, sink, renderer) surfaces on [error] instead of
     * escaping — an uncaught throw on this path is a process death,
     * and this is the first-play path. Returns false when playback
     * could not start.
     *
     * Hotfix 2.2 discipline kept: a [CancellationException] is
     * rethrown, never converted into an error.
     */
    private fun feedPlaylist(index: Int, startPositionMs: Long): Boolean {
        val tracks = _queue.value
        if (index !in tracks.indices) return false
        val track = tracks[index]
        _error.value = null
        _errorCode.value = null
        recoveryBudget.onReady()
        // Pre-play breadcrumb (Hotfix 2.3 §8a): the tap itself is
        // recorded, so "tapped, nothing happened" still leaves a
        // last-known step even before the resolver runs.
        CrashLog.recordEvent(
            context,
            "play",
            "play requested ${track.videoId} queue=${tracks.size} index=$index " +
                "position=$startPositionMs",
            null,
        )
        return try {
            ensureAudioFocus()
            player.setMediaItems(tracks.map(::seedMediaItem), index, startPositionMs)
            player.prepare()
            player.setPlaybackParameters(
                PlaybackParameters(equalizerManager.speed.value, 1.0f),
            )
            player.playWhenReady = true
            playlistFed = true
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            logPlaybackFailure(
                "feedPlaylist",
                "track=${track.videoId} ${streamDetail()}",
                e,
            )
            _error.value = PlaybackErrors.humanMessage(e)
                ?: PlaybackErrors.START_FAILED_MESSAGE
            _isPlaying.value = false
            false
        }
    }

    /**
     * Hotfix 2.3 — re-drive the CURRENT item in place (Echo's
     * recovery shape: `seekTo(index, position)` + `prepare()` +
     * `play()` on the same MediaItem). The resolver runs again
     * inside `open()` — a cleared cache means a fresh resolve, a
     * fresh cache means the same URL — but the player is never
     * re-fed a new item. Used by the retry loop and by Retry.
     */
    private fun redriveInPlace(): Boolean {
        if (!playlistFed || _queue.value.isEmpty()) return false
        val index = _currentIndex.value.coerceIn(0, _queue.value.lastIndex)
        val position = if (playerCreated) {
            player.currentPosition.coerceAtLeast(0L)
        } else {
            0L
        }
        _error.value = null
        _errorCode.value = null
        return try {
            player.seekTo(index, position)
            player.prepare()
            player.setPlaybackParameters(
                PlaybackParameters(equalizerManager.speed.value, 1.0f),
            )
            player.play()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            logPlaybackFailure(
                "redrive",
                "track=${_currentTrack.value?.videoId} ${streamDetail()}",
                e,
            )
            _error.value = PlaybackErrors.humanMessage(e)
                ?: PlaybackErrors.START_FAILED_MESSAGE
            _isPlaying.value = false
            false
        }
    }

    /**
     * Hotfix 2.3 — the WIRED Retry (Echo's `PlaybackError` Retry:
     * re-open the same item). Clears the cached stream so the retry
     * re-resolves fresh, resets the budget for this track, and
     * re-drives in place. Called from the player screen's Retry
     * button — never the play/pause toggle.
     */
    fun retryPlayback() {
        val track = _currentTrack.value ?: return
        recoveryJob?.cancel()
        playGeneration++
        streamResolver.streamCache.clear(track.videoId)
        recoveryBudget.onReady()
        _error.value = null
        _errorCode.value = null
        if (!playlistFed || player.playbackState == Player.STATE_IDLE) {
            playAt(_currentIndex.value)
            return
        }
        redriveInPlace()
    }

    /** One pending recovery (retry-after-delay). Superseded by any newer play. */
    private fun scheduleRecovery(delayMs: Long, action: () -> Unit) {
        val generation = playGeneration
        recoveryJob?.cancel()
        recoveryJob = scope.launch {
            delay(delayMs)
            if (playGeneration != generation) return@launch
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                logPlaybackFailure(
                    "recovery",
                    "track=${_currentTrack.value?.videoId}",
                    e,
                )
                _error.value = PlaybackErrors.START_FAILED_MESSAGE
                _isPlaying.value = false
            }
        }
    }

    /**
     * Hotfix 2.3 — retry with the per-song budget (Echo:
     * `MAX_RETRY_PER_SONG = 3`). The cache is already cleared by
     * the caller when the failure needs a fresh resolve; the retry
     * itself just re-drives in place.
     */
    private fun retryWithBudget(error: PlaybackException, kind: PlaybackFailureKind) {
        val track = _currentTrack.value
        if (track == null) {
            surfaceFinalError(error, kind)
            return
        }
        val delayMs = recoveryBudget.nextRetryDelayMs()
        if (delayMs == null) {
            surfaceFinalError(error, kind)
            return
        }
        logPlaybackFailure(
            "playerError:retry",
            "track=${track.videoId} kind=$kind ${streamDetail()} " +
                "errorCode=${error.errorCode} retryIn=${delayMs}ms",
            error,
        )
        _error.value = PlaybackErrors.RETRYING_MESSAGE
        scheduleRecovery(delayMs) { redriveInPlace() }
    }

    /**
     * Hotfix 2.3 — final failure (Echo's `handleFinalFailure` with
     * auto-skip OFF, the default): pause on the failed track and
     * show the human sentence WITH its code. Never skip silently,
     * never retry forever, never crash.
     */
    private fun surfaceFinalError(error: PlaybackException, kind: PlaybackFailureKind) {
        recoveryBudget.recordFinalFailure()
        logPlaybackFailure(
            "playerError:final",
            "track=${_currentTrack.value?.videoId} kind=$kind ${streamDetail()} " +
                "errorCode=${error.errorCode}",
            error,
        )
        _error.value = PlaybackErrors.humanMessageForPlayerError(error)
        _errorCode.value = error.errorCode
        _isPlaying.value = false
        if (playerCreated) runCatching { player.pause() }
    }

    /**
     * Hotfix 2.2 — one line for the Diagnostics log per failure:
     * the track, the resolved format (itag/codec/bitrate) and, for
     * player errors, the Media3 error code. The UI shows only the
     * human sentence; the detail lives here so the next phone test
     * can name the failing stream instead of guessing.
     */
    private fun streamDetail(): String {
        val stream = _currentStream.value
        return if (stream != null) {
            "itag=${stream.format.itag} ${stream.format.mimeType} " +
                "~${stream.format.bitrate / 1000}kbps client=${stream.clientName}"
        } else {
            "stream=<unresolved>"
        }
    }

    private fun logPlaybackFailure(tag: String, detail: String, cause: Throwable?) {
        CrashLog.recordEvent(context, "playback:$tag", detail, cause)
    }

    /**
     * Hotfix 2.2 — every callback body is guarded. ExoPlayer calls
     * listeners on the main thread, and a throw here is a process
     * death — there is no `onPlayerError` for a listener, and the
     * 2.1 guards did not cover these paths (the Mode 2 "plays a
     * microsecond, then crashes" shape). A listener failure is
     * logged to the Diagnostics crash log and swallowed; playback
     * itself is untouched.
     */
    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            try {
                _isPlaying.value = isPlaying
                // Media-session visibility: the first transition to
                // playing makes the MediaSession real for the system
                // (QS tile, lock screen, notification). Idempotent —
                // the gate connects once; a failed connect retries
                // on a later play.
                if (isPlaying) ensureMediaSession()
            } catch (e: Throwable) {
                logPlaybackFailure("listener:onIsPlayingChanged", "isPlaying=$isPlaying", e)
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            try {
                onMediaItemTransitionInner(mediaItem, reason)
            } catch (e: Throwable) {
                logPlaybackFailure(
                    "listener:onMediaItemTransition",
                    "mediaId=${mediaItem?.mediaId}",
                    e,
                )
            }
        }

        private fun onMediaItemTransitionInner(mediaItem: MediaItem?, reason: Int) {
            if (mediaItem == null) return
            val previousTrack = _currentTrack.value
            val index = _queue.value.indexOfFirst { it.videoId == mediaItem.mediaId }
            if (index >= 0) {
                _currentIndex.value = index
                _currentTrack.value = _queue.value[index]
            } else {
                // Slice 2.3: a track started outside the queue (the
                // MediaLibraryService browse tree plays downloaded
                // files straight through the session player). The
                // queue does not know it, but Now Playing still
                // needs a track — rebuild it from the media metadata
                // the browse tree attached to the item.
                val metadata = mediaItem.mediaMetadata
                _currentTrack.value = Track(
                    videoId = mediaItem.mediaId,
                    title = metadata.title?.toString().orEmpty(),
                    artist = metadata.artist?.toString().orEmpty(),
                    album = metadata.albumTitle?.toString(),
                    durationSeconds = null,
                    thumbnailUrl = metadata.artworkUri?.toString(),
                )
            }
            val track = _currentTrack.value ?: return
            // A natural advance (AUTO) past a track that played to
            // ~the end counts as completed (Echo's transition
            // bookkeeping). A seek / re-feed is not a completion.
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                previousTrack != null &&
                previousTrack.videoId != track.videoId &&
                lastDurationMs > 0 && lastPositionMs >= lastDurationMs * 0.9
            ) {
                recordCompleteOnce(previousTrack)
            }
            if (track.videoId != previousTrack?.videoId) {
                completeRecordedVideoId = null
                cutoffGuardUsedVideoId = null
                smartAdvanceUsedVideoId = null
                brainInjectedForVideoId = null
            }
            // End-of-track sleep timer (backstop — the poll pre-empts
            // it). Only on a real advance: a fresh feed must never
            // trip the timer.
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                sleepTimer.onTrackEnded()
            ) {
                pause()
                return
            }
            // Record the play once per track.
            if (track.videoId != lastRecordedVideoId) {
                lastRecordedVideoId = track.videoId
                recordPlayAsync(track)
            }
            // Smart Queue: refresh the Up Next suggestions for the
            // track now playing (best-effort — a failure just leaves
            // the old list; suggestions never break playback).
            if (track.videoId != previousTrack?.videoId) {
                scope.launch {
                    runCatching { smartQueueEngine.refreshSuggestions(track, _queue.value) }
                }
            }
            // Prefetch the next item (8 s grace, 1 item, in-order only).
            schedulePrefetch()
            // Radio queue upkeep (queue-echo-rea.md §3 + §4): page the
            // next /next page as the queue drains, and inject the
            // Brain batch when the radio itself runs dry.
            maybePageRadio()
            maybeInjectBrain(track)
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            try {
                // Slice 2.5: the EQ effects belong to this session — a
                // new session id means re-attaching (and re-applying the
                // current preset/bands/bass) to the new effects.
                equalizerManager.attach(audioSessionId)
            } catch (e: Throwable) {
                logPlaybackFailure(
                    "listener:onAudioSessionIdChanged",
                    "sessionId=$audioSessionId",
                    e,
                )
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            try {
                onPlaybackStateChangedInner(playbackState)
            } catch (e: Throwable) {
                logPlaybackFailure(
                    "listener:onPlaybackStateChanged",
                    "state=$playbackState",
                    e,
                )
            }
        }

        private fun onPlaybackStateChangedInner(playbackState: Int) {
            if (!playerCreated) return
            _isPlaying.value = player.isPlaying
            if (playbackState == Player.STATE_READY) {
                val duration = player.duration
                _durationMs.value = if (duration > 0) duration else 0L
                // A track is playing again — the error clears and
                // every recovery budget resets.
                _error.value = null
                _errorCode.value = null
                recoveryBudget.onReady()
            }
            if (playbackState == Player.STATE_ENDED) {
                _isPlaying.value = false
                val track = _currentTrack.value
                val inQueue = track != null &&
                    _queue.value.any { it.videoId == track.videoId }
                if (track != null && inQueue) {
                    val duration = player.duration
                    val position = player.currentPosition.coerceAtLeast(0L)
                    // Premature-cutoff guard (Echo): a track that
                    // "ended" far short of its canonical duration is
                    // replayed from the cutoff point instead of
                    // stopping — once per track, never a loop.
                    if (duration > 30_000L && position < duration * 9L / 10L &&
                        cutoffGuardUsedVideoId != track.videoId
                    ) {
                        cutoffGuardUsedVideoId = track.videoId
                        logPlaybackFailure(
                            "cutoffGuard",
                            "track=${track.videoId} ended at $position of " +
                                "$duration — replaying",
                            null,
                        )
                        runCatching {
                            player.seekTo(_currentIndex.value, position)
                            player.prepare()
                            player.play()
                        }
                        return
                    }
                    // Slice 2.2: a finished track counts as completed
                    // (history + COMPLETE ai_event). Never breaks playback.
                    recordCompleteOnce(track)
                    // Queue-end continuation (queue-echo-rea.md §3C
                    // + §4): STATE_ENDED only fires once the player
                    // itself has exhausted the manual queue (Repeat
                    // ONE/ALL never reach ENDED), so this can only
                    // ever fire AFTER the user's own queue is done —
                    // the manual order is untouched; the radio page
                    // / Brain batch / Smart Queue pick is appended
                    // after it. Skipped when the sleep timer is set
                    // to end of track, when Smart Queue is off, or
                    // when this track already triggered it once.
                    maybeContinueAfterQueueEnds(track)
                }
                // Playlist over. Repeat ONE/ALL never reach ENDED —
                // the player loops internally — so there is nothing
                // to advance to. The sleep timer's end-of-track mode
                // already fired in the poll pre-empt / transition
                // backstop; this final check is harmless.
                sleepTimer.onTrackEnded()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            try {
                onPlayerErrorInner(error)
            } catch (e: Throwable) {
                logPlaybackFailure("listener:onPlayerError", "errorCode=${error.errorCode}", e)
                _error.value = PlaybackErrors.START_FAILED_MESSAGE
                _errorCode.value = error.errorCode
                _isPlaying.value = false
            }
        }

        private fun onPlayerErrorInner(error: PlaybackException) {
            // Hotfix 2.3 — classified recovery (Echo's onPlayerError
            // taxonomy). 429/503 pacing is checked FIRST: it never
            // consumes the per-song budget and never clears the
            // cache. A resolve failure arrives here too (the resolver
            // throws a typed PlaybackException), so it is a retryable
            // player error now — never the old dead end.
            val track = _currentTrack.value
            val kind = PlaybackRecovery.classify(error.errorCode, error.cause)
            if (track == null) {
                surfaceFinalError(error, kind)
                return
            }
            when (kind) {
                PlaybackFailureKind.RATE_LIMITED -> {
                    val delayMs = recoveryBudget.nextPacingDelayMs()
                    if (delayMs == null) {
                        surfaceFinalError(error, kind)
                        return
                    }
                    // The host is pacing: prefetch pauses too, so it
                    // cannot cause the 429 that fails the next track.
                    prefetchPausedUntilMs =
                        System.currentTimeMillis() + delayMs + 30_000L
                    logPlaybackFailure(
                        "playerError:rateLimited",
                        "track=${track.videoId} ${streamDetail()} " +
                            "errorCode=${error.errorCode} retryIn=${delayMs}ms",
                        error,
                    )
                    _error.value = PlaybackErrors.RETRYING_MESSAGE
                    scheduleRecovery(delayMs) { redriveInPlace() }
                }
                PlaybackFailureKind.RENDERER -> {
                    // Transient device state (Echo): pause, wait a
                    // fixed 3 s, resume the SAME item at the SAME
                    // position. The cache is NOT cleared, so the
                    // resolver reuses the fresh stream — no re-resolve.
                    val delayMs = recoveryBudget.nextRetryDelayMs(fixedMs = 3000L)
                    if (delayMs == null) {
                        surfaceFinalError(error, kind)
                        return
                    }
                    logPlaybackFailure(
                        "playerError:renderer",
                        "track=${track.videoId} ${streamDetail()} " +
                            "errorCode=${error.errorCode} retryIn=${delayMs}ms",
                        error,
                    )
                    _error.value = PlaybackErrors.RETRYING_MESSAGE
                    scheduleRecovery(delayMs) { redriveInPlace() }
                }
                PlaybackFailureKind.EXPIRED_URL -> {
                    // 403: the client that minted this URL is refused
                    // for this track (10 min, Echo §4.5); the cached
                    // stream is cleared so the retry re-resolves fresh.
                    streamResolver.excludeClientForTrack(
                        track.videoId,
                        _currentStream.value?.clientName,
                    )
                    streamResolver.streamCache.clear(track.videoId)
                    retryWithBudget(error, kind)
                }
                PlaybackFailureKind.CONNECTION,
                PlaybackFailureKind.GENERIC -> {
                    // Stale stream / network failure: clear the cached
                    // stream so the retry re-resolves fresh.
                    streamResolver.streamCache.clear(track.videoId)
                    retryWithBudget(error, kind)
                }
            }
        }
    }

    init {
        // Hotfix 2.3 — EAGER player (Echo: player + session are built
        // in the service's onCreate, never lazily on first play). A
        // build failure here is a construction-time failure, not a
        // first-tap failure — and it is guarded: a stock player that
        // cannot be built at all is a device Media3 failure, logged
        // and rethrown so the app fails loudly at startup instead of
        // dying silently on the first song.
        player = buildStockPlayer().apply {
            addListener(playerListener)
            playerCreated = true
        }
        // The resolver reports the stream it just opened; Now Playing
        // shows the itag/codec/bitrate line for the CURRENT track
        // only — the player may open the next item early to buffer
        // ahead, and that must not flip the line mid-song. (The
        // callback runs on the loader thread; StateFlow is
        // thread-safe, so no hop is needed.)
        streamResolver.onResolved = { videoId, resolved ->
            if (_currentTrack.value?.videoId == videoId) {
                _currentStream.value = resolved
            }
        }

        // Poll position/duration every 500 ms while the app is alive.
        // Hotfix 2.2: the body is guarded — an uncaught throw in this
        // `scope.launch` is a process death, and it reads live player
        // state every 500 ms, so a transient bad state must never
        // kill the app (the first failure is logged, then swallowed).
        scope.launch {
            while (true) {
                delay(500)
                try {
                    pollOnce()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    if (!pollErrorLogged) {
                        pollErrorLogged = true
                        logPlaybackFailure("poll", "position poll failed", e)
                    }
                }
            }
        }

        // Slice 2.5 wiring — every callback is guarded so a failure
        // in an enhancement can never break playback.
        sleepTimer.onFade = { fade ->
            sleepFadeVolume = fade
            updateEffectiveVolume()
        }
        sleepTimer.onFinish = {
            pause()
            focusSoundPlayer.stopAll()
            sleepFadeVolume = 1.0f
            updateEffectiveVolume()
        }
        shakeDetector.onShake = { sleepTimer.extendBy10() }
        scope.launch {
            sleepTimer.state.collect { state ->
                if (state.shakeArmed && preferencesStore.shakeToExtendTimer.first()) {
                    shakeDetector.start()
                } else {
                    shakeDetector.stop()
                }
            }
        }
        bluetoothAudioWatcher.onPauseForBluetooth = { pause() }
        bluetoothAudioWatcher.onResumeForBluetooth = {
            scope.launch {
                if (preferencesStore.resumeOnBluetooth.first()) {
                    if (playerCreated && !player.isPlaying) player.play()
                }
            }
        }
        bluetoothAudioWatcher.start()
        scope.launch {
            equalizerManager.speed.collect { speed ->
                if (playerCreated) {
                    // Stock sink: speed/pitch flows through Media3's
                    // own SonicAudioProcessor (last in the default
                    // chain) — the 2.3 prime suspect is gone by
                    // construction.
                    player.setPlaybackParameters(PlaybackParameters(speed, 1.0f))
                }
            }
        }
        // Hotfix 2.3 — the DSP collectors are GONE with the DSP
        // sink: night-mode / skip-silence / spatial write to
        // processors no player uses any more. The settings stay in
        // PreferencesStore (and the EQ sheet says they are paused);
        // the processors return only behind a proven-safe switch.
        // Slice 2.5 — restore the saved queue + position on launch
        // (paused; the user taps play to resume).
        scope.launch { restoreQueue() }
    }

    /**
     * Hotfix 2.3 — bounded prefetch (Echo's `preloadUpcomingItems`):
     * after an 8-second grace period, resolve the ONE next in-order
     * track into the expiry-checked stream cache, so the next
     * boundary costs no resolve latency. Shuffle disables it (the
     * guess would usually be wrong); a pacing pause disables it
     * (prefetch must never cause the 429 that fails the next track);
     * a prefetch failure is silent — the track just resolves
     * normally when it plays.
     */
    private fun schedulePrefetch() {
        prefetchJob?.cancel()
        if (_shuffleEnabled.value) return
        val nextIndex = _currentIndex.value + 1
        val tracks = _queue.value
        if (nextIndex !in tracks.indices) return
        val next = tracks[nextIndex]
        prefetchJob = scope.launch {
            delay(8000L)
            if (System.currentTimeMillis() < prefetchPausedUntilMs) return@launch
            if (_currentIndex.value + 1 !in _queue.value.indices) return@launch
            val currentNext = _queue.value[_currentIndex.value + 1]
            if (currentNext.videoId != next.videoId) return@launch
            runCatching { streamResolver.prefetch(next.videoId) }
        }
    }

    /** Record history + COMPLETE ai_event once per track (never twice). */
    private fun recordCompleteOnce(track: Track) {
        if (completeRecordedVideoId == track.videoId) return
        completeRecordedVideoId = track.videoId
        scope.launch {
            runCatching { libraryRepository.recordComplete(track.videoId) }
            // Slice 2.3: auto-promote — a track finished 3+ times
            // becomes a download on Wi-Fi when smart downloads is
            // on. Fire-and-forget.
            runCatching { downloadManager.maybeAutoPromote(track) }
        }
    }

    /**
     * Queue-end continuation (queue-echo-rea.md §3C + §4): when the
     * manual+radio queue is exhausted, keep playing — in order:
     * 1. a pending radio page (the /next continuation still has
     *    songs), appended after the queue;
     * 2. a fresh radio queue from the last-played song (Echo's
     *    `startRadioSeamlessly`: fresh /next, current song itself
     *    dropped, appended after it);
     * 3. a Brain batch (3 scored tracks from up to 5 seeds — the
     *    ended song first, then top history seeds — expanded over
     *    /next), injected to play next and marked AI;
     * 4. the local Smart Queue pick, as before.
     *
     * Guards (all on the calling/main thread, before any I/O):
     * Repeat must be OFF, the end-of-track sleep timer must not be
     * armed, and this track must not have triggered the advance
     * already. After every (IO) step, the queue + current track
     * must still be the ones that ended — if the user tapped
     * something in the meantime, the advance is abandoned. The
     * engine, the ExoPlayer setup and the resolve chain are
     * untouched; only next-track SELECTION changes.
     */
    private fun maybeContinueAfterQueueEnds(ended: Track) {
        if (_repeatMode.value != RepeatMode.OFF) return
        if (sleepTimer.state.value.duration == SleepTimerDuration.END_OF_TRACK) return
        if (smartAdvanceUsedVideoId == ended.videoId) return
        smartAdvanceUsedVideoId = ended.videoId
        scope.launch {
            /** True when the user has not acted since [ended] ended. */
            fun stillEnded(): Boolean =
                _currentTrack.value?.videoId == ended.videoId &&
                    _queue.value.lastOrNull()?.videoId == ended.videoId &&
                    !(playerCreated && player.isPlaying)

            // 1. A pending radio page still covers the drain.
            val continuation = radioContinuation
            if (radioActive && continuation != null) {
                val page = runCatching {
                    searchRepository.getRadioQueuePage(continuation).getOrNull()
                }.getOrNull()
                if (page != null && stillEnded()) {
                    val fresh = radioDeduper?.filter(page.tracks).orEmpty()
                    radioContinuation = page.continuation
                    if (fresh.isNotEmpty()) {
                        val firstNew = _queue.value.size
                        appendTracksToQueue(fresh)
                        playAt(firstNew)
                        return@launch
                    }
                }
            }
            // 2. Fresh radio from the last-played song.
            val radio = runCatching {
                searchRepository.getRadioQueue(ended.videoId).getOrNull()
            }.getOrNull()
            if (radio != null && stillEnded()) {
                val deduper = RadioQueueDeduper(ended).apply { preseed(_queue.value) }
                val fresh = deduper.filter(radio.tracks).take(RADIO_INITIAL_CAP)
                if (fresh.isNotEmpty()) {
                    radioDeduper = deduper
                    radioContinuation = radio.continuation
                    radioActive = true
                    radioGeneration++
                    val firstNew = _queue.value.size
                    appendTracksToQueue(fresh)
                    playAt(firstNew)
                    return@launch
                }
            }
            // 3. Brain batch from seeds (ended song first, then top
            // history seeds), expanded over /next.
            val batch = buildBrainBatch(ended)
            if (batch.isNotEmpty() && stillEnded()) {
                val tracks = batch.map { it.track }
                radioDeduper = RadioQueueDeduper(ended).apply {
                    preseed(_queue.value)
                    preseed(tracks)
                }
                radioContinuation = null
                radioActive = true
                radioGeneration++
                _aiQueuedIds.value = _aiQueuedIds.value + tracks.map { it.videoId }.toSet()
                val firstNew = _queue.value.size
                appendTracksToQueue(tracks)
                playAt(firstNew)
                return@launch
            }
            // 4. Local Smart Queue pick, as before.
            val next = runCatching {
                smartQueueEngine.pickNext(ended, _queue.value)
            }.getOrNull() ?: return@launch
            if (!stillEnded()) return@launch
            enqueue(next)
            playAt(_queue.value.lastIndex)
        }
    }

    /**
     * One Brain batch for [current]: expand up to 5 seeds (the
     * current song first, then top history seeds) over /next and
     * score the merged candidates. Empty when Smart Queue is off,
     * the expansion yields nothing, or nothing survives scoring —
     * the caller falls back, never errors.
     */
    private suspend fun buildBrainBatch(current: Track): List<ScoredTrack> {
        val seeds = (listOf(current) + runCatching {
            smartQueueEngine.selectBrainSeeds(SmartQueueEngine.MAX_BRAIN_SEEDS - 1)
        }.getOrDefault(emptyList()))
            .distinctBy { it.videoId }
            .take(SmartQueueEngine.MAX_BRAIN_SEEDS)
        val candidates = mutableListOf<Track>()
        for (seed in seeds) {
            val page = runCatching {
                searchRepository.getRadioQueue(seed.videoId).getOrNull()
            }.getOrNull()
            if (page != null) candidates += page.tracks
        }
        if (candidates.isEmpty()) return emptyList()
        return smartQueueEngine.generateBrainBatch(current, _queue.value, candidates)
    }

    /**
     * Page the next radio page as the queue drains (Echo's lazy
     * queue: initial page + nextPage via continuation). Fires when
     * 3 or fewer songs remain after the current track, at most one
     * fetch at a time. A late page for a superseded generation is
     * dropped, never appended to the wrong queue.
     */
    private fun maybePageRadio() {
        if (!radioActive) return
        val continuation = radioContinuation ?: return
        if (radioPagingJob?.isActive == true) return
        if (_queue.value.size - _currentIndex.value - 1 > RADIO_PAGE_THRESHOLD) return
        val deduper = radioDeduper ?: return
        val generation = radioGeneration
        radioPagingJob = scope.launch {
            val page = runCatching {
                searchRepository.getRadioQueuePage(continuation).getOrNull()
            }.getOrNull() ?: return@launch
            if (generation != radioGeneration) return@launch
            val fresh = deduper.filter(page.tracks)
            radioContinuation = page.continuation
            if (fresh.isNotEmpty()) appendTracksToQueue(fresh)
        }
    }

    /**
     * Brain injection ("Runway", queue-echo-rea.md §4): when the
     * radio queue itself runs dry (no continuation left) and 3 or
     * fewer songs remain, inject the next batch of 3 Brain-scored
     * tracks to play NEXT — right after the current track, not at
     * the bottom — and mark them AI. One-shot per track, at most
     * one fetch at a time. A fresh user (no history) still gets a
     * batch: the scorer falls back to discovery + vibe alone.
     */
    private fun maybeInjectBrain(current: Track) {
        if (!radioActive) return
        if (radioContinuation != null) return
        if (brainInjectionJob?.isActive == true) return
        if (brainInjectedForVideoId == current.videoId) return
        if (_queue.value.size - _currentIndex.value - 1 > BRAIN_INJECT_THRESHOLD) return
        brainInjectedForVideoId = current.videoId
        val generation = radioGeneration
        brainInjectionJob = scope.launch {
            val batch = buildBrainBatch(current)
            if (generation != radioGeneration) return@launch
            if (_currentTrack.value?.videoId != current.videoId) return@launch
            if (batch.isEmpty()) return@launch
            val tracks = batch.map { it.track }
            radioDeduper?.preseed(tracks)
            _aiQueuedIds.value = _aiQueuedIds.value + tracks.map { it.videoId }.toSet()
            insertTracksAfterCurrent(tracks)
        }
    }

    /** Append [tracks] to the end of the queue AND the player timeline. No autoplay. */
    private fun appendTracksToQueue(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        _queue.value = _queue.value + tracks
        if (playlistFed) runCatching { player.addMediaItems(tracks.map(::seedMediaItem)) }
        persistQueueNow()
    }

    /** Insert [tracks] right after the playing track, in queue and timeline. No autoplay. */
    private fun insertTracksAfterCurrent(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val insertAt = (_currentIndex.value + 1).coerceIn(0, _queue.value.size)
        val queue = _queue.value
        _queue.value = queue.subList(0, insertAt) + tracks + queue.subList(insertAt, queue.size)
        if (playlistFed) runCatching {
            player.addMediaItems(insertAt, tracks.map(::seedMediaItem))
        }
        persistQueueNow()
    }

    /** Drop the radio state: a new queue starts with no continuation, no deduper, no pending fetch. */
    private fun resetRadioState() {
        radioActive = false
        radioContinuation = null
        radioDeduper = null
        radioGeneration++
        radioPagingJob?.cancel()
        brainInjectionJob?.cancel()
        brainInjectedForVideoId = null
    }

    /** Drop AI marks for tracks no longer in the queue. */
    private fun pruneAiIds() {
        val ids = _queue.value.map { it.videoId }.toSet()
        _aiQueuedIds.value = _aiQueuedIds.value.intersect(ids)
    }

    /** One position-poll tick (extracted so the loop can guard it). */
    private fun pollOnce() {
        if (!playerCreated) return
        val position = player.currentPosition.coerceAtLeast(0L)
        _positionMs.value = position
        val duration = player.duration
        _durationMs.value = if (duration > 0) duration else 0L
        // Hotfix 2.3 — the last sampled position/duration drive the
        // completion check on the next AUTO transition.
        lastPositionMs = position
        lastDurationMs = duration
        // Hotfix 2.3 — end-of-track sleep timer, pre-empted: pause
        // in the last half-second instead of letting the player
        // advance and then pausing on the next song's first frames.
        // (The transition backstop covers the case where the track
        // ends between two poll ticks.)
        if (sleepTimer.state.value.duration == SleepTimerDuration.END_OF_TRACK &&
            duration > 0 && position >= duration - 500L
        ) {
            sleepTimer.onTrackEnded()
            return
        }
        // Slice 2.5 — A-B loop: at (or past) B, loop back to A.
        val loop = _abLoop.value
        if (loop.isActive && loop.shouldLoopBack(position)) {
            player.seekTo(loop.pointA!!)
            _positionMs.value = loop.pointA!!
        }
        // Slice 2.5 — alarm volume ramp progresses here.
        if (alarmRampStartMs != null) updateEffectiveVolume()
        // Slice 2.5 — persist the position every ~10 s
        // while playing, so a relaunch resumes mid-track.
        if (player.isPlaying) {
            val now = System.currentTimeMillis()
            if (now - lastQueuePositionSaveMs > 10_000L) {
                lastQueuePositionSaveMs = now
                val pos = player.currentPosition.coerceAtLeast(0L)
                scope.launch {
                    try {
                        queuePersistence.savePosition(pos)
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    /** Effective player volume: sleep fade × alarm ramp × focus duck. */
    private fun updateEffectiveVolume() {
        if (!playerCreated) return
        val ramp = alarmRampStartMs?.let { start ->
            val elapsed = System.currentTimeMillis() - start
            if (elapsed >= AlarmScheduler.ALARM_RAMP_SECONDS * 1000L) {
                alarmRampStartMs = null
                1.0f
            } else {
                0.05f + 0.95f * (elapsed.toFloat() / (AlarmScheduler.ALARM_RAMP_SECONDS * 1000L))
            }
        } ?: 1.0f
        player.volume = (sleepFadeVolume * ramp * duckFactor).coerceIn(0f, 1.0f)
    }

    /**
     * Restore the saved queue on launch (Slice 2.5, §7.2). The queue
     * + current track + position are restored, paused — the user
     * taps play to resume at [pendingResumePositionMs]. (Hotfix 2.3:
     * the player itself is already built eagerly at construction;
     * restore only sets app state.)
     */
    private suspend fun restoreQueue() {
        if (!preferencesStore.persistentQueue.first()) return
        val saved = try {
            queuePersistence.load()
        } catch (_: Exception) {
            null
        } ?: return
        if (saved.tracks.isEmpty()) return
        // Hotfix 2.4 — never index the restored list on trust. The
        // decoder already clamps, but a stale index from any older
        // build must not throw IndexOutOfBoundsException on the Main
        // dispatcher here. Clamp to the last valid track; the saved
        // position is clamped to >= 0 as well.
        val safeIndex = clampRestoredIndex(saved.index, saved.tracks.size)
        _queue.value = saved.tracks
        _currentIndex.value = safeIndex
        _currentTrack.value = saved.tracks[safeIndex]
        pendingResumePositionMs = saved.positionMs.coerceAtLeast(0L)
        _positionMs.value = pendingResumePositionMs
        _durationMs.value = (saved.tracks[safeIndex].durationSeconds ?: 0L) * 1000L
    }

    /** Play a single track, replacing the queue. */
    fun playTrack(track: Track) {
        if (track.videoId != _currentTrack.value?.videoId) recordSkipForCurrent()
        resetRadioState()
        _queue.value = listOf(track)
        _currentIndex.value = 0
        _currentTrack.value = track
        pruneAiIds()
        playAt(0)
    }

    /**
     * Play [tracks] starting at [index].
     *
     * Queue rebuild (queue-echo-rea.md §3B): deliberate lists
     * (Home/Artist/Album/Browse/Downloads/History/playlists) keep
     * their order, but the two-layer dedupe keeps the FIRST
     * occurrence of each video ID and each normalized title+artist
     * and drops later duplicates — no two versions of one song in
     * a queue. The index is remapped onto the deduped list by
     * video ID, so the tapped track still starts.
     */
    fun playQueue(tracks: List<Track>, index: Int) {
        if (tracks.isEmpty()) return
        val safeIndex = index.coerceIn(0, tracks.lastIndex)
        val tapped = tracks[safeIndex]
        if (tapped.videoId != _currentTrack.value?.videoId) {
            recordSkipForCurrent()
        }
        resetRadioState()
        val deduped = QueueDedupe.dedupeTracks(tracks)
        val newIndex = deduped.indexOfFirst { it.videoId == tapped.videoId }
            .takeIf { it >= 0 } ?: 0
        _queue.value = deduped
        _currentIndex.value = newIndex
        _currentTrack.value = deduped[newIndex]
        pruneAiIds()
        playAt(newIndex)
    }

    /**
     * Search tap → radio queue (queue-echo-rea.md §3B): the queue
     * is NEVER the search-results list. The tapped track starts
     * instantly (same no-coroutine-between-tap-and-first-frame
     * discipline as [playQueue]); the /next radio page for it
     * joins the queue as soon as it arrives — tapped track first
     * at index 0, then up to ~25 deduped related songs, with more
     * pages arriving via the continuation as the queue drains.
     * If /next fails entirely, the queue honestly stays just the
     * tapped track (then the queue-end continuation takes over) —
     * never the search list. Cold start is safe: a fresh user with
     * no history still gets the full radio page.
     */
    fun playRadioFromSearch(track: Track) {
        if (track.videoId.isBlank()) return
        if (track.videoId != _currentTrack.value?.videoId) recordSkipForCurrent()
        resetRadioState()
        _queue.value = listOf(track)
        _currentIndex.value = 0
        _currentTrack.value = track
        pruneAiIds()
        playAt(0)
        val seed = track
        radioDeduper = RadioQueueDeduper(seed)
        radioActive = true
        val generation = radioGeneration
        scope.launch {
            val page = runCatching {
                searchRepository.getRadioQueue(seed.videoId).getOrNull()
            }.getOrNull() ?: return@launch
            if (generation != radioGeneration) return@launch
            if (_currentTrack.value?.videoId != seed.videoId) return@launch
            val deduper = radioDeduper ?: return@launch
            val fresh = deduper.filter(page.tracks).take(RADIO_INITIAL_CAP)
            radioContinuation = page.continuation
            if (fresh.isNotEmpty()) appendTracksToQueue(fresh)
        }
    }

    /**
     * "Not Interested" on a queued track (queue-echo-rea.md §4):
     * writes the exclusion (the track never auto-plays again) and
     * removes the track from the queue. Removing the playing track
     * lets the player advance itself, exactly like a manual remove.
     */
    fun markNotInterested(track: Track) {
        if (track.videoId.isBlank()) return
        scope.launch {
            runCatching { smartQueueEngine.markNotInterested(track) }
            val index = _queue.value.indexOfFirst { it.videoId == track.videoId }
            if (index >= 0) removeQueueItem(index)
        }
    }

    /**
     * Hotfix 2.2 — Echo-parity queue editing (QueueSheet): drag to
     * reorder, remove any item, clear the whole queue. The current
     * index follows the playing track ([QueueOps]).
     *
     * Hotfix 2.3 — edits go through the PLAYER's timeline as well as
     * the app queue: the playlist IS the queue, so a move/remove
     * must land in both. Removing the playing track lets the player
     * advance itself to the track now at that position (its own
     * transition updates the current track); removing the last track
     * stops the player. The edited queue is re-persisted so a
     * relaunch resumes it.
     */
    fun moveQueueItem(from: Int, to: Int) {
        val queue = _queue.value
        val moved = QueueOps.move(queue, from, to)
        if (moved === queue) return
        _queue.value = moved
        _currentIndex.value = QueueOps.currentIndexAfterMove(_currentIndex.value, from, to)
        if (playlistFed) runCatching { player.moveMediaItem(from, to) }
        persistQueueNow()
    }

    fun removeQueueItem(index: Int) {
        val queue = _queue.value
        if (index !in queue.indices) return
        val removed = QueueOps.remove(queue, index)
        recoveryJob?.cancel()
        playGeneration++
        if (removed.isEmpty()) {
            if (playerCreated) {
                runCatching { player.stop() }
                runCatching { player.clearMediaItems() }
            }
            playlistFed = false
            _queue.value = emptyList()
            _currentIndex.value = 0
            _currentTrack.value = null
            _currentStream.value = null
            _isPlaying.value = false
            _error.value = null
            _errorCode.value = null
            pruneAiIds()
            persistQueueNow()
            return
        }
        _queue.value = removed
        _currentIndex.value =
            QueueOps.currentIndexAfterRemove(_currentIndex.value, index, removed.size)
        if (playlistFed) {
            // The player advances itself when the playing item is
            // removed; onMediaItemTransition updates the current
            // track. The index math above is the source of truth
            // until that callback fires.
            runCatching { player.removeMediaItem(index) }
            _currentTrack.value = removed[_currentIndex.value]
        } else {
            _currentTrack.value = removed[_currentIndex.value]
        }
        pruneAiIds()
        persistQueueNow()
    }

    fun clearQueue() {
        recoveryJob?.cancel()
        playGeneration++
        prefetchJob?.cancel()
        resetRadioState()
        if (playerCreated) {
            runCatching { player.stop() }
            runCatching { player.clearMediaItems() }
        }
        playlistFed = false
        _queue.value = emptyList()
        _currentIndex.value = 0
        _currentTrack.value = null
        _currentStream.value = null
        _isPlaying.value = false
        _error.value = null
        _errorCode.value = null
        pruneAiIds()
        persistQueueNow()
    }

    // --- Queue feature: enqueue API (redesign/queue-lyrics-queue) -----
    //
    // The missing piece the queue sheet's move/remove/clear needed:
    // add a track to the END of the queue, or right AFTER the
    // playing track ("Play next"), without starting playback and
    // without touching the resolve path. Every edit lands in BOTH
    // the app queue ([_queue], the source of truth for the UI and
    // for [persistQueueNow]) and the player timeline (the playlist
    // IS the queue, Hotfix 2.3), so the player keeps advancing
    // through enqueued tracks on its own. A track enqueued into an
    // empty queue becomes the current track but does NOT autoplay —
    // the user asked to queue it, not play it; the next tap on play
    // (or [togglePlayPause] from idle) starts it via [playAt].
    //
    // Nothing here resolves, seeks, or re-feeds: playback is
    // untouched except for the timeline append/insert, and the
    // WAKE_LOCK / isPlayable fixes are not involved.

    /** Append [track] to the end of the queue. No autoplay. */
    fun enqueue(track: Track) {
        if (track.videoId.isBlank()) return
        val queue = _queue.value
        val wasEmpty = queue.isEmpty()
        _queue.value = QueueOps.enqueue(queue, track)
        if (playlistFed) runCatching { player.addMediaItem(seedMediaItem(track)) }
        if (wasEmpty) {
            _currentIndex.value = 0
            _currentTrack.value = track
        }
        persistQueueNow()
    }

    /** Insert [track] right after the playing track ("Play next"). No autoplay. */
    fun enqueueNext(track: Track) {
        if (track.videoId.isBlank()) return
        val queue = _queue.value
        if (queue.isEmpty()) {
            enqueue(track)
            return
        }
        val insertAt = (_currentIndex.value + 1).coerceIn(0, queue.size)
        _queue.value = QueueOps.enqueueNext(queue, _currentIndex.value, track)
        if (playlistFed) runCatching { player.addMediaItem(insertAt, seedMediaItem(track)) }
        persistQueueNow()
    }

    /** Append every track in [tracks] to the end of the queue. No autoplay. */
    fun enqueueAll(tracks: List<Track>) {
        val valid = tracks.filter { it.videoId.isNotBlank() }
        if (valid.isEmpty()) return
        val queue = _queue.value
        val wasEmpty = queue.isEmpty()
        _queue.value = QueueOps.enqueueAll(queue, valid)
        if (playlistFed) runCatching { player.addMediaItems(valid.map(::seedMediaItem)) }
        if (wasEmpty) {
            _currentIndex.value = 0
            _currentTrack.value = valid.first()
        }
        persistQueueNow()
    }

    /** Re-persist the queue after an edit (best-effort, never throws). */
    private fun persistQueueNow() {
        val tracks = _queue.value
        val index = _currentIndex.value
        val position = if (playerCreated) {
            runCatching { player.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
        } else {
            _positionMs.value
        }
        scope.launch {
            try {
                if (tracks.isEmpty()) {
                    queuePersistence.clear()
                } else {
                    queuePersistence.save(tracks, index, position)
                }
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Hotfix 2.3 — play the queued track at [index] (Echo's
     * `playQueue`: one call feeds the whole playlist).
     *
     * SYNCHRONOUS: [feedPlaylist] runs on the calling (main)
     * thread, so there is no coroutine between the tap and the
     * first frame — the Hotfix 2.2 cancellation bug has no shape
     * left to live in. The only coroutine here persists the queue
     * position, and it never touches the player. On failure the
     * error is exposed on [error], playback state stays idle (never
     * a stuck loading spinner), and nothing throws.
     */
    private fun playAt(index: Int) {
        val tracks = _queue.value
        if (index !in tracks.indices) return
        val track = tracks[index]
        if (track.videoId != _currentTrack.value?.videoId) recordSkipForCurrent()
        _currentIndex.value = index
        _currentTrack.value = track
        _error.value = null
        _errorCode.value = null
        _currentStream.value = null
        // A user play supersedes any pending recovery.
        recoveryJob?.cancel()
        playGeneration++
        alarmRampStartMs = null
        // Slice 2.5: the A-B loop belongs to one track — it clears
        // on every track change.
        _abLoop.value = AbLoopState()
        // Slice 2.5: per-song EQ + speed for this track.
        equalizerManager.applyForTrack(track.videoId)
        bluetoothAudioWatcher.clearPausedFlag()
        // Slice 2.5: resume position from a relaunch — only for the
        // restored track; any other track starts at 0.
        val startPosition = pendingResumePositionMs.takeIf { it > 0L } ?: 0L
        pendingResumePositionMs = 0L
        _positionMs.value = startPosition
        _durationMs.value = 0L
        lastRecordedVideoId = null
        completeRecordedVideoId = null

        scope.launch {
            try {
                queuePersistence.save(_queue.value, index, 0L)
            } catch (_: Exception) {
            }
        }
        feedPlaylist(index, startPosition)
    }

    // Hotfix 2.3 — DELETED: playResolved / playLocalFile /
    // prefetchNext (old). Resolve-then-feed is gone: the stream
    // resolves lazily inside [StreamResolver] at DataSource-open
    // time, downloaded files are routed there too, and prefetch is
    // [schedulePrefetch] (8 s grace, one item, expiry-checked).
    // The shared-mutable User-Agent field and the per-play coroutine
    // are deleted with them.

    /**
     * Slice 2.2: the track started, so this counts as a play —
     * history row + PLAY ai_event. A recording failure must never
     * break playback, and the pause toggle is honoured inside.
     */
    private fun recordPlayAsync(track: Track) {
        scope.launch {
            runCatching { libraryRepository.recordPlay(track) }
        }
    }

    /**
     * Record a SKIP ai_event for the track currently playing, with the
     * position at skip in the context (§10: skip timing is a scoring
     * signal). No-op when nothing is playing, when playback never
     * started, or when the track already ended (COMPLETE covers that).
     */
    private fun recordSkipForCurrent() {
        val track = _currentTrack.value ?: return
        if (!playerCreated) return
        val position = player.currentPosition.coerceAtLeast(0L)
        if (position <= 0L) return
        val duration = player.duration.takeIf { it > 0 } ?: 0L
        if (duration > 0 && position >= duration) return
        scope.launch {
            runCatching { libraryRepository.recordSkip(track.videoId, position, duration) }
        }
    }

    fun togglePlayPause() {
        if (player.playbackState == Player.STATE_IDLE && _queue.value.isNotEmpty()) {
            playAt(_currentIndex.value)
            return
        }
        if (player.isPlaying) pause() else player.play()
    }

    /** Pause if playing. Also persists the position (queue resume, §7.2). */
    fun pause() {
        if (!playerCreated) return
        if (player.isPlaying) {
            player.pause()
            val position = player.currentPosition.coerceAtLeast(0L)
            scope.launch {
                try {
                    queuePersistence.savePosition(position)
                } catch (_: Exception) {
                }
            }
        }
    }

    // --- Slice 2.5: A-B loop ------------------------------------------------

    /** Set loop point A at the current position (clears any old B). */
    fun setLoopPointA() {
        val position = if (playerCreated) {
            player.currentPosition.coerceAtLeast(0L)
        } else {
            _positionMs.value
        }
        _abLoop.value = _abLoop.value.withPointA(position)
    }

    /** Set loop point B at the current position (ignored when B ≤ A). */
    fun setLoopPointB() {
        val position = if (playerCreated) {
            player.currentPosition.coerceAtLeast(0L)
        } else {
            _positionMs.value
        }
        _abLoop.value = _abLoop.value.withPointB(position)
    }

    fun clearLoop() {
        _abLoop.value = AbLoopState()
    }

    // --- Slice 2.5: wake-up alarm playback ----------------------------------

    /**
     * Play the saved queue for the wake-up alarm (§7.2): starts at
     * the beginning of the restored queue with the volume ramping
     * gently from ~5% to full over ~30 s (see
     * [AlarmScheduler.ALARM_RAMP_SECONDS]). Called by
     * [AlarmReceiver] from the alarm broadcast — with the app
     * closed, the queue comes from [QueuePersistence]. A no-op
     * when there is no queue at all (the alarm notification's Play
     * action is the fallback then).
     */
    fun playAlarm() {
        scope.launch {
            val saved = try {
                queuePersistence.load()
            } catch (_: Exception) {
                null
            }
            val tracks = saved?.tracks ?: _queue.value
            if (tracks.isEmpty()) return@launch
            val index = saved?.index ?: _currentIndex.value.coerceIn(0, tracks.lastIndex)
            _queue.value = tracks
            _currentIndex.value = index
            _currentTrack.value = tracks[index]
            pendingResumePositionMs = 0L
            playAt(index)
            alarmRampStartMs = System.currentTimeMillis()
            sleepFadeVolume = 1.0f
            updateEffectiveVolume()
        }
    }

    fun seekTo(ms: Long) {
        if (!playerCreated) return
        val duration = player.duration
        val target = if (duration > 0) ms.coerceIn(0L, duration) else ms.coerceAtLeast(0L)
        player.seekTo(target)
        _positionMs.value = target
    }

    /**
     * Hotfix 2.3 — next is the PLAYER's `seekToNext()` (Echo §2.2):
     * shuffle and repeat-ALL wrap are the player's own modes, so
     * there is no app-level index arithmetic, no re-resolve, no new
     * coroutine. A skip is recorded only when there actually is a
     * next item.
     *
     * Autoplay fix (1 Dec 2026): a skip is a PLAY command. `seekToNext()`
     * only preserves `playWhenReady` — it never turns it on — so when
     * the player was paused at tap time (paused by hand, audio-focus
     * loss, Bluetooth disconnect, sleep timer, or a recovery that
     * left it paused), the next song loaded at 0:00 and sat there
     * until the user pressed play himself. `play()` after the seek
     * forces the next track to start in every case; when the player
     * was already playing it is a no-op.
     */
    fun next() {
        if (_queue.value.isEmpty() || !playlistFed) return
        if (!player.hasNextMediaItem()) return
        recordSkipForCurrent()
        recoveryJob?.cancel()
        playGeneration++
        runCatching { player.seekToNext() }
        runCatching { player.play() }
    }

    /**
     * Music Flow (Dec 2026): jump to a queue index WITHOUT
     * resetting the radio state — the reel swipes through the
     * queue the radio built, so the continuation, deduper and
     * Brain injection must survive the jump. Unlike [playQueue],
     * this never re-feeds the playlist and never clears the radio
     * state; it is [playAt] made public for the reel.
     */
    fun jumpTo(index: Int) {
        if (_queue.value.isEmpty() || !playlistFed) return
        if (index !in _queue.value.indices) return
        if (index == _currentIndex.value) return
        recordSkipForCurrent()
        recoveryJob?.cancel()
        playGeneration++
        playAt(index)
    }

    /**
     * Music Flow cellular prefetch (Dec 2026): resolve one track's
     * stream into the expiry-checked cache right now, instead of
     * waiting for the 8-second grace in [schedulePrefetch]. The
     * reel advances faster than the grace, so the next reel item
     * gets warmed the moment the page changes. A failure is
     * silent — the track just resolves normally when it plays.
     */
    fun prefetchTrack(videoId: String) {
        if (videoId.isBlank()) return
        scope.launch { runCatching { streamResolver.prefetch(videoId) } }
    }

    /**
     * Hotfix 2.3 — previous is the PLAYER's
     * `seekToPreviousMediaItem()` (Echo §2.2): Media3 itself
     * restarts the current track when more than 3 seconds in, else
     * goes back — the old manual 3 s check is deleted.
     *
     * Autoplay fix (1 Dec 2026): same as [next] — a skip is a PLAY
     * command, so the previous / restarted track starts even when
     * the player was paused at tap time.
     */
    fun previous() {
        if (_queue.value.isEmpty() || !playlistFed) return
        recoveryJob?.cancel()
        playGeneration++
        runCatching { player.seekToPreviousMediaItem() }
        runCatching { player.play() }
    }

    /**
     * Hotfix 2.3 — shuffle is the PLAYER's own mode now (Echo §3.1),
     * not app-level random-next. The player owns the shuffle order.
     */
    fun toggleShuffle() {
        _shuffleEnabled.value = !_shuffleEnabled.value
        if (playerCreated) {
            runCatching { player.shuffleModeEnabled = _shuffleEnabled.value }
        }
    }

    /** Hotfix 2.3 — repeat is the PLAYER's own mode (Echo §3.1). */
    fun cycleRepeatMode() {
        _repeatMode.value = _repeatMode.value.next()
        if (playerCreated) {
            runCatching { player.repeatMode = _repeatMode.value.toPlayerRepeatMode() }
        }
    }

    private fun RepeatMode.toPlayerRepeatMode(): Int = when (this) {
        RepeatMode.OFF -> Player.REPEAT_MODE_OFF
        RepeatMode.ONE -> Player.REPEAT_MODE_ONE
        RepeatMode.ALL -> Player.REPEAT_MODE_ALL
    }

    // Hotfix 2.3 — DELETED: advanceAfterTrackEnd. The player advances
    // itself on a track boundary (zero network, zero coroutines);
    // the app only does transition bookkeeping in
    // onMediaItemTransitionInner and stops at the end of the playlist
    // in onPlaybackStateChangedInner.

    /** Release the player. Called only from the application, never by the service. */
    fun release() {
        recoveryJob?.cancel()
        prefetchJob?.cancel()
        resetRadioState()
        shakeDetector.stop()
        bluetoothAudioWatcher.stop()
        equalizerManager.release()
        focusSoundPlayer.release()
        audioFocusRequest?.let { request ->
            runCatching { audioManager?.abandonAudioFocusRequest(request) }
        }
        audioFocusRequest = null
        mediaControllerFuture?.let { MediaController.releaseFuture(it) }
        mediaControllerFuture = null
        if (playerCreated) player.release()
        supervisorJob.cancel()
    }

    companion object {
        /** Initial radio page cap (queue-echo-rea.md §3B): ~25 items. */
        const val RADIO_INITIAL_CAP = 25

        /** Page the next radio page when this many songs remain after the current track. */
        const val RADIO_PAGE_THRESHOLD = 3

        /** Inject the Brain batch when this many songs remain after the current track. */
        const val BRAIN_INJECT_THRESHOLD = 3

        /**
         * Hotfix 2.5 — the ExoPlayer wake mode for the build: network
         * wake lock when the permission is granted, no wake lock
         * when it is not. The runtime check in [buildStockPlayer]
         * feeds this; a missing permission then costs battery
         * optimisation, never a SecurityException on first play.
         * Pure function so unit tests can pin both branches.
         */
        internal fun wakeModeFor(wakeLockGranted: Boolean): Int =
            if (wakeLockGranted) C.WAKE_MODE_NETWORK else C.WAKE_MODE_NONE
    }
}

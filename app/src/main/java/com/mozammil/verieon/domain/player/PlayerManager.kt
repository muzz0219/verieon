package com.mozammil.verieon.domain.player

import android.Manifest
import android.content.ComponentName
import android.app.UiModeManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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
import com.mozammil.verieon.data.cache.AUDIO_BYTE_PREFETCH_MAX_BYTES
import com.mozammil.verieon.data.cache.OctaveCache
import com.mozammil.verieon.data.cache.StreamBytePrefetcher
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.data.innertube.ResolvedStream
import com.mozammil.verieon.data.innertube.SearchRepository
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.repository.DownloadsRepository
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.data.repository.LyricsRepository
import com.mozammil.verieon.data.repository.LocalMediaRepository
import com.mozammil.verieon.diagnostics.CrashLog
import com.mozammil.verieon.domain.discovery.LocalTrack
import com.mozammil.verieon.domain.downloads.DownloadManager
import com.mozammil.verieon.domain.downloads.NetworkStatus
import com.mozammil.verieon.domain.smartqueue.SmartQueueEngine
import com.mozammil.verieon.domain.smartqueue.SmartQueueScorer.ScoredTrack
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.model.UsbDacVolumeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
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

    /**
     * OFF → ALL → ONE → OFF (user order, v1.2 queue work, Dec 2026):
     * the first tap repeats the whole queue, the second repeats the
     * one song playing. [PlayerManager.cycleRepeatMode] is the only
     * caller; the persisted mode name is unchanged ("OFF"/"ONE"/"ALL").
     */
    fun next(): RepeatMode = when (this) {
        OFF -> ALL
        ALL -> ONE
        ONE -> OFF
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
    private val lyricsRepository: LyricsRepository,
    private val muteWatcher: MuteWatcher,
    private val usbDacWatcher: UsbDacWatcher,
    // Integrations leftover (1 Dec 2026): the extension-audio
    // resolver the lazy stream resolver tries first when "Prefer
    // Extension Audio" is on. Hilt provides it; it does nothing
    // until the user enables extension audio and adds a server.
    private val extensionAudioResolver: com.mozammil.verieon.data.integrations.ExtensionAudioResolver,
    private val localMediaRepository: LocalMediaRepository,
    // v1.2 prefetch: reads the first bytes of upcoming tracks into
    // the stream cache so Next starts instantly. Hilt provides it.
    private val bytePrefetcher: StreamBytePrefetcher,
) {

    private val supervisorJob = SupervisorJob()
    private val scope = CoroutineScope(supervisorJob + Dispatchers.Main)

    private val _currentTrack = MutableStateFlow<Track?>(null)
    val currentTrack: StateFlow<Track?> = _currentTrack.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    /**
     * True while ExoPlayer is buffering the current track. Read-only
     * for Listen Together smart resync (1 Dec 2026): a guest parks
     * a track change until this clears instead of guessing with a
     * fixed delay. Nothing else reads it; playback itself is
     * untouched.
     */
    private val _isBuffering = MutableStateFlow(false)
    val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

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
        extensionAudioResolver = extensionAudioResolver,
    )

    /** Classified recovery budgets (Echo: 3/song, pacing 3/6/12/24 s). */
    private val recoveryBudget = RecoveryBudget()

    /** The one pending recovery job (retry-after-delay). One owner. */
    private var recoveryJob: Job? = null

    /** The one pending prefetch job (8 s grace, one item). */
    private var prefetchJob: Job? = null

    /**
     * Buffering watchdog (Dec 2026, playback-stall fix): a tap
     * that never leaves STATE_BUFFERING used to sit silent at
     * 0:00 forever — nothing observed the state, nothing logged
     * it, nothing retried it. One job per buffering episode; it
     * logs the stall, forces one fresh re-resolve, and then
     * surfaces the honest error instead of waiting forever.
     */
    private var bufferingWatchdogJob: Job? = null

    /**
     * The videoId the watchdog already spent its one re-resolve
     * on. Reset on READY and on every track change, so a new
     * stall on the same track gets a fresh attempt.
     */
    private var bufferingWatchdogRedriveDoneFor: String? = null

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

    // --- Smart auto-queue (v1.2, user order Dec 2026) -----------------
    //
    // A manual queue (Home/History tap) is only the songs from the
    // section tapped — nothing extended it, so it stopped when the
    // list ended. The auto-queue extends it from the song now
    // playing before it runs out: library taste first, YTM radio
    // fallback. One fetch at a time, one-shot per track; the
    // queue-end chain (maybeContinueAfterQueueEnds) still owns the
    // fully-drained case.

    /** The one pending smart auto-queue fetch. */
    private var autoExtendJob: Job? = null

    /** Last videoId the auto-queue extended for (one-shot per track). */
    private var autoExtendUsedVideoId: String? = null

    /**
     * Songs played this session (videoIds, oldest first, capped
     * at [SESSION_PLAYED_CAP]) — the auto-queue never repeats
     * one, even after it has left the queue. Session-scoped by
     * design: a song played yesterday may still be picked from
     * the library taste pool.
     */
    private val sessionPlayedIds = LinkedHashSet<String>()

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

    /** Sleep-timer fade multiplier (1.0 = full volume). */
    private var sleepFadeVolume: Float = 1.0f

    /** Audio-focus duck multiplier (1.0 = full volume). */
    private var duckFactor: Float = 1.0f

    /** Alarm ramp start (epoch ms); null when no ramp is running. */
    private var alarmRampStartMs: Long? = null

    private var lastQueuePositionSaveMs: Long = 0L

    /** Hotfix 2.2: the position poll logs its first failure only. */
    private var pollErrorLogged = false

    // --- Player & Audio (fix/player-audio, Echo §9.6 #130–178) --------
    //
    // Cached setting values, kept fresh by collectors in init.
    // Playback code reads these fields (never DataStore directly on
    // the hot path), and every one defaults to Verieon's current
    // behaviour — a feature only changes playback when its toggle
    // is on. [autoSkipOnError] is the sharpest case: OFF means the
    // long-standing pause-on-error, ON means skip-to-next.

    /** #140 — the AutoMix debug overlay's live state. */
    private val _automixDebug = MutableStateFlow(
        AutomixDebugInfo(mode = "Off", durationMs = 5_000L),
    )
    val automixDebug: StateFlow<AutomixDebugInfo> = _automixDebug.asStateFlow()

    /** #152 — a USB DAC is connected right now (watcher-driven). */
    private val _usbDacConnected = MutableStateFlow(false)
    val usbDacConnected: StateFlow<Boolean> = _usbDacConnected.asStateFlow()

    /** #152 — the connected USB DAC's product name, or null. */
    private val _usbDacName = MutableStateFlow<String?>(null)
    val usbDacName: StateFlow<String?> = _usbDacName.asStateFlow()

    /**
     * #178 — audio-fallback events ("Switched to a different
     * stream source"). Emitted only while the toast setting is on;
     * the player screen shows them as a toast.
     */
    private val _fallbackEvent = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val fallbackEvent: SharedFlow<String> = _fallbackEvent.asSharedFlow()

    private var crossfadeOn = false
    private var crossfadeDurationMs = 5_000L
    private var gaplessOn = true
    private var automixOn = false
    private var autoSkipOnError = false
    private var disableLoadMoreRepeatAll = false
    private var preloadNextOn = true
    private var preloadLimitN = 5
    private var preloadLyricsOn = true
    private var pauseOnMuteOn = false
    private var autoplayAutomotiveOn = false
    private var fallbackToastOn = false
    private var audioOffloadOn = false
    private var usbDacOn = false
    private var usbDacMode = UsbDacVolumeMode.PURE_BIT_PERFECT
    private var persistentShuffleOn = false
    private var shufflePlaylistFirstOn = false
    private var seekAddUpOn = false

    /** The live crossfade volume factor (fade-out × fade-in), 1.0 when idle. */
    private var crossfadeVolume = 1.0f

    /** Epoch ms the current fade-in started, or null when no fade-in is running. */
    private var crossfadeFadeInStartMs: Long? = null

    /** True while the crossfade fade is actually running (debug overlay). */
    private var crossfadeActiveNow = false

    /** How many upcoming tracks the last prefetch round resolved. */
    private var preloadedCount = 0

    /** The pending gapless-off gap job (one owner). */
    private var gaplessGapJob: Job? = null

    /** Epoch ms the user last paused (guards the gapless-off gap resume). */
    private var userPausedAtMs = 0L

    /**
     * Fix/audio-focus-auto-resume (10 Dec 2026): true when a
     * TRANSIENT audio-focus loss paused playback (a Snapchat snap,
     * a notification sound). AUDIOFOCUS_GAIN then resumes the same
     * song from the same position. Set only by the focus handler;
     * cleared by a user pause, a fresh play, task-clear stop, or
     * queue clear/empty — any of those means there is nothing to
     * auto-resume. The player and queue are never released on a
     * focus loss, so a set flag always has something to resume.
     */
    @Volatile
    private var pausedForAudioFocus = false

    /** Add-up seek state (Echo #160). Reset on every track change. */
    private val seekAddUp = SeekAddUp()

    /** The car-mode receiver (Echo #173), registered in init. */
    private val carModeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != UiModeManager.ACTION_ENTER_CAR_MODE) return
            scope.launch {
                if (!autoplayAutomotiveOn) return@launch
                if (_queue.value.isEmpty()) return@launch
                if (!playerCreated || player.isPlaying) return@launch
                if (player.playbackState == Player.STATE_IDLE) {
                    playAt(_currentIndex.value.coerceIn(0, _queue.value.lastIndex))
                } else {
                    runCatching { player.play() }
                }
            }
        }
    }

    /** The fade length in force: AutoMix auto-picks, else the crossfade duration. */
    private fun effectiveCrossfadeDurationMs(): Long =
        if (automixOn) {
            automixDurationMs(_durationMs.value.takeIf { it > 0 } ?: 0L)
        } else {
            crossfadeDurationMs
        }

    /** True while any fade transition is enabled. */
    private fun crossfadeActive(): Boolean = crossfadeOn || automixOn

    /** True while the USB-DAC pure mode locks the volume at 100%. */
    private fun usbDacPureActive(): Boolean =
        usbDacOn && _usbDacConnected.value &&
            usbDacMode == UsbDacVolumeMode.PURE_BIT_PERFECT

    /** Recompute the AutoMix debug overlay state from the live values. */
    private fun refreshAutomixDebug() {
        val mode = when {
            automixOn -> "AutoMix"
            crossfadeOn -> "Crossfade"
            else -> "Off"
        }
        _automixDebug.value = AutomixDebugInfo(
            mode = mode,
            durationMs = if (crossfadeActive()) effectiveCrossfadeDurationMs() else 0L,
            preloadedCount = preloadedCount,
            crossfadeActive = crossfadeActiveNow,
        )
    }

    /**
     * Audio offload (Echo #151): enabled only when the setting is
     * on AND no crossfade is running — an offloaded track cannot be
     * faded, so crossfade wins and offload is forced off (Echo's
     * own rule). Applies to subsequently loaded tracks.
     */
    private fun applyOffload() {
        if (!playerCreated) return
        val enabled = audioOffloadOn && !crossfadeActive()
        val mode = if (enabled) {
            AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
        } else {
            AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
        }
        runCatching {
            player.trackSelectionParameters = player.trackSelectionParameters
                .buildUpon()
                .setAudioOffloadPreferences(
                    AudioOffloadPreferences.Builder()
                        .setAudioOffloadMode(mode)
                        .build(),
                )
                .build()
        }
    }

    /**
     * USB-DAC state (Echo #152/#153): when the toggle is on and a
     * DAC is connected, every DSP effect is bypassed (the
     * EqualizerManager drops its effects) and, in pure mode, the
     * volume locks at 100% ([updateEffectiveVolume]).
     */
    private fun updateUsbDacState() {
        val active = usbDacOn && _usbDacConnected.value
        equalizerManager.setUsbDacBypass(active)
        updateEffectiveVolume()
    }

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

    /**
     * QS-player fix (12 Dec 2026): the gate used to stay "requested"
     * forever after the first play. When PlaybackService died
     * (recents swipe with stopOnTaskClear, or an OEM battery kill)
     * while this process lived, the next play never connected a new
     * controller, so the new service instance never registered its
     * session and the QS tile stayed "Not playing" until process
     * death. The disconnect listener below (plus the service's
     * onDestroy callback into [onPlaybackServiceDestroyed]) resets
     * the gate; if playback is still running, reconnect immediately
     * so the tile comes back without waiting for the next play.
     */
    private val mediaControllerListener = object : MediaController.Listener {
        override fun onDisconnected(controller: MediaController) {
            // QS-player fix (12 Dec 2026, vCode 36): ignore a STALE
            // disconnect. onPlaybackServiceDestroyed releases the
            // old future and immediately reconnects; the old
            // controller's onDisconnected can arrive AFTER the new
            // connect, and resetting the gate / dropping the future
            // then would orphan the live controller. Only the
            // controller we currently hold may declare the session
            // lost. (If the current future has not completed yet we
            // cannot compare identity, so treat it as current.)
            val current = mediaControllerFuture
            val currentController = if (current != null && current.isDone) {
                runCatching { current.get() }.getOrNull()
            } else {
                null
            }
            if (currentController != null && currentController !== controller) {
                return
            }
            onMediaSessionLost()
        }
    }

    private fun onMediaSessionLost() {
        mediaSessionGate.onSessionReleased()
        mediaControllerFuture = null
        if (_isPlaying.value) ensureMediaSession()
    }

    /**
     * Called by [PlaybackService.onDestroy] — belt-and-braces for
     * the stopSelf path, where the controller's onDisconnected may
     * not arrive promptly. Playback itself is untouched.
     */
    fun onPlaybackServiceDestroyed() {
        mediaSessionGate.onSessionReleased()
        mediaControllerFuture?.let { MediaController.releaseFuture(it) }
        mediaControllerFuture = null
        if (_isPlaying.value) ensureMediaSession()
    }

    private fun ensureMediaSession() {
        if (!mediaSessionGate.onPlayingChanged(true)) return
        try {
            val token = SessionToken(
                context,
                ComponentName(context, PlaybackService::class.java),
            )
            val future = MediaController.Builder(context, token)
                .setListener(mediaControllerListener)
                .buildAsync()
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
                        mediaControllerFuture = null
                    }
                },
                ContextCompat.getMainExecutor(context),
            )
        } catch (_: Exception) {
            // Session visibility is a nicety; playback must never
            // fail because the controller could not connect.
            mediaSessionGate.onSessionReleased()
            mediaControllerFuture = null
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

    /**
     * Fix/audio-focus-auto-resume (10 Dec 2026): the old handler
     * paused on every focus loss and never resumed on gain — only
     * duck volume was restored — so a song paused by a Snapchat
     * snap stayed dead after the snap closed. Now:
     * - TRANSIENT loss: pause only, keep player + queue alive,
     *   remember to resume on gain. Pauses the player directly
     *   (not via [pause]) so the system pause is not stamped as
     *   a user pause (`userPausedAtMs`).
     * - Permanent LOSS: pause as before, no auto-resume — another
     *   app owns audio long-term.
     * - GAIN: restore duck volume; if a transient loss paused us,
     *   resume the same song from the same position.
     * The focus request is never abandoned on a loss (only
     * [release] abandons it), so the gain callback is the signal
     * that our audio is back.
     */
    private fun onAudioFocusChange(focusChange: Int) {
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                pausedForAudioFocus = false
                audioFocusRequest = null // re-request on next play (P-03)
                pause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (playerCreated && (player.isPlaying || player.playWhenReady)) {
                    pausedForAudioFocus = true
                    runCatching { player.pause() }
                    player.playWhenReady = false
                    val position = player.currentPosition.coerceAtLeast(0L)
                    scope.launch {
                        runCatching { queuePersistence.savePosition(position) }
                    }
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                duckFactor = 0.2f
                updateEffectiveVolume()
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                duckFactor = 1.0f
                updateEffectiveVolume()
                if (pausedForAudioFocus) {
                    pausedForAudioFocus = false
                    resumeAfterAudioFocusGain()
                }
            }
        }
    }

    /**
     * Resume the song a transient focus loss paused, from the same
     * position. Guards: the player still holds the paused item —
     * if the user stopped or cleared playback while focus was
     * away, there is nothing to resume and this is a no-op.
     */
    private fun resumeAfterAudioFocusGain() {
        if (
            !shouldAutoResumeAfterFocusGain(
                hasQueue = _queue.value.isNotEmpty(),
                playlistFed = playlistFed,
                playbackStateIdle = !playerCreated ||
                    player.playbackState == Player.STATE_IDLE,
                hasCurrentMediaItem = playerCreated &&
                    player.currentMediaItem != null,
                isPlaying = playerCreated && player.isPlaying,
            )
        ) {
            return
        }
        runCatching { player.play() }
    }

    /**
     * Hotfix 2.3 — a queue item as a MediaItem (Echo's
     * `Song.toMediaItem()` / `playbackSeedUri`, behaviour only).
     * The URI is a SEED, never a stream URL; the videoId is the
     * custom cache key (Echo: `customCacheKey = videoId`) and the
     * full metadata rides along for the notification / lock screen.
     *
     * Local files (fix/features-discovery): a track whose videoId
     * starts with `local:` carries its `content://` URI in
     * [localUriById] instead — the resolver passes content URIs
     * through untouched and the ContentDataSource reads the file.
     * No stream is ever resolved for a local file.
     */
    private val localUriById = mutableMapOf<String, String>()

    private fun seedMediaItem(track: Track): MediaItem {
        val localUri = localUriById[track.videoId]
        if (localUri != null) {
            return MediaItem.Builder()
                .setMediaId(track.videoId)
                .setUri(localUri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .setAlbumTitle(track.album)
                        .build(),
                )
                .build()
        }
        return seedStreamingMediaItem(track)
    }

    private fun seedStreamingMediaItem(track: Track): MediaItem =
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
     * Buffering watchdog (Dec 2026, playback-stall fix). The audio
     * player never had a load timeout — the Video tab and Flow got
     * 10 s ones, the player sat silent at 0:00 forever. Started on
     * every entry into STATE_BUFFERING, cancelled on READY / track
     * change / release.
     *
     * On expiry the player is still buffering the same track for
     * the same play: log the stall with the stream detail (itag /
     * client vs `stream=<unresolved>` — that one field tells
     * Diagnostics whether the resolve never finished or the bytes
     * never came), then force one fresh re-resolve and re-arm once.
     * A second expiry means the re-resolve stalled too, so the
     * honest error surfaces instead of a third silent wait.
     */
    private fun startBufferingWatchdog() {
        cancelBufferingWatchdog()
        val videoId = _currentTrack.value?.videoId ?: return
        bufferingWatchdogJob = launchBufferingWatchdog(videoId, playGeneration)
    }

    private fun launchBufferingWatchdog(videoId: String, generation: Int): Job {
        val startedAtMs = System.currentTimeMillis()
        return scope.launch {
            delay(BUFFERING_WATCHDOG_MS)
            if (playGeneration != generation) return@launch
            if (_currentTrack.value?.videoId != videoId) return@launch
            if (!playerCreated || player.playbackState != Player.STATE_BUFFERING) return@launch
            // The user paused while buffering — leave it alone.
            if (!player.playWhenReady) return@launch
            val bufferedForMs = System.currentTimeMillis() - startedAtMs
            logPlaybackFailure(
                "buffering-watchdog",
                "track=$videoId bufferedForMs=$bufferedForMs ${streamDetail()}",
                null,
            )
            val timedOut = PlaybackException(
                "Timed out waiting for the song to start",
                null,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            )
            if (bufferingWatchdogRedriveDoneFor == videoId) {
                surfaceFinalError(timedOut, PlaybackFailureKind.CONNECTION)
            } else {
                bufferingWatchdogRedriveDoneFor = videoId
                streamResolver.streamCache.clear(videoId)
                _error.value = PlaybackErrors.RETRYING_MESSAGE
                if (redriveInPlace()) {
                    // Still buffering after the re-resolve: re-arm
                    // once. The second expiry surfaces the error.
                    // (Launched directly, not via start — the fired
                    // job is already done, so no self-cancel.)
                    bufferingWatchdogJob =
                        launchBufferingWatchdog(videoId, generation)
                } else {
                    surfaceFinalError(timedOut, PlaybackFailureKind.CONNECTION)
                }
            }
        }
    }

    private fun cancelBufferingWatchdog() {
        bufferingWatchdogJob?.cancel()
        bufferingWatchdogJob = null
    }

    /**
     * Hotfix 2.3 — final failure (Echo's `handleFinalFailure` with
     * auto-skip OFF, the default): pause on the failed track and
     * show the human sentence WITH its code. Never skip silently,
     * never retry forever, never crash.
     *
     * Fix/player-audio (#167): when the user turned auto-skip on,
     * a final failure jumps to the next track instead — the toggle
     * defaults OFF, so the pause-on-error behaviour above is what
     * ships unless the user asked for the skip.
     */
    private fun surfaceFinalError(error: PlaybackException, kind: PlaybackFailureKind) {
        recoveryBudget.recordFinalFailure()
        logPlaybackFailure(
            "playerError:final",
            "track=${_currentTrack.value?.videoId} kind=$kind ${streamDetail()} " +
                "errorCode=${error.errorCode}",
            error,
        )
        if (autoSkipOnError && skipToNextOnError()) return
        _error.value = PlaybackErrors.humanMessageForPlayerError(error)
        _errorCode.value = error.errorCode
        _isPlaying.value = false
        if (playerCreated) runCatching { player.pause() }
    }

    /**
     * #167 — skip to the next track after a final failure. Returns
     * false when there is no next track (the caller then pauses on
     * the failed track as before). The next track's own failure
     * goes through the same path with its own budget — a queue of
     * broken tracks walks to its end, then pauses.
     */
    private fun skipToNextOnError(): Boolean {
        val nextIndex = _currentIndex.value + 1
        if (nextIndex !in _queue.value.indices) return false
        val failed = _currentTrack.value
        logPlaybackFailure(
            "playerError:autoSkip",
            "track=${failed?.videoId} failed — skipping to index $nextIndex",
            null,
        )
        _error.value = null
        _errorCode.value = null
        playAt(nextIndex)
        return true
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
            val playerIndex = runCatching { player.currentMediaItemIndex }.getOrDefault(-1)
            val index = if (playerIndex in _queue.value.indices &&
                _queue.value[playerIndex].videoId == mediaItem.mediaId) playerIndex
                else _queue.value.indexOfFirst { it.videoId == mediaItem.mediaId }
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
            // Restore fix (boss, 17 Dec 2026): persist the queue at
            // the NEW index on every advance/skip. Before this, an
            // auto-advance never updated the saved index, so closing
            // the app on the playlist's 10th song reopened the mini
            // player on the 1st. PLAYLIST_CHANGED is the playAt feed,
            // which already saved queue + index. Position 0: every
            // song starts from the beginning (boss order).
            if (index >= 0 &&
                reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED
            ) {
                persistQueueNow(0L)
            }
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
                autoExtendUsedVideoId = null
                // Smart auto-queue (v1.2): the song now starting
                // counts as played this session, so the auto-queue
                // never picks it again even after it leaves the
                // queue. Oldest ids drop off past the cap.
                if (track.videoId.isNotBlank()) {
                    sessionPlayedIds.add(track.videoId)
                    while (sessionPlayedIds.size > SESSION_PLAYED_CAP) {
                        sessionPlayedIds.remove(sessionPlayedIds.first())
                    }
                }
                // Fix/player-audio: a new track invalidates the
                // add-up seek target (#160) and the preload count
                // (#154–#156), and starts the crossfade fade-in
                // (#136/#139) when a fade is enabled.
                seekAddUp.reset()
                preloadedCount = 0
                if (crossfadeActive()) {
                    crossfadeFadeInStartMs = System.currentTimeMillis()
                }
                refreshAutomixDebug()
            }
            // #138 — gapless OFF: a natural advance leaves a short
            // audible gap instead of the playlist's seamless
            // handoff. The player is paused for 700 ms, then resumes
            // — unless the user paused in the meantime (the
            // userPausedAtMs stamp guards that: the gap pauses
            // through the player directly, never through pause()).
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                !gaplessOn && player.isPlaying
            ) {
                val gapStartedAtMs = System.currentTimeMillis()
                val gapTrackId = track.videoId
                gaplessGapJob?.cancel()
                gaplessGapJob = scope.launch {
                    runCatching { player.pause() }
                    delay(700L)
                    if (_currentTrack.value?.videoId == gapTrackId &&
                        userPausedAtMs < gapStartedAtMs &&
                        !player.isPlaying
                    ) {
                        runCatching { player.play() }
                    }
                }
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
            // Record the play once per track. Local files count in
            // `local_plays` (fix/features-discovery), never in the
            // streaming history — they have no videoId to resolve.
            if (track.videoId != lastRecordedVideoId) {
                lastRecordedVideoId = track.videoId
                if (LocalTrack.isLocalVideoId(track.videoId)) {
                    val mediaId = LocalTrack.mediaIdOf(track.videoId)
                    if (mediaId != null) {
                        scope.launch {
                            runCatching { localMediaRepository.recordLocalPlay(mediaId) }
                        }
                    }
                } else {
                    recordPlayAsync(track)
                }
            }
            // Local files play alone: no Smart Queue suggestions, no
            // prefetch (there is no stream to resolve), no radio
            // paging, no Brain injection — all of those are
            // streaming-only and would call /next with a `local:` id.
            if (LocalTrack.isLocalVideoId(track.videoId)) return
            // Smart Queue: refresh the Up Next suggestions for the
            // track now playing (best-effort — a failure just leaves
            // the old list; suggestions never break playback).
            if (track.videoId != previousTrack?.videoId) {
                scope.launch {
                    runCatching { smartQueueEngine.refreshSuggestions(track, _queue.value) }
                }
            }
            // Prefetch the next tracks (8 s grace, URLs for the
            // next N, first bytes for the next 2, in-order only).
            schedulePrefetch()
            // Radio queue upkeep (queue-echo-rea.md §3 + §4): page the
            // next /next page as the queue drains, and inject the
            // Brain batch when the radio itself runs dry.
            maybePageRadio()
            maybeInjectBrain(track)
            // Smart auto-queue (v1.2): extend a manual queue with
            // taste-matched songs before it runs out — library
            // first, YTM radio fallback. Radio queues page/inject
            // through their own machinery above; this only fires
            // for manual queues, and only while songs remain.
            maybeAutoExtendQueue(track)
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
            _isBuffering.value = playbackState == Player.STATE_BUFFERING
            if (playbackState == Player.STATE_BUFFERING) {
                startBufferingWatchdog()
            } else {
                cancelBufferingWatchdog()
            }
            if (playbackState == Player.STATE_READY) {
                // A track that started clears the watchdog's spent
                // re-resolve, so a later stall on it gets a fresh one.
                bufferingWatchdogRedriveDoneFor = null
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
                    // #178 — the retry resolves through a DIFFERENT
                    // client: a real audio-source fallback. The toast
                    // fires only when the setting is on.
                    if (fallbackToastOn) {
                        _fallbackEvent.tryEmit(
                            "Switched to a different stream source",
                        )
                    }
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

        // Poll position/duration every 100 ms while the app is alive.
        // v1.3: was 500 ms — the lyrics highlight reads this clock,
        // so it trailed the real audio by up to half a second in
        // every skin ("song aage, lyrics slow"). 100 ms keeps the
        // highlight within ~a tenth of a second of the vocal, and
        // the checks in pollOnce() (sleep-timer end, A-B loop,
        // crossfade fade, completion backstop) only get MORE
        // accurate on a finer tick. The tick body is cheap — two
        // player reads + StateFlow sets, volume re-set only when
        // the fade factor actually moved — and a paused player
        // reports a constant position, so StateFlow does not
        // re-emit while paused.
        // Hotfix 2.2: the body is guarded — an uncaught throw in this
        // `scope.launch` is a process death, and it reads live player
        // state every 100 ms, so a transient bad state must never
        // kill the app (the first failure is logged, then swallowed).
        scope.launch {
            while (true) {
                delay(100)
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
        // --- Player & Audio (fix/player-audio) -------------------------
        // Cached-setting collectors: every toggle above defaults to
        // current behaviour, and the collectors only flip the cached
        // field + re-apply the side effect (offload, USB bypass,
        // debug overlay). A collector failure is swallowed — a
        // setting read must never break playback.
        scope.launch {
            preferencesStore.crossfadeEnabled.collect { value ->
                crossfadeOn = value
                applyOffload()
                refreshAutomixDebug()
            }
        }
        scope.launch {
            preferencesStore.crossfadeDurationSeconds.collect { value ->
                crossfadeDurationMs = value * 1000L
                refreshAutomixDebug()
            }
        }
        scope.launch {
            preferencesStore.crossfadeGapless.collect { value -> gaplessOn = value }
        }
        scope.launch {
            preferencesStore.automixEnabled.collect { value ->
                automixOn = value
                applyOffload()
                refreshAutomixDebug()
            }
        }
        scope.launch {
            preferencesStore.autoSkipOnError.collect { value -> autoSkipOnError = value }
        }
        scope.launch {
            preferencesStore.disableLoadMoreRepeatAll.collect { value ->
                disableLoadMoreRepeatAll = value
            }
        }
        scope.launch {
            preferencesStore.preloadNext.collect { value -> preloadNextOn = value }
        }
        scope.launch {
            preferencesStore.preloadLimit.collect { value -> preloadLimitN = value }
        }
        scope.launch {
            preferencesStore.preloadLyrics.collect { value -> preloadLyricsOn = value }
        }
        scope.launch {
            preferencesStore.pauseOnMute.collect { value -> pauseOnMuteOn = value }
        }
        scope.launch {
            preferencesStore.autoplayOnAutomotive.collect { value ->
                autoplayAutomotiveOn = value
            }
        }
        scope.launch {
            preferencesStore.audioFallbackToast.collect { value -> fallbackToastOn = value }
        }
        scope.launch {
            preferencesStore.audioOffload.collect { value ->
                audioOffloadOn = value
                applyOffload()
            }
        }
        scope.launch {
            preferencesStore.usbDacBitPerfect.collect { value ->
                usbDacOn = value
                updateUsbDacState()
            }
        }
        scope.launch {
            preferencesStore.usbDacVolumeMode.collect { value ->
                usbDacMode = value
                updateUsbDacState()
            }
        }
        scope.launch {
            preferencesStore.persistentShuffle.collect { value ->
                persistentShuffleOn = value
            }
        }
        scope.launch {
            preferencesStore.shufflePlaylistFirst.collect { value ->
                shufflePlaylistFirstOn = value
            }
        }
        scope.launch {
            preferencesStore.seekAddUp.collect { value -> seekAddUpOn = value }
        }
        applyOffload()
        // Pause on mute (Echo #171): the watcher only reports; the
        // setting gates the pause.
        muteWatcher.onMuted = {
            scope.launch {
                if (pauseOnMuteOn && playerCreated && player.isPlaying) pause()
            }
        }
        muteWatcher.start()
        // USB DAC (Echo #152): connect/disconnect updates the bypass
        // + volume lock; the setting gates whether it acts.
        usbDacWatcher.onUsbDacChanged = { connected, name ->
            _usbDacConnected.value = connected
            _usbDacName.value = name
            updateUsbDacState()
        }
        usbDacWatcher.start()
        // Autoplay on automotive (Echo #173): Android Auto / car
        // mode entry resumes the queue when the setting is on.
        runCatching {
            ContextCompat.registerReceiver(
                context,
                carModeReceiver,
                IntentFilter(UiModeManager.ACTION_ENTER_CAR_MODE),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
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
     * after an 8-second grace period, resolve the next in-order
     * tracks into the expiry-checked stream cache, so the next
     * boundaries cost no resolve latency. Shuffle disables it (the
     * guess would usually be wrong); a pacing pause disables it
     * (prefetch must never cause the 429 that fails the next track);
     * a prefetch failure is silent — the track just resolves
     * normally when it plays.
     *
     * Fix/player-audio (#154–#156): the toggle gates prefetch
     * entirely (default ON = current behaviour), the limit caps
     * how many upcoming tracks resolve (default 10), and preload
     * lyrics also caches the lyrics for those tracks (LRCLib fetch
     * into the Room cache — a failure is silent, lyrics just load
     * on demand later).
     *
     * v1.2 — byte prefetch: resolving the URL is only half the
     * wait; the next track still fetches its first bytes cold, and
     * that fetch is what the user feels as "loading" on Next. So
     * the first [BYTE_PREFETCH_ITEMS] upcoming tracks also get
     * their first bytes read into the shared stream cache (same
     * key the player opens — the plain videoId), capped at
     * [AUDIO_BYTE_PREFETCH_MAX_BYTES] each. Downloaded tracks
     * need no bytes (the file is already on the phone) and the
     * prefetcher skips their file:// streams itself.
     */
    private fun schedulePrefetch() {
        prefetchJob?.cancel()
        if (!preloadNextOn) return
        if (_shuffleEnabled.value) return
        val tracks = _queue.value
        val upcoming = (1..preloadLimitN)
            .mapNotNull { offset ->
                tracks.getOrNull(_currentIndex.value + offset)
            }
            // Local files have no stream to pre-resolve.
            .filterNot { com.mozammil.verieon.domain.discovery.LocalTrack.isLocalVideoId(it.videoId) }
        if (upcoming.isEmpty()) return
        prefetchJob = scope.launch {
            delay(1000L) // boss critical: preload next 5 fast, no 8s wait
            if (System.currentTimeMillis() < prefetchPausedUntilMs) return@launch
            // Dec 2026 (playback-stall fix): never prefetch while
            // the current track itself is still resolving or
            // buffering — on a thin pipe the prefetch (URL resolves
            // + byte reads) competes with the tap that is already
            // waiting. Checked after the 8 s grace, so a healthy
            // track is READY by then and prefetch proceeds normally.
            var waited = 0
            while (_isBuffering.value && waited < 15000) { delay(1000L); waited += 1000 }
            if (_isBuffering.value) return@launch
            // Single pass (P-07): parallel resolve+bytes for next-5 only,
            // lyrics in same pass. No second sequential re-resolve.
            var resolved = 0
            val byteTargets = upcoming.take(BYTE_PREFETCH_ITEMS)
            kotlinx.coroutines.coroutineScope {
                upcoming.map { track -> async {
                    if (_isBuffering.value) return@async null
                    val stream0 = runCatching { streamResolver.prefetch(track.videoId) }.getOrNull()
                    if (stream0 != null) {
                        if (track in byteTargets) runCatching {
                            bytePrefetcher.prefetch(track.videoId, stream0, AUDIO_BYTE_PREFETCH_MAX_BYTES)
                        }
                        if (preloadLyricsOn) runCatching { lyricsRepository.lyricsFor(track) }
                    }
                    stream0
                } }.forEach { if (it.await() != null) resolved++ }
            }
            preloadedCount = resolved
            refreshAutomixDebug()
        }
    }

    /** Record history + COMPLETE ai_event once per track (never twice). Local files: never. */
    private fun recordCompleteOnce(track: Track) {
        if (LocalTrack.isLocalVideoId(track.videoId)) return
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
        // Local files end the queue: no /next radio, no Brain
        // batch, no Smart Queue pick — all streaming-only.
        // (fix/musicflow-arm-radio: every outcome is logged to
        // CrashLog so the phone's Diagnostics can prove whether
        // the chain ran — it used to fail silently.)
        if (LocalTrack.isLocalVideoId(ended.videoId)) {
            CrashLog.recordEvent(
                context, "queueEnd",
                "skipped-guard local ended=${ended.videoId}",
            )
            return
        }
        if (_repeatMode.value != RepeatMode.OFF) {
            CrashLog.recordEvent(
                context, "queueEnd",
                "skipped-guard repeat=${_repeatMode.value} ended=${ended.videoId}",
            )
            return
        }
        if (sleepTimer.state.value.duration == SleepTimerDuration.END_OF_TRACK) {
            CrashLog.recordEvent(
                context, "queueEnd",
                "skipped-guard sleep-end-of-track ended=${ended.videoId}",
            )
            return
        }
        if (smartAdvanceUsedVideoId == ended.videoId) {
            CrashLog.recordEvent(
                context, "queueEnd",
                "skipped-guard already-advanced ended=${ended.videoId}",
            )
            return
        }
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
                        CrashLog.recordEvent(
                            context, "queueEnd",
                            "ran layer=1-continuation appended=${fresh.size} " +
                                "ended=${ended.videoId}",
                        )
                        appendTracksToQueue(fresh)
                        playAt(firstNew)
                        return@launch
                    }
                }
                CrashLog.recordEvent(
                    context, "queueEnd",
                    "layer-1-empty ended=${ended.videoId} " +
                        "pageNull=${page == null} stillEnded=${stillEnded()}",
                )
            } else {
                CrashLog.recordEvent(
                    context, "queueEnd",
                    "layer-1-skipped radioActive=$radioActive " +
                        "continuationNull=${continuation == null} " +
                        "ended=${ended.videoId}",
                )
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
                    CrashLog.recordEvent(
                        context, "queueEnd",
                        "ran layer=2-fresh-radio appended=${fresh.size} " +
                            "ended=${ended.videoId}",
                    )
                    appendTracksToQueue(fresh)
                    playAt(firstNew)
                    return@launch
                }
            }
            CrashLog.recordEvent(
                context, "queueEnd",
                "layer-2-empty ended=${ended.videoId} " +
                    "radioNull=${radio == null} stillEnded=${stillEnded()}",
            )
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
                CrashLog.recordEvent(
                    context, "queueEnd",
                    "ran layer=3-brain appended=${tracks.size} " +
                        "ended=${ended.videoId}",
                )
                appendTracksToQueue(tracks)
                playAt(firstNew)
                return@launch
            }
            CrashLog.recordEvent(
                context, "queueEnd",
                "layer-3-empty ended=${ended.videoId} " +
                    "batchSize=${batch.size} stillEnded=${stillEnded()}",
            )
            // 4. Local Smart Queue pick, as before.
            val next = runCatching {
                smartQueueEngine.pickNext(ended, _queue.value)
            }.getOrNull()
            if (next == null) {
                CrashLog.recordEvent(
                    context, "queueEnd",
                    "layer-4-null ended=${ended.videoId}",
                )
                return@launch
            }
            if (!stillEnded()) return@launch
            CrashLog.recordEvent(
                context, "queueEnd",
                "ran layer=4-smart-queue next=${next.videoId} " +
                    "ended=${ended.videoId}",
            )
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
        // #162 — with Repeat All on and the setting on, the player
        // loops the queue itself: no more radio pages are loaded.
        if (_repeatMode.value == RepeatMode.ALL && disableLoadMoreRepeatAll) return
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

    /**
     * Smart auto-queue (v1.2, user order Dec 2026): the queue
     * extends itself from the song now playing — taste/mood
     * matched, never a repeat, never a gap. Fires when 2 or
     * fewer songs remain after the current track, one-shot per
     * track, at most one fetch at a time.
     *
     * Only for manual queues: a radio queue already pages its
     * continuation and injects Brain batches as it drains.
     * Repeat ONE never extends (the one song loops by design);
     * the end-of-track sleep timer never extends either. The
     * Smart Queue setting is the master switch. Local files
     * never reach here (the transition handler returns early
     * for them).
     *
     * Sources, in order: (1) the library taste pool — liked
     * songs + listening history, Brain-scored for the current
     * song (same artist / history affinity; a Track carries no
     * genre/tempo, so mood is artist + history affinity, never
     * invented); (2) the YouTube Music radio page for the
     * current song, topping the batch up to size. Every
     * candidate is deduped against the queue, the current song
     * and everything played this session, so nothing repeats.
     * Shuffle on shuffles the appended batch.
     *
     * Failure is silent and safe: any fetch failure, empty
     * result or stale queue just leaves the queue alone — the
     * queue ends normally, playback never stalls, no error is
     * shown. Only the append path touches the queue/player,
     * through the existing appendTracksToQueue; the player
     * core, the resolve chain and the WAKE_LOCK path are
     * untouched. The radio state is NOT armed by the fallback
     * fetch — it is a one-off top-up, not a radio queue.
     */
    private fun maybeAutoExtendQueue(current: Track) {
        if (radioActive) return
        if (_repeatMode.value == RepeatMode.ONE) return
        if (sleepTimer.state.value.duration == SleepTimerDuration.END_OF_TRACK) return
        if (_queue.value.isEmpty() || _currentIndex.value !in _queue.value.indices) return
        if (autoExtendJob?.isActive == true) return
        if (autoExtendUsedVideoId == current.videoId) return
        if (_queue.value.size - _currentIndex.value - 1 > AUTO_EXTEND_THRESHOLD) return
        autoExtendUsedVideoId = current.videoId
        val generation = radioGeneration
        autoExtendJob = scope.launch {
            // Master switch: Smart Queue off means no auto-queue.
            if (!smartQueueEngine.isEnabled()) return@launch
            if (generation != radioGeneration) return@launch
            // 1. Library taste pool, Brain-scored for this song.
            // generateBrainBatch with no radio candidates scores
            // the local pool alone (liked + history, exclusions
            // and repeatedly-skipped dropped, deduped against
            // the queue + the current song).
            val local = runCatching {
                smartQueueEngine.generateBrainBatch(
                    current = current,
                    manualQueue = _queue.value,
                    radioCandidates = emptyList(),
                    count = AUTO_EXTEND_BATCH_SIZE,
                )
            }.getOrDefault(emptyList()).map { it.track }
            // 2. YTM radio for this song, topping the batch up.
            var radioTracks: List<Track> = emptyList()
            if (local.size < AUTO_EXTEND_BATCH_SIZE) {
                val page = runCatching {
                    searchRepository.getRadioQueue(current.videoId).getOrNull()
                }.getOrNull()
                if (page != null) {
                    val deduper = RadioQueueDeduper(current).apply {
                        preseed(_queue.value)
                        preseed(local)
                    }
                    radioTracks = deduper.filter(page.tracks)
                        .take(AUTO_EXTEND_BATCH_SIZE - local.size)
                }
            }
            // Merge (library first), drop anything already queued
            // or played this session, cap, shuffle when enabled.
            val batch = QueueOps.autoExtendBatch(
                local = local,
                radio = radioTracks,
                excludeVideoIds =
                    _queue.value.map { it.videoId }.toSet() + sessionPlayedIds,
                batchSize = AUTO_EXTEND_BATCH_SIZE,
                shuffle = _shuffleEnabled.value,
            )
            if (batch.isEmpty()) {
                CrashLog.recordEvent(
                    context, "autoQueue",
                    "empty current=${current.videoId} " +
                        "local=${local.size} radio=${radioTracks.size}",
                )
                return@launch
            }
            // Stale-queue guards: the user must still be on this
            // song, in a manual queue, with room to extend —
            // never land a batch into a queue the user already
            // changed (new queue, Radio tapped, songs queued).
            if (_currentTrack.value?.videoId != current.videoId) return@launch
            if (radioActive || generation != radioGeneration) return@launch
            if (_queue.value.size - _currentIndex.value - 1 > AUTO_EXTEND_THRESHOLD) return@launch
            CrashLog.recordEvent(
                context, "autoQueue",
                "appended=${batch.size} local=${local.size} " +
                    "radio=${radioTracks.size} current=${current.videoId}",
            )
            appendTracksToQueue(batch)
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
        // Smart auto-queue (v1.2): a new queue is a fresh start —
        // a pending extension for the old queue must never land,
        // and the new queue's first track may extend again even
        // when it is the same song.
        autoExtendJob?.cancel()
        autoExtendUsedVideoId = null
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
        // Fix/player-audio — crossfade fade (#136/#139): the volume
        // factor is fade-out × fade-in, recomputed on the poll.
        // Fade-out runs over the last `fadeMs` of the track;
        // fade-in runs for `fadeMs` after a track boundary. When no
        // fade is enabled the factor stays 1.0 and the volume path
        // is untouched. The factor is applied only when it moved,
        // so a steady track never re-sets the volume.
        if (crossfadeActive() && player.isPlaying) {
            val fadeMs = effectiveCrossfadeDurationMs()
            val outFactor = crossfadeOutFactor(position, duration, fadeMs)
            val inFactor = crossfadeFadeInStartMs?.let { start ->
                crossfadeInFactor(System.currentTimeMillis() - start, fadeMs)
            } ?: 1.0f
            if (inFactor >= 1.0f) crossfadeFadeInStartMs = null
            val nextFactor = outFactor * inFactor
            val wasActive = crossfadeActiveNow
            crossfadeActiveNow = nextFactor < 0.999f
            if (kotlin.math.abs(nextFactor - crossfadeVolume) > 0.01f ||
                crossfadeActiveNow != wasActive
            ) {
                crossfadeVolume = nextFactor
                updateEffectiveVolume()
                if (crossfadeActiveNow != wasActive) refreshAutomixDebug()
            }
        } else if (crossfadeVolume != 1.0f) {
            crossfadeVolume = 1.0f
            crossfadeActiveNow = false
            updateEffectiveVolume()
            refreshAutomixDebug()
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

    /** Effective player volume: sleep fade × alarm ramp × focus duck × crossfade fade. */
    private fun updateEffectiveVolume() {
        if (!playerCreated) return
        // USB-DAC pure bit-perfect (Echo #152/#153): the app volume
        // is locked at 100% — no software gain stage at all, fades
        // included. The DAC's own control is the only volume.
        if (usbDacPureActive()) {
            player.volume = 1.0f
            return
        }
        val ramp = alarmRampStartMs?.let { start ->
            val elapsed = System.currentTimeMillis() - start
            if (elapsed >= AlarmScheduler.ALARM_RAMP_SECONDS * 1000L) {
                alarmRampStartMs = null
                1.0f
            } else {
                0.05f + 0.95f * (elapsed.toFloat() / (AlarmScheduler.ALARM_RAMP_SECONDS * 1000L))
            }
        } ?: 1.0f
        player.volume =
            (sleepFadeVolume * ramp * duckFactor * crossfadeVolume).coerceIn(0f, 1.0f)
    }

    /**
     * Restore the saved queue on launch (Slice 2.5, §7.2): the
     * queue + last played track come back in the mini player,
     * paused. Boss order (17 Dec 2026): songs always start from
     * the beginning — the saved position is NOT resumed, play
     * starts this song at 0 like any tap. (Hotfix 2.3: the player
     * itself is already built eagerly at construction; restore
     * only sets app state.)
     */
    private suspend fun restoreQueue() {
        if (!preferencesStore.persistentQueue.first()) return
        val saved = try {
            queuePersistence.load()
        } catch (_: Exception) {
            null
        } ?: return
        if (saved.tracks.isEmpty()) return
        if (_queue.value.isNotEmpty() || _currentTrack.value != null || playGeneration > 0) return
        // Hotfix 2.4 — never index the restored list on trust. The
        // decoder already clamps, but a stale index from any older
        // build must not throw IndexOutOfBoundsException on the Main
        // dispatcher here. Clamp to the last valid track; the saved
        // position is clamped to >= 0 as well.
        val safeIndex = clampRestoredIndex(saved.index, saved.tracks.size)
        _queue.value = saved.tracks
        _currentIndex.value = safeIndex
        _currentTrack.value = saved.tracks[safeIndex]
        // Start from the beginning, never mid-song (boss order).
        _positionMs.value = 0L
        _durationMs.value = (saved.tracks[safeIndex].durationSeconds ?: 0L) * 1000L
        // Fix/player-audio (#143): restore shuffle + repeat when
        // the setting is on (default ON). When it is off, the modes
        // start fresh (OFF) exactly as before.
        if (preferencesStore.rememberShuffleRepeat.first()) {
            val shuffle = preferencesStore.shuffleEnabledState.first()
            val repeat = when (preferencesStore.repeatModeState.first()) {
                "ONE" -> RepeatMode.ONE
                "ALL" -> RepeatMode.ALL
                else -> RepeatMode.OFF
            }
            _shuffleEnabled.value = shuffle
            _repeatMode.value = repeat
            if (playerCreated) {
                runCatching {
                    player.shuffleModeEnabled = shuffle
                    player.repeatMode = repeat.toPlayerRepeatMode()
                }
            }
        }
    }

    /**
     * Fix/player-audio (#142): starting a new queue resets shuffle
     * to OFF unless persistent shuffle is on — the player itself
     * keeps its shuffle flag across setMediaItems, so without this
     * the OFF case would leak shuffle into the new queue.
     */
    private fun resetShuffleForNewQueue() {
        if (persistentShuffleOn) return
        if (!_shuffleEnabled.value) return
        _shuffleEnabled.value = false
        if (playerCreated) runCatching { player.shuffleModeEnabled = false }
    }

    /**
     * Fix/player-audio (#168): when shuffle-playlist-first is on,
     * the tapped track still starts first and the REST of the list
     * is shuffled — the playlist starts shuffled without losing
     * the track the user tapped.
     */
    private fun shufflePlaylistFirstIfEnabled(
        tracks: List<Track>,
        tappedIndex: Int,
    ): Pair<List<Track>, Int> {
        if (!shufflePlaylistFirstOn || tracks.size < 2) return tracks to tappedIndex
        val tapped = tracks[tappedIndex]
        val rest = tracks.filterIndexed { index, _ -> index != tappedIndex }.shuffled()
        return (listOf(tapped) + rest) to 0
    }

    /** Play a single track, replacing the queue. */
    fun playTrack(track: Track) {
        if (track.videoId != _currentTrack.value?.videoId) recordSkipForCurrent()
        resetRadioState()
        resetShuffleForNewQueue()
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
        resetShuffleForNewQueue()
        // Tapped track first in dedupe order so the exact tapped version plays (P-09)
        val dedupedAll = QueueDedupe.dedupeTracks(listOf(tapped) + tracks)
        val deduped = dedupedAll.sortedBy { d -> tracks.indexOfFirst { it.videoId == d.videoId }.let { if (it<0) Int.MAX_VALUE else it } }
        val tappedIndex = deduped.indexOfFirst { it.videoId == tapped.videoId }
            .takeIf { it >= 0 } ?: 0
        // #168 — shuffle the playlist (tapped track stays first).
        val (ordered, newIndex) = shufflePlaylistFirstIfEnabled(deduped, tappedIndex)
        _queue.value = ordered
        _currentIndex.value = newIndex
        _currentTrack.value = ordered[newIndex]
        pruneAiIds()
        playAt(newIndex)
    }

    /**
     * Play device files (fix/features-discovery — Echo §1.4 local
     * media). The files become [Track]s with `local:` videoIds so
     * the queue, mini-player and Now Playing all work unchanged,
     * but their MediaItems carry the `content://` URIs (see
     * [seedMediaItem]) — no stream is resolved, no history row is
     * written (the transition handler counts the play in
     * `local_plays` instead), and the queue is never persisted
     * (a relaunch cannot re-resolve a `local:` id). Radio, Brain
     * injection and Smart Queue advance are all streaming-only and
     * stay off while a local track plays.
     */
    fun playLocalQueue(tracks: List<LocalTrack>, index: Int) {
        if (tracks.isEmpty()) return
        val safeIndex = index.coerceIn(0, tracks.lastIndex)
        val tapped = tracks[safeIndex]
        if (tapped.toTrack().videoId != _currentTrack.value?.videoId) {
            recordSkipForCurrent()
        }
        resetRadioState()
        resetShuffleForNewQueue()
        val deduped = tracks.distinctBy { it.mediaId }
        val newIndex = deduped.indexOfFirst { it.mediaId == tapped.mediaId }
            .takeIf { it >= 0 } ?: 0
        deduped.forEach { localUriById[it.toTrack().videoId] = it.uriString }
        val asTracks = deduped.map { it.toTrack() }
        _queue.value = asTracks
        _currentIndex.value = newIndex
        _currentTrack.value = asTracks[newIndex]
        pruneAiIds()
        playAt(newIndex)
    }

    /** Insert a device file right after the playing track ("Play next"). */
    fun enqueueLocalNext(track: LocalTrack) {
        localUriById[track.toTrack().videoId] = track.uriString
        enqueueNext(track.toTrack())
    }

    /** Append device files to the end of the queue (mixed local + streaming queues work). */
    fun enqueueLocalTracks(tracks: List<LocalTrack>) {
        if (tracks.isEmpty()) return
        val deduped = tracks.distinctBy { it.mediaId }
        deduped.forEach { localUriById[it.toTrack().videoId] = it.uriString }
        enqueueAll(deduped.map { it.toTrack() })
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
        resetShuffleForNewQueue()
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
     * Arm radio for [track] WITHOUT rebuilding the queue
     * (fix/musicflow-arm-radio): the arming half of
     * [playRadioFromSearch], minus its queue rebuild. A finite
     * manual queue (Home/History taps → [playQueue]/[playTrack])
     * calls [resetRadioState] and never arms radio, so
     * [maybePageRadio]/[maybeInjectBrain] and the queue-end
     * chain's layer 1 were dead for it — the reel stopped after
     * its seeded songs. Calling this when Music Flow opens makes
     * the reel endless from the start: the /next page joins as
     * soon as it arrives, and the drain-time paging + Brain
     * injection start working. Never restarts, reorders or
     * replays anything; never touches playback. [excludeVideoIds]
     * (e.g. Music Flow's hide-recent set) is dropped from the
     * first page only — continuation pages were never filtered.
     * No-op when radio is already armed, the id is blank, or the
     * track is a local file.
     */
    fun ensureRadioFor(track: Track, excludeVideoIds: Set<String> = emptySet()) {
        if (track.videoId.isBlank()) return
        if (LocalTrack.isLocalVideoId(track.videoId)) return
        if (radioActive) return
        radioDeduper = RadioQueueDeduper(track)
        radioActive = true
        val generation = radioGeneration
        scope.launch {
            val page = runCatching {
                searchRepository.getRadioQueue(track.videoId).getOrNull()
            }.getOrNull() ?: return@launch
            if (generation != radioGeneration) return@launch
            if (_currentTrack.value?.videoId != track.videoId) return@launch
            val deduper = radioDeduper ?: return@launch
            val fresh = deduper.filter(page.tracks)
                .filter { it.videoId !in excludeVideoIds }
                .take(RADIO_INITIAL_CAP)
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
        persistQueueNow(); schedulePrefetch()
    }

    fun removeQueueItem(index: Int) {
        val queue = _queue.value
        if (index !in queue.indices) return
        val removed = QueueOps.remove(queue, index)
        if (index == _currentIndex.value) {
            recoveryJob?.cancel(); cancelBufferingWatchdog(); playGeneration++
            _currentStream.value = null; _positionMs.value = 0L; _durationMs.value = 0L
        }
        if (removed.isEmpty()) {
            // Fix/audio-focus-auto-resume: nothing left to resume.
            pausedForAudioFocus = false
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
        persistQueueNow(); schedulePrefetch()
    }

    fun clearQueue() {
        recoveryJob?.cancel()
        cancelBufferingWatchdog()
        playGeneration++
        prefetchJob?.cancel()
        resetRadioState()
        // Fix/audio-focus-auto-resume: queue gone, nothing to resume.
        pausedForAudioFocus = false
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
        persistQueueNow(); schedulePrefetch()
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
        persistQueueNow(); schedulePrefetch()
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
        persistQueueNow(); schedulePrefetch()
    }

    /** Re-persist the queue after an edit (best-effort, never throws). Local queues are never persisted. */
    private fun persistQueueNow(positionOverrideMs: Long? = null) {
        val allTracks = _queue.value
        val tracks = allTracks.filterNot { LocalTrack.isLocalVideoId(it.videoId) }
        if (tracks.isEmpty() && allTracks.isNotEmpty()) return
        val index = tracks.indexOfFirst { it.videoId == _currentTrack.value?.videoId }
            .takeIf { it >= 0 } ?: _currentIndex.value.coerceIn(0, maxOf(0, tracks.lastIndex))
        val position = positionOverrideMs ?: if (playerCreated) {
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
        cancelBufferingWatchdog()
        bufferingWatchdogRedriveDoneFor = null
        playGeneration++
        alarmRampStartMs = null
        // Slice 2.5: the A-B loop belongs to one track — it clears
        // on every track change.
        _abLoop.value = AbLoopState()
        // Slice 2.5: per-song EQ + speed for this track.
        equalizerManager.applyForTrack(track.videoId)
        bluetoothAudioWatcher.clearPausedFlag()
        // Fix/audio-focus-auto-resume: a fresh play supersedes
        // any pending focus auto-resume.
        pausedForAudioFocus = false
        // Boss order (17 Dec 2026): every song starts from the
        // beginning — a tap never resumes mid-song.
        val startPosition = 0L
        _positionMs.value = startPosition
        _durationMs.value = 0L
        lastRecordedVideoId = null
        completeRecordedVideoId = null

        scope.launch {
            try {
                // Local queues are never persisted: a relaunch
                // cannot re-resolve a `local:` id, and restoring
                // one would feed the resolver a fake videoId.
                if (_queue.value.none { LocalTrack.isLocalVideoId(it.videoId) }) {
                    queuePersistence.save(_queue.value, index, 0L)
                }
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
        if (LocalTrack.isLocalVideoId(track.videoId)) return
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
        if (LocalTrack.isLocalVideoId(track.videoId)) return
        if (!playerCreated) return
        val position = player.currentPosition.coerceAtLeast(0L)
        if (position <= 0L) return
        val duration = player.duration.takeIf { it > 0 } ?: 0L
        if (duration > 0 && position >= duration) return
        scope.launch {
            runCatching { libraryRepository.recordSkip(track.videoId, position, duration) }
        }
    }

    /**
     * The video (Video tab / Wave) currently owning the sound, if
     * any. Set by the UI when a video binds, cleared when it unbinds
     * (tab left, reel left, audio fallback). While set, a play/pause
     * command must go to the VIDEO, never to the service audio —
     * otherwise the shade's play button (the session talks to this
     * ExoPlayer directly, bypassing this class) and the in-app play
     * buttons restart the service audio on top of the video (double
     * audio, 2 Dec 2026).
     */
    @Volatile
    private var videoSoundOwnerId: String? = null
    private var videoToggleHandler: (() -> Unit)? = null

    fun setVideoSoundOwner(videoId: String?, onToggleVideo: (() -> Unit)? = null) {
        videoSoundOwnerId = videoId
        videoToggleHandler = onToggleVideo
    }

    /**
     * A play/pause command while a video owns the sound: toggle the
     * video instead of starting the service audio. Returns true when
     * a video owned the sound — the caller must not also touch the
     * service player.
     */
    fun handleVideoOwnedPlayPause(): Boolean {
        if (videoSoundOwnerId == null) return false
        videoToggleHandler?.invoke()
        return true
    }

    fun togglePlayPause() {
        if (handleVideoOwnedPlayPause()) return
        if (player.playbackState == Player.STATE_IDLE && _queue.value.isNotEmpty()) {
            playAt(_currentIndex.value)
            return
        }
        if (player.isPlaying) pause() else player.play()
    }

    /** Pause if playing. Also persists the position (queue resume, §7.2). */
    fun pause() {
        if (!playerCreated) return
        // Fix/audio-focus-auto-resume: a user pause cancels the
        // pending focus auto-resume — the user stopped it on
        // purpose, so a later focus gain must not restart it.
        pausedForAudioFocus = false
        if (player.isPlaying) {
            // Fix/player-audio (#138): the gapless-off gap resume
            // must not override a real user pause — stamp it.
            userPausedAtMs = System.currentTimeMillis()
            player.pause()
            val position = player.currentPosition.coerceAtLeast(0L)
            scope.launch {
                try {
                    queuePersistence.savePosition(position)
                } catch (_: Exception) {
                }
            }
        } else {
            // A track still resolving/buffering is not isPlaying
            // yet, so the pause above is a no-op — but playWhenReady
            // is still true, so the audio starts on its own the
            // moment it is ready, while a video owns the sound
            // (double audio, 2 Dec 2026). Clear the intent and stamp
            // it like a real pause, so the gap resume cannot restart
            // it either.
            userPausedAtMs = System.currentTimeMillis()
            player.playWhenReady = false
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
            val index = clampRestoredIndex(saved?.index ?: _currentIndex.value, tracks.size)
            _queue.value = tracks
            _currentIndex.value = index
            _currentTrack.value = tracks[index]
            alarmRampStartMs = System.currentTimeMillis()
            sleepFadeVolume = 1.0f
            updateEffectiveVolume()
            playAt(index)
            alarmRampStartMs = System.currentTimeMillis()
            updateEffectiveVolume()
        }
    }

    fun seekTo(ms: Long) {
        if (!playerCreated) return
        val duration = player.duration
        val target = if (duration > 1000) ms.coerceIn(0L, duration - 1000) else ms.coerceAtLeast(0L)
        player.seekTo(target)
        _positionMs.value = target
    }

    /**
     * Fix/player-audio (#159/#160): seek 10 s back (−1) or forward
     * (+1). With add-up seek on, quick repeated taps in one
     * direction keep adding to the same pending target (three
     * quick +10 s taps jump 30 s); otherwise each tap seeks 10 s
     * from the current position.
     */
    fun seekBy10(direction: Int) {
        if (!playerCreated || direction == 0) return
        val now = System.currentTimeMillis()
        val target = if (seekAddUpOn) {
            seekAddUp.target(_positionMs.value, direction, now)
        } else {
            (runCatching { player.currentPosition }.getOrDefault(_positionMs.value)) + (if (direction > 0) 10_000L else -10_000L)
        }
        seekTo(target)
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
        if (_queue.value.isEmpty()) return
        if (!playlistFed) { val n = (_currentIndex.value + 1).coerceAtMost(_queue.value.lastIndex); playAt(n); return }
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
        if (_queue.value.isEmpty()) return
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
        if (_queue.value.isEmpty()) return
        if (!playlistFed) { playAt((_currentIndex.value - 1).coerceAtLeast(0)); return }
        recoveryJob?.cancel()
        playGeneration++
        runCatching { player.seekToPreviousMediaItem() }
        runCatching { player.play() }
    }

    /**
     * Hotfix 2.3 — shuffle is the PLAYER's own mode now (Echo §3.1),
     * not app-level random-next. The player owns the shuffle order.
     *
     * Fix/player-audio (#143): the flag is persisted so a restart
     * restores it when "remember shuffle & repeat" is on.
     */
    fun toggleShuffle() {
        _shuffleEnabled.value = !_shuffleEnabled.value
        if (playerCreated) {
            runCatching { player.shuffleModeEnabled = _shuffleEnabled.value }
        }
        val enabled = _shuffleEnabled.value
        scope.launch {
            runCatching { preferencesStore.setShuffleEnabledState(enabled) }
        }
    }

    /**
     * Hotfix 2.3 — repeat is the PLAYER's own mode (Echo §3.1).
     *
     * Fix/player-audio (#143): the mode is persisted so a restart
     * restores it when "remember shuffle & repeat" is on.
     */
    fun cycleRepeatMode() {
        _repeatMode.value = _repeatMode.value.next()
        if (playerCreated) {
            runCatching { player.repeatMode = _repeatMode.value.toPlayerRepeatMode() }
        }
        val mode = _repeatMode.value.name
        scope.launch {
            runCatching { preferencesStore.setRepeatModeState(mode) }
        }
    }

    /**
     * Fix/player-audio (#170): stop music when the app is swiped
     * away from recents. Called from [PlaybackService.onTaskRemoved]
     * only when the setting is on — with it off, playback keeps
     * going in the background.
     */
    fun stopPlaybackOnTaskClear() {
        gaplessGapJob?.cancel()
        recoveryJob?.cancel()
        // Keep the saved queue on the last played song so reopening
        // shows it in the mini player (from the beginning).
        persistQueueNow(0L)
        // Fix/audio-focus-auto-resume: task gone, nothing to resume.
        pausedForAudioFocus = false
        if (playerCreated) {
            runCatching { player.pause() }
            runCatching { player.stop() }
        }
        _isPlaying.value = false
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
        cancelBufferingWatchdog()
        prefetchJob?.cancel()
        gaplessGapJob?.cancel()
        resetRadioState()
        shakeDetector.stop()
        bluetoothAudioWatcher.stop()
        muteWatcher.stop()
        usbDacWatcher.stop()
        runCatching { context.unregisterReceiver(carModeReceiver) }
        equalizerManager.release()
        focusSoundPlayer.release()
        audioFocusRequest?.let { request ->
            runCatching { audioManager?.abandonAudioFocusRequest(request) }
        }
        audioFocusRequest = null
        mediaControllerFuture?.let { MediaController.releaseFuture(it) }
        mediaControllerFuture = null
        mediaSessionGate.onSessionReleased()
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

        /** Smart auto-queue (v1.2): extend when this many songs remain after the current track. */
        const val AUTO_EXTEND_THRESHOLD = 2

        /** Smart auto-queue (v1.2): tracks appended per extension. */
        const val AUTO_EXTEND_BATCH_SIZE = 5

        /** Smart auto-queue (v1.2): session played-set cap — oldest ids drop off past this. */
        const val SESSION_PLAYED_CAP = 500

        /** v1.2 prefetch — how many upcoming tracks get their first bytes cached (URLs resolve for more). */
        const val BYTE_PREFETCH_ITEMS = 5

        /**
         * Buffering watchdog (Dec 2026, playback-stall fix): how
         * long a track may sit in STATE_BUFFERING before the
         * watchdog logs the stall and forces one fresh re-resolve
         * (a second expiry surfaces the honest error). Same shape
         * as the Video tab's 10 s load timeout — the audio player
         * never had one.
         */
        const val BUFFERING_WATCHDOG_MS = 20_000L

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

        /**
         * Fix/audio-focus-auto-resume (10 Dec 2026): pure decision
         * for resuming after a transient focus loss. Pure function
         * so unit tests can pin every guard: resume only when the
         * player still holds the paused item (queue present,
         * playlist fed, not idle, has a current item) and is not
         * already playing. A missing item means the user stopped
         * or cleared playback while focus was away.
         */
        internal fun shouldAutoResumeAfterFocusGain(
            hasQueue: Boolean,
            playlistFed: Boolean,
            playbackStateIdle: Boolean,
            hasCurrentMediaItem: Boolean,
            isPlaying: Boolean,
        ): Boolean =
            hasQueue && playlistFed && !playbackStateIdle &&
                hasCurrentMediaItem && !isPlaying
    }
}

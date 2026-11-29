package com.mozammil.octave.domain.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.mozammil.octave.data.cache.DownloadFileNames
import com.mozammil.octave.data.cache.OctaveCache
import com.mozammil.octave.data.cache.OctaveDataSourceFactory
import com.mozammil.octave.data.innertube.ArtworkUrls
import com.mozammil.octave.data.innertube.ResolvedStream
import com.mozammil.octave.data.innertube.SearchRepository
import com.mozammil.octave.data.innertube.StreamFormat
import com.mozammil.octave.data.local.PreferencesStore
import com.mozammil.octave.data.repository.DownloadsRepository
import com.mozammil.octave.data.repository.LibraryRepository
import com.mozammil.octave.diagnostics.CrashLog
import com.mozammil.octave.domain.downloads.DownloadManager
import com.mozammil.octave.domain.downloads.NetworkStatus
import com.mozammil.octave.model.Track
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
 * Owns the single Media3 ExoPlayer instance for Octave.
 *
 * The player is created lazily on first use. Stream URLs are resolved
 * on demand through [SearchRepository] (InnerTube), one track at a time,
 * so a failed resolution never leaves the player in a stuck state and
 * never crashes the app — the failure surfaces on [error] instead.
 *
 * The foreground [PlaybackService] uses [player] for its MediaSession
 * but never releases it; this class owns the player's lifecycle.
 *
 * Shuffle/repeat (Slice 2.1b) live here, at the queue level — not on
 * ExoPlayer's own shuffle/repeat modes, which only shuffle a playlist
 * of media items, and this player is fed one media item at a time.
 *
 * Slice 2.5 additions (ARCHITECTURE.md §7.2): the EQ is attached to
 * the player's audio session ([EqualizerManager]); the sleep timer
 * ([SleepTimer]) pauses with a fade; the A-B loop is checked on the
 * position poll; the queue + position persist ([QueuePersistence])
 * and resume paused on relaunch; stream failures retry with
 * backoff (re-resolve once per attempt, resume at the same
 * position); the next track's stream is prefetched while the
 * current one plays, so the inter-track gap is the resolve latency
 * no longer (near-gapless — true sample-accurate gapless would need
 * feeding a playlist to ExoPlayer instead of one item at a time,
 * a bigger refactor than this slice); skip-silence / spatial /
 * night-mode run as own-code Media3 AudioProcessors, all default
 * OFF so the chain is byte-identical to the pre-2.5 path until the
 * user turns a feature on.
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

    // --- Slice 2.5 state -------------------------------------------------

    private val _abLoop = MutableStateFlow(AbLoopState())
    /** A-B loop points; empty when no loop is set. Clears on track change. */
    val abLoop: StateFlow<AbLoopState> = _abLoop.asStateFlow()

    /** The sleep timer — the UI reads its state, PlayerManager owns its callbacks. */
    val sleepTimerState: StateFlow<SleepTimerState> get() = sleepTimer.state

    /** Own-code DSP processors (all default OFF — see AudioProcessors.kt). */
    private val silenceProcessor = SilenceSkipAudioProcessor()
    private val widenerProcessor = StereoWidenerAudioProcessor()
    private val nightModeProcessor = NightModeAudioProcessor()

    /** Prefetched stream for the next in-order track (gapless, §7.2). */
    private var prefetchVideoId: String? = null
    private var prefetchCache: ResolvedStream? = null

    /** Retry-with-backoff state (§7.2): attempts for the current track. */
    private var retryAttempts = 0
    private var retryJob: Job? = null
    /** Bumped on every playAt — a retry only fires for the track it was started for. */
    private var playGeneration = 0

    /** Position the queue was restored at (resume on relaunch, §7.2). */
    private var pendingResumePositionMs: Long = 0L

    /** Sleep-timer fade multiplier (1.0 = full volume). */
    private var sleepFadeVolume: Float = 1.0f

    /** Alarm ramp start (epoch ms); null when no ramp is running. */
    private var alarmRampStartMs: Long? = null

    private var lastQueuePositionSaveMs: Long = 0L

    /** Hotfix 2.2: the position poll logs its first failure only. */
    private var pollErrorLogged = false

    @Volatile
    private var playerCreated = false

    /**
     * Slice 2.3d — eager MediaSession (ARCHITECTURE.md §7.1/§7.2).
     *
     * The system Quick Settings tile / lock screen only show a track
     * when an *active* MediaSession exists. [PlaybackService] builds
     * its session lazily in `onGetSession`, which only runs when a
     * controller connects — and nothing in the app ever connected one,
     * so during normal playback there was no session at all and the
     * QS tile said "Not playing" while a song played.
     *
     * Fix: the first time playback starts, PlayerManager connects its
     * own MediaController to the service. That connection triggers
     * `onGetSession`, the session registers with the system, and
     * Media3 posts the media notification while the player plays.
     * The controller is kept for the app lifetime (the tile keeps
     * showing the paused track with working controls) and released
     * only in [release]. [MediaSessionGate] makes the connect
     * exactly-once; a failed build resets the gate so a later play
     * retries. The UI keeps driving PlayerManager directly — the
     * controller exists only to make the session real for the system.
     * If the connection fails, playback is unaffected.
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
            mediaControllerFuture =
                MediaController.Builder(context, token).buildAsync()
        } catch (_: Throwable) {
            // Session visibility is a nicety; playback must never
            // fail because the controller could not connect.
            mediaSessionGate.onSessionReleased()
        }
    }

    /**
     * DataSource factory that sends the resolving client's
     * User-Agent (Slice 2.1c, §6.1). ExoPlayer creates a fresh
     * DataSource per stream load, so the factory reads the current
     * UA at creation time — [playAt] sets it just before the media
     * item is set. A mismatched UA risks a 403 from the stream host.
     */
    private class ResolvingClientDataSourceFactory : DataSource.Factory {
        @Volatile
        var userAgent: String = "Octave/1.0 (Android)"

        override fun createDataSource(): DataSource =
            DefaultHttpDataSource.Factory().setUserAgent(userAgent).createDataSource()
    }

    private val streamDataSourceFactory = ResolvingClientDataSourceFactory()

    /**
     * The single shared ExoPlayer. Created lazily on first access.
     *
     * Interruptions (ARCHITECTURE.md §7.2, Slice 2.1c):
     * `setHandleAudioBecomingNoisy(true)` pauses on headphone
     * unplug; audio attributes with `handleAudioFocus = true` let
     * ExoPlayer duck (lower volume) on transient focus loss instead
     * of pausing, and pause on permanent loss.
     *
     * Slice 2.3: streams flow through [OctaveDataSourceFactory] —
     * local files play straight from disk, HTTP streams through the
     * one LRU stream cache (keyed videoId+itag).
     */
    val player: ExoPlayer by lazy {
        // Hotfix 2.1: the custom DSP sink must never take playback
        // down with it. If the player cannot be built with the DSP
        // renderers factory — sink construction, renderer creation,
        // anything on this device — fall back to a stock player with
        // no processors at all. Only a failure inside stock Media3
        // itself can still throw here.
        val built = try {
            buildExoPlayer(
                // Slice 2.5: own-code DSP in the audio sink (see
                // OctaveRenderersFactory) — skip-silence, stereo
                // widening, night-mode compressor. Every processor
                // reports inactive while its feature is off, so
                // ExoPlayer bypasses them and playback is byte-identical
                // to the pre-2.5 path.
                OctaveRenderersFactory(
                    context,
                    arrayOf(silenceProcessor, widenerProcessor, nightModeProcessor),
                ),
            )
        } catch (_: Throwable) {
            buildExoPlayer(null)
        }
        built.apply {
            addListener(playerListener)
            playerCreated = true
        }
    }

    /**
     * One ExoPlayer build. A null [renderersFactory] means stock
     * Media3 renderers — no DSP in the audio sink (the Hotfix 2.1
     * fallback when the custom factory cannot build a player).
     */
    private fun buildExoPlayer(renderersFactory: RenderersFactory?): ExoPlayer {
        val builder = if (renderersFactory != null) {
            ExoPlayer.Builder(context, renderersFactory)
        } else {
            ExoPlayer.Builder(context)
        }
        return builder
            .setHandleAudioBecomingNoisy(true)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus= */ true,
            )
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(
                    OctaveDataSourceFactory(octaveCache, streamDataSourceFactory),
                ),
            )
            .build()
    }

    /**
     * Hotfix 2.1 — the guarded tail shared by [playResolved] and
     * [playLocalFile]: set the item, prepare, apply speed, seek,
     * play. A failure here (player construction, sink, renderer)
     * surfaces on [error] instead of escaping into the calling
     * coroutine and killing the process — an uncaught throw in a
     * [scope].launch is a process death, and this is the first-play
     * path, so it is exactly where a device-specific init failure
     * lands. Returns false when playback could not start.
     *
     * Hotfix 2.2 — a [CancellationException] is rethrown, never
     * converted into an error: a cancelled job was superseded (a
     * newer play, a skip), not failed. Any other failure is logged
     * to the Diagnostics crash log with the track + stream detail
     * and shown in human words — never a raw exception message.
     */
    private fun startMediaItem(
        mediaItem: MediaItem,
        startPositionMs: Long,
        autoplay: Boolean,
    ): Boolean {
        return try {
            player.setMediaItem(mediaItem)
            player.prepare()
            player.setPlaybackParameters(
                PlaybackParameters(equalizerManager.speed.value, 1.0f),
            )
            if (startPositionMs > 0L) {
                player.seekTo(startPositionMs)
                _positionMs.value = startPositionMs
            }
            if (autoplay) {
                player.play()
                prefetchNext()
            } else {
                _isPlaying.value = false
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            logPlaybackFailure(
                "startMediaItem",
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
                // Slice 2.3d: the first transition to playing makes the
                // MediaSession real for the system (QS tile, lock screen,
                // notification). Idempotent — the gate connects once.
                if (isPlaying) ensureMediaSession()
            } catch (e: Throwable) {
                logPlaybackFailure("listener:onIsPlayingChanged", "isPlaying=$isPlaying", e)
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            try {
                onMediaItemTransitionInner(mediaItem)
            } catch (e: Throwable) {
                logPlaybackFailure(
                    "listener:onMediaItemTransition",
                    "mediaId=${mediaItem?.mediaId}",
                    e,
                )
            }
        }

        private fun onMediaItemTransitionInner(mediaItem: MediaItem?) {
            if (mediaItem == null) return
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
                // A track is playing again — the retry budget resets.
                retryAttempts = 0
            }
            if (playbackState == Player.STATE_ENDED) {
                _isPlaying.value = false
                // Slice 2.2: a finished track counts as completed
                // (history + COMPLETE ai_event). Never breaks playback.
                _currentTrack.value?.let { track ->
                    scope.launch {
                        runCatching { libraryRepository.recordComplete(track.videoId) }
                        // Slice 2.3: auto-promote — a track finished
                        // 3+ times becomes a download on Wi-Fi when
                        // smart downloads is on. Fire-and-forget.
                        runCatching { downloadManager.maybeAutoPromote(track) }
                    }
                }
                // Slice 2.5: end-of-track sleep timer — pause here
                // instead of advancing the queue.
                if (sleepTimer.onTrackEnded()) return
                // Slice 2.1b: the queue advances on its own — repeat
                // ONE replays the track, shuffle picks a random next
                // track, otherwise the next track plays (wrapping to
                // the start when repeat is ALL).
                advanceAfterTrackEnd()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            try {
                onPlayerErrorInner(error)
            } catch (e: Throwable) {
                logPlaybackFailure("listener:onPlayerError", "errorCode=${error.errorCode}", e)
                _error.value = PlaybackErrors.START_FAILED_MESSAGE
                _isPlaying.value = false
            }
        }

        private fun onPlayerErrorInner(error: PlaybackException) {
            // Hotfix 2.2 — a renderer failure (decoder / audio-track
            // init) is deterministic for this device + format:
            // retrying the same stream three times just shows
            // "retrying…" and fails the same way, so it surfaces
            // immediately in human words and is logged with the
            // itag + error code. Network / source errors keep the
            // retry-with-backoff below.
            val track = _currentTrack.value
            if (PlaybackErrors.isRendererError(error.errorCode)) {
                logPlaybackFailure(
                    "playerError:renderer",
                    "track=${track?.videoId} ${streamDetail()} " +
                        "errorCode=${error.errorCode}",
                    error,
                )
                _error.value = PlaybackErrors.humanMessageForPlayerError(error)
                _isPlaying.value = false
                return
            }
            // Slice 2.5: retry with backoff. A stream failure
            // (expired URL, 403/410 mid-playback, throttled source)
            // re-resolves the track and resumes at the same position
            // — up to 3 attempts at 1 s / 2 s / 4 s. The generation
            // guard means a retry never fires for a track the user
            // already skipped away from. After the budget is spent
            // the error surfaces exactly as before.
            val generation = playGeneration
            if (track != null && retryAttempts < MAX_RETRY_ATTEMPTS) {
                retryAttempts++
                val backoffMs = RETRY_BASE_MS shl (retryAttempts - 1)
                val position = if (playerCreated) {
                    player.currentPosition.coerceAtLeast(0L)
                } else {
                    0L
                }
                _error.value = PlaybackErrors.RETRYING_MESSAGE
                retryJob?.cancel()
                retryJob = scope.launch {
                    delay(backoffMs)
                    if (playGeneration != generation) return@launch
                    prefetchVideoId = null
                    prefetchCache = null
                    try {
                        playResolved(track, position, autoplay = true)
                    } catch (_: CancellationException) {
                        // Superseded by a newer play (playAt cancels
                        // this job): a cancelled retry is not an
                        // error and must never surface as one.
                    }
                }
                return
            }
            logPlaybackFailure(
                "playerError:exhausted",
                "track=${track?.videoId} ${streamDetail()} " +
                    "errorCode=${error.errorCode} attempts=$retryAttempts",
                error,
            )
            _error.value = PlaybackErrors.humanMessageForPlayerError(error)
            _isPlaying.value = false
        }
    }

    companion object {
        private const val MAX_RETRY_ATTEMPTS = 3
        private const val RETRY_BASE_MS = 1000L
    }

    init {
        // Poll position/duration every 500 ms while the app is alive.
        // Guarded by playerCreated so polling never forces player creation.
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
                    player.setPlaybackParameters(PlaybackParameters(speed, 1.0f))
                }
            }
        }
        scope.launch {
            equalizerManager.nightMode.collect { enabled ->
                nightModeProcessor.enabled = enabled
            }
        }
        scope.launch {
            combine(
                preferencesStore.skipSilence,
                preferencesStore.skipSilenceMode,
            ) { enabled, mode -> enabled to mode }.collect { (enabled, mode) ->
                silenceProcessor.mode = when {
                    !enabled -> SkipSilenceMode.OFF
                    mode == "instant" -> SkipSilenceMode.INSTANT
                    else -> SkipSilenceMode.FADE
                }
            }
        }
        scope.launch {
            combine(
                preferencesStore.spatialAudio,
                preferencesStore.spatialWidth,
            ) { enabled, width -> enabled to width }.collect { (enabled, width) ->
                widenerProcessor.enabled = enabled
                widenerProcessor.width = (width / 100f).coerceIn(0f, 1f)
            }
        }
        // Slice 2.5 — restore the saved queue + position on launch
        // (paused; the user taps play to resume).
        scope.launch { restoreQueue() }
    }

    /** One position-poll tick (extracted so the loop can guard it). */
    private fun pollOnce() {
        if (!playerCreated) return
        val position = player.currentPosition.coerceAtLeast(0L)
        _positionMs.value = position
        val duration = player.duration
        _durationMs.value = if (duration > 0) duration else 0L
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

    /** Effective player volume: sleep fade × alarm ramp. */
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
        player.volume = (sleepFadeVolume * ramp).coerceIn(0f, 1.0f)
    }

    /**
     * Restore the saved queue on launch (Slice 2.5, §7.2). The queue
     * + current track + position are restored, paused — the player
     * itself is NOT created here, so launch stays light; the first
     * play resumes at [pendingResumePositionMs].
     */
    private suspend fun restoreQueue() {
        if (!preferencesStore.persistentQueue.first()) return
        val saved = try {
            queuePersistence.load()
        } catch (_: Exception) {
            null
        } ?: return
        if (saved.tracks.isEmpty()) return
        _queue.value = saved.tracks
        _currentIndex.value = saved.index
        _currentTrack.value = saved.tracks[saved.index]
        pendingResumePositionMs = saved.positionMs
        _positionMs.value = saved.positionMs
        _durationMs.value = (saved.tracks[saved.index].durationSeconds ?: 0L) * 1000L
    }

    /** Play a single track, replacing the queue. */
    fun playTrack(track: Track) {
        if (track.videoId != _currentTrack.value?.videoId) recordSkipForCurrent()
        _queue.value = listOf(track)
        _currentIndex.value = 0
        _currentTrack.value = track
        playAt(0)
    }

    /** Play [tracks] starting at [index]. */
    fun playQueue(tracks: List<Track>, index: Int) {
        if (tracks.isEmpty()) return
        val safeIndex = index.coerceIn(0, tracks.lastIndex)
        if (tracks[safeIndex].videoId != _currentTrack.value?.videoId) {
            recordSkipForCurrent()
        }
        _queue.value = tracks
        _currentIndex.value = safeIndex
        _currentTrack.value = tracks[safeIndex]
        playAt(safeIndex)
    }

    /**
     * Hotfix 2.2 — Echo-parity queue editing (QueueSheet): drag to
     * reorder, remove any item, clear the whole queue. The current
     * index follows the playing track ([QueueOps]); removing the
     * playing track jumps to the track now at that position, and
     * removing the last track stops the player. The edited queue is
     * re-persisted so a relaunch resumes it.
     */
    fun moveQueueItem(from: Int, to: Int) {
        val queue = _queue.value
        val moved = QueueOps.move(queue, from, to)
        if (moved === queue) return
        _queue.value = moved
        _currentIndex.value = QueueOps.currentIndexAfterMove(_currentIndex.value, from, to)
        persistQueueNow()
    }

    fun removeQueueItem(index: Int) {
        val queue = _queue.value
        if (index !in queue.indices) return
        val wasCurrent = index == _currentIndex.value
        val removed = QueueOps.remove(queue, index)
        if (removed.isEmpty()) {
            retryJob?.cancel()
            playGeneration++
            if (playerCreated) player.stop()
            _queue.value = emptyList()
            _currentIndex.value = 0
            _currentTrack.value = null
            _currentStream.value = null
            _isPlaying.value = false
            _error.value = null
            persistQueueNow()
            return
        }
        _queue.value = removed
        _currentIndex.value =
            QueueOps.currentIndexAfterRemove(_currentIndex.value, index, removed.size)
        if (wasCurrent) {
            playAt(_currentIndex.value)
        } else {
            _currentTrack.value = removed[_currentIndex.value]
            persistQueueNow()
        }
    }

    fun clearQueue() {
        retryJob?.cancel()
        playGeneration++
        prefetchVideoId = null
        prefetchCache = null
        if (playerCreated) player.stop()
        _queue.value = emptyList()
        _currentIndex.value = 0
        _currentTrack.value = null
        _currentStream.value = null
        _isPlaying.value = false
        _error.value = null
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
     * Resolve the stream URL for the queued track at [index] and play it.
     * On failure the error is exposed on [error], playback state stays
     * idle (never a stuck loading spinner), and nothing throws.
     *
     * Slice 2.1c: resolution keeps the winning format + client
     * ([ResolvedStream]) — the stream's User-Agent is set on the
     * DataSource factory before the media item is set, and the
     * format is published on [currentStream] for Now Playing.
     *
     * Slice 2.3 — the offline rule (§7.1): a local file for the track
     * is always preferred; never resolve a URL for a downloaded
     * track. With no network and no download, the error says so
     * plainly ("You're offline — this song isn't downloaded") instead
     * of a generic load failure. Streamed items carry a custom cache
     * key of `videoId:itag` so the LRU stream cache never confuses
     * one format's bytes for another's.
     */
    private fun playAt(index: Int) {
        val tracks = _queue.value
        if (index !in tracks.indices) return
        val track = tracks[index]
        _currentIndex.value = index
        _currentTrack.value = track
        _error.value = null
        _currentStream.value = null
        retryJob?.cancel()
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

        scope.launch {
            try {
                queuePersistence.save(_queue.value, index, 0L)
            } catch (_: Exception) {
            }
            try {
                playResolved(track, startPosition, autoplay = true)
            } catch (e: CancellationException) {
                // Hotfix 2.2 — THE Mode 1 fix, part 2 of 2: a
                // cancelled play job must stay cancelled. The 2.1
                // backstop caught Throwable here and set "Playback
                // failed", which both masked the supersede AND
                // (together with the resolve catch below) let a
                // cancellation surface as an error. Rethrowing is
                // safe: the child just dies silently under the
                // SupervisorJob, no crash, no error state.
                throw e
            } catch (e: Throwable) {
                // Hotfix 2.1 backstop: nothing in the first-play path
                // may escape this coroutine uncaught — that is a
                // process death, not an error state.
                logPlaybackFailure(
                    "playAt",
                    "track=${track.videoId} ${streamDetail()}",
                    e,
                )
                _error.value = PlaybackErrors.humanMessage(e)
                    ?: PlaybackErrors.START_FAILED_MESSAGE
                _isPlaying.value = false
            }
        }
    }

    /**
     * Resolve the stream for [track] and play it, starting at
     * [startPositionMs] when > 0. Shared by [playAt] (fresh play),
     * the retry path (same position after a failure) and the
     * alarm. [autoplay] = false prepares paused (used by the
     * alarm path only when it needs a silent prepare — the alarm
     * itself plays).
     *
     * Slice 2.1c: resolution keeps the winning format + client
     * ([ResolvedStream]) — the stream's User-Agent is set on the
     * DataSource factory before the media item is set, and the
     * format is published on [currentStream] for Now Playing.
     *
     * Slice 2.3 — the offline rule (§7.1): a local file for the track
     * is always preferred; never resolve a URL for a downloaded
     * track. With no network and no download, the error says so
     * plainly ("You're offline — this song isn't downloaded") instead
     * of a generic load failure. Streamed items carry a custom cache
     * key of `videoId:itag` so the LRU stream cache never confuses
     * one format's bytes for another's.
     *
     * Slice 2.5 — gapless prefetch: a stream resolved while the
     * previous track played is used here instead of resolving again.
     */
    private suspend fun playResolved(
        track: Track,
        startPositionMs: Long,
        autoplay: Boolean,
    ) {
        _error.value = null
        // Offline rule: downloaded file first, no resolve at all.
        val local = withContext(Dispatchers.IO) {
            runCatching { downloadsRepository.localDownloadFor(track.videoId) }
                .getOrNull()
        }
        if (local?.file != null) {
            playLocalFile(track, local, startPositionMs, autoplay)
            return
        }

        // Honest offline state: no network and nothing downloaded.
        if (!networkStatus.isOnline()) {
            _error.value = "You're offline — this song isn't downloaded"
            _isPlaying.value = false
            return
        }

        val prefetched = if (prefetchVideoId == track.videoId) prefetchCache else null
        prefetchVideoId = null
        prefetchCache = null
        val resolved = prefetched ?: try {
            withContext(Dispatchers.IO) {
                searchRepository.getResolvedStream(track.videoId)
            }.getOrNull()
        } catch (e: CancellationException) {
            // Hotfix 2.2 — THE Mode 1 fix, part 1 of 2: this catch
            // used to be `catch (e: Exception)`, which swallowed
            // the CancellationException thrown when this job is
            // cancelled mid-resolve (a later playAt cancels the
            // in-flight retry via `retryJob?.cancel()`) and set
            // `_error` to its raw message — the literal
            // "StandaloneCoroutine was cancelled" in the screenshot.
            // A cancelled job dies silently here; the newer play
            // owns the error state now.
            throw e
        } catch (e: Exception) {
            logPlaybackFailure("resolve", "track=${track.videoId}", e)
            _error.value = PlaybackErrors.humanMessage(e)
                ?: PlaybackErrors.LOAD_FAILED_MESSAGE
            _isPlaying.value = false
            return
        }

        if (resolved == null || resolved.url.isBlank()) {
            logPlaybackFailure(
                "resolve:empty",
                "track=${track.videoId} resolved=${resolved != null}",
                null,
            )
            _error.value = PlaybackErrors.LOAD_FAILED_MESSAGE
            _isPlaying.value = false
            return
        }

        // The DataSource reads this UA when it is created for
        // this stream — set it before setMediaItem.
        if (resolved.userAgent.isNotBlank()) {
            streamDataSourceFactory.userAgent = resolved.userAgent
        }
        _currentStream.value = resolved

        val mediaItem = MediaItem.Builder()
            .setMediaId(track.videoId)
            .setUri(resolved.url)
            // Stream-cache key: videoId + itag (§7.3).
            .setCustomCacheKey("${track.videoId}:${resolved.format.itag}")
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

        if (autoplay) recordPlayAsync(track)

        startMediaItem(mediaItem, startPositionMs, autoplay)
    }

    /**
     * Slice 2.5 — gapless prefetch: while the current track plays,
     * resolve the next in-order track's stream so the next playAt
     * starts instantly instead of paying the resolve latency. Only
     * the immediate next track, only in-order (shuffle picks a
     * random next, so prefetching would usually guess wrong).
     * A prefetch failure is silent — the next playAt just resolves
     * normally.
     */
    private fun prefetchNext() {
        if (_shuffleEnabled.value) return
        val nextIndex = _currentIndex.value + 1
        val tracks = _queue.value
        if (nextIndex !in tracks.indices) return
        val next = tracks[nextIndex]
        if (prefetchVideoId == next.videoId) return
        scope.launch {
            val resolved = try {
                withContext(Dispatchers.IO) {
                    searchRepository.getResolvedStream(next.videoId)
                }.getOrNull()
            } catch (_: Exception) {
                null
            }
            if (resolved != null && resolved.url.isNotBlank()) {
                prefetchVideoId = next.videoId
                prefetchCache = resolved
            }
        }
    }

    /**
     * Play a downloaded file, straight from disk. The codec line in
     * Now Playing still shows the real format: the itag is stored
     * with the download, and the average bitrate is the file size
     * over its duration — the honest number for this exact file.
     */
    private fun playLocalFile(
        track: Track,
        local: com.mozammil.octave.model.DownloadItem,
        startPositionMs: Long = 0L,
        autoplay: Boolean = true,
    ) {
        val file = local.file ?: return
        val durationSeconds = track.durationSeconds ?: 0L
        val bitrate = if (durationSeconds > 0) {
            file.length() * 8 / durationSeconds
        } else {
            0L
        }
        _currentStream.value = ResolvedStream(
            url = Uri.fromFile(file).toString(),
            format = StreamFormat(
                itag = local.itag,
                mimeType = DownloadFileNames.mimeTypeForItag(local.itag),
                bitrate = bitrate,
                url = Uri.fromFile(file).toString(),
            ),
            clientName = "Downloaded",
            userAgent = "",
        )
        val mediaItem = MediaItem.Builder()
            .setMediaId(track.videoId)
            .setUri(Uri.fromFile(file))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    // Slice 2.3d: hi-res artwork in the session
                    // metadata (QS tile / lock screen), same as streams.
                    .setArtworkUri(
                        ArtworkUrls.highResArtworkUrl(
                            track.thumbnailUrl,
                            track.videoId,
                        )?.let(Uri::parse),
                    )
                    .build(),
            )
            .build()

        if (autoplay) recordPlayAsync(track)

        startMediaItem(mediaItem, startPositionMs, autoplay)
    }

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
        if (!playerCreated) {
            // Nothing has ever played; start the current queue if there is one.
            if (_queue.value.isNotEmpty()) playAt(_currentIndex.value)
            return
        }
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

    fun next() {
        val queueSize = _queue.value.size
        if (queueSize == 0) return
        if (_shuffleEnabled.value && queueSize > 1) {
            // Random next track, never the one just played.
            recordSkipForCurrent()
            val others = (0 until queueSize).filter { it != _currentIndex.value }
            playAt(others.random())
            return
        }
        val nextIndex = _currentIndex.value + 1
        if (nextIndex < queueSize) {
            recordSkipForCurrent()
            playAt(nextIndex)
        } else if (_repeatMode.value == RepeatMode.ALL) {
            recordSkipForCurrent()
            playAt(0)
        }
    }

    fun previous() {
        // Restart the current track if more than 3 seconds in, else go back.
        if (playerCreated && player.currentPosition > 3_000L) {
            seekTo(0L)
            return
        }
        val prevIndex = _currentIndex.value - 1
        if (prevIndex >= 0) {
            recordSkipForCurrent()
            playAt(prevIndex)
        } else seekTo(0L)
    }

    fun toggleShuffle() {
        _shuffleEnabled.value = !_shuffleEnabled.value
    }

    fun cycleRepeatMode() {
        _repeatMode.value = _repeatMode.value.next()
    }

    /**
     * What happens when a track ends naturally (Slice 2.1b): repeat
     * ONE replays the track; otherwise the queue advances (shuffled
     * or in order), wrapping to the start when repeat is ALL; with
     * repeat OFF the queue simply stops at the last track.
     */
    private fun advanceAfterTrackEnd() {
        if (_repeatMode.value == RepeatMode.ONE) {
            seekTo(0L)
            if (playerCreated) player.play()
            return
        }
        val queueSize = _queue.value.size
        if (queueSize == 0) return
        if (_shuffleEnabled.value && queueSize > 1) {
            val others = (0 until queueSize).filter { it != _currentIndex.value }
            playAt(others.random())
            return
        }
        val nextIndex = _currentIndex.value + 1
        if (nextIndex < queueSize) {
            playAt(nextIndex)
        } else if (_repeatMode.value == RepeatMode.ALL) {
            playAt(0)
        }
    }

    /** Release the player. Called only from the application, never by the service. */
    fun release() {
        retryJob?.cancel()
        shakeDetector.stop()
        bluetoothAudioWatcher.stop()
        equalizerManager.release()
        focusSoundPlayer.release()
        mediaControllerFuture?.let { MediaController.releaseFuture(it) }
        mediaControllerFuture = null
        mediaSessionGate.onSessionReleased()
        if (playerCreated) player.release()
        supervisorJob.cancel()
    }
}

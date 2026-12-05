package com.mozammil.verieon.ui.flow

import android.content.Context
import android.view.SurfaceView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.mozammil.verieon.data.cache.videoStreamCacheKey
import com.mozammil.verieon.data.innertube.ResolvedStream
import com.mozammil.verieon.diagnostics.CrashLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Resolve state of the Music Flow page video (same states as the Video tab). */
sealed interface FlowVideoState {
    data object Idle : FlowVideoState
    data class Loading(val videoId: String) : FlowVideoState
    data class Ready(val videoId: String) : FlowVideoState
    /**
     * No playable video (or the video player errored mid-stream).
     * [resumeService] says whether the service audio should pick up
     * from [entryPositionMs] — false when the user paused first.
     */
    data class Unavailable(
        val videoId: String,
        val entryPositionMs: Long,
        val resumeService: Boolean,
    ) : FlowVideoState
}

/** What the reel hands back to the service player when it is left. */
data class FlowVideoExit(
    val positionMs: Long,
    val wasPlaying: Boolean,
    /** A video was the sound source — the service resumes from [positionMs]. */
    val hasVideo: Boolean,
    /** A video was still resolving — the service resumes from the entry point. */
    val wasLoading: Boolean,
)

/**
 * The Music Flow video player (Dec 2026, own code — same handoff
 * pattern as the Video tab, adapted for a reel).
 *
 * One shared ExoPlayer for the whole reel visit. The service audio
 * player is never re-fed, never re-resolved, never touched except
 * pause/seek/resume through [com.mozammil.verieon.domain.player.PlayerManager]
 * calls the screen makes, so the audio path cannot break:
 *
 * - A page becoming current calls [bind]: the outgoing video's
 *   audio stops at once, the service is paused by the caller, and
 *   this page's video resolves (itag 22 → 18, same resolver as
 *   the Video tab). When it is ready it starts at the captured
 *   entry position and plays while the service stays paused — one
 *   audio stream at a time, never two.
 * - A page that stops being current is superseded by the next
 *   [bind]; [suspend] only ever pauses the video it names, so a
 *   late suspend can never silence the new page's video.
 * - A track with no progressive video, or a video that errors
 *   mid-stream, reports [FlowVideoState.Unavailable] and the
 *   screen resumes the service audio from the video's position —
 *   the song continues as audio, never a black stuck screen.
 * - [toggle] during a pending resolve flips the user's intent
 *   instead of touching the service: a pause tapped before the
 *   video loads keeps it paused when it lands.
 *
 * All player access runs on the main thread (the scope below);
 * the resolver does its own IO internally.
 *
 * v1.2 prefetch: [mediaSourceFactory] may carry the shared stream
 * cache (the caller passes the cache-backed factory); the video
 * then starts from bytes prefetched for the next page instead of
 * a cold fetch. Null keeps the old plain-HTTP source. The
 * MediaItem's custom cache key carries the itag, so a 720p / 360p
 * switch never reads the other itag's bytes.
 */
class FlowVideoController(
    private val context: Context,
    private val mediaSourceFactory: DataSource.Factory? = null,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow<FlowVideoState>(FlowVideoState.Idle)
    val state: StateFlow<FlowVideoState> = _state.asStateFlow()

    /** The video currently bound (resolving or ready) — null when none. */
    private val _boundVideoId = MutableStateFlow<String?>(null)
    val boundVideoId: StateFlow<String?> = _boundVideoId.asStateFlow()

    /** The video actually owning the sound right now (Ready only). */
    private val _activeVideoId = MutableStateFlow<String?>(null)
    val activeVideoId: StateFlow<String?> = _activeVideoId.asStateFlow()

    /**
     * Playing state of the reel's sound — the video's intent while
     * it resolves, the player's real state once it plays. The
     * screen reads this (not the service's) to decide whether the
     * next page's video should start playing.
     */
    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    /** The bound video's clock (0 until it is ready). */
    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    /** The videoId whose video just ended (cleared on the next bind). */
    private val _endedVideoId = MutableStateFlow<String?>(null)
    val endedVideoId: StateFlow<String?> = _endedVideoId.asStateFlow()

    private var bindJob: Job? = null
    private var boundVideoIdValue: String? = null
    private var lastStartPositionMs: Long = 0L
    private var lastShouldPlay: Boolean = false
    private var userPaused: Boolean = false
    private var attachedSurface: SurfaceView? = null
    private var released: Boolean = false
    // The last bind's fresh-resolver + exclusion hook, so a
    // refused URL can re-resolve through another client (Dec
    // 2026, same recovery as the Video tab).
    private var lastFreshResolver: (suspend (String) -> Result<ResolvedStream>)? = null
    private var lastExcludeClient: ((String, String) -> Unit)? = null
    /** Client that minted the bound video's stream (null until resolved). */
    private var lastStreamClientName: String? = null
    /** The videoId a 2004 was already auto-retried for (once per bind). */
    private var autoRetriedVideoId: String? = null
    /** Whether the bound load ever reached STATE_READY (load timeout). */
    private var loadReadyReached: Boolean = false
    private var loadTimeoutJob: Job? = null

    private val player: ExoPlayer = ExoPlayer.Builder(context).build().apply {
        // Full-bleed like the reel art: crop to fill, never letterbox.
        setVideoScalingMode(C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING)
        repeatMode = Player.REPEAT_MODE_OFF
        addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                // Listener callbacks arrive async: only trust them
                // for the video that is Ready right now. A callback
                // from the outgoing video must never clobber the
                // next page's intent (bind sets Loading first).
                if (_state.value !is FlowVideoState.Ready) return
                _isPlaying.value = isPlaying
                if (!isPlaying) {
                    _positionMs.value = currentPosition.coerceAtLeast(0L)
                    _durationMs.value = duration.takeIf { it > 0 } ?: 0L
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (_state.value !is FlowVideoState.Ready) return
                if (playbackState == Player.STATE_READY) {
                    loadReadyReached = true
                    loadTimeoutJob?.cancel()
                    _durationMs.value = duration.takeIf { it > 0 } ?: 0L
                }
                if (playbackState == Player.STATE_ENDED) {
                    _endedVideoId.value = _activeVideoId.value
                    _isPlaying.value = false
                    _positionMs.value = currentPosition.coerceAtLeast(0L)
                }
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                // Only the Ready video's errors count: an error from
                // a superseded video (state already Loading for the
                // next page) is stale and must not kill the new bind.
                if (_state.value !is FlowVideoState.Ready) return
                val id = _activeVideoId.value ?: return
                // Log the error with its HTTP status (Dec 2026: the
                // Video tab's Diagnostics could not tell a 403 from
                // a 404/429 — the status is what names the cause).
                // The message is redacted — it can carry the signed
                // stream URL, which must never reach the log.
                val httpStatus = httpResponseCode(error)
                val detail = "videoId=$id " +
                    "errorCode=${error.errorCode} " +
                    "(${androidx.media3.common.PlaybackException.getErrorCodeName(error.errorCode)}) " +
                    "httpStatus=${httpStatus ?: "?"} " +
                    "message=${redactUrls(error.message)}"
                CrashLog.recordEvent(context, "FlowVideo player error", detail)
                loadTimeoutJob?.cancel()
                // A 2004 is a refused URL: the client that minted
                // it is dead for this track (Dec 2026 probe:
                // ANDROID_VR's itag 18 URL 403s while
                // IOS_PRODUCER's is live). Retried fresh ONCE per
                // bind — exclude that client and re-resolve through
                // the fresh resolver instead of falling back to
                // audio at once. The second failure falls back.
                // Only a real 403 retries fresh: a 404/429 is not
                // a refused client, so it must not burn the one
                // retry on a re-resolve that cannot help.
                if (error.errorCode ==
                    androidx.media3.common.PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS &&
                    httpStatus == 403 &&
                    autoRetriedVideoId != id &&
                    lastExcludeClient != null &&
                    lastFreshResolver != null
                ) {
                    autoRetriedVideoId = id
                    val client = lastStreamClientName
                    if (!client.isNullOrBlank()) {
                        lastExcludeClient?.invoke(id, client)
                    }
                    val resumeAt = currentPosition.coerceAtLeast(0L)
                    val resume = isPlaying || playWhenReady
                    bind(
                        videoId = id,
                        startPositionMs = resumeAt,
                        shouldPlay = resume,
                        resolver = lastFreshResolver!!,
                        excludeClient = lastExcludeClient,
                        freshResolver = lastFreshResolver,
                    )
                    return
                }
                // A video that dies mid-stream (expired signed URL,
                // network blip) falls back to audio instead of a
                // black stuck screen: the screen resumes the
                // service from the video's position.
                val resumeAt = currentPosition.coerceAtLeast(0L)
                val resume = isPlaying || playWhenReady
                _activeVideoId.value = null
                _boundVideoId.value = null
                boundVideoIdValue = null
                _isPlaying.value = false
                _state.value = FlowVideoState.Unavailable(
                    videoId = id,
                    entryPositionMs = resumeAt,
                    resumeService = resume,
                )
            }
        })
    }

    init {
        // Position poll for the progress bar + synced lyrics, while playing.
        scope.launch {
            while (true) {
                if (player.isPlaying) {
                    _positionMs.value = player.currentPosition.coerceAtLeast(0L)
                    _durationMs.value = player.duration.takeIf { it > 0 } ?: 0L
                }
                delay(250L)
            }
        }
    }

    fun isBoundFor(videoId: String): Boolean = _boundVideoId.value == videoId

    fun isActiveFor(videoId: String): Boolean = _activeVideoId.value == videoId

    /**
     * Bind this page's video. Stops the outgoing video's audio at
     * once; resolves [videoId] through [resolver]; when ready, the
     * video starts at [startPositionMs] and plays iff
     * [shouldPlay] (and the user has not paused meanwhile). A bind
     * superseded by a newer one, or by [suspend], is dropped —
     * a late resolve can never start audio for a page already gone.
     */
    fun bind(
        videoId: String,
        startPositionMs: Long,
        shouldPlay: Boolean,
        resolver: suspend (String) -> Result<ResolvedStream>,
        excludeClient: ((videoId: String, clientName: String) -> Unit)? = null,
        freshResolver: (suspend (String) -> Result<ResolvedStream>)? = null,
    ) {
        if (released) return
        bindJob?.cancel()
        loadTimeoutJob?.cancel()
        // A re-bind of the SAME video (error-path re-resolve,
        // quality change) keeps the once-per-track auto-retry
        // guard — only a genuinely new page resets it. (Resetting
        // it here would let a double-403 loop through clients.)
        if (boundVideoIdValue != videoId) autoRetriedVideoId = null
        boundVideoIdValue = videoId
        _boundVideoId.value = videoId
        lastStartPositionMs = startPositionMs
        lastShouldPlay = shouldPlay
        userPaused = false
        _endedVideoId.value = null
        _positionMs.value = 0L
        _durationMs.value = 0L
        lastExcludeClient = excludeClient
        lastFreshResolver = freshResolver
        lastStreamClientName = null
        loadReadyReached = false
        // State first: the outgoing video's listener callbacks
        // arrive async and must not clobber the new page's intent.
        _state.value = FlowVideoState.Loading(videoId)
        _activeVideoId.value = null
        // The outgoing video's audio stops now, not when the new
        // video resolves — swiping never leaves the old song playing.
        player.playWhenReady = false
        _isPlaying.value = shouldPlay
        bindJob = scope.launch {
            val result = resolver(videoId)
            if (boundVideoIdValue != videoId) return@launch
            result.fold(
                onSuccess = { stream ->
                    if (boundVideoIdValue != videoId || released) return@launch
                    lastStreamClientName = stream.clientName
                    val factory = mediaSourceFactory?.let {
                        ProgressiveMediaSource.Factory(it)
                    } ?: ProgressiveMediaSource.Factory(
                        DefaultHttpDataSource.Factory()
                            // Same UA as the service player
                            // ("Verieon/1.0 (Android)",
                            // StreamResolver.mediaSourceFactory),
                            // not the winning /player client's UA.
                            // (Dec 2026 probe: the UA is exonerated
                            // — a refused URL is the client's, not
                            // the fetch's; a 2004 re-resolves through
                            // another client instead.)
                            .setUserAgent("Verieon/1.0 (Android)"),
                    )
                    player.setMediaSource(
                        factory.createMediaSource(
                            MediaItem.Builder()
                                .setUri(stream.url)
                                .setCustomCacheKey(
                                    videoStreamCacheKey(videoId, stream.format.itag),
                                )
                                .build(),
                        ),
                    )
                    player.prepare()
                    // Seek to lastStartPositionMs (== startPositionMs
                    // at bind time, but a timeline seek during the
                    // resolve may have moved it — see seekTo()).
                    player.seekTo(lastStartPositionMs.coerceAtLeast(0L))
                    player.playWhenReady = shouldPlay && !userPaused
                    _activeVideoId.value = videoId
                    _state.value = FlowVideoState.Ready(videoId)
                    // Load timeout (parity with the Video tab's
                    // 10s): a load that never reaches STATE_READY
                    // used to black-screen Wave forever — no error
                    // ever fired. Treat it as a failed load (audio
                    // fallback) instead of sitting black.
                    loadReadyReached = false
                    loadTimeoutJob?.cancel()
                    loadTimeoutJob = scope.launch {
                        delay(FLOW_VIDEO_LOAD_TIMEOUT_MS)
                        if (released) return@launch
                        if (boundVideoIdValue != videoId) return@launch
                        if (_state.value !is FlowVideoState.Ready) return@launch
                        if (loadReadyReached) return@launch
                        CrashLog.recordEvent(
                            context,
                            "FlowVideo load timeout",
                            "videoId=$videoId " +
                                "playbackState=${player.playbackState}",
                        )
                        val resumeAt = player.currentPosition.coerceAtLeast(0L)
                        val resume = player.isPlaying || player.playWhenReady
                        _activeVideoId.value = null
                        _boundVideoId.value = null
                        boundVideoIdValue = null
                        _isPlaying.value = false
                        _state.value = FlowVideoState.Unavailable(
                            videoId = videoId,
                            entryPositionMs = resumeAt,
                            resumeService = resume,
                        )
                    }
                },
                onFailure = {
                    if (boundVideoIdValue != videoId) return@launch
                    _activeVideoId.value = null
                    _boundVideoId.value = null
                    boundVideoIdValue = null
                    _isPlaying.value = false
                    _state.value = FlowVideoState.Unavailable(
                        videoId = videoId,
                        entryPositionMs = startPositionMs,
                        resumeService = shouldPlay && !userPaused,
                    )
                },
            )
        }
    }

    /**
     * The named page stopped being current. Only ever silences
     * that video — if a newer bind already took over, this is a
     * no-op, so a late suspend can never pause the new page.
     */
    fun suspend(videoId: String) {
        if (boundVideoIdValue != videoId && _activeVideoId.value != videoId) return
        bindJob?.cancel()
        loadTimeoutJob?.cancel()
        boundVideoIdValue = null
        _boundVideoId.value = null
        _activeVideoId.value = null
        player.playWhenReady = false
        _isPlaying.value = false
        if (_state.value is FlowVideoState.Loading ||
            _state.value is FlowVideoState.Ready
        ) {
            _state.value = FlowVideoState.Idle
        }
    }

    /** The reel's play/pause button for the bound video. */
    fun toggle() {
        val id = _boundVideoId.value ?: return
        if (_state.value is FlowVideoState.Ready && _activeVideoId.value == id) {
            if (player.playbackState == Player.STATE_ENDED) {
                _endedVideoId.value = null
                player.seekTo(0L)
                player.play()
            } else if (player.isPlaying) {
                player.pause()
            } else {
                player.play()
            }
        } else {
            // Still resolving: flip the intent — a pause tapped
            // before the video loads keeps it paused when it lands.
            userPaused = !userPaused
            _isPlaying.value = lastShouldPlay && !userPaused
        }
    }

    /** Play the bound video (the service-isPlaying reconciliation). */
    fun play() {
        if (_state.value is FlowVideoState.Ready && _activeVideoId.value != null) {
            if (player.playbackState == Player.STATE_ENDED) {
                _endedVideoId.value = null
                player.seekTo(0L)
            }
            player.play()
        } else if (_boundVideoId.value != null) {
            userPaused = false
            _isPlaying.value = lastShouldPlay
        }
    }

    /** Replay the ended video from the start (repeat-ONE end). */
    fun replay() {
        if (_activeVideoId.value == null) return
        _endedVideoId.value = null
        player.seekTo(0L)
        player.play()
    }

    /**
     * Restart the bound video from the top (the reel's Previous
     * button). The player's playWhenReady is untouched, so a
     * playing video replays and a paused one stays paused at 0.
     * The service restarts the same track in parallel — the two
     * clocks agree because the service stays paused while the
     * video owns the sound.
     */
    /** Seek the bound video (the reel's timeline). */
    fun seekTo(ms: Long) {
        if (released) return
        val target = ms.coerceAtLeast(0L)
        if (_state.value is FlowVideoState.Ready && _activeVideoId.value != null) {
            val dur = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
            val clamped = target.coerceIn(0L, dur)
            // Clear the ended flag first: a seek off the end must
            // not trip the end-of-track handler.
            _endedVideoId.value = null
            player.seekTo(clamped)
            // Refresh the clock at once (the poll only runs while
            // playing, so a paused seek would otherwise show stale).
            _positionMs.value = clamped
        } else if (_boundVideoId.value != null) {
            // Still resolving: land at the sought position when the
            // video arrives instead of the bind entry point (bind
            // seeks to lastStartPositionMs on success).
            lastStartPositionMs = target
            _positionMs.value = target
        }
        // No video bound: nothing to seek — the screen routes those
        // pages to the service player instead.
    }

    fun restartCurrent() {
        if (_activeVideoId.value == null) return
        _endedVideoId.value = null
        player.seekTo(0L)
    }

    fun attachSurface(surfaceView: SurfaceView) {
        if (attachedSurface !== surfaceView) {
            player.setVideoSurfaceView(surfaceView)
            attachedSurface = surfaceView
        }
    }

    fun detachSurface(surfaceView: SurfaceView) {
        if (attachedSurface === surfaceView) {
            player.setVideoSurfaceView(null)
            attachedSurface = null
        }
    }

    /** Where the service player should resume when the reel is left. */
    fun exitSnapshot(): FlowVideoExit {
        val st = _state.value
        return when {
            st is FlowVideoState.Ready && _activeVideoId.value == st.videoId -> FlowVideoExit(
                positionMs = player.currentPosition.coerceAtLeast(0L),
                wasPlaying = player.isPlaying || player.playWhenReady,
                hasVideo = true,
                wasLoading = false,
            )
            st is FlowVideoState.Loading -> FlowVideoExit(
                positionMs = lastStartPositionMs,
                wasPlaying = lastShouldPlay,
                hasVideo = false,
                wasLoading = true,
            )
            else -> FlowVideoExit(
                positionMs = 0L,
                wasPlaying = false,
                hasVideo = false,
                wasLoading = false,
            )
        }
    }

    fun release() {
        if (released) return
        released = true
        bindJob?.cancel()
        loadTimeoutJob?.cancel()
        scope.cancel()
        player.setVideoSurfaceView(null)
        attachedSurface = null
        player.release()
    }
}

/** How long a Ready load gets to reach STATE_READY before Wave treats it as failed (Video tab parity). */
private const val FLOW_VIDEO_LOAD_TIMEOUT_MS = 10_000L

/**
 * Strip http(s) URLs from a [androidx.media3.common.PlaybackException]
 * message before it is logged — the message can carry the signed
 * stream URL, which must never reach the Diagnostics log.
 */
private fun redactUrls(message: String?): String =
    message?.replace(Regex("https?://\\S+"), "[url]") ?: "null"

/**
 * The HTTP status behind a player error, when the cause chain
 * carries one (Dec 2026: the Diagnostics log used to name only
 * the error code, so a 403 could not be told from a 404/429).
 * Null when no InvalidResponseCodeException is in the chain, or
 * its response code is unknown (-1).
 */
private fun httpResponseCode(error: androidx.media3.common.PlaybackException): Int? {
    var cause: Throwable? = error.cause
    while (cause != null) {
        if (cause is HttpDataSource.InvalidResponseCodeException) {
            return cause.responseCode.takeIf { it != -1 }
        }
        cause = cause.cause
    }
    return null
}

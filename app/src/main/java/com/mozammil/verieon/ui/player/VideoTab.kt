package com.mozammil.verieon.ui.player

import android.content.Context
import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import coil.compose.AsyncImage
import com.mozammil.verieon.data.cache.OctaveCache
import com.mozammil.verieon.data.cache.OctaveDataSourceFactory
import com.mozammil.verieon.data.cache.StreamBytePrefetcher
import com.mozammil.verieon.data.cache.VIDEO_BYTE_PREFETCH_ITEMS
import com.mozammil.verieon.data.cache.VIDEO_BYTE_PREFETCH_MAX_BYTES
import com.mozammil.verieon.data.cache.videoStreamCacheKey
import com.mozammil.verieon.data.innertube.ResolvedStream
import com.mozammil.verieon.data.innertube.SearchRepository
import com.mozammil.verieon.data.innertube.VideoQuality
import com.mozammil.verieon.data.innertube.VideoQualityStore
import com.mozammil.verieon.data.innertube.VideoStreams
import com.mozammil.verieon.data.innertube.estimatedBandwidthBps
import com.mozammil.verieon.diagnostics.CrashLog
import com.mozammil.verieon.domain.discovery.LocalTrack
import com.mozammil.verieon.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The Video tab's resolve state: loading, a playable video, or none. */
sealed interface VideoUiState {
    data object Loading : VideoUiState
    /** [streams] carries both itags the resolve served (720p / 360p). */
    data class Ready(val videoId: String, val streams: VideoStreams) : VideoUiState
    /** No progressive video stream exists for this song — honest empty state. */
    data object Unavailable : VideoUiState
}

/**
 * Resolves the current song's music video (progressive itag 22/18)
 * through [SearchRepository.getVideoStreams]. Owns no player — the
 * composable below owns the ExoPlayer; this ViewModel only resolves
 * and picks the stream for the user's quality choice (Hotfix 1).
 *
 * v1.2 prefetch: resolved video streams are cached expiry-checked
 * (same pattern as Music Flow), the next 2 queue videos are
 * resolved + byte-prefetched ahead, and the player reads through
 * the shared stream cache ([videoDataSourceFactory]) so a
 * prefetched video starts from cached bytes.
 */
@HiltViewModel
class VideoTabViewModel @Inject constructor(
    private val searchRepository: SearchRepository,
    private val qualityStore: VideoQualityStore,
    @ApplicationContext private val appContext: Context,
    private val octaveCache: OctaveCache,
    private val bytePrefetcher: StreamBytePrefetcher,
) : ViewModel() {

    /**
     * The video player's data source: streams go through the
     * shared stream cache (keyed by video+itag), so bytes
     * prefetched for the next video are served from the cache
     * instead of a cold fetch. Same UA as before.
     */
    val videoDataSourceFactory =
        OctaveDataSourceFactory(
            appContext,
            octaveCache,
            DefaultHttpDataSource.Factory()
                .setUserAgent("Verieon/1.0 (Android)"),
        )

    /** Expiry-checked cache of resolved video streams, keyed by videoId. */
    private val videoStreamCache = mutableMapOf<String, VideoStreams>()

    private var prefetchJob: Job? = null

    private val _state = MutableStateFlow<VideoUiState>(VideoUiState.Loading)
    val state: StateFlow<VideoUiState> = _state.asStateFlow()

    /** The stream the player should use for the current quality choice. */
    private val _selectedStream = MutableStateFlow<ResolvedStream?>(null)
    val selectedStream: StateFlow<ResolvedStream?> = _selectedStream.asStateFlow()

    /** Qualities the current resolve can honestly offer. */
    private val _availableQualities =
        MutableStateFlow<List<VideoQuality>>(emptyList())
    val availableQualities: StateFlow<List<VideoQuality>> =
        _availableQualities.asStateFlow()

    /** The user's quality choice (shared with Music Flow). */
    val selectedQuality: StateFlow<VideoQuality> = qualityStore.selected

    private var loadJob: Job? = null

    init {
        // A quality change re-picks from the already-resolved
        // streams — no re-resolve, no restart from 0.
        viewModelScope.launch {
            qualityStore.selected.collect { refreshSelection() }
        }
    }

    fun load(videoId: String, forceRefresh: Boolean = false) {
        loadJob?.cancel()
        _state.value = VideoUiState.Loading
        _selectedStream.value = null
        _availableQualities.value = emptyList()
        loadJob = viewModelScope.launch {
            // A prefetched resolve is a cache hit — the bind never
            // waits on a cold resolve for a video warmed ahead.
            val streams = resolveVideoStreams(videoId, forceRefresh)
            _state.value = if (streams != null) {
                VideoUiState.Ready(videoId, streams)
            } else {
                VideoUiState.Unavailable
            }
            refreshSelection()
        }
    }

    /**
     * v1.2 — warm the next 2 queue videos: resolve their streams
     * and cache their first bytes, so tapping Next in the Video
     * tab starts the video instantly. Silent on failure — the
     * video just resolves normally when its track arrives. A new
     * call cancels the previous round (skip / reorder / shuffle
     * never leaves a stale prefetch running).
     */
    fun prefetchNext(queue: List<Track>, currentIndex: Int) {
        val upcoming = (1..VIDEO_BYTE_PREFETCH_ITEMS)
            .mapNotNull { queue.getOrNull(currentIndex + it) }
            .filterNot { LocalTrack.isLocalVideoId(it.videoId) }
        if (upcoming.isEmpty()) return
        prefetchJob?.cancel()
        prefetchJob = viewModelScope.launch {
            val now = System.currentTimeMillis()
            for (track in upcoming) {
                // Stop if the user moved on — a stale prefetch
                // must never warm tracks that are no longer next.
                if (queue.indexOfFirst { it.videoId == track.videoId } <= currentIndex) {
                    return@launch
                }
                val streams = resolveVideoStreams(track.videoId) ?: continue
                val picked = streams.pick(
                    quality = qualityStore.selected.value,
                    estimatedBandwidthBps = estimatedBandwidthBps(appContext),
                    nowMs = now,
                ) ?: continue
                runCatching {
                    bytePrefetcher.prefetch(
                        videoStreamCacheKey(track.videoId, picked.format.itag),
                        picked,
                        VIDEO_BYTE_PREFETCH_MAX_BYTES,
                    )
                }
            }
        }
    }

    /** Resolve [videoId]'s streams, reusing a fresh cached resolve. */
    private suspend fun resolveVideoStreams(
        videoId: String,
        forceRefresh: Boolean = false,
    ): VideoStreams? {
        val now = System.currentTimeMillis()
        // A forced refresh skips the cache: after a 403 the cached
        // resolve still holds the refused URL, and returning it
        // would re-serve the dead stream instead of resolving
        // through the next client (Dec 2026: the retry was a
        // no-op — the cache short-circuited the exclusion, so
        // every refused video ended on the Retry screen).
        if (!forceRefresh) {
            videoStreamCache[videoId]?.takeIf { it.hasFresh(now) }?.let { return it }
        }
        val resolved = searchRepository.getVideoStreams(videoId).getOrNull()
            ?: return null
        videoStreamCache[videoId] = resolved
        return resolved
    }

    /**
     * Re-resolve [videoId] after a 403: refuse the client that
     * minted the current stream for 10 minutes (the audio path's
     * EXPIRED_URL recovery, Echo §4.5) and resolve fresh — the
     * chain skips the excluded client and falls through to the
     * next one (IOS_PRODUCER's itag 18 URL is live where
     * ANDROID_VR's is refused, Dec 2026 probe). A blank client
     * just re-resolves without an exclusion.
     */
    fun retryWithFreshResolve(videoId: String) {
        val client = _selectedStream.value?.clientName
        if (!client.isNullOrBlank()) {
            searchRepository.excludeClient(videoId, client)
        }
        // Forced refresh: the exclusion above only matters if the
        // resolve actually runs again (see resolveVideoStreams).
        load(videoId, forceRefresh = true)
    }

    fun selectQuality(quality: VideoQuality) = qualityStore.select(quality)

    private fun refreshSelection() {
        val ready = _state.value as? VideoUiState.Ready ?: run {
            _selectedStream.value = null
            _availableQualities.value = emptyList()
            return
        }
        val now = System.currentTimeMillis()
        _availableQualities.value = ready.streams.availableQualities(now)
        _selectedStream.value = ready.streams.pick(
            quality = qualityStore.selected.value,
            estimatedBandwidthBps = estimatedBandwidthBps(appContext),
            nowMs = now,
        )
    }
}

/**
 * The Video tab of Now Playing (Dec 2026, Echo's Song | Video |
 * Music Flow tabs, own code).
 *
 * The video plays on its OWN ExoPlayer — the service audio player
 * is never re-fed, never re-resolved, never touched except
 * pause/seek/resume through the existing [PlayerViewModel] calls,
 * so the audio path cannot break:
 *
 * - On entry: the service player's position + playing state are
 *   captured, the service is paused, and the video resolves.
 * - The video starts at the captured position and plays while the
 *   service stays paused — one audio stream at a time, never two.
 * - Track change (next/prev, or the video ending with a next
 *   track): the service's new audio is paused at once and the new
 *   video resolves.
 * - On exit (tab switch or sheet close): the video player is
 *   released, the service is seeked to the video's position, and
 *   it resumes only if the video was playing (or was still loading
 *   from a playing entry). A paused video leaves the service
 *   paused; a song with no video resumes from where it was paused.
 *
 * A track with no progressive video shows an honest "No video for
 * this song" state — never a broken player.
 */
@Composable
fun VideoTab(
    track: Track,
    playerViewModel: PlayerViewModel,
    videoViewModel: VideoTabViewModel = hiltViewModel(),
    accent: Color,
    cornerRadiusDp: Int,
    onBackToSong: () -> Unit,
) {
    val context = LocalContext.current
    val videoState by videoViewModel.state.collectAsState()
    val selectedStream by videoViewModel.selectedStream.collectAsState()
    val availableQualities by videoViewModel.availableQualities.collectAsState()
    val selectedQuality by videoViewModel.selectedQuality.collectAsState()
    val isLiked by playerViewModel.isLiked.collectAsState()
    // Service clock, for the audio fallback: when the video fails
    // and the user picks "Listen to audio", the transport + seek
    // bar follow the service instead of the dead video player.
    val servicePlaying by playerViewModel.isPlaying.collectAsState()

    // Entry snapshot: where the song was, and whether it played.
    var entryPositionMs by remember { mutableStateOf(0L) }
    var entryWasPlaying by remember { mutableStateOf(false) }
    var entered by remember { mutableStateOf(false) }
    // Whether the video was playing when the track changed (so the
    // next video starts playing too instead of sitting paused).
    var videoWasPlayingBeforeChange by remember { mutableStateOf(false) }
    var firstReadyDone by remember { mutableStateOf(false) }
    // Which track the player was last loaded with — a quality
    // switch on the same track resumes at the current position,
    // while a new track always starts at 0.
    var lastLoadedVideoId by remember { mutableStateOf<String?>(null) }
    // Quality picker menu state (Hotfix 1).
    var qualityMenuExpanded by remember { mutableStateOf(false) }

    var isVideoPlaying by remember { mutableStateOf(false) }
    var videoEnded by remember { mutableStateOf(false) }
    var showEnded by remember { mutableStateOf(false) }
    var videoPositionMs by remember { mutableStateOf(0L) }
    var videoDurationMs by remember { mutableStateOf(0L) }
    var draggingSeek by remember { mutableStateOf<Float?>(null) }
    // Video load failure (Hotfix 5): a player error, or a load
    // that never reaches STATE_READY, used to leave a silent black
    // 0:00 screen. [videoLoadError] holds the short reason (the
    // full error code + message goes to CrashLog); the UI shows a
    // friendly message with Retry + "Listen to audio" instead.
    var videoLoadError by remember { mutableStateOf<String?>(null) }
    // The user chose the audio fallback after a load failure — the
    // service owns the sound from here on; the exit handoff must
    // leave it exactly as the user left it.
    var audioFallbackActive by remember { mutableStateOf(false) }
    // Whether the current load ever reached STATE_READY (drives
    // the load timeout below).
    var loadReadyReached by remember { mutableStateOf(false) }
    // Retry counter — bumping it re-runs the stream-load effect
    // for the same stream (a retry, not a track change).
    var videoRetryCount by remember { mutableStateOf(0) }
    // Auto re-resolve guard (Dec 2026): a 2004 is retried fresh
    // ONCE per track — the second failure is shown honestly
    // instead of looping through clients forever.
    var videoAutoRetried by remember { mutableStateOf(false) }
    // The last player error's code, so Retry knows whether the
    // failure was a refused URL (2004 → fresh re-resolve) or
    // something else (→ same-stream retry, as before).
    var lastVideoErrorCode by remember { mutableStateOf<Int?>(null) }
    // Current videoId for the remembered listener's log line (a
    // plain capture would close over the first track).
    val latestVideoId = rememberUpdatedState(track.videoId)

    // The video player: one instance for the whole tab visit,
    // released on exit. The listener only flips compose state.
    val videoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    isVideoPlaying = isPlaying
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY) {
                        loadReadyReached = true
                    }
                    if (playbackState == Player.STATE_ENDED) {
                        videoEnded = true
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    // A video that dies (bad/expired URL, network
                    // blip, decoder failure) used to sit black at
                    // 0:00 with no message and no log — the exact
                    // failure behind the Piya More / Prem Ratan
                    // Dhan Payo black screens. Record it (error
                    // code + HTTP status + message, NEVER the URL
                    // — the message is redacted) and show the
                    // honest error state instead; the song can
                    // still play as audio. Stale errors for a
                    // superseded track are dropped, like
                    // FlowVideoController does.
                    if (videoState !is VideoUiState.Ready) return
                    if (videoLoadError != null) return
                    lastVideoErrorCode = error.errorCode
                    val httpStatus = httpResponseCode(error)
                    val detail = "videoId=${latestVideoId.value} " +
                        "errorCode=${error.errorCode} " +
                        "(${PlaybackException.getErrorCodeName(error.errorCode)}) " +
                        "httpStatus=${httpStatus ?: "?"} " +
                        "message=${redactUrls(error.message)}"
                    CrashLog.recordEvent(context, "VideoTab player error", detail)
                    // A 2004 is a refused URL: the client that
                    // minted it is dead for this track (Dec 2026
                    // probe: ANDROID_VR's itag 18 URL 403s while
                    // IOS_PRODUCER's is live). Retried fresh ONCE
                    // per track — exclude that client and resolve
                    // again instead of showing the error at once.
                    // The second failure is shown honestly. Only a
                    // real 403 retries fresh: a 404/429 is not a
                    // refused client, so it must not burn the one
                    // retry (or the exclusion) on a re-resolve
                    // that cannot help.
                    if (error.errorCode ==
                        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS &&
                        httpStatus == 403 &&
                        !videoAutoRetried
                    ) {
                        videoAutoRetried = true
                        videoViewModel.retryWithFreshResolve(latestVideoId.value)
                        return
                    }
                    videoLoadError = "Playback error ${error.errorCode}"
                }
            })
        }
    }

    // Entry + track change: pause the service audio at once, then
    // resolve the video for the new track. The first run captures
    // the entry snapshot; later runs only re-pause + re-resolve.
    // A new track is a fresh video — any load failure / audio
    // fallback from the previous track is cleared.
    LaunchedEffect(track.videoId) {
        videoLoadError = null
        audioFallbackActive = false
        loadReadyReached = false
        videoAutoRetried = false
        lastVideoErrorCode = null
        if (!entered) {
            entered = true
            entryPositionMs = playerViewModel.positionMs.value
            entryWasPlaying = playerViewModel.isPlaying.value
            videoWasPlayingBeforeChange = entryWasPlaying
        } else {
            // Playing state is the INTENT, not just the current
            // state: a video still loading has playWhenReady set
            // but isPlaying false — capturing only isPlaying
            // would start the next video paused after a skip
            // during load. The entry snapshot is per track, not
            // per tab visit: a no-video track must resume from
            // ITS entry point, not the first track's, and a pause
            // before the change must survive the exit handoff.
            videoWasPlayingBeforeChange = isVideoPlaying || videoPlayer.playWhenReady
            entryPositionMs = playerViewModel.positionMs.value
            entryWasPlaying = videoWasPlayingBeforeChange
            showEnded = false
        }
        playerViewModel.playerManager.pause()
        videoViewModel.load(track.videoId)
        // Warm the next videos while this one plays, so Next
        // starts from cached bytes instead of a cold resolve.
        videoViewModel.prefetchNext(
            playerViewModel.queue.value,
            playerViewModel.currentIndex.value,
        )
    }

    // The picked stream goes onto the player. First load starts at
    // the entry position; a new track starts at 0; a quality
    // switch resumes at the video's current position, keeping the
    // playing state — the switch never restarts the video.
    // playWhenReady follows the playing state the handoff captured.
    // A retry re-runs this effect for the same stream (the
    // [videoRetryCount] key); a quality switch after a failure is
    // a retry too, with the other itag.
    LaunchedEffect(selectedStream, videoRetryCount) {
        val stream = selectedStream ?: return@LaunchedEffect
        val ready = videoState as? VideoUiState.Ready ?: return@LaunchedEffect
        if (ready.videoId != track.videoId) return@LaunchedEffect
        val isNewTrack = ready.videoId != lastLoadedVideoId
        val startAt = when {
            !firstReadyDone -> entryPositionMs
            isNewTrack -> 0L
            else -> videoPlayer.currentPosition.coerceAtLeast(0L)
        }
        val shouldPlay = when {
            !firstReadyDone -> entryWasPlaying
            isNewTrack -> videoWasPlayingBeforeChange
            else -> isVideoPlaying || videoPlayer.playWhenReady
        }
        firstReadyDone = true
        lastLoadedVideoId = ready.videoId
        // A (re)load clears the previous failure: if the audio
        // fallback was active, the service is paused again first
        // so the video takes the sound back — never two streams.
        if (audioFallbackActive) {
            playerViewModel.playerManager.pause()
            audioFallbackActive = false
        }
        videoLoadError = null
        loadReadyReached = false
        // The video players fetch media through the shared stream
        // cache (OctaveDataSourceFactory, same as the service
        // player), so bytes prefetched for the next video are
        // served from the cache instead of a cold fetch. The
        // cache key carries the itag, so a 720p / 360p switch
        // never reads the other itag's bytes. The UA is the
        // service player's ("Verieon/1.0 (Android)"), NOT the
        // winning /player client's UA — the service plays these
        // exact itag 18 URLs fine. (Dec 2026 probe: the UA is
        // exonerated — a refused URL is the client's, not the
        // fetch's; a 2004 re-resolves through another client
        // instead.)
        val factory = ProgressiveMediaSource.Factory(
            videoViewModel.videoDataSourceFactory,
        )
        videoPlayer.setMediaSource(
            factory.createMediaSource(
                MediaItem.Builder()
                    .setUri(stream.url)
                    .setCustomCacheKey(
                        videoStreamCacheKey(track.videoId, stream.format.itag),
                    )
                    .build(),
            ),
        )
        videoPlayer.prepare()
        videoPlayer.seekTo(startAt.coerceAtLeast(0L))
        videoPlayer.playWhenReady = shouldPlay
        // Load timeout: a player that never reaches STATE_READY
        // sits black at 0:00 forever (the position poll only runs
        // while playing). Treat it as a load failure instead of
        // sitting black — the effect restarts on a new stream /
        // retry, so the wait is per load, not per tab visit.
        delay(VIDEO_LOAD_TIMEOUT_MS)
        if (!loadReadyReached && videoLoadError == null) {
            CrashLog.recordEvent(
                context,
                "VideoTab load timeout",
                "videoId=${track.videoId} " +
                    "playbackState=${videoPlayer.playbackState}",
            )
            videoLoadError = "Timed out waiting for the video to start"
        }
    }

    // The video owns the sound from the moment its stream loads
    // until the tab is left or the audio fallback takes over — so the
    // shade's play button and the in-app play buttons toggle the
    // video instead of restarting the service audio on top of it
    // (double audio, 2 Dec 2026).
    LaunchedEffect(selectedStream, audioFallbackActive) {
        if (selectedStream != null && !audioFallbackActive) {
            playerViewModel.playerManager.setVideoSoundOwner(track.videoId) {
                if (videoPlayer.isPlaying) videoPlayer.pause() else videoPlayer.play()
            }
        } else {
            playerViewModel.playerManager.setVideoSoundOwner(null)
        }
    }

    // Position poll for the seek bar + time labels, while playing —
    // or while the audio fallback owns the sound, in which case the
    // service's clock is the clock (the dead video's stays 0:00).
    LaunchedEffect(isVideoPlaying, audioFallbackActive, servicePlaying) {
        while (isVideoPlaying || (audioFallbackActive && servicePlaying)) {
            if (audioFallbackActive) {
                videoPositionMs = playerViewModel.positionMs.value
                videoDurationMs = playerViewModel.durationMs.value
            } else {
                videoPositionMs = videoPlayer.currentPosition.coerceAtLeast(0L)
                videoDurationMs = videoPlayer.duration.takeIf { it > 0 } ?: 0L
            }
            delay(500L)
        }
    }

    // The video ended: advance when there is a next track (the
    // track-change effect above pauses the new audio and loads the
    // new video); on the last queue item show the ended overlay —
    // the service's queue-end chain resumes when the user goes
    // back to Song, so the audio path still owns continuation.
    LaunchedEffect(videoEnded) {
        if (!videoEnded) return@LaunchedEffect
        videoEnded = false
        val queue = playerViewModel.queue.value
        val index = playerViewModel.currentIndex.value
        if (index + 1 < queue.size) {
            videoWasPlayingBeforeChange = true
            playerViewModel.next()
        } else {
            showEnded = true
        }
    }

    // Exit handoff (tab switch or sheet close): release the video
    // player, put the service back where the video left off, and
    // resume it only when the video was playing — or when it never
    // got the chance to play (still loading / no video) from a
    // playing entry. A paused video leaves the service paused.
    DisposableEffect(Unit) {
        onDispose {
            // Clear the video-sound owner FIRST: the resume below
            // toggles the service, and must not route to the video
            // that is being released here.
            playerViewModel.playerManager.setVideoSoundOwner(null)
            if (audioFallbackActive) {
                // The service owns the sound — leave it exactly as
                // the user left it (playing or paused). Seeking it
                // back to the dead video's position would restart
                // the song from 0.
                videoPlayer.setVideoSurfaceView(null)
                videoPlayer.release()
                return@onDispose
            }
            val resumePlaying = videoPlayer.isPlaying ||
                videoPlayer.playWhenReady ||
                (entryWasPlaying && videoState !is VideoUiState.Ready)
            val resumePosition = if (videoState is VideoUiState.Ready) {
                val pos = videoPlayer.currentPosition.coerceAtLeast(0L)
                // A video that never reached READY never played —
                // resume from where the song was on entry, not 0.
                if (pos > 0L || loadReadyReached) pos else entryPositionMs
            } else {
                entryPositionMs
            }
            videoPlayer.setVideoSurfaceView(null)
            videoPlayer.release()
            playerViewModel.seekTo(resumePosition)
            if (resumePlaying && !playerViewModel.isPlaying.value) {
                playerViewModel.togglePlayPause()
            }
        }
    }

    // Retry the video after a load failure: clear the error and
    // re-run the stream-load effect. The effect pauses the service
    // first when the audio fallback was active, so the video takes
    // the sound back — never two streams. A refused URL (2004)
    // re-resolves fresh through another client instead of
    // re-fetching the same dead URL — the old Retry re-fetched
    // Binte Dil's dead URL twice, 7s apart (Dec 2026).
    val retryVideo: () -> Unit = {
        videoLoadError = null
        audioFallbackActive = false
        // A manual retry is a new attempt: the once-per-track
        // auto-retry guard resets, so a refused URL gets one
        // more fresh client instead of failing at once (the old
        // Retry re-fetched through the same dead URL, then gave
        // up without ever trying another client).
        videoAutoRetried = false
        if (lastVideoErrorCode ==
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
        ) {
            videoViewModel.retryWithFreshResolve(track.videoId)
        } else {
            videoRetryCount++
        }
    }
    // "Listen to audio": the Flow's audio fallback — resume the
    // service from where the video left off (or where the song was
    // on entry, if the video never started) and keep the tab open
    // on the error state, with the transport now driving audio.
    val listenToAudio: () -> Unit = {
        audioFallbackActive = true
        val resumeAt = videoPlayer.currentPosition.takeIf { it > 0 }
            ?: entryPositionMs
        playerViewModel.seekTo(resumeAt)
        if (!playerViewModel.isPlaying.value) {
            playerViewModel.togglePlayPause()
        }
    }
    // What the transport play/pause button shows + drives: the
    // video normally, the service once the audio fallback is on.
    val transportIsPlaying = if (audioFallbackActive) servicePlaying else isVideoPlaying

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
    ) {
        // The video surface (16:9, black, skin radius). Tap toggles
        // play/pause when a video is ready.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(cornerRadiusDp.dp))
                .background(Color.Black)
                .clickable(enabled = videoState is VideoUiState.Ready) {
                    if (audioFallbackActive) {
                        playerViewModel.togglePlayPause()
                    } else if (videoPlayer.isPlaying) {
                        videoPlayer.pause()
                    } else {
                        videoPlayer.play()
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            when (videoState) {
                is VideoUiState.Loading -> {
                    AsyncImage(
                        model = track.thumbnailUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = accent)
                    }
                }

                is VideoUiState.Ready -> {
                    AndroidView(
                        factory = { ctx -> SurfaceView(ctx) },
                        update = { surfaceView ->
                            videoPlayer.setVideoSurfaceView(surfaceView)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                    // Load failure (player error or load timeout):
                    // an honest error state over the thumbnail —
                    // never a silent black 0:00. Retry reloads the
                    // video; "Listen to audio" resumes the service
                    // from the video's position (the Flow's
                    // fallback). Once the audio is playing, only
                    // Retry stays — the song is already playing.
                    if (videoLoadError != null) {
                        AsyncImage(
                            model = track.thumbnailUrl,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "Video couldn't load",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (audioFallbackActive) {
                                        "Playing the audio instead."
                                    } else {
                                        "The video didn't start — the audio still works."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.75f),
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row {
                                    TextButton(onClick = retryVideo) {
                                        Text("Retry", color = accent)
                                    }
                                    if (!audioFallbackActive) {
                                        TextButton(onClick = listenToAudio) {
                                            Text("Listen to audio", color = Color.White)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (showEnded) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "Video ended",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                TextButton(onClick = {
                                    showEnded = false
                                    videoPlayer.seekTo(0L)
                                    videoPlayer.play()
                                }) {
                                    Text("Replay", color = accent)
                                }
                                TextButton(onClick = onBackToSong) {
                                    Text("Back to song", color = Color.White)
                                }
                            }
                        }
                    }
                }

                is VideoUiState.Unavailable -> {
                    AsyncImage(
                        model = track.thumbnailUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "No video for this song",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "The video isn't available for this track.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.75f),
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Title / artist + like, like the Song tab's header row.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = { playerViewModel.toggleLike() }) {
                Icon(
                    imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = if (isLiked) "Unlike" else "Like",
                    tint = if (isLiked) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Seek bar (video's own clock) + times.
        val shownPosition = draggingSeek?.toLong() ?: videoPositionMs
        val duration = videoDurationMs.coerceAtLeast(1L)
        Slider(
            value = shownPosition.toFloat().coerceIn(0f, duration.toFloat()),
            onValueChange = { draggingSeek = it },
            onValueChangeFinished = {
                draggingSeek?.let {
                    // The audio fallback's seek bar is the service's
                    // clock — seeking the dead video would do nothing.
                    if (audioFallbackActive) playerViewModel.seekTo(it.toLong())
                    else videoPlayer.seekTo(it.toLong())
                }
                draggingSeek = null
            },
            valueRange = 0f..duration.toFloat(),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatVideoTime(shownPosition),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = formatVideoTime(videoDurationMs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Quality picker (Hotfix 1): Auto + the itags this resolve
        // actually served — never a quality no client provided. A
        // switch re-picks the stream in place (same position, same
        // playing state), never a restart.
        if (videoState is VideoUiState.Ready && availableQualities.size > 1) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                Box {
                    TextButton(onClick = { qualityMenuExpanded = true }) {
                        Text(
                            "Quality: ${selectedQuality.label}",
                            color = accent,
                        )
                    }
                    DropdownMenu(
                        expanded = qualityMenuExpanded,
                        onDismissRequest = { qualityMenuExpanded = false },
                    ) {
                        availableQualities.forEach { quality ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (quality == VideoQuality.AUTO) {
                                            "Auto (adaptive)"
                                        } else {
                                            quality.label
                                        },
                                    )
                                },
                                onClick = {
                                    qualityMenuExpanded = false
                                    videoViewModel.selectQuality(quality)
                                },
                                leadingIcon = if (quality == selectedQuality) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                        )
                                    }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Transport: previous / play-pause / next drive the service
        // queue (the track-change effect above keeps the video in
        // step). The video's own play/pause is the middle button
        // when a video is ready.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = { playerViewModel.previous() },
                modifier = Modifier.size(56.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipPrevious,
                    contentDescription = "Previous",
                    modifier = Modifier.size(36.dp),
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(
                onClick = {
                    if (audioFallbackActive) {
                        playerViewModel.togglePlayPause()
                    } else if (videoState is VideoUiState.Ready) {
                        if (videoPlayer.isPlaying) videoPlayer.pause() else videoPlayer.play()
                    }
                },
                modifier = Modifier.size(72.dp),
            ) {
                Icon(
                    imageVector = if (transportIsPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (transportIsPlaying) "Pause" else "Play",
                    tint = accent,
                    modifier = Modifier.size(56.dp),
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(
                onClick = { playerViewModel.next() },
                modifier = Modifier.size(56.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipNext,
                    contentDescription = "Next",
                    modifier = Modifier.size(36.dp),
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        TextButton(
            onClick = onBackToSong,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        ) {
            Text("Back to song", color = accent)
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

/** How long a Ready resolve gets to reach STATE_READY before the load is treated as failed. */
private const val VIDEO_LOAD_TIMEOUT_MS = 10_000L

/**
 * Strip http(s) URLs from a [PlaybackException] message before it
 * is logged — the message can carry the signed stream URL, which
 * must never reach the Diagnostics log.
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
private fun httpResponseCode(error: PlaybackException): Int? {
    var cause: Throwable? = error.cause
    while (cause != null) {
        if (cause is HttpDataSource.InvalidResponseCodeException) {
            return cause.responseCode.takeIf { it != -1 }
        }
        cause = cause.cause
    }
    return null
}

/** "0:07" / "3:12" for the video seek bar. */
private fun formatVideoTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}

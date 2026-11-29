package com.mozammil.octave.domain.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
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
import com.mozammil.octave.data.repository.DownloadsRepository
import com.mozammil.octave.data.repository.LibraryRepository
import com.mozammil.octave.domain.downloads.DownloadManager
import com.mozammil.octave.domain.downloads.NetworkStatus
import com.mozammil.octave.model.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
        } catch (_: Exception) {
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
        ExoPlayer.Builder(context)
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
            .build().apply {
                addListener(playerListener)
                playerCreated = true
            }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _isPlaying.value = isPlaying
            // Slice 2.3d: the first transition to playing makes the
            // MediaSession real for the system (QS tile, lock screen,
            // notification). Idempotent — the gate connects once.
            if (isPlaying) ensureMediaSession()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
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

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (!playerCreated) return
            _isPlaying.value = player.isPlaying
            if (playbackState == Player.STATE_READY) {
                val duration = player.duration
                _durationMs.value = if (duration > 0) duration else 0L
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
                // Slice 2.1b: the queue advances on its own — repeat
                // ONE replays the track, shuffle picks a random next
                // track, otherwise the next track plays (wrapping to
                // the start when repeat is ALL).
                advanceAfterTrackEnd()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _error.value = error.message ?: "Playback failed"
            _isPlaying.value = false
        }
    }

    init {
        // Poll position/duration every 500 ms while the app is alive.
        // Guarded by playerCreated so polling never forces player creation.
        scope.launch {
            while (true) {
                delay(500)
                if (playerCreated) {
                    _positionMs.value = player.currentPosition.coerceAtLeast(0L)
                    val duration = player.duration
                    _durationMs.value = if (duration > 0) duration else 0L
                }
            }
        }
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
        _positionMs.value = 0L
        _durationMs.value = 0L
        _currentStream.value = null

        scope.launch {
            // Offline rule: downloaded file first, no resolve at all.
            val local = withContext(Dispatchers.IO) {
                runCatching { downloadsRepository.localDownloadFor(track.videoId) }
                    .getOrNull()
            }
            if (local?.file != null) {
                playLocalFile(track, local)
                return@launch
            }

            // Honest offline state: no network and nothing downloaded.
            if (!networkStatus.isOnline()) {
                _error.value = "You're offline — this song isn't downloaded"
                _isPlaying.value = false
                return@launch
            }

            val streamResult = try {
                withContext(Dispatchers.IO) {
                    searchRepository.getResolvedStream(track.videoId)
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Could not load this song"
                _isPlaying.value = false
                return@launch
            }

            val resolved = streamResult.getOrNull()
            if (resolved == null || resolved.url.isBlank()) {
                _error.value = "Could not load this song"
                _isPlaying.value = false
                return@launch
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

            recordPlayAsync(track)

            player.setMediaItem(mediaItem)
            player.prepare()
            player.play()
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

        recordPlayAsync(track)

        player.setMediaItem(mediaItem)
        player.prepare()
        player.play()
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
        if (player.isPlaying) player.pause() else player.play()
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
        mediaControllerFuture?.let { MediaController.releaseFuture(it) }
        mediaControllerFuture = null
        mediaSessionGate.onSessionReleased()
        if (playerCreated) player.release()
        supervisorJob.cancel()
    }
}

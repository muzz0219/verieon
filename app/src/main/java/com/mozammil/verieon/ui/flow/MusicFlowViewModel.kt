package com.mozammil.verieon.ui.flow

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import com.mozammil.verieon.data.cache.OctaveCache
import com.mozammil.verieon.data.cache.OctaveDataSourceFactory
import com.mozammil.verieon.data.cache.StreamBytePrefetcher
import com.mozammil.verieon.data.cache.VIDEO_BYTE_PREFETCH_MAX_BYTES
import com.mozammil.verieon.data.cache.videoStreamCacheKey
import com.mozammil.verieon.data.innertube.ResolvedStream
import com.mozammil.verieon.data.innertube.SearchRepository
import com.mozammil.verieon.data.innertube.VideoQuality
import com.mozammil.verieon.data.innertube.VideoQualityStore
import com.mozammil.verieon.data.innertube.VideoStreams
import com.mozammil.verieon.data.innertube.estimatedBandwidthBps
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.domain.downloads.NetworkStatus
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Music Flow (Dec 2026, Echo's swipe reel, own code): a
 * full-screen vertical reel driven by the ONE audio path — the
 * service player. The reel never plays anything itself; it only
 * steers [PlayerManager].
 *
 * Feed (taste + mood matched — the standing Smart Queue rule):
 * the reel shows the player's queue. When the queue is just the
 * one playing song, the reel seeds it from /next radio for that
 * song (dedupe via [RadioQueueDeduper], the same two-layer dedupe
 * as search radio — no two versions of one song), appended with
 * [PlayerManager.enqueueAll] so the playing song is NEVER
 * restarted by opening the reel. Past that seed the player's own
 * queue-end chain (radio → Brain batch → local Smart Queue) keeps
 * the reel endless, exactly like Up Next does.
 *
 * Settings (Echo §9.7) all have real behaviour here: autoplay
 * starts playback on open; auto-next is honoured by the screen's
 * end-of-track pause (see MusicFlowScreen); animated background
 * drives the zoom; lyrics gates the synced lines; cellular
 * prefetch warms the next reel track on mobile data (Wi-Fi always
 * prefetches); hide recent filters recently played songs out of a
 * freshly built feed.
 */
@HiltViewModel
class MusicFlowViewModel @Inject constructor(
    val playerManager: PlayerManager,
    private val preferencesStore: PreferencesStore,
    private val searchRepository: SearchRepository,
    private val libraryRepository: LibraryRepository,
    private val networkStatus: NetworkStatus,
    private val qualityStore: VideoQualityStore,
    @ApplicationContext private val appContext: Context,
    private val octaveCache: OctaveCache,
    private val bytePrefetcher: StreamBytePrefetcher,
) : ViewModel() {

    /**
     * v1.2 — the reel video player's data source: videos read
     * through the shared stream cache, so a page whose bytes were
     * prefetched starts from the cache instead of a cold fetch.
     * Same UA as the plain source before.
     */
    val videoDataSourceFactory: DataSource.Factory =
        OctaveDataSourceFactory(
            appContext,
            octaveCache,
            DefaultHttpDataSource.Factory()
                .setUserAgent("Verieon/1.0 (Android)"),
        )

    val queue = playerManager.queue
    val currentIndex = playerManager.currentIndex
    val currentTrack = playerManager.currentTrack
    val isPlaying = playerManager.isPlaying
    val positionMs = playerManager.positionMs
    val durationMs = playerManager.durationMs

    val enabled: StateFlow<Boolean> = preferencesStore.musicFlowEnabled.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )
    val autoplay: StateFlow<Boolean> = preferencesStore.musicFlowAutoplay.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )
    val autoNext: StateFlow<Boolean> = preferencesStore.musicFlowAutoNext.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )
    val animatedBg: StateFlow<Boolean> = preferencesStore.musicFlowAnimatedBg.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )
    val lyricsEnabled: StateFlow<Boolean> = preferencesStore.musicFlowLyrics.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )
    val cellularPrefetch: StateFlow<Boolean> =
        preferencesStore.musicFlowCellularPrefetch.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )
    val hideRecent: StateFlow<Boolean> = preferencesStore.musicFlowHideRecent.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    /** Whether the currently playing (reel) track is liked. */
    val isCurrentLiked: StateFlow<Boolean> = currentTrack
        .flatMapLatest { track ->
            if (track == null) flowOf(false)
            else libraryRepository.isLiked(track.videoId)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    /** How many recent history entries the hide-recent filter checks. */
    private companion object {
        const val RECENT_WINDOW = 50
    }

    /**
     * Music Flow video (Dec 2026): expiry-checked cache of the
     * Video tab's progressive video streams (itag 22 → 18), keyed
     * by videoId. The reel resolves a page's video when the page
     * is composed (prefetch) and re-uses it when the page becomes
     * current — the bind never waits on a cold resolve. A stale
     * (expired signed URL) entry re-resolves instead of handing
     * the player a dead link.
     *
     * Hotfix 1 (Dec 2026): the cache holds BOTH itags per video;
     * [resolveVideo] picks the stream for the user's quality
     * choice (Auto = adaptive on the measured bandwidth).
     */
    private val videoStreamCache = mutableMapOf<String, VideoStreams>()

    /** Qualities the current reel video can honestly offer. */
    private val _currentVideoQualities =
        MutableStateFlow<List<VideoQuality>>(emptyList())
    val currentVideoQualities: StateFlow<List<VideoQuality>> =
        _currentVideoQualities.asStateFlow()

    /** The user's quality choice (shared with the Video tab). */
    val selectedQuality: StateFlow<VideoQuality> = qualityStore.selected

    fun selectQuality(quality: VideoQuality) = qualityStore.select(quality)

    suspend fun resolveVideo(
        videoId: String,
        forceRefresh: Boolean = false,
    ): Result<ResolvedStream> {
        val now = System.currentTimeMillis()
        val cached = if (!forceRefresh) {
            videoStreamCache[videoId]?.takeIf { it.hasFresh(now) }
        } else {
            null
        }
        val streams = cached ?: run {
            val result = searchRepository.getVideoStreams(videoId)
            val resolved = result.getOrNull()
                ?: return Result.failure(
                    result.exceptionOrNull()
                        ?: IllegalStateException("No video for this song"),
                )
            videoStreamCache[videoId] = resolved
            resolved
        }
        if (videoId == currentTrack.value?.videoId) {
            _currentVideoQualities.value = streams.availableQualities(now)
        }
        val picked = streams.pick(
            quality = qualityStore.selected.value,
            estimatedBandwidthBps = estimatedBandwidthBps(appContext),
            nowMs = now,
        ) ?: return Result.failure(
            IllegalStateException("No video stream for this quality"),
        )
        return Result.success(picked)
    }

    /**
     * Refuse [clientName] for [videoId] for 10 minutes (403 path,
     * Echo's window) — the Wave video re-resolve hook: after a
     * 2004 the controller excludes the client that minted the dead
     * URL and re-resolves through the fresh resolver instead.
     */
    fun excludeVideoClient(videoId: String, clientName: String) {
        if (clientName.isBlank()) return
        searchRepository.excludeClient(videoId, clientName)
    }

    /**
     * Warm a page's video stream: always on Wi-Fi, on mobile data
     * only when the cellular-prefetch setting is on (same gate as
     * the audio prefetch). Silent on failure — the track just
     * resolves normally when its page becomes current.
     *
     * v1.2 — warming now also caches the video's first bytes, so
     * the page starts from cached bytes instead of a cold fetch.
     */
    fun prefetchVideo(videoId: String) {
        if (videoId.isBlank()) return
        viewModelScope.launch {
            runCatching {
                val cellular = preferencesStore.musicFlowCellularPrefetch.first()
                if (networkStatus.isWifi() || cellular) {
                    val stream = resolveVideo(videoId).getOrNull() ?: return@runCatching
                    bytePrefetcher.prefetch(
                        videoStreamCacheKey(videoId, stream.format.itag),
                        stream,
                        VIDEO_BYTE_PREFETCH_MAX_BYTES,
                    )
                }
            }
        }
    }

    /**
     * Hotfix 3: the video-ended advance must play. When a reel video
     * ends, the screen's ended handler advances the player (next()
     * or the queue-end chain) and the service starts playing — but
     * the settled-page effect then reads `wasPlaying` off the ENDED
     * video (already false), pauses the service and binds the next
     * video paused. This flag records that the advance was an
     * auto-advance, so the effect binds the next video playing
     * instead. Set by the screen before it advances; consumed
     * exactly once by the settled-page effect on the next bind.
     * Plain var: only ever touched from the main-thread effects.
     */
    private var autoAdvanced = false

    /** Mark the next page bind as an auto-advance (a video ended). */
    fun markAutoAdvance() {
        autoAdvanced = true
    }

    /**
     * Consume the auto-advance mark; true only for the bind that
     * follows a video end. Manual swipes see false and keep the
     * existing wasPlaying behaviour.
     */
    fun takeAutoAdvance(): Boolean {
        val value = autoAdvanced
        autoAdvanced = false
        return value
    }

    /**
     * The current page's video ended on the LAST queue item with
     * auto-next on: hand the track's end back to the service
     * player (seek to its duration and play) so its own
     * STATE_ENDED fires and the queue-end chain (radio → Brain →
     * Smart Queue) appends and advances — the reel stays endless
     * instead of stopping at a dead video. Returns false (a no-op)
     * when the duration is unknown.
     */
    fun continueAfterVideoEnded(): Boolean {
        val duration = durationMs.value
        if (duration <= 0L) return false
        playerManager.seekTo(duration)
        if (!isPlaying.value) playerManager.togglePlayPause()
        return true
    }

    private var seeded = false

    /**
     * Build the reel feed once per screen visit.
     * (fix/musicflow-arm-radio): radio is armed for the current
     * track on EVERY finite queue — a 2-song manual queue used to
     * return below with no seed at all, so the reel stopped after
     * it. The /next fetch that used to live here for the 1-song
     * case now lives in [PlayerManager.ensureRadioFor] (one fetch,
     * no duplicate appends — the old fetch and the arming fetch
     * would have appended the same page twice); the hide-recent
     * set is passed through as the exclusion. A queue with
     * upcoming tracks is the feed as-is. Nothing playing →
     * nothing to seed.
     */
    fun ensureSeed() {
        if (seeded) return
        seeded = true
        val current = currentTrack.value ?: return
        viewModelScope.launch {
            val recent = if (preferencesStore.musicFlowHideRecent.first()) {
                runCatching {
                    libraryRepository.history().first()
                        .take(RECENT_WINDOW).map { it.videoId }.toSet()
                }.getOrDefault(emptySet())
            } else {
                emptySet()
            }
            playerManager.ensureRadioFor(current, excludeVideoIds = recent)
            maybeAutoplay()
        }
    }

    /** Autoplay: start playback on open when the setting is on. */
    private fun maybeAutoplay() {
        viewModelScope.launch {
            if (preferencesStore.musicFlowAutoplay.first() &&
                queue.value.isNotEmpty() && !isPlaying.value
            ) {
                playerManager.togglePlayPause()
            }
        }
    }

    /**
     * The settled reel page drives the player. [PlayerManager.jumpTo]
     * moves without resetting the radio state, so the continuation,
     * deduper and Brain injection survive every swipe. A no-op
     * when the page is already playing.
     */
    fun onPageChanged(index: Int) {
        if (queue.value.isEmpty()) return
        if (index != currentIndex.value) {
            playerManager.jumpTo(index)
        }
        prefetchNext(index)
    }

    /**
     * Warm the next reel track's stream: always on Wi-Fi, on mobile
     * data only when the cellular-prefetch setting is on. Silent on
     * failure — the track just resolves normally when it plays.
     */
    private fun prefetchNext(index: Int) {
        val next = queue.value.getOrNull(index + 1) ?: return
        viewModelScope.launch {
            val cellular = preferencesStore.musicFlowCellularPrefetch.first()
            if (networkStatus.isWifi() || cellular) {
                playerManager.prefetchTrack(next.videoId)
            }
        }
    }

    fun togglePlayPause() = playerManager.togglePlayPause()

    fun next() = playerManager.next()

    fun previous() = playerManager.previous()

    fun toggleLike() {
        val track = currentTrack.value ?: return
        viewModelScope.launch {
            runCatching { libraryRepository.toggleLike(track) }
        }
    }

    /**
     * Launch (1 Dec 2026): Reels-style double-tap to like — always
     * LIKES, never unlikes (like Instagram Reels). Uses the same
     * persisted liked-songs store as the heart button, the mini
     * player and the full player, so a double-tap like shows as
     * liked on the heart, and vice versa.
     */
    fun likeCurrent() {
        val track = currentTrack.value ?: return
        viewModelScope.launch {
            runCatching { libraryRepository.like(track) }
        }
    }

    /** The off-state screen's enable button. */
    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setMusicFlowEnabled(enabled) }
    }
}

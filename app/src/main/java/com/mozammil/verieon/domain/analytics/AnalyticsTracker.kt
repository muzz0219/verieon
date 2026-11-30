package com.mozammil.verieon.domain.analytics

import com.mozammil.verieon.BuildConfig
import com.mozammil.verieon.data.backend.AnalyticsEvent
import com.mozammil.verieon.data.backend.VerieonBackend
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.domain.player.PlayerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Anonymous usage analytics (integrations, 30 Nov 2026).
 *
 * Sends the events the dashboard's Stats tab counts — installs,
 * app opens, stream starts/heartbeats/ends, room creates/joins —
 * to `POST /v1/events` (API.md §3). No personal data: the only
 * identifier is a random UUID made once on first launch and
 * stored on the device. Events are batched (max 50) and flushed
 * periodically; a failed flush is re-queued, never lost silently,
 * never retried in a tight loop.
 *
 * Honest limits:
 * - When "Pause listen history" is on, no stream events are sent
 *   at all — the setting means "stop recording songs you play",
 *   and that covers the anonymous counts too. Install / app-open
 *   (no song data) still go.
 * - `durationMs` on heartbeats/ends is the ms played since the
 *   last report only — never the whole session — so the dashboard
 *   never double-counts listening time.
 */
@Singleton
class AnalyticsTracker @Inject constructor(
    private val backend: VerieonBackend,
    private val preferencesStore: PreferencesStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()

    @Volatile
    private var cachedDeviceId: String? = null

    private val pending = ArrayList<AnalyticsEvent>()
    private var flushJob: Job? = null
    private var trackingJob: Job? = null

    /**
     * The anonymous device id, creating it on first use. Returns
     * whether it was just created — the caller sends `install`
     * exactly then, once, ever.
     */
    suspend fun deviceId(): Pair<String, Boolean> {
        cachedDeviceId?.let { return it to false }
        val stored = preferencesStore.analyticsDeviceId.first()
        if (stored != null) {
            cachedDeviceId = stored
            return stored to false
        }
        val fresh = UUID.randomUUID().toString()
        preferencesStore.setAnalyticsDeviceId(fresh)
        cachedDeviceId = fresh
        return fresh to true
    }

    /** Queue one event; flushes soon (immediately past 10 queued). */
    fun track(event: AnalyticsEvent) {
        synchronized(lock) { pending.add(event) }
        val size = synchronized(lock) { pending.size }
        if (size >= 10) {
            flushJob?.cancel()
            flushJob = scope.launch { flush() }
        } else if (flushJob?.isActive != true) {
            flushJob = scope.launch {
                delay(30_000)
                flush()
            }
        }
    }

    fun trackInstall() = track(AnalyticsEvent("install"))
    fun trackAppOpen() = track(AnalyticsEvent("app_open"))
    fun trackRoomCreated() = track(AnalyticsEvent("room_created"))
    fun trackRoomJoined() = track(AnalyticsEvent("room_joined"))

    /** Sends up to 50 queued events; failures stay queued. */
    suspend fun flush() {
        val (id, _) = runCatching { deviceId() }.getOrNull() ?: return
        val batch = synchronized(lock) {
            if (pending.isEmpty()) return
            val take = pending.take(50)
            repeat(take.size) { pending.removeAt(0) }
            take
        }
        runCatching {
            backend.postEvents(id, BuildConfig.VERSION_NAME, batch)
        }.onFailure {
            // Back on the queue (capped — an offline week must not
            // grow the list without bound).
            synchronized(lock) {
                pending.addAll(0, batch)
                while (pending.size > 200) pending.removeAt(pending.lastIndex)
            }
        }
    }

    /**
     * Watches the player and emits stream events. Call once, from
     * app start. Safe to call twice — the second call is a no-op.
     * Never touches playback; it only observes public flows.
     */
    fun startPlaybackTracking(playerManager: PlayerManager) {
        if (trackingJob?.isActive == true) return
        trackingJob = scope.launch {
            var currentVideoId: String? = null
            var currentTitle: String? = null
            var playing = false
            var lastReportWallMs = System.currentTimeMillis()

            // Heartbeat ticker: every ~60 s while playing.
            val heartbeatJob = launch {
                while (true) {
                    delay(60_000)
                    val id = currentVideoId
                    if (playing && id != null && !historyPaused()) {
                        val now = System.currentTimeMillis()
                        track(
                            AnalyticsEvent(
                                type = "stream_heartbeat",
                                videoId = id,
                                durationMs = (now - lastReportWallMs).coerceAtLeast(0L),
                            ),
                        )
                        lastReportWallMs = now
                    }
                }
            }

            try {
                combine(
                    playerManager.currentTrack,
                    playerManager.isPlaying,
                ) { track, isPlaying -> track to isPlaying }
                    .collect { (track, isPlaying) ->
                        val now = System.currentTimeMillis()
                        val newVideoId = track?.videoId
                        if (newVideoId != currentVideoId) {
                            // Track changed: close the old stream.
                            if (currentVideoId != null && playing && !historyPaused()) {
                                track(
                                    AnalyticsEvent(
                                        type = "stream_end",
                                        videoId = currentVideoId,
                                        durationMs = (now - lastReportWallMs)
                                            .coerceAtLeast(0L),
                                    ),
                                )
                            }
                            currentVideoId = newVideoId
                            currentTitle = track?.title
                            lastReportWallMs = now
                            if (newVideoId != null && isPlaying && !historyPaused()) {
                                track(
                                    AnalyticsEvent(
                                        type = "stream_start",
                                        videoId = newVideoId,
                                        title = currentTitle,
                                    ),
                                )
                            }
                        } else if (isPlaying != playing) {
                            // Same track, play state flipped.
                            if (isPlaying) {
                                lastReportWallMs = now
                                if (newVideoId != null && !historyPaused()) {
                                    track(
                                        AnalyticsEvent(
                                            type = "stream_start",
                                            videoId = newVideoId,
                                            title = currentTitle,
                                        ),
                                    )
                                }
                            } else if (currentVideoId != null && !historyPaused()) {
                                track(
                                    AnalyticsEvent(
                                        type = "stream_end",
                                        videoId = currentVideoId,
                                        durationMs = (now - lastReportWallMs)
                                            .coerceAtLeast(0L),
                                    ),
                                )
                            }
                        }
                        playing = isPlaying
                    }
            } finally {
                heartbeatJob.cancel()
            }
        }
    }

    private suspend fun historyPaused(): Boolean =
        runCatching { preferencesStore.pauseListenHistory.first() }.getOrDefault(false)
}

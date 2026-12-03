package com.mozammil.verieon.data.integrations

import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One ListenBrainz listen waiting to be (re)sent.
 *
 * [listenedAtSeconds] is the epoch second playback of the track
 * started — ListenBrainz wants the start time, not the scrobble
 * time.
 */
data class PendingListen(
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String?,
    val durationSeconds: Long?,
    val listenedAtSeconds: Long,
)

/** JSON codec for the pending-listen queue. Pure — unit-tested. */
object ListenBrainzPendingCodec {
    const val MAX_PENDING = 50

    fun encode(listens: List<PendingListen>): String {
        val array = JSONArray()
        for (listen in listens) {
            array.put(
                JSONObject().apply {
                    put("videoId", listen.videoId)
                    put("title", listen.title)
                    put("artist", listen.artist)
                    if (listen.album != null) put("album", listen.album)
                    if (listen.durationSeconds != null) {
                        put("durationSeconds", listen.durationSeconds)
                    }
                    put("listenedAtSeconds", listen.listenedAtSeconds)
                },
            )
        }
        return array.toString()
    }

    fun decode(json: String): List<PendingListen> {
        if (json.isBlank()) return emptyList()
        val array = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        val out = ArrayList<PendingListen>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val videoId = obj.optString("videoId")
            val title = obj.optString("title")
            val artist = obj.optString("artist")
            if (videoId.isBlank() || title.isBlank() || artist.isBlank()) continue
            out += PendingListen(
                videoId = videoId,
                title = title,
                artist = artist,
                album = obj.optString("album").takeIf { it.isNotBlank() },
                durationSeconds = if (obj.has("durationSeconds")) {
                    obj.optLong("durationSeconds")
                } else {
                    null
                },
                listenedAtSeconds = obj.optLong("listenedAtSeconds"),
            )
        }
        return out
    }
}

/**
 * ListenBrainz scrobbling observer (Integrations leftover, 1 Dec
 * 2026 — Echo settings #331–332).
 *
 * Watches playback — and only playback — from the outside: it
 * observes [PlayerManager]'s public flows and calls
 * [ListenBrainzClient]. It never touches the player, the queue or
 * the library, so playback cannot break because of it. Every
 * network failure is swallowed into the pending queue (max 50,
 * oldest dropped first) and the last-error line on the
 * ListenBrainz screen — a missed scrobble is a missed scrobble,
 * never a crash and never a retry storm.
 *
 * Scrobble rule: a track counts as played once at least half of
 * it — or 4 minutes, whichever comes first — has played, and only
 * for tracks at least 30 seconds long. A skip past the threshold
 * still counts (final chance on track change). The timestamp sent
 * is when playback of that track started.
 *
 * Respects "Pause listen history": when that is on, nothing is
 * sent to ListenBrainz either — scrobbling IS recording listening
 * history, just on someone else's server.
 *
 * Started once from [com.mozammil.verieon.OctaveApp.onCreate] via
 * a Hilt entry point. A fresh install with scrobbling off does
 * nothing at all — the observer checks the toggle first.
 */
@Singleton
class ListenBrainzScrobbleObserver @Inject constructor(
    private val playerManager: PlayerManager,
    private val preferencesStore: PreferencesStore,
    private val listenBrainzClient: ListenBrainzClient,
    private val tokenVault: ListenBrainzTokenVault,
) {
    companion object {
        /** Scrobble once 4 minutes have played, even for long tracks. */
        private const val FOUR_MINUTES_MS = 4 * 60 * 1000L

        /** Tracks shorter than this are never scrobbled. */
        private const val MIN_TRACK_DURATION_MS = 30 * 1000L

        /** True when this position counts as "played" for a scrobble. */
        fun isScrobbleEligible(positionMs: Long, durationMs: Long): Boolean {
            if (positionMs <= 0L) return false
            if (durationMs in 1 until MIN_TRACK_DURATION_MS) return false
            val threshold = if (durationMs > 0L) {
                minOf(durationMs / 2, FOUR_MINUTES_MS)
            } else {
                FOUR_MINUTES_MS
            }
            return positionMs >= threshold
        }

        private val TIME_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("d MMM, HH:mm")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var started = false
    private var noTokenErrorShown = false

    /** Idempotent — safe to call from Application.onCreate. */
    fun start() {
        if (started) return
        started = true
        scope.launch { observePlayback() }
    }

    private suspend fun observePlayback() {
        // Flush anything left pending from a previous run first.
        flushPending()
        var lastTrack: Track? = null
        var lastPositionMs = 0L
        var lastDurationMs = 0L
        var trackStartedAtSeconds = 0L
        var scrobbledCurrent = false

        combine(
            playerManager.currentTrack,
            playerManager.positionMs,
            playerManager.durationMs,
            playerManager.isPlaying,
            preferencesStore.listenBrainzEnabled,
            preferencesStore.pauseListenHistory,
        ) { values ->
            // The vararg combine overload hands the six latest
            // values as an array, in argument order.
            PlaybackSnapshot(
                track = values[0] as Track?,
                positionMs = values[1] as Long,
                durationMs = values[2] as Long,
                playing = values[3] as Boolean,
                scrobblingOn = values[4] as Boolean,
                historyPaused = values[5] as Boolean,
            )
        }.collect { snapshot ->
            val track = snapshot.track
            val active = snapshot.scrobblingOn && !snapshot.historyPaused
            if (track?.videoId != lastTrack?.videoId) {
                // Track changed: the previous one gets its final
                // chance (a skip at 60% still counts as played).
                lastTrack?.let { previous ->
                    if (!scrobbledCurrent && active &&
                        isScrobbleEligible(lastPositionMs, lastDurationMs)
                    ) {
                        scrobble(previous, trackStartedAtSeconds)
                        scrobbledCurrent = true
                    }
                }
                lastTrack = track
                lastPositionMs = 0L
                lastDurationMs = snapshot.durationMs
                trackStartedAtSeconds = System.currentTimeMillis() / 1000L
                scrobbledCurrent = false
            } else {
                lastPositionMs = snapshot.positionMs
                lastDurationMs = snapshot.durationMs
            }
            if (track != null && active && !scrobbledCurrent &&
                snapshot.playing &&
                isScrobbleEligible(snapshot.positionMs, snapshot.durationMs)
            ) {
                scrobble(track, trackStartedAtSeconds)
                scrobbledCurrent = true
            }
        }
    }

    private data class PlaybackSnapshot(
        val track: Track?,
        val positionMs: Long,
        val durationMs: Long,
        val playing: Boolean,
        val scrobblingOn: Boolean,
        val historyPaused: Boolean,
    )

    private suspend fun scrobble(track: Track, startedAtSeconds: Long) {
        if (track.videoId.isBlank() || track.title.isBlank() ||
            track.artist.isBlank()
        ) {
            return
        }
        val token = tokenVault.readToken()
        if (token.isNullOrBlank()) {
            if (!noTokenErrorShown) {
                noTokenErrorShown = true
                preferencesStore.setListenBrainzLastError(
                    "Scrobbling is on but no token is saved.",
                )
            }
            return
        }
        noTokenErrorShown = false
        val durationSeconds = track.durationSeconds
            ?.takeIf { it > 0 }
        val result = listenBrainzClient.submitListen(
            token = token,
            trackTitle = track.title,
            artist = track.artist,
            album = track.album,
            durationSeconds = durationSeconds,
            listenedAtSeconds = startedAtSeconds,
        )
        if (result.isSuccess) {
            recordSuccess(track)
            flushPending()
        } else {
            queuePending(track, startedAtSeconds)
            preferencesStore.setListenBrainzLastError(
                result.exceptionOrNull()?.message
                    ?: "ListenBrainz could not be reached.",
            )
        }
    }

    private suspend fun recordSuccess(track: Track) {
        val now = LocalDateTime.ofInstant(
            Instant.ofEpochMilli(System.currentTimeMillis()),
            ZoneId.systemDefault(),
        )
        preferencesStore.setListenBrainzLastScrobble(
            "${track.title} — ${track.artist} · ${TIME_FORMAT.format(now)}",
        )
        preferencesStore.setListenBrainzLastError(null)
        val count = preferencesStore.listenBrainzScrobbleCount.first()
        preferencesStore.setListenBrainzScrobbleCount(count + 1)
    }

    private suspend fun queuePending(track: Track, startedAtSeconds: Long) {
        val pending = ListenBrainzPendingCodec
            .decode(preferencesStore.listenBrainzPending.first())
            .toMutableList()
        if (pending.none { it.videoId == track.videoId }) {
            pending += PendingListen(
                videoId = track.videoId,
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationSeconds = track.durationSeconds?.takeIf { it > 0 },
                listenedAtSeconds = startedAtSeconds,
            )
        }
        while (pending.size > ListenBrainzPendingCodec.MAX_PENDING) {
            pending.removeAt(0)
        }
        preferencesStore.setListenBrainzPending(
            ListenBrainzPendingCodec.encode(pending),
        )
    }

    /** Retry queued listens, oldest first; keeps whatever still fails. */
    private suspend fun flushPending() {
        val token = tokenVault.readToken() ?: return
        if (!preferencesStore.listenBrainzEnabled.first()) return
        val pending = ListenBrainzPendingCodec
            .decode(preferencesStore.listenBrainzPending.first())
        if (pending.isEmpty()) return
        val remaining = pending.toMutableList()
        for (listen in pending) {
            val result = listenBrainzClient.submitListen(
                token = token,
                trackTitle = listen.title,
                artist = listen.artist,
                album = listen.album,
                durationSeconds = listen.durationSeconds,
                listenedAtSeconds = listen.listenedAtSeconds,
            )
            if (result.isSuccess) {
                remaining.remove(listen)
                val count = preferencesStore.listenBrainzScrobbleCount.first()
                preferencesStore.setListenBrainzScrobbleCount(count + 1)
            } else {
                // Stop at the first failure — the server is probably
                // down, and hammering it helps nobody.
                break
            }
        }
        preferencesStore.setListenBrainzPending(
            ListenBrainzPendingCodec.encode(remaining),
        )
    }
}

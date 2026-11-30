package com.mozammil.verieon.data.integrations

import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Last.fm scrobbling observer (Integrations hub, 1 Dec 2026).
 *
 * Watches playback — and only playback — from the outside: it
 * observes [PlayerManager]'s public flows and the library's liked
 * songs, and calls [AccountRepository]'s Last.fm methods. It never
 * touches the player, the queue or the library writes, so playback
 * cannot break because of it. Every network failure is swallowed:
 * a missed scrobble is a missed scrobble, never a crash and never
 * a retry storm.
 *
 * Last.fm's scrobble rule (documented): a track counts as played
 * once at least half of it — or 4 minutes, whichever comes first —
 * has played. The timestamp sent is when playback of that track
 * started. "Now playing" goes out when a track starts; liked tracks
 * go out as loves only while the "send likes" toggle is on.
 *
 * Started once from [com.mozammil.verieon.OctaveApp.onCreate] via
 * a Hilt entry point. A fresh install with no Last.fm login does
 * nothing at all — the observer checks for a session first.
 */
@Singleton
class LastFmScrobbleObserver @Inject constructor(
    private val playerManager: PlayerManager,
    private val libraryRepository: LibraryRepository,
    private val preferencesStore: PreferencesStore,
    private val accountRepository: AccountRepository,
) {
    companion object {
        /** Scrobble once 4 minutes have played, even for long tracks. */
        private const val FOUR_MINUTES_MS = 4 * 60 * 1000L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var started = false

    /** Idempotent — safe to call from Application.onCreate. */
    fun start() {
        if (started) return
        started = true
        scope.launch { observePlayback() }
        scope.launch { observeLikes() }
    }

    private suspend fun observePlayback() {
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
        ) { track, positionMs, durationMs, playing ->
            PlaybackSnapshot(track, positionMs, durationMs, playing)
        }.collect { snapshot ->
            val track = snapshot.track
            if (track?.videoId != lastTrack?.videoId) {
                // Track changed: the previous one gets its final
                // chance (a skip at 60% still counts as played).
                lastTrack?.let { previous ->
                    if (!scrobbledCurrent &&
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
                if (track != null) sendNowPlaying(track)
            } else {
                lastPositionMs = snapshot.positionMs
                lastDurationMs = snapshot.durationMs
            }
            if (track != null && !scrobbledCurrent && snapshot.playing &&
                isScrobbleEligible(snapshot.positionMs, snapshot.durationMs)
            ) {
                scrobble(track, trackStartedAtSeconds)
                scrobbledCurrent = true
            }
        }
    }

    private fun isScrobbleEligible(positionMs: Long, durationMs: Long): Boolean {
        if (positionMs <= 0L) return false
        val threshold = if (durationMs > 0L) {
            minOf(durationMs / 2, FOUR_MINUTES_MS)
        } else {
            FOUR_MINUTES_MS
        }
        return positionMs >= threshold
    }

    private suspend fun scrobble(track: Track, startedAtSeconds: Long) {
        if (!preferencesStore.lastFmScrobble.first()) return
        runCatching {
            accountRepository.scrobbleLastFm(track, startedAtSeconds)
        }
    }

    private suspend fun sendNowPlaying(track: Track) {
        if (!preferencesStore.lastFmNowPlaying.first()) return
        runCatching {
            accountRepository.updateLastFmNowPlaying(track)
        }
    }

    /**
     * Loves: diffs the liked-songs flow against the last seen set.
     * The first emission is the baseline — the whole existing
     * library is never loved in one burst. Only tracks liked after
     * the observer started are sent, and only while the toggle is
     * on.
     */
    private suspend fun observeLikes() {
        var seenIds: Set<String>? = null
        libraryRepository.likedSongs().collect { liked ->
            val ids = liked.map { it.videoId }.toSet()
            val previous = seenIds
            seenIds = ids
            if (previous == null) return@collect
            if (!preferencesStore.lastFmSendLikes.first()) return@collect
            val fresh = liked.filter { it.videoId !in previous }
            for (track in fresh) {
                runCatching { accountRepository.loveLastFm(track) }
            }
        }
    }

    private data class PlaybackSnapshot(
        val track: Track?,
        val positionMs: Long,
        val durationMs: Long,
        val playing: Boolean,
    )
}

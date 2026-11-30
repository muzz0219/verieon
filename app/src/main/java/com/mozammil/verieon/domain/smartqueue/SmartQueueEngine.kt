package com.mozammil.verieon.domain.smartqueue

import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.domain.content.ContentFilter
import com.mozammil.verieon.domain.smartqueue.SmartQueueScorer.ListeningHistory
import com.mozammil.verieon.domain.smartqueue.SmartQueueScorer.ScoredTrack
import com.mozammil.verieon.domain.smartqueue.SmartQueueScorer.TrackHistory
import com.mozammil.verieon.domain.smartqueue.SmartQueueScorer.toFeatures
import com.mozammil.verieon.model.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Smart AI Queue — the repo-backed engine (organisation pass).
 *
 * Builds the candidate pool from the user's own on-device library
 * (liked songs first, then listening history, most recent first)
 * and ranks it with the pure, deterministic
 * [SmartQueueScorer]. No network, no external AI API — the
 * library, the history and the skip log never leave the phone.
 *
 * The engine NEVER touches the manual queue. It only produces an
 * ordered suggestions list ([suggestions], for the QueueSheet to
 * show later as Up Next) and a single [pickNext] answer for the
 * moment the manual queue runs out. [PlayerManager] is the only
 * caller that appends a pick, and it does so only after the player
 * itself has exhausted the manual queue (STATE_ENDED) — the
 * manual order is never reordered, removed or replaced.
 *
 * Honesty note: a [Track] carries no genre / energy / tempo today
 * (InnerTube search returns none of them), so the scorer runs on
 * artist/album affinity + history + skips, and the energy/tempo
 * weights stay dormant until a real metadata source exists. The
 * engine does not invent those signals.
 */
@Singleton
class SmartQueueEngine @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val preferencesStore: PreferencesStore,
    private val contentFilter: ContentFilter,
) {

    /** Up Next suggestions for the track now playing (empty when off / unknown). */
    private val _suggestions = MutableStateFlow<List<ScoredTrack>>(emptyList())
    val suggestions: StateFlow<List<ScoredTrack>> = _suggestions.asStateFlow()

    /** Settings → Playback toggle, default ON. */
    val smartQueueEnabled: Flow<Boolean> = preferencesStore.smartQueueEnabled

    suspend fun isEnabled(): Boolean =
        runCatching { preferencesStore.smartQueueEnabled.first() }.getOrDefault(true)

    /**
     * Recompute Up Next for [current] against [manualQueue].
     * Best-effort: any failure leaves the previous list alone
     * (an empty list when nothing was computed yet) and never
     * throws — suggestions must never break playback.
     */
    suspend fun refreshSuggestions(current: Track?, manualQueue: List<Track>) {
        if (current == null) {
            _suggestions.value = emptyList()
            return
        }
        if (!isEnabled()) {
            _suggestions.value = emptyList()
            return
        }
        _suggestions.value =
            runCatching { rankFor(current, manualQueue) }.getOrDefault(emptyList())
    }

    /**
     * The single best next track once the manual queue is
     * exhausted, or null when Smart Queue is off, the library is
     * empty, or every candidate was repeatedly skipped. The caller
     * appends it after the manual queue — never inside it.
     */
    suspend fun pickNext(current: Track, manualQueue: List<Track>): Track? {
        if (!isEnabled()) return null
        return runCatching { rankFor(current, manualQueue).firstOrNull()?.track }
            .getOrNull()
    }

    /**
     * Candidate pool: liked songs first (the strongest taste
     * signal), then history most-recent-first, deduplicated, capped
     * at [SmartQueueScorer.MAX_CANDIDATES]. The scorer then drops
     * the current track, everything already in the manual queue,
     * and every repeatedly-skipped track.
     */
    private suspend fun rankFor(current: Track, manualQueue: List<Track>): List<ScoredTrack> {
        val liked = libraryRepository.likedSongs().first()
        val historyEntries = libraryRepository.historyEntries().first()
        val skipStats = libraryRepository.skipStats()
        val likedIds = liked.map { it.videoId }.toSet()

        val historyById = mutableMapOf<String, TrackHistory>()
        for (entry in historyEntries) {
            val skips = skipStats[entry.track.videoId]
            historyById[entry.track.videoId] = TrackHistory(
                playCount = entry.playCount,
                completedLastPlay = entry.completed,
                liked = entry.track.videoId in likedIds,
                totalSkips = skips?.totalSkips ?: 0,
                earlySkips = skips?.earlySkips ?: 0,
            )
        }
        // Liked songs with no history row still count as taste.
        for (track in liked) {
            if (track.videoId !in historyById) {
                historyById[track.videoId] = TrackHistory(liked = true)
            }
        }

        val pool = (liked + historyEntries.map { it.track })
            .distinctBy { it.videoId }
            // Content #210 / #211 / #253 / #254: a disliked song, a
            // blocked artist's song, an explicit track (when hidden)
            // or a video song (when hidden) never becomes a Smart
            // Queue pick. A failed filter read leaves the pool
            // alone — suggestions must never break playback.
            .let { candidates ->
                val snapshot = runCatching { contentFilter.snapshot() }.getOrNull()
                if (snapshot == null) candidates
                else candidates.filter { contentFilter.keepTrack(it, snapshot) }
            }
            .take(SmartQueueScorer.MAX_CANDIDATES)
        return SmartQueueScorer.rank(
            candidateTracks = pool,
            current = current.toFeatures(),
            history = ListeningHistory(historyById),
            excludeVideoIds = manualQueue.map { it.videoId }.toSet(),
        )
    }
}

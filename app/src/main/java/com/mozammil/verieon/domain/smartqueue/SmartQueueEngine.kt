package com.mozammil.verieon.domain.smartqueue

import com.mozammil.verieon.data.lastfm.LastFmClient
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.domain.player.QueueDedupe
import com.mozammil.verieon.domain.smartqueue.SmartQueueScorer.BrainExternalSignals
import com.mozammil.verieon.domain.smartqueue.SmartQueueScorer.ListeningHistory
import com.mozammil.verieon.domain.smartqueue.SmartQueueScorer.ScoredTrack
import com.mozammil.verieon.domain.smartqueue.SmartQueueScorer.SeedCandidate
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
 * [SmartQueueScorer]. The library, the history and the skip log
 * never leave the phone.
 *
 * The ONE network call this engine makes is the Brain's external
 * signal: [LastFmClient] asks Last.fm for tracks/artists similar
 * to the song now playing — only the current song's artist +
 * title leave the phone, on Last.fm's public endpoint, and only
 * to score the batch. A missing key, a failed lookup or no
 * network all mean the same thing: the external bonuses stay 0
 * and the batch scores on local signals alone. The engine never
 * scrobbles, never asks for a per-user key, and a Last.fm
 * failure can never break the queue.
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
    private val lastFmClient: LastFmClient,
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

    // --- Brain (queue-echo-rea.md §4) ------------------------------------
    //
    // Echo's RecommendationEngine, adapted: seeds from 30-day
    // most-played (top 100, fallback 20 most recent), liked boost,
    // time-of-day as a seed-ranking input; expansion over the /next
    // radio source (the caller fetches it — one source, two uses);
    // merge + two-layer dedupe + cap; composite Brain scoring
    // (local-stats base or flat discovery base for unplayed, plus
    // the external-similar bonuses — real Last.fm similar-track /
    // similar-artist matches from the baked-in default key, 0 when
    // the key is absent or the lookup fails); exclusions drop out
    // everywhere. Cold start is safe by construction: with no
    // history the seed list is empty and the batch scores radio
    // candidates on discovery + vibe alone — never an empty queue
    // or an error for a fresh user.

    companion object {
        /** Brain injection batch ("Runway"): 3 tracks at a time. */
        const val BRAIN_BATCH_SIZE = 3

        /** Seeds the expansion reads per batch (tapped song first, then history seeds). */
        const val MAX_BRAIN_SEEDS = 5

        /** Seed pool: last 30 days' most-played, top 100. */
        const val MAX_SEED_POOL = 100

        /** Seed fallback when the 30-day pool is empty: 20 most recent. */
        const val SEED_RECENT_FALLBACK = 20

        /** 30 days in milliseconds. */
        const val SEED_WINDOW_MS = 30L * 24L * 60L * 60L * 1000L
    }

    /**
     * Brain seeds: the top history seeds for expansion, best first.
     * Empty for a fresh user (no history) — the caller then expands
     * from the tapped song alone, and the batch still works.
     */
    suspend fun selectBrainSeeds(maxSeeds: Int = MAX_BRAIN_SEEDS): List<Track> =
        runCatching {
            val entries = libraryRepository.historyEntries().first()
            if (entries.isEmpty()) return@runCatching emptyList<Track>()
            val likedIds = libraryRepository.likedSongs().first()
                .map { it.videoId }.toSet()
            val now = System.currentTimeMillis()
            val windowStart = now - SEED_WINDOW_MS
            val recent = entries.filter { it.playedAt >= windowStart }
            val seedPool = if (recent.isNotEmpty()) {
                recent.sortedByDescending { it.playCount }.take(MAX_SEED_POOL)
            } else {
                entries.sortedByDescending { it.playedAt }.take(SEED_RECENT_FALLBACK)
            }
            val candidates = seedPool.map { entry ->
                SeedCandidate(
                    track = entry.track,
                    playCount = entry.playCount,
                    liked = entry.track.videoId in likedIds,
                    lastPlayedAtMs = entry.playedAt,
                )
            }
            SmartQueueScorer.rankSeeds(candidates, SmartQueueScorer.currentTimeOfDay(now))
                .take(maxSeeds.coerceAtLeast(0))
                .map { it.track }
        }.getOrDefault(emptyList())

    /**
     * One Brain batch ("Runway"): the next [count] tracks to inject
     * after the current song, Brain-scored from [radioCandidates]
     * (the /next expansion, tapped song first) merged with the
     * local taste pool.
     *
     * Merge, dedupe, cap (Echo's step 4): two-layer dedupe
     * (video ID + normalized title+artist) against each other and
     * against the manual queue + current track; exclusions and
     * repeatedly-skipped tracks dropped outright; composite Brain
     * score; sort desc; take [count]. Empty when Smart Queue is
     * off or nothing survives — the caller falls back to the plain
     * radio page, never to an error.
     */
    suspend fun generateBrainBatch(
        current: Track,
        manualQueue: List<Track>,
        radioCandidates: List<Track>,
        count: Int = BRAIN_BATCH_SIZE,
    ): List<ScoredTrack> {
        if (!isEnabled()) return emptyList()
        return runCatching {
            val (pool, history) = localPoolAndHistory()
            val excluded = runCatching {
                libraryRepository.excludedVideoIds().first()
            }.getOrDefault(emptySet())
            val excludeIds = manualQueue.map { it.videoId }.toSet() + excluded
            // External signal, once per batch (not per candidate):
            // Last.fm tracks/artists similar to the song now
            // playing. Its own runCatching, so a missing key, a
            // failed lookup or no network yields EMPTY and the
            // batch scores on local signals alone — a Last.fm
            // failure can never drop the batch.
            val similar = runCatching {
                lastFmClient.similarFor(current.artist, current.title)
            }.getOrDefault(LastFmClient.SimilarResult.EMPTY)
            // Radio candidates first (fresh discovery), then the
            // local pool; preseed = manual queue + current, so a
            // version of anything already queued (or playing) never
            // enters the batch.
            val merged = QueueDedupe.dedupeTracks(
                radioCandidates + pool,
                preseed = manualQueue + current,
            )
            val scored = merged.mapIndexedNotNull { index, track ->
                if (track.videoId.isBlank()) return@mapIndexedNotNull null
                if (track.videoId == current.videoId) return@mapIndexedNotNull null
                if (track.videoId in excludeIds) return@mapIndexedNotNull null
                val trackHistory = history.forTrack(track.videoId)
                if (SmartQueueScorer.isRepeatedlySkipped(trackHistory)) {
                    return@mapIndexedNotNull null
                }
                val scored = SmartQueueScorer.scoreBrainCandidate(
                    candidate = track.toFeatures(),
                    current = current.toFeatures(),
                    history = trackHistory,
                    external = BrainExternalSignals(
                        similarTrack = similar.isSimilarTrack(track),
                        similarArtist = similar.isSimilarArtist(track),
                    ),
                    track = track,
                )
                IndexedScored(index, trackHistory.playCount, scored)
            }
            scored.sortedWith(
                compareByDescending<IndexedScored> { it.scored.score }
                    .thenByDescending { it.playCount }
                    .thenBy { it.index },
            ).take(count.coerceAtLeast(0)).map { it.scored }
        }.getOrDefault(emptyList())
    }

    private data class IndexedScored(
        val index: Int,
        val playCount: Int,
        val scored: ScoredTrack,
    )

    /** "Not Interested" from the queue sheet: exclude + never return. */
    suspend fun markNotInterested(track: Track) {
        runCatching { libraryRepository.markNotInterested(track) }
    }

    /** The local taste pool + history map behind [rankFor] / [generateBrainBatch]. */
    private suspend fun localPoolAndHistory(): Pair<List<Track>, ListeningHistory> {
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
            .take(SmartQueueScorer.MAX_CANDIDATES)
        return pool to ListeningHistory(historyById)
    }

    /**
     * Candidate pool: liked songs first (the strongest taste
     * signal), then history most-recent-first, deduplicated, capped
     * at [SmartQueueScorer.MAX_CANDIDATES]. The scorer then drops
     * the current track, everything already in the manual queue,
     * every "Not Interested" exclusion, and every repeatedly-skipped
     * track.
     */
    private suspend fun rankFor(current: Track, manualQueue: List<Track>): List<ScoredTrack> {
        val (pool, history) = localPoolAndHistory()
        val excluded = runCatching {
            libraryRepository.excludedVideoIds().first()
        }.getOrDefault(emptySet())
        return SmartQueueScorer.rank(
            candidateTracks = pool,
            current = current.toFeatures(),
            history = history,
            excludeVideoIds = manualQueue.map { it.videoId }.toSet() + excluded,
        )
    }
}

package com.mozammil.verieon.domain.smartqueue

import com.mozammil.verieon.model.Track

/**
 * Smart AI Queue — deterministic on-device scorer (organisation pass).
 *
 * The queue adapts to the listener's taste and keeps the vibe
 * consistent: no jarring mood jumps (a low-energy song is not
 * followed by a high-energy one). Everything runs on-device from
 * signals the app already has — no external AI API, no network
 * calls for this feature.
 *
 * ## Signals (all honest — nothing invented)
 * - Song metadata the app actually carries: artist, album, and —
 *   ONLY when present — genre, energy (0..1) and tempo (BPM).
 *   Today InnerTube search returns no genre / energy / tempo for a
 *   [Track], so those weights stay dormant (null) and the scorer
 *   falls back to artist/genre affinity + history. A null signal
 *   contributes exactly 0 and earns no reason label.
 * - Listening history: play counts, repeats, completed last play
 *   (positive), liked songs (strong positive).
 * - Skip behaviour: tracks skipped repeatedly — especially within
 *   the first seconds (early skips) — are strongly down-ranked, and
 *   a track skipped repeatedly is excluded outright.
 *
 * ## What this module NEVER does
 * - It never labels a mood the metadata does not support. There is
 *   no "sad" / "party" tag anywhere here; [ScoreReason] only names
 *   signals that genuinely fired (same artist, liked, close energy
 *   …). The UI must not render a mood badge from a score.
 * - It never reorders, removes or replaces anything the user
 *   arranged by hand. [rank] only orders *candidates* for auto-play
 *   / Up Next, and [appendSuggestions] only appends after the
 *   manual queue, in its original order. The manual queue is sacred.
 *
 * Deterministic: same inputs → same order, every time. No
 * randomness, no wall-clock, no black box. Ties break on play
 * count, then on the candidate's original position.
 */
object SmartQueueScorer {

    /** How many Up Next suggestions the engine keeps at most. */
    const val MAX_SUGGESTIONS = 10

    /** Candidate pool cap in the engine (liked + played, most recent first). */
    const val MAX_CANDIDATES = 200

    /**
     * A skip counts as "early" when the user bailed within the first
     * 10 seconds, or within the first 10% of the track — whichever
     * the stored timings support. Early skips weigh double: the
     * listener rejected the song almost immediately.
     */
    const val EARLY_SKIP_WINDOW_MS = 10_000L

    /** A track with this many skips (or this many early skips) never auto-plays. */
    const val REPEATED_SKIP_TOTAL = 3
    const val REPEATED_SKIP_EARLY = 2

    // --- Weights (documented, so a score can always be explained) ---
    const val WEIGHT_LIKED = 0.35f
    const val WEIGHT_PER_PLAY = 0.05f
    const val MAX_PLAY_BONUS = 0.20f
    const val WEIGHT_COMPLETED_LAST_PLAY = 0.10f
    const val WEIGHT_SAME_ARTIST = 0.25f
    const val WEIGHT_SAME_ALBUM = 0.10f
    const val WEIGHT_SAME_GENRE = 0.20f
    /** Energy closeness: +0.15 when identical, -0.15 when opposite. */
    const val WEIGHT_ENERGY = 0.15f
    /** Tempo closeness: +0.10 when identical, -0.10 when opposite. */
    const val WEIGHT_TEMPO = 0.10f
    const val PENALTY_PER_SKIP = -0.08f
    const val MAX_SKIP_PENALTY = -0.24f
    const val PENALTY_PER_EARLY_SKIP = -0.12f
    const val MAX_EARLY_SKIP_PENALTY = -0.24f

    /** Energy counts as "close" (earns its reason label) within this gap. */
    const val ENERGY_CLOSE_GAP = 0.20f

    /** Tempo counts as "close" within this relative difference. */
    const val TEMPO_CLOSE_RATIO = 0.15f

    /**
     * The per-track signals the scorer reads. [genre], [energy] and
     * [tempoBpm] are null when the metadata does not carry them —
     * null means "unknown", never a guessed value.
     */
    data class TrackFeatures(
        val videoId: String,
        val title: String,
        val artist: String,
        val album: String?,
        val genre: String? = null,
        val energy: Float? = null,
        val tempoBpm: Float? = null,
    )

    /** What the app knows about one track from the user's own behaviour. */
    data class TrackHistory(
        val playCount: Int = 0,
        /** True when the track's most recent play ran to completion. */
        val completedLastPlay: Boolean = false,
        val liked: Boolean = false,
        val totalSkips: Int = 0,
        val earlySkips: Int = 0,
    )

    /** The user's taste, keyed by videoId. Missing = never played. */
    data class ListeningHistory(
        val byVideoId: Map<String, TrackHistory> = emptyMap(),
    ) {
        fun forTrack(videoId: String): TrackHistory =
            byVideoId[videoId] ?: TrackHistory()
    }

    /**
     * One scoring signal that genuinely fired. The labels are
     * deliberately factual — "Same artist", "Liked" — never a mood
     * claim ("because it is sad"). The UI may show these verbatim.
     */
    enum class ScoreReason {
        SAME_ARTIST,
        SAME_ALBUM,
        SAME_GENRE,
        ENERGY_CLOSE,
        TEMPO_CLOSE,
        LIKED,
        OFTEN_PLAYED,
        COMPLETED_LAST_PLAY,
    }

    /** A candidate with its deterministic score and honest reasons. */
    data class ScoredTrack(
        val track: Track,
        val score: Float,
        val reasons: List<ScoreReason>,
    )

    /** [Track] → features. Genre/energy/tempo are unknown today, so null. */
    fun Track.toFeatures(): TrackFeatures =
        TrackFeatures(videoId, title, artist, album)

    /** Human label for a reason, safe to show in the UI as-is. */
    fun reasonLabel(reason: ScoreReason): String = when (reason) {
        ScoreReason.SAME_ARTIST -> "Same artist"
        ScoreReason.SAME_ALBUM -> "Same album"
        ScoreReason.SAME_GENRE -> "Same genre"
        ScoreReason.ENERGY_CLOSE -> "Similar energy"
        ScoreReason.TEMPO_CLOSE -> "Similar tempo"
        ScoreReason.LIKED -> "Liked"
        ScoreReason.OFTEN_PLAYED -> "Played often"
        ScoreReason.COMPLETED_LAST_PLAY -> "Played through"
    }

    /** True when the user has rejected this track repeatedly — it must never auto-play. */
    fun isRepeatedlySkipped(history: TrackHistory): Boolean =
        history.totalSkips >= REPEATED_SKIP_TOTAL ||
            history.earlySkips >= REPEATED_SKIP_EARLY

    /**
     * Score one [candidate] against the [current] track.
     * Pure and deterministic. Signals that are unknown contribute 0.
     * [track] is the full track the score belongs to (artwork,
     * duration); it defaults to a snapshot built from [candidate].
     */
    fun score(
        candidate: TrackFeatures,
        current: TrackFeatures,
        history: TrackHistory,
        track: Track = Track(
            candidate.videoId,
            candidate.title,
            candidate.artist,
            candidate.album,
            durationSeconds = null,
            thumbnailUrl = null,
        ),
    ): ScoredTrack {
        var score = 0f
        val reasons = mutableListOf<ScoreReason>()

        // --- Taste: what the user already did with this track. ---
        if (history.liked) {
            score += WEIGHT_LIKED
            reasons += ScoreReason.LIKED
        }
        if (history.playCount > 0) {
            score += (WEIGHT_PER_PLAY * history.playCount).coerceAtMost(MAX_PLAY_BONUS)
            if (history.playCount >= 3) reasons += ScoreReason.OFTEN_PLAYED
        }
        if (history.completedLastPlay) {
            score += WEIGHT_COMPLETED_LAST_PLAY
            reasons += ScoreReason.COMPLETED_LAST_PLAY
        }

        // --- Vibe: keep the mood consistent with what is playing. ---
        if (candidate.artist.isNotBlank() &&
            candidate.artist.equals(current.artist, ignoreCase = true)
        ) {
            score += WEIGHT_SAME_ARTIST
            reasons += ScoreReason.SAME_ARTIST
        }
        val candidateAlbum = candidate.album
        if (!candidateAlbum.isNullOrBlank() &&
            candidateAlbum.equals(current.album, ignoreCase = true)
        ) {
            score += WEIGHT_SAME_ALBUM
            reasons += ScoreReason.SAME_ALBUM
        }
        val candidateGenre = candidate.genre
        val currentGenre = current.genre
        if (!candidateGenre.isNullOrBlank() && !currentGenre.isNullOrBlank() &&
            candidateGenre.equals(currentGenre, ignoreCase = true)
        ) {
            score += WEIGHT_SAME_GENRE
            reasons += ScoreReason.SAME_GENRE
        }
        // Energy: only when BOTH tracks carry it. A big gap is a
        // penalty (that is what stops the sad → party jump); a close
        // match is a bonus. Unknown energy contributes exactly 0.
        val candidateEnergy = candidate.energy
        val currentEnergy = current.energy
        if (candidateEnergy != null && currentEnergy != null) {
            val gap = kotlin.math.abs(candidateEnergy - currentEnergy).coerceIn(0f, 1f)
            score += WEIGHT_ENERGY * (1f - 2f * gap)
            if (gap <= ENERGY_CLOSE_GAP) reasons += ScoreReason.ENERGY_CLOSE
        }
        // Tempo: same shape — close tempo keeps the flow, a far
        // tempo drags the score down. Unknown tempo contributes 0.
        val candidateTempo = candidate.tempoBpm
        val currentTempo = current.tempoBpm
        if (candidateTempo != null && currentTempo != null && currentTempo > 0f) {
            val ratio = (
                kotlin.math.abs(candidateTempo - currentTempo) / currentTempo
                ).coerceIn(0f, 1f)
            score += WEIGHT_TEMPO * (1f - 2f * ratio)
            if (ratio <= TEMPO_CLOSE_RATIO) reasons += ScoreReason.TEMPO_CLOSE
        }

        // --- Skips: the user already said no. ---
        if (history.totalSkips > 0) {
            score += (PENALTY_PER_SKIP * history.totalSkips).coerceAtLeast(MAX_SKIP_PENALTY)
        }
        if (history.earlySkips > 0) {
            score += (PENALTY_PER_EARLY_SKIP * history.earlySkips)
                .coerceAtLeast(MAX_EARLY_SKIP_PENALTY)
        }

        return ScoredTrack(
            track = track,
            score = score,
            reasons = reasons,
        )
    }

    /**
     * Order [candidates] for auto-play / Up Next after [current].
     *
     * Excluded, always: the track now playing, anything in
     * [excludeVideoIds] (the manual queue — the scorer never
     * suggests a song the user already queued by hand), blank ids,
     * and tracks the user repeatedly skipped. The rest sort by
     * score desc, then play count desc, then original position —
     * fully deterministic.
     *
     * NOTE: [candidateTracks] carry the full [Track] (artwork,
     * duration); the features used for scoring are derived from
     * them, so each returned [ScoredTrack.track] is the original
     * track object.
     */
    fun rank(
        candidateTracks: List<Track>,
        candidateFeatures: (Track) -> TrackFeatures = { it.toFeatures() },
        current: TrackFeatures,
        history: ListeningHistory,
        excludeVideoIds: Set<String> = emptySet(),
        maxResults: Int = MAX_SUGGESTIONS,
    ): List<ScoredTrack> {
        val scored = candidateTracks.mapIndexedNotNull { index, track ->
            if (track.videoId.isBlank()) return@mapIndexedNotNull null
            if (track.videoId == current.videoId) return@mapIndexedNotNull null
            if (track.videoId in excludeVideoIds) return@mapIndexedNotNull null
            val trackHistory = history.forTrack(track.videoId)
            if (isRepeatedlySkipped(trackHistory)) return@mapIndexedNotNull null
            val scored = score(candidateFeatures(track), current, trackHistory, track)
            IndexedScored(index, trackHistory.playCount, scored)
        }
        return scored.sortedWith(
            compareByDescending<IndexedScored> { it.scored.score }
                .thenByDescending { it.playCount }
                .thenBy { it.index },
        ).take(maxResults.coerceAtLeast(0)).map { it.scored }
    }

    private data class IndexedScored(
        val index: Int,
        val playCount: Int,
        val scored: ScoredTrack,
    )

    /**
     * Manual-queue protection, as a pure function: the ONLY way
     * smart suggestions join a queue is appended AFTER the manual
     * queue, in suggestion order, skipping anything already in it.
     * The manual queue's order and contents are returned untouched
     * — nothing is reordered, removed or replaced.
     */
    fun appendSuggestions(
        manualQueue: List<Track>,
        suggestions: List<ScoredTrack>,
    ): List<Track> {
        val queuedIds = manualQueue.map { it.videoId }.toSet()
        val fresh = suggestions.map { it.track }
            .filter { it.videoId.isNotBlank() && it.videoId !in queuedIds }
        if (fresh.isEmpty()) return manualQueue
        return manualQueue + fresh
    }
}

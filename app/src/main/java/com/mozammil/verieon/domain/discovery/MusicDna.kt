package com.mozammil.verieon.domain.discovery

import com.mozammil.verieon.model.HistoryEntry
import com.mozammil.verieon.model.Track
import java.util.Calendar
import java.util.TimeZone

/**
 * Music DNA — the taste profile (Echo REA §1.2: "Music DNA (new in
 * recent releases) — track backstory: Genius annotations first,
 * Wikipedia extracts as fallback" — that is Echo's per-track story
 * variant; Verieon's DNA is the taste profile the task asks for:
 * built ONLY from the user's real local listening history — top
 * artists, top tracks, listening rhythm, repeat-vs-discovery.
 * Nothing is invented: every number below is counted from history
 * + liked songs + local plays, and the profile says so when the
 * history is too short to mean anything).
 *
 * Honest limits, stated in the UI, not hidden:
 * - No genre data exists anywhere in Verieon today: a [Track]
 *   carries no genre, and InnerTube search returns none (the
 *   SmartQueueEngine honesty note says the same). DNA therefore
 *   reports NO genres rather than guessing them from artist names.
 *   [genreTags] stays empty until a real tag source exists — the
 *   Last.fm track owns that client; DNA accepts an optional
 *   [GenreTagProvider] and uses it only when one is wired in.
 * - "Moods" are the listening rhythm (time-of-day buckets), not
 *   audio analysis — Verieon does not analyse audio files.
 * - Cold start: fewer than [MIN_PLAYS_FOR_DNA] plays and the screen
 *   says the profile is still forming, with the exact count.
 */
data class TopArtist(val name: String, val plays: Int)
data class TopTrack(val track: Track, val plays: Int)

/** One time-of-day bucket, with the share of all plays in it. */
data class RhythmBucket(val label: String, val plays: Int, val share: Float)

data class MusicDna(
    /** Total counted plays (streaming history + local plays). */
    val totalPlays: Int,
    /** Distinct artists in the counted history. */
    val distinctArtists: Int,
    /** Distinct tracks in the counted history. */
    val distinctTracks: Int,
    /** Days with at least one play, in the window the caller passed in. */
    val activeDays: Int,
    val topArtists: List<TopArtist>,
    val topTracks: List<TopTrack>,
    /** Morning / Afternoon / Evening / Night shares of all plays. */
    val rhythm: List<RhythmBucket>,
    /** The bucket the user listens in most ("Evening" etc., "" when no plays). */
    val primeTime: String,
    /**
     * Repeat rate: share of plays that are re-plays of an already
     * heard track (1.0 = only repeats, 0.0 = every play a first
     * listen). 0 when there are no plays.
     */
    val repeatRate: Float,
    /** Genre tags from a real tag source, or empty (see the file doc). */
    val genreTags: List<String>,
    /** True when the history is too short for a profile — the UI shows the forming state. */
    val isColdStart: Boolean,
    /** Plays counted, for the "X plays so far" line in the forming state. */
    val playsSoFar: Int,
) {
    companion object {
        /** Below this many plays the profile is "still forming". */
        const val MIN_PLAYS_FOR_DNA = 10
        const val TOP_ARTISTS = 5
        const val TOP_TRACKS = 5
    }
}

/** Optional genre-tag source (Last.fm artist tags). Null = no source wired in: no genres shown. */
fun interface GenreTagProvider {
    suspend fun topTagsForArtists(artists: List<String>): List<String>
}

/**
 * Pure DNA computation over real history (unit-tested).
 *
 * [history] is the streaming history (already deduped per track
 * with play counts); [liked] is the liked list (a liked track with
 * no history row still counts as taste, one play of weight);
 * [localPlays] maps a local file's MediaStore id to its play count
 * — local files have no artist row here, so they feed only the
 * totals, the rhythm (via [localLastPlayedAtMs]) and the repeat
 * rate, never the artist/track tables (their titles would be
 * unresolvable streaming entries).
 *
 * [nowMs] / [timeZone] pin the time-of-day buckets so tests can fix
 * them; production passes the real clock and the device zone.
 */
fun computeMusicDna(
    history: List<HistoryEntry>,
    liked: List<Track>,
    localPlays: Map<Long, Int>,
    localLastPlayedAtMs: Map<Long, Long>,
    genreTags: List<String> = emptyList(),
    nowMs: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault(),
): MusicDna {
    val totalPlays = history.sumOf { it.playCount } + localPlays.values.sum()
    val coldStart = totalPlays < MusicDna.MIN_PLAYS_FOR_DNA

    val artistPlays = mutableMapOf<String, Int>()
    for (entry in history) {
        val artist = entry.track.artist.trim()
        if (artist.isEmpty()) continue
        artistPlays[artist] = (artistPlays[artist] ?: 0) + entry.playCount
    }
    for (track in liked) {
        val artist = track.artist.trim()
        if (artist.isEmpty()) continue
        // A liked track with no history row is taste, not a play:
        // it puts the artist on the board (1) but never outranks a
        // genuinely played artist.
        if (artist !in artistPlays) artistPlays[artist] = 1
    }
    val topArtists = artistPlays.entries
        .sortedByDescending { it.value }
        .take(MusicDna.TOP_ARTISTS)
        .map { TopArtist(it.key, it.value) }
    val topTracks = history
        .sortedByDescending { it.playCount }
        .take(MusicDna.TOP_TRACKS)
        .map { TopTrack(it.track, it.playCount) }

    val buckets = longArrayOf(0L, 0L, 0L, 0L) // morning / afternoon / evening / night
    fun bucketFor(epochMs: Long): Int {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = epochMs }
        return when (cal.get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> 0 // morning
            in 12..16 -> 1 // afternoon
            in 17..21 -> 2 // evening
            else -> 3 // night
        }
    }
    // History rows carry only the LAST play time, not every play —
    // so the rhythm weights each row by its play count at its last
    // play time. That is an approximation, and the UI labels the
    // section "When you listen (by last play)" so it is not
    // oversold as per-play precision.
    for (entry in history) {
        buckets[bucketFor(entry.playedAt)] += entry.playCount.toLong()
    }
    for ((_, lastPlayedAt) in localLastPlayedAtMs) {
        buckets[bucketFor(lastPlayedAt)] += 1
    }
    val labels = listOf("Morning", "Afternoon", "Evening", "Night")
    val total = buckets.sum().coerceAtLeast(1L)
    val rhythm = labels.mapIndexed { index, label ->
        RhythmBucket(label, buckets[index].toInt(), buckets[index].toFloat() / total.toFloat())
    }
    val primeTime = if (totalPlays == 0) "" else rhythm.maxByOrNull { it.plays }?.label.orEmpty()

    val distinctTracks = history.size
    val distinctArtists = artistPlays.size
    val firstPlays = distinctTracks + localPlays.size
    val repeatRate = if (totalPlays == 0) 0f else {
        ((totalPlays - firstPlays).coerceAtLeast(0).toFloat() / totalPlays.toFloat())
            .coerceIn(0f, 1f)
    }
    val windowStart = nowMs - 30L * 24L * 60L * 60L * 1000L
    val activeDays = history
        .filter { it.playedAt >= windowStart }
        .map { entry ->
            val cal = Calendar.getInstance(timeZone).apply { timeInMillis = entry.playedAt }
            "%04d-%02d-%02d".format(
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH),
            )
        }
        .toSet().size

    return MusicDna(
        totalPlays = totalPlays,
        distinctArtists = distinctArtists,
        distinctTracks = distinctTracks,
        activeDays = activeDays,
        topArtists = topArtists,
        topTracks = topTracks,
        rhythm = rhythm,
        primeTime = primeTime,
        repeatRate = repeatRate,
        genreTags = genreTags,
        isColdStart = coldStart,
        playsSoFar = totalPlays,
    )
}

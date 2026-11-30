package com.mozammil.verieon.domain.ai

import com.mozammil.verieon.data.repository.PlayEvent
import com.mozammil.verieon.model.HistoryEntry
import com.mozammil.verieon.model.Track
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Listening stats (Echo REA §9.16, items 339–340) — pure
 * computation over the local history the phone already keeps.
 *
 * Sources, all on-device: the `history` table (per-track play
 * counts) and the `ai_events` log (one PLAY / COMPLETE row per
 * play, with a timestamp). Nothing leaves the phone.
 *
 * Honesty rules baked in here, not in the UI:
 * - Minutes listened come ONLY from COMPLETE events (a play that
 *   ran to the end) times that track's duration. A half-heard
 *   song never counts as its full length.
 * - All-time minutes are an *estimate* (play count × duration),
 *   because the history table keeps counts, not per-play timings
 *   — the UI labels it as estimated.
 * - Wrapped needs at least [WRAPPED_MIN_PLAYS] plays in the year;
 *   below that the UI shows "not enough listening yet" with the
 *   real count so far — never invented numbers.
 */
object ListeningStats {

    /** Plays in the year before Wrapped shows a recap instead of "not enough yet". */
    const val WRAPPED_MIN_PLAYS = 10

    data class RankedTrack(val track: Track, val plays: Int)
    data class RankedArtist(val name: String, val plays: Int)
    data class RankedAlbum(val name: String, val plays: Int)

    data class PeriodStats(
        val totalPlays: Int,
        /** Minutes from completed plays only — see the header note. */
        val minutesListened: Long,
        val distinctSongs: Int,
        val topTracks: List<RankedTrack>,
        val topArtists: List<RankedArtist>,
        val topAlbums: List<RankedAlbum>,
        val topDay: Pair<LocalDate, Int>?,
        /** Consecutive days with at least one play, ending today or yesterday. */
        val streakDays: Int,
    )

    data class AllTimeStats(
        val totalPlays: Int,
        /** Estimated: play count × duration, labelled as such in the UI. */
        val estimatedMinutes: Long,
        val distinctSongs: Int,
        val topTracks: List<RankedTrack>,
        val topArtists: List<RankedArtist>,
        val topAlbums: List<RankedAlbum>,
    )

    data class WrappedStats(
        val year: Int,
        val totalPlays: Int,
        val minutesListened: Long,
        val distinctSongs: Int,
        val topTracks: List<RankedTrack>,
        val topArtists: List<RankedArtist>,
        val topAlbums: List<RankedAlbum>,
        val topDay: Pair<LocalDate, Int>?,
        val streakDays: Int,
        val firstListenDay: LocalDate?,
        /** False below [WRAPPED_MIN_PLAYS] plays — the UI shows the honest empty state. */
        val enoughData: Boolean,
    )

    private fun dayOf(timestamp: Long, zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()

    /**
     * Stats for plays at/after [sinceMs] (0 = everything the event
     * log holds). [tracksById] resolves event videoIds to tracks;
     * events for tracks no longer in history still count toward
     * totals, they just cannot be ranked by title.
     */
    fun computePeriod(
        playEvents: List<PlayEvent>,
        completeEvents: List<PlayEvent>,
        tracksById: Map<String, Track>,
        durationsById: Map<String, Long>,
        sinceMs: Long,
        nowMs: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        topN: Int = 10,
    ): PeriodStats {
        val plays = playEvents.filter { it.timestamp >= sinceMs }
        val completes = completeEvents.filter { it.timestamp >= sinceMs }
        val minutes = completes.sumOf { durationsById[it.videoId]?.div(60L) ?: 0L }

        val byTrack = plays.groupingBy { it.videoId }.eachCount()
        val topTracks = byTrack.entries
            .mapNotNull { (videoId, count) ->
                tracksById[videoId]?.let { RankedTrack(it, count) }
            }
            .sortedByDescending { it.plays }
            .take(topN)
        val topArtists = plays.mapNotNull { tracksById[it.videoId]?.artist }
            .groupingBy { it }.eachCount().entries
            .sortedByDescending { it.value }.take(topN)
            .map { RankedArtist(it.key, it.value) }
        val topAlbums = plays.mapNotNull { tracksById[it.videoId]?.album }
            .filter { it.isNotBlank() }
            .groupingBy { it }.eachCount().entries
            .sortedByDescending { it.value }.take(topN)
            .map { RankedAlbum(it.key, it.value) }

        val byDay = plays.groupingBy { dayOf(it.timestamp, zone) }.eachCount()
        val topDay = byDay.maxByOrNull { it.value }?.toPair()
        val streak = currentStreak(byDay.keys, dayOf(nowMs, zone))

        return PeriodStats(
            totalPlays = plays.size,
            minutesListened = minutes,
            distinctSongs = byTrack.size,
            topTracks = topTracks,
            topArtists = topArtists,
            topAlbums = topAlbums,
            topDay = topDay,
            streakDays = streak,
        )
    }

    /** All-time ranking straight from the history table's play counts. */
    fun computeAllTime(entries: List<HistoryEntry>, topN: Int = 10): AllTimeStats {
        val totalPlays = entries.sumOf { it.playCount }
        val estimatedMinutes = entries.sumOf { entry ->
            val seconds = entry.track.durationSeconds ?: 0L
            (entry.playCount.toLong() * seconds) / 60L
        }
        val topTracks = entries.sortedByDescending { it.playCount }.take(topN)
            .map { RankedTrack(it.track, it.playCount) }
        val topArtists = entries.groupBy { it.track.artist }
            .map { (artist, list) -> RankedArtist(artist, list.sumOf { it.playCount }) }
            .sortedByDescending { it.plays }.take(topN)
        val topAlbums = entries.filter { !it.track.album.isNullOrBlank() }
            .groupBy { it.track.album!! }
            .map { (album, list) -> RankedAlbum(album, list.sumOf { it.playCount }) }
            .sortedByDescending { it.plays }.take(topN)
        return AllTimeStats(
            totalPlays = totalPlays,
            estimatedMinutes = estimatedMinutes,
            distinctSongs = entries.size,
            topTracks = topTracks,
            topArtists = topArtists,
            topAlbums = topAlbums,
        )
    }

    /** Year-in-sound recap for [year] (Wrapped). */
    fun computeWrapped(
        playEvents: List<PlayEvent>,
        completeEvents: List<PlayEvent>,
        tracksById: Map<String, Track>,
        durationsById: Map<String, Long>,
        year: Int,
        nowMs: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): WrappedStats {
        val startOfYear = LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val startOfNextYear = LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val yearPlays = playEvents.filter { it.timestamp in startOfYear until startOfNextYear }
        val yearCompletes = completeEvents.filter { it.timestamp in startOfYear until startOfNextYear }
        val period = computePeriod(
            playEvents = yearPlays,
            completeEvents = yearCompletes,
            tracksById = tracksById,
            durationsById = durationsById,
            sinceMs = startOfYear,
            nowMs = nowMs,
            zone = zone,
        )
        val firstListen = yearPlays.minOfOrNull { dayOf(it.timestamp, zone) }
        return WrappedStats(
            year = year,
            totalPlays = period.totalPlays,
            minutesListened = period.minutesListened,
            distinctSongs = period.distinctSongs,
            topTracks = period.topTracks,
            topArtists = period.topArtists,
            topAlbums = period.topAlbums,
            topDay = period.topDay,
            streakDays = period.streakDays,
            firstListenDay = firstListen,
            enoughData = period.totalPlays >= WRAPPED_MIN_PLAYS,
        )
    }

    /** Consecutive days with a play, counting back from today (or yesterday). Pure. */
    fun currentStreak(playDays: Set<LocalDate>, today: LocalDate): Int {
        var day = if (today in playDays) today else today.minusDays(1)
        if (day !in playDays) return 0
        var streak = 0
        while (day in playDays) {
            streak++
            day = day.minusDays(1)
        }
        return streak
    }
}

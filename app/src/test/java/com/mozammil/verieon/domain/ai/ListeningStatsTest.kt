package com.mozammil.verieon.domain.ai

import com.mozammil.verieon.data.repository.PlayEvent
import com.mozammil.verieon.model.HistoryEntry
import com.mozammil.verieon.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/**
 * Listening stats — pure computation over fake history and event
 * rows. The honesty rules are tested directly: minutes come only
 * from completed plays, and Wrapped refuses to invent a recap
 * below the play threshold.
 */
class ListeningStatsTest {

    private val zone = ZoneId.of("UTC")
    private val dayMs = 24L * 60L * 60L * 1000L
    /** Fixed "now": 2026-12-01 12:00 UTC. */
    private val now = LocalDate.of(2026, 12, 1).atStartOfDay(zone)
        .toInstant().toEpochMilli() + 12 * 60 * 60 * 1000L

    private fun track(id: String, artist: String, seconds: Long?) =
        Track(id, "Song $id", artist, "Album $id", seconds, null)

    private fun history(id: String, artist: String, plays: Int, seconds: Long?) =
        HistoryEntry(track(id, artist, seconds), plays, now, false)

    @Test
    fun period_minutesComeOnlyFromCompletedPlays() {
        val tracks = mapOf(
            "a" to track("a", "Artist A", 180L),
            "b" to track("b", "Artist B", 240L),
        )
        val durations = mapOf("a" to 180L, "b" to 240L)
        // 3 plays of a (only 1 completed), 1 play of b (completed).
        val plays = listOf(
            PlayEvent("a", now - dayMs), PlayEvent("a", now - 2 * dayMs),
            PlayEvent("a", now - 3 * dayMs), PlayEvent("b", now - dayMs),
        )
        val completes = listOf(
            PlayEvent("a", now - dayMs), PlayEvent("b", now - dayMs),
        )
        val stats = ListeningStats.computePeriod(
            plays, completes, tracks, durations, sinceMs = 0, nowMs = now, zone = zone,
        )
        assertEquals(4, stats.totalPlays)
        // 3 min (a) + 4 min (b) — the two uncompleted a-plays add nothing.
        assertEquals(7L, stats.minutesListened)
        assertEquals(2, stats.distinctSongs)
    }

    @Test
    fun period_topTracksAndArtistsRankByPlays() {
        val tracks = mapOf(
            "a" to track("a", "Artist A", 180L),
            "b" to track("b", "Artist B", 180L),
            "c" to track("c", "Artist A", 180L),
        )
        val plays = listOf(
            PlayEvent("a", now), PlayEvent("a", now), PlayEvent("a", now),
            PlayEvent("b", now), PlayEvent("c", now), PlayEvent("c", now),
        )
        val stats = ListeningStats.computePeriod(
            plays, emptyList(), tracks, emptyMap(), sinceMs = 0, nowMs = now, zone = zone,
        )
        assertEquals("a", stats.topTracks.first().track.videoId)
        assertEquals(3, stats.topTracks.first().plays)
        assertEquals("Artist A", stats.topArtists.first().name)
        assertEquals(5, stats.topArtists.first().plays)
    }

    @Test
    fun period_topDayIsTheBusiestDay() {
        val tracks = mapOf("a" to track("a", "Artist A", 180L))
        val plays = listOf(
            PlayEvent("a", now),
            PlayEvent("a", now - dayMs), PlayEvent("a", now - dayMs),
            PlayEvent("a", now - dayMs),
        )
        val stats = ListeningStats.computePeriod(
            plays, emptyList(), tracks, emptyMap(), sinceMs = 0, nowMs = now, zone = zone,
        )
        val topDay = stats.topDay
        assertEquals(3, topDay?.second)
        assertEquals(LocalDate.of(2026, 11, 30), topDay?.first)
    }

    @Test
    fun streak_countsBackFromToday() {
        val days = setOf(
            LocalDate.of(2026, 12, 1),
            LocalDate.of(2026, 11, 30),
            LocalDate.of(2026, 11, 29),
            LocalDate.of(2026, 11, 27),
        )
        assertEquals(3, ListeningStats.currentStreak(days, LocalDate.of(2026, 12, 1)))
    }

    @Test
    fun streak_allowsYesterdayAsLatestDay() {
        val days = setOf(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 11, 29))
        assertEquals(2, ListeningStats.currentStreak(days, LocalDate.of(2026, 12, 1)))
    }

    @Test
    fun streak_zeroWhenNoRecentPlay() {
        val days = setOf(LocalDate.of(2026, 11, 20))
        assertEquals(0, ListeningStats.currentStreak(days, LocalDate.of(2026, 12, 1)))
    }

    @Test
    fun allTime_minutesAreEstimatedFromCounts() {
        val entries = listOf(
            history("a", "Artist A", 10, 180L),
            history("b", "Artist B", 5, 240L),
        )
        val stats = ListeningStats.computeAllTime(entries)
        assertEquals(15, stats.totalPlays)
        // 10×3 min + 5×4 min = 50 min.
        assertEquals(50L, stats.estimatedMinutes)
        assertEquals("a", stats.topTracks.first().track.videoId)
    }

    @Test
    fun wrapped_belowThresholdShowsNotEnough() {
        val tracks = mapOf("a" to track("a", "Artist A", 180L))
        val plays = List(9) { PlayEvent("a", now - it * dayMs) }
        val stats = ListeningStats.computeWrapped(
            plays, emptyList(), tracks, emptyMap(), year = 2026, nowMs = now, zone = zone,
        )
        assertFalse(stats.enoughData)
        assertEquals(9, stats.totalPlays)
    }

    @Test
    fun wrapped_atThresholdShowsRecap() {
        val tracks = mapOf("a" to track("a", "Artist A", 180L))
        val plays = List(10) { PlayEvent("a", now - it * dayMs) }
        val stats = ListeningStats.computeWrapped(
            plays, emptyList(), tracks, emptyMap(), year = 2026, nowMs = now, zone = zone,
        )
        assertTrue(stats.enoughData)
        assertEquals(10, stats.totalPlays)
    }

    @Test
    fun wrapped_ignoresLastYearsPlays() {
        val tracks = mapOf("a" to track("a", "Artist A", 180L))
        val lastYear = LocalDate.of(2025, 6, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val plays = List(20) { PlayEvent("a", lastYear + it * dayMs) }
        val stats = ListeningStats.computeWrapped(
            plays, emptyList(), tracks, emptyMap(), year = 2026, nowMs = now, zone = zone,
        )
        assertEquals(0, stats.totalPlays)
        assertFalse(stats.enoughData)
        assertNull(stats.firstListenDay)
    }
}

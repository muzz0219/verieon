package com.mozammil.verieon.domain.discovery

import com.mozammil.verieon.model.HistoryEntry
import com.mozammil.verieon.model.Track
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Music DNA (fix/features-discovery): pure counting over real history — nothing invented. */
class MusicDnaTest {

    private fun track(id: String, artist: String, title: String = "Song $id") =
        Track(id, title, artist, null, 200L, null)

    private fun entry(track: Track, plays: Int, playedAt: Long) =
        HistoryEntry(track, plays, playedAt)

    // Verified with `date -d`: 2026-11-02 10:00 UTC is morning, 20:00 UTC is evening.
    private val utc = TimeZone.getTimeZone("UTC")
    private val morningMs = 1_793_613_600_000L // 2026-11-02 10:00 UTC (morning bucket)
    private val eveningMs = 1_793_649_600_000L // 2026-11-02 20:00 UTC (evening bucket)

    @Test
    fun `cold start below ten plays`() {
        val dna = computeMusicDna(
            history = listOf(entry(track("a", "A"), 3, morningMs)),
            liked = emptyList(),
            localPlays = emptyMap(),
            localLastPlayedAtMs = emptyMap(),
            nowMs = eveningMs,
            timeZone = utc,
        )
        assertTrue(dna.isColdStart)
        assertEquals(3, dna.playsSoFar)
        assertEquals(3, dna.totalPlays)
    }

    @Test
    fun `top artists and tracks rank by play count`() {
        val history = listOf(
            entry(track("a", "Artist A"), 12, morningMs),
            entry(track("b", "Artist B"), 5, morningMs),
            entry(track("c", "Artist A"), 4, eveningMs),
        )
        val dna = computeMusicDna(history, emptyList(), emptyMap(), emptyMap(), nowMs = eveningMs, timeZone = utc)
        assertFalse(dna.isColdStart)
        assertEquals(21, dna.totalPlays)
        assertEquals("Artist A", dna.topArtists.first().name)
        assertEquals(16, dna.topArtists.first().plays)
        assertEquals("a", dna.topTracks.first().track.videoId)
        assertEquals(12, dna.topTracks.first().plays)
        assertEquals(2, dna.distinctArtists)
        assertEquals(3, dna.distinctTracks)
    }

    @Test
    fun `a liked track with no history still counts as taste`() {
        val dna = computeMusicDna(
            history = listOf(entry(track("a", "Artist A"), 12, morningMs)),
            liked = listOf(track("z", "Artist Z", "Liked Song")),
            localPlays = emptyMap(),
            localLastPlayedAtMs = emptyMap(),
            nowMs = eveningMs,
            timeZone = utc,
        )
        assertTrue(dna.topArtists.any { it.name == "Artist Z" && it.plays == 1 })
    }

    @Test
    fun `rhythm buckets weight by play count and name the prime time`() {
        val history = listOf(
            entry(track("a", "Artist A"), 10, morningMs),
            entry(track("b", "Artist B"), 2, eveningMs),
        )
        val dna = computeMusicDna(history, emptyList(), emptyMap(), emptyMap(), nowMs = eveningMs, timeZone = utc)
        val morning = dna.rhythm.first { it.label == "Morning" }
        val evening = dna.rhythm.first { it.label == "Evening" }
        assertEquals(10, morning.plays)
        assertEquals(2, evening.plays)
        assertEquals("Morning", dna.primeTime)
    }

    @Test
    fun `local plays feed the totals and the repeat rate`() {
        val history = listOf(entry(track("a", "Artist A"), 10, morningMs))
        val dna = computeMusicDna(
            history,
            emptyList(),
            localPlays = mapOf(7L to 5),
            localLastPlayedAtMs = mapOf(7L to morningMs),
            nowMs = eveningMs,
            timeZone = utc,
        )
        assertEquals(15, dna.totalPlays)
        // First listens: 1 streaming track + 1 local file = 2 of 15.
        assertEquals(13f / 15f, dna.repeatRate, 0.001f)
    }

    @Test
    fun `no genres without a tag source`() {
        val dna = computeMusicDna(
            history = listOf(entry(track("a", "Artist A"), 12, morningMs)),
            liked = emptyList(),
            localPlays = emptyMap(),
            localLastPlayedAtMs = emptyMap(),
            nowMs = eveningMs,
            timeZone = utc,
        )
        assertTrue(dna.genreTags.isEmpty())
    }

    @Test
    fun `empty history is a cold start with zero everything`() {
        val dna = computeMusicDna(emptyList(), emptyList(), emptyMap(), emptyMap(), nowMs = eveningMs, timeZone = utc)
        assertTrue(dna.isColdStart)
        assertEquals(0, dna.totalPlays)
        assertEquals("", dna.primeTime)
        assertEquals(0f, dna.repeatRate, 0.001f)
    }
}

package com.mozammil.verieon.domain.ai

import com.mozammil.verieon.domain.smartqueue.SmartQueueScorer.TrackHistory
import com.mozammil.verieon.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Daily AI playlists — the taste ranking is deterministic and
 * honest: liked and often-played tracks rank first, repeatedly
 * skipped tracks never appear, and the recommendations mix
 * prefers songs not heard in the last 7 days.
 */
class AiDailyPlaylistsTest {

    private fun track(id: String, artist: String = "Artist $id") =
        Track(id, "Song $id", artist, "Album $id", 200L, null)

    @Test
    fun tasteMixName_followsTimeOfDay() {
        assertEquals("Taste Mix (Morning)", AiDailyPlaylists.tasteMixName(8))
        assertEquals("Taste Mix (Afternoon)", AiDailyPlaylists.tasteMixName(14))
        assertEquals("Taste Mix (Evening)", AiDailyPlaylists.tasteMixName(19))
        assertEquals("Taste Mix (Night)", AiDailyPlaylists.tasteMixName(23))
        assertEquals("Taste Mix (Night)", AiDailyPlaylists.tasteMixName(2))
    }

    @Test
    fun rankByTaste_likedAndOftenPlayedFirst() {
        val liked = listOf(track("liked"))
        val history = listOf(
            track("often") to TrackHistory(playCount = 8, completedLastPlay = true),
            track("once") to TrackHistory(playCount = 1),
        )
        val ranked = AiDailyPlaylists.rankByTaste(liked, history, emptyMap())
        assertEquals("liked", ranked.first().videoId)
        assertEquals("often", ranked[1].videoId)
        assertEquals("once", ranked[2].videoId)
    }

    @Test
    fun rankByTaste_repeatedlySkippedNeverAppears() {
        val history = listOf(
            track("good") to TrackHistory(playCount = 5),
            track("skipped") to TrackHistory(playCount = 5),
        )
        val skipStats = mapOf("skipped" to (3 to 0))
        val ranked = AiDailyPlaylists.rankByTaste(
            liked = emptyList(),
            history = history,
            skipStats = skipStats,
        )
        assertEquals(listOf("good"), ranked.map { it.videoId })
    }

    @Test
    fun rankByTaste_recommendationsPreferNotHeardLately() {
        val history = listOf(
            track("recent") to TrackHistory(playCount = 9, completedLastPlay = true),
            track("old") to TrackHistory(playCount = 9, completedLastPlay = true),
        )
        val ranked = AiDailyPlaylists.rankByTaste(
            liked = emptyList(),
            history = history,
            skipStats = emptyMap(),
            recentlyPlayedIds = setOf("recent"),
            preferUnplayedRecently = true,
        )
        assertEquals("old", ranked.first().videoId)
        assertEquals("recent", ranked.last().videoId)
    }

    @Test
    fun rankByTaste_emptyLibraryRanksEmpty() {
        assertTrue(
            AiDailyPlaylists.rankByTaste(emptyList(), emptyList(), emptyMap()).isEmpty(),
        )
    }

    @Test
    fun rankByTaste_capsAtMixSize() {
        val history = (1..40).map { i ->
            track("t$i") to TrackHistory(playCount = 1)
        }
        val ranked = AiDailyPlaylists.rankByTaste(emptyList(), history, emptyMap())
        assertEquals(AiDailyPlaylists.MIX_SIZE, ranked.size)
    }

    @Test
    fun rankByTaste_likedWithNoHistoryStillCounts() {
        val ranked = AiDailyPlaylists.rankByTaste(
            liked = listOf(track("liked-only")),
            history = emptyList(),
            skipStats = emptyMap(),
        )
        assertEquals(listOf("liked-only"), ranked.map { it.videoId })
        assertFalse(ranked.isEmpty())
    }
}

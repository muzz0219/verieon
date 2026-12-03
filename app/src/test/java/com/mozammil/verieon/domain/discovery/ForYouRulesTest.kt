package com.mozammil.verieon.domain.discovery

import com.mozammil.verieon.model.HistoryEntry
import com.mozammil.verieon.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Rules-based "For you" tests (Slice 2.6). These rules are
 * deterministic — the same history/likes always build the same
 * shelves — and cold start yields nothing (no invented picks).
 */
class ForYouRulesTest {

    private fun track(id: String, artist: String, title: String = "Song $id") =
        Track(
            videoId = id,
            title = title,
            artist = artist,
            album = null,
            durationSeconds = 200L,
            thumbnailUrl = null,
        )

    private fun entry(
        track: Track,
        playCount: Int,
        playedAt: Long = 1_000L,
    ) = HistoryEntry(track, playCount, playedAt)

    @Test
    fun coldStartYieldsNoShelves() {
        assertTrue(ForYouRules.buildShelves(emptyList(), emptyList()).isEmpty())
    }

    @Test
    fun mostPlayedRanksByPlayCountThenRecency() {
        val history = listOf(
            entry(track("a", "A"), playCount = 3, playedAt = 1_000L),
            entry(track("b", "B"), playCount = 5, playedAt = 500L),
            entry(track("c", "C"), playCount = 1, playedAt = 2_000L),
        )
        val shelves = ForYouRules.buildShelves(history, emptyList())
        val mostPlayed = shelves.first { it.title == "Your most played" }
        // Only playCount >= 2 qualifies; 5 plays first, then 3.
        assertEquals(listOf("b", "a"), mostPlayed.items.map { it.videoId })
    }

    @Test
    fun singlePlayIsNotMostPlayed() {
        val history = listOf(
            entry(track("a", "A"), playCount = 1, playedAt = 1_000L),
            entry(track("b", "B"), playCount = 1, playedAt = 2_000L),
            entry(track("c", "C"), playCount = 1, playedAt = 3_000L),
        )
        val shelves = ForYouRules.buildShelves(history, emptyList())
        assertTrue(shelves.none { it.title == "Your most played" })
        // But recency still works with 3+ tracks.
        val recent = shelves.first { it.title == "Recently played" }
        assertEquals(listOf("c", "b", "a"), recent.items.map { it.videoId })
    }

    @Test
    fun recentlyPlayedNeedsThreeTracks() {
        val history = listOf(
            entry(track("a", "A"), playCount = 1, playedAt = 1_000L),
            entry(track("b", "B"), playCount = 1, playedAt = 2_000L),
        )
        assertTrue(
            ForYouRules.buildShelves(history, emptyList())
                .none { it.title == "Recently played" },
        )
    }

    @Test
    fun becauseYouLikedUsesMostLikedArtist() {
        val liked = listOf(
            track("a", "Arijit Singh"),
            track("b", "Arijit Singh"),
            track("c", "Someone Else"),
        )
        val shelves = ForYouRules.buildShelves(emptyList(), liked)
        val shelf = shelves.first { it.title == "Because you liked Arijit Singh" }
        assertEquals(listOf("a", "b"), shelf.items.map { it.videoId })
    }

    @Test
    fun oneLikedTrackIsNotABecauseShelf() {
        val liked = listOf(track("a", "Arijit Singh"))
        assertTrue(
            ForYouRules.buildShelves(emptyList(), liked)
                .none { it.title.startsWith("Because you liked") },
        )
    }

    @Test
    fun moreFromUsesHighestTotalPlayCount() {
        val history = listOf(
            entry(track("a", "Arijit Singh"), playCount = 3, playedAt = 1_000L),
            entry(track("b", "Arijit Singh"), playCount = 2, playedAt = 2_000L),
            entry(track("c", "Other Artist"), playCount = 4, playedAt = 3_000L),
        )
        val shelves = ForYouRules.buildShelves(history, emptyList())
        // Arijit total 5 > Other total 4.
        val shelf = shelves.first { it.title == "More from Arijit Singh" }
        assertEquals(listOf("a", "b"), shelf.items.map { it.videoId })
    }

    @Test
    fun shelfItemsAreCappedAtTwenty() {
        val history = (1..25).map { i ->
            entry(track("v$i", "Artist"), playCount = 2, playedAt = i.toLong())
        }
        val shelves = ForYouRules.buildShelves(history, emptyList())
        val mostPlayed = shelves.first { it.title == "Your most played" }
        assertEquals(ForYouRules.MAX_SHELF_ITEMS, mostPlayed.items.size)
    }
}

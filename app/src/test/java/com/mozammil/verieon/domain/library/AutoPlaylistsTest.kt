package com.mozammil.verieon.domain.library

import com.mozammil.verieon.model.HistoryEntry
import com.mozammil.verieon.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Auto-playlist tests (Library slice, after 2.6).
 * Only playlists with real backing data are built — Top and Bottom
 * from history, Cached from completed downloads. Exported and
 * Uploaded are never built here: no export / local-file feature
 * exists yet, so there is no data behind them.
 */
class AutoPlaylistsTest {

    private fun track(id: String) =
        Track(id, "Song $id", "Artist", null, 200L, null)

    private fun entry(id: String, playCount: Int, playedAt: Long = 1_000L) =
        HistoryEntry(track(id), playCount, playedAt)

    @Test
    fun coldStartBuildsNothing() {
        assertTrue(buildAutoPlaylists(emptyList(), emptyList()).isEmpty())
    }

    @Test
    fun topRanksByPlayCountWithReason() {
        val lists = buildAutoPlaylists(
            history = listOf(
                entry("a", playCount = 2),
                entry("b", playCount = 9),
                entry("c", playCount = 4),
            ),
            downloadedTracks = emptyList(),
        )
        assertEquals(listOf("top"), lists.map { it.id })
        assertEquals(listOf("b", "c", "a"), lists[0].tracks.map { it.videoId })
        assertTrue(lists[0].reason.contains("9"))
    }

    @Test
    fun bottomExcludesTopTracks() {
        // 60 tracks: Top takes the 50 most-played, Bottom takes the
        // remaining 10 least-played — the two lists never repeat a song.
        val history = (1..60).map { entry("t$it", playCount = it) }
        val lists = buildAutoPlaylists(history, emptyList())
        assertEquals(listOf("top", "bottom"), lists.map { it.id })
        val topIds = lists[0].tracks.map { it.videoId }.toSet()
        val bottomIds = lists[1].tracks.map { it.videoId }.toSet()
        assertTrue(topIds.intersect(bottomIds).isEmpty())
        assertEquals(50, lists[0].tracks.size)
        assertEquals(10, lists[1].tracks.size)
        assertTrue(lists[1].reason.contains("least-played"))
    }

    @Test
    fun tinyHistoryHasNoBottom() {
        // One track cannot be both most- and least-played.
        val lists = buildAutoPlaylists(
            history = listOf(entry("a", playCount = 1)),
            downloadedTracks = emptyList(),
        )
        assertEquals(listOf("top"), lists.map { it.id })
    }

    @Test
    fun cachedComesFromDownloadsOnly() {
        val lists = buildAutoPlaylists(
            history = emptyList(),
            downloadedTracks = listOf(track("d1"), track("d2")),
        )
        assertEquals(listOf("cached"), lists.map { it.id })
        assertEquals(2, lists[0].tracks.size)
        assertTrue(lists[0].reason.contains("no network"))
    }

    @Test
    fun allThreeTogetherInOrder() {
        // 60 tracks: Top takes 50, Bottom takes the remaining 10,
        // Cached comes from the download — all three in order.
        val history = (1..60).map { entry("t$it", playCount = it) }
        val lists = buildAutoPlaylists(history, listOf(track("d1")))
        assertEquals(listOf("top", "bottom", "cached"), lists.map { it.id })
    }
}

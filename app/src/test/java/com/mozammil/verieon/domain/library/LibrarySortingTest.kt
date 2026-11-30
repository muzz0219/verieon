package com.mozammil.verieon.domain.library

import com.mozammil.verieon.model.HistoryEntry
import com.mozammil.verieon.model.LikedEntry
import com.mozammil.verieon.model.Playlist
import com.mozammil.verieon.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Library sorting / grouping tests (Library slice, after 2.6).
 * Pure logic over the real fields: likedAt, playedAt, playCount,
 * updatedAt, trackCount. No fake data — an empty library sorts to
 * an empty list.
 */
class LibrarySortingTest {

    private fun track(
        id: String,
        title: String,
        artist: String = "Artist",
        album: String? = null,
    ) = Track(id, title, artist, album, 200L, null)

    private fun liked(track: Track, likedAt: Long) = LikedEntry(track, likedAt)

    private fun entry(track: Track, playCount: Int, playedAt: Long) =
        HistoryEntry(track, playCount, playedAt)

    @Test
    fun mergeKeepsBothDatesAndRealPlayCount() {
        val song = track("a", "Song A")
        val merged = mergeLibrarySongs(
            liked = listOf(liked(song, likedAt = 1_000L)),
            history = listOf(entry(song, playCount = 3, playedAt = 2_000L)),
        )
        assertEquals(1, merged.size)
        assertEquals(1_000L, merged[0].likedAt)
        assertEquals(2_000L, merged[0].playedAt)
        assertEquals(3, merged[0].playCount)
    }

    @Test
    fun mergeDeduplicatesLikedAndPlayed() {
        val a = track("a", "Song A")
        val b = track("b", "Song B")
        val merged = mergeLibrarySongs(
            liked = listOf(liked(a, 1_000L), liked(b, 1_100L)),
            history = listOf(entry(a, playCount = 2, playedAt = 2_000L)),
        )
        assertEquals(2, merged.size)
        assertEquals(0, merged.first { it.track.videoId == "b" }.playCount)
    }

    @Test
    fun mergeEmptyLibraryIsEmpty() {
        assertTrue(mergeLibrarySongs(emptyList(), emptyList()).isEmpty())
    }

    @Test
    fun sortRecentlyAddedUsesLatestTouch() {
        val songs = listOf(
            LibrarySong(track("a", "A"), likedAt = 1_000L, playedAt = null, playCount = 0),
            LibrarySong(track("b", "B"), likedAt = null, playedAt = 5_000L, playCount = 1),
            LibrarySong(track("c", "C"), likedAt = 3_000L, playedAt = 4_000L, playCount = 2),
        )
        val sorted = sortLibrarySongs(songs, LibrarySongSort.RECENTLY_ADDED)
        assertEquals(listOf("b", "c", "a"), sorted.map { it.track.videoId })
    }

    @Test
    fun sortTitleIsCaseInsensitive() {
        val songs = listOf(
            LibrarySong(track("a", "banana"), null, null, 0),
            LibrarySong(track("b", "Apple"), null, null, 0),
            LibrarySong(track("c", "cherry"), null, null, 0),
        )
        val sorted = sortLibrarySongs(songs, LibrarySongSort.TITLE_A_Z)
        assertEquals(listOf("b", "a", "c"), sorted.map { it.track.videoId })
    }

    @Test
    fun sortMostPlayedRanksByCountThenRecency() {
        val songs = listOf(
            LibrarySong(track("a", "A"), null, 1_000L, 2),
            LibrarySong(track("b", "B"), null, 2_000L, 2),
            LibrarySong(track("c", "C"), null, 3_000L, 5),
        )
        val sorted = sortLibrarySongs(songs, LibrarySongSort.MOST_PLAYED)
        assertEquals(listOf("c", "b", "a"), sorted.map { it.track.videoId })
    }

    @Test
    fun groupAlbumsSkipsTracksWithoutAlbum() {
        val songs = listOf(
            LibrarySong(track("a", "A", album = "Hits"), 1_000L, null, 0),
            LibrarySong(track("b", "B", album = "Hits"), 2_000L, null, 0),
            LibrarySong(track("c", "C", album = null), 3_000L, null, 0),
        )
        val albums = groupLibraryAlbums(songs)
        assertEquals(1, albums.size)
        assertEquals("Hits", albums[0].name)
        assertEquals(2, albums[0].trackCount)
    }

    @Test
    fun sortAlbumsByMostSongs() {
        val albums = listOf(
            LibraryAlbum("Small", "X", listOf(
                LibrarySong(track("a", "A"), 1_000L, null, 0),
            )),
            LibraryAlbum("Big", "Y", listOf(
                LibrarySong(track("b", "B"), 1_000L, null, 0),
                LibrarySong(track("c", "C"), 1_000L, null, 0),
            )),
        )
        val sorted = sortLibraryAlbums(albums, LibraryAlbumSort.MOST_SONGS)
        assertEquals(listOf("Big", "Small"), sorted.map { it.name })
    }

    @Test
    fun groupArtistsCountsTracks() {
        val songs = listOf(
            LibrarySong(track("a", "A", artist = "X"), 1_000L, null, 0),
            LibrarySong(track("b", "B", artist = "X"), 2_000L, null, 0),
            LibrarySong(track("c", "C", artist = "Y"), 3_000L, null, 0),
        )
        val artists = groupLibraryArtists(songs)
        assertEquals(2, artists.size)
        assertEquals(2, artists.first { it.name == "X" }.trackCount)
    }

    // Library Artists fix (1 Dec 2026): a multi-artist credit
    // splits into one entry per artist, and the song counts under
    // each of them — never a glued "A & B" bucket, and never a
    // "0 songs" row (every emitted artist holds >= 1 track).
    @Test
    fun groupArtistsSplitsMultiArtistCredits() {
        val songs = listOf(
            LibrarySong(
                track("a", "A", artist = "Mika Singh & Neeti Mohan"),
                1_000L, null, 0,
            ),
            LibrarySong(
                track("b", "B", artist = "Mika Singh"),
                2_000L, null, 0,
            ),
        )
        val artists = groupLibraryArtists(songs)
        assertEquals(
            listOf("Mika Singh", "Neeti Mohan"),
            artists.map { it.name }.sorted(),
        )
        assertEquals(2, artists.first { it.name == "Mika Singh" }.trackCount)
        assertEquals(1, artists.first { it.name == "Neeti Mohan" }.trackCount)
        assertTrue(artists.all { it.trackCount > 0 })
    }

    @Test
    fun groupArtistsSplitsCommaAndFeatCredits() {
        val songs = listOf(
            LibrarySong(
                track("a", "A", artist = "Arijit Singh, Sanjay Leela Bhansali"),
                1_000L, null, 0,
            ),
            LibrarySong(
                track("b", "B", artist = "X feat. Y"),
                2_000L, null, 0,
            ),
            LibrarySong(
                track("c", "C", artist = "   "),
                3_000L, null, 0,
            ),
        )
        val artists = groupLibraryArtists(songs)
        assertEquals(
            listOf("Arijit Singh", "Sanjay Leela Bhansali", "X", "Y"),
            artists.map { it.name }.sorted(),
        )
        assertTrue(artists.all { it.trackCount == 1 })
    }

    @Test
    fun splitArtistCreditsDropsBlankAndGluedCounts() {
        assertEquals(
            listOf("A.M. Turaz"),
            splitArtistCredits("A.M. Turaz219M plays"),
        )
        assertEquals(emptyList<String>(), splitArtistCredits("   "))
        assertEquals(
            listOf("X"),
            splitArtistCredits("X & x"),
        )
    }

    @Test
    fun sortPlaylistsByNameAndBySongs() {
        val playlists = listOf(
            Playlist(1, "Zebra", 1_000L, 1_000L, 1),
            Playlist(2, "apple", 2_000L, 2_000L, 5),
            Playlist(3, "Mango", 3_000L, 3_000L, 3),
        )
        assertEquals(
            listOf("apple", "Mango", "Zebra"),
            sortPlaylists(playlists, PlaylistSort.NAME_A_Z).map { it.name },
        )
        assertEquals(
            listOf("apple", "Mango", "Zebra"),
            sortPlaylists(playlists, PlaylistSort.MOST_SONGS).map { it.name },
        )
        assertEquals(
            listOf("Mango", "apple", "Zebra"),
            sortPlaylists(playlists, PlaylistSort.RECENTLY_UPDATED).map { it.name },
        )
    }
}

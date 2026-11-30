package com.mozammil.verieon.domain.discovery

import com.mozammil.verieon.model.AlbumResult
import com.mozammil.verieon.model.ArtistResult
import com.mozammil.verieon.model.PlaylistResult
import com.mozammil.verieon.model.SearchResult
import com.mozammil.verieon.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Search-tab mapping tests (Slice 2.6). */
class SearchTabsTest {

    private val result = SearchResult(
        songs = listOf(
            Track("v1", "Song One", "A", null, null, null),
            Track("v2", "Song Two", "B", null, null, null),
        ),
        artists = listOf(ArtistResult("UC1", "Artist One", null)),
        albums = listOf(AlbumResult("MPRE1", "Album One", "A", null)),
        playlists = listOf(
            PlaylistResult("VLPL1", "Playlist One", "YouTube Music • 50 songs", null),
        ),
    )

    @Test
    fun countsAreHonestPerTab() {
        assertEquals(5, result.countFor(SearchTab.ALL))
        assertEquals(2, result.countFor(SearchTab.SONGS))
        assertEquals(1, result.countFor(SearchTab.ARTISTS))
        assertEquals(1, result.countFor(SearchTab.ALBUMS))
        assertEquals(1, result.countFor(SearchTab.PLAYLISTS))
    }

    @Test
    fun forTabKeepsOnlyThatTab() {
        val songsOnly = result.forTab(SearchTab.SONGS)
        assertEquals(2, songsOnly.songs.size)
        assertTrue(songsOnly.artists.isEmpty())
        assertTrue(songsOnly.albums.isEmpty())
        assertTrue(songsOnly.playlists.isEmpty())

        val playlistsOnly = result.forTab(SearchTab.PLAYLISTS)
        assertTrue(playlistsOnly.songs.isEmpty())
        assertEquals(1, playlistsOnly.playlists.size)
        assertEquals("VLPL1", playlistsOnly.playlists[0].browseId)
    }

    @Test
    fun allTabReturnsResultUnchanged() {
        assertEquals(result, result.forTab(SearchTab.ALL))
    }

    @Test
    fun availableTabsOmitEmptyTabs() {
        val songsOnly = SearchResult(
            songs = listOf(Track("v1", "Song One", "A", null, null, null)),
            artists = emptyList(),
            albums = emptyList(),
            playlists = emptyList(),
        )
        assertEquals(
            listOf(SearchTab.ALL, SearchTab.SONGS),
            songsOnly.availableTabs(),
        )
    }

    @Test
    fun emptyResultHasOnlyAllTab() {
        val empty = SearchResult(emptyList(), emptyList(), emptyList())
        assertEquals(listOf(SearchTab.ALL), empty.availableTabs())
        assertEquals(0, empty.countFor(SearchTab.ALL))
    }
}

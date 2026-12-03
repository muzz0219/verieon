package com.mozammil.verieon.domain.discovery

import com.mozammil.verieon.model.AlbumResult
import com.mozammil.verieon.model.ArtistResult
import com.mozammil.verieon.model.PlaylistResult
import com.mozammil.verieon.model.SearchResult
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.model.VideoResult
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
        videos = listOf(
            VideoResult("v9", "Video One", "A", null, null, "29M views"),
        ),
    )

    @Test
    fun countsAreHonestPerTab() {
        assertEquals(6, result.countFor(SearchTab.ALL))
        assertEquals(2, result.countFor(SearchTab.SONGS))
        assertEquals(1, result.countFor(SearchTab.ARTISTS))
        assertEquals(1, result.countFor(SearchTab.ALBUMS))
        assertEquals(1, result.countFor(SearchTab.PLAYLISTS))
        assertEquals(1, result.countFor(SearchTab.VIDEOS))
    }

    @Test
    fun availableTabsOrderIsAllSongsVideosFirst() {
        // 1 Dec 2026 (user order): Videos sits right after Songs.
        assertEquals(
            listOf(
                SearchTab.ALL,
                SearchTab.SONGS,
                SearchTab.VIDEOS,
                SearchTab.ARTISTS,
                SearchTab.ALBUMS,
                SearchTab.PLAYLISTS,
            ),
            result.availableTabs(),
        )
    }

    @Test
    fun forTabKeepsOnlyThatTab() {
        val songsOnly = result.forTab(SearchTab.SONGS)
        assertEquals(2, songsOnly.songs.size)
        assertTrue(songsOnly.artists.isEmpty())
        assertTrue(songsOnly.albums.isEmpty())
        assertTrue(songsOnly.playlists.isEmpty())
        assertTrue(songsOnly.videos.isEmpty())

        val playlistsOnly = result.forTab(SearchTab.PLAYLISTS)
        assertTrue(playlistsOnly.songs.isEmpty())
        assertEquals(1, playlistsOnly.playlists.size)
        assertEquals("VLPL1", playlistsOnly.playlists[0].browseId)

        val videosOnly = result.forTab(SearchTab.VIDEOS)
        assertTrue(videosOnly.songs.isEmpty())
        assertTrue(videosOnly.artists.isEmpty())
        assertTrue(videosOnly.albums.isEmpty())
        assertTrue(videosOnly.playlists.isEmpty())
        assertEquals(1, videosOnly.videos.size)
        assertEquals("v9", videosOnly.videos[0].videoId)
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
    fun videosTabAppearsOnlyWhenVideosExist() {
        val videosOnly = SearchResult(
            songs = emptyList(),
            artists = emptyList(),
            albums = emptyList(),
            playlists = emptyList(),
            videos = listOf(
                VideoResult("v9", "Video One", "A", null, null, "29M views"),
            ),
        )
        assertEquals(
            listOf(SearchTab.ALL, SearchTab.VIDEOS),
            videosOnly.availableTabs(),
        )
    }

    @Test
    fun emptyResultHasOnlyAllTab() {
        val empty = SearchResult(emptyList(), emptyList(), emptyList())
        assertEquals(listOf(SearchTab.ALL), empty.availableTabs())
        assertEquals(0, empty.countFor(SearchTab.ALL))
    }

    @Test
    fun topResultSurvivesTabFiltering() {
        // The Top result is a highlight, not a list entry: tab
        // filtering (which empties the other lists) must not drop
        // it — the UI decides per tab whether to show it.
        val top = Track("v0", "Top Song", "Top Artist", null, null, null)
        val withTop = result.copy(topResult = top)
        assertEquals(top, withTop.forTab(SearchTab.ALL).topResult)
        assertEquals(top, withTop.forTab(SearchTab.SONGS).topResult)
        assertEquals(top, withTop.forTab(SearchTab.ARTISTS).topResult)
    }
}

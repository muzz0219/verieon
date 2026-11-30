package com.mozammil.verieon.domain.discovery

import com.mozammil.verieon.model.SearchResult

/**
 * Search tabs (Slice 2.6, REA interface-study fold-in): one search
 * call, filtered client-side into Songs / Albums / Artists /
 * Playlists. The counts come from the same result the All tab shows
 * — a tab never claims results the search did not return.
 *
 * Pure functions, unit-tested ([SearchTabsTest]).
 */
enum class SearchTab(val label: String) {
    ALL("All"),
    SONGS("Songs"),
    ARTISTS("Artists"),
    ALBUMS("Albums"),
    PLAYLISTS("Playlists"),
}

/** Result count for one tab (0 when the search returned none). */
fun SearchResult.countFor(tab: SearchTab): Int =
    when (tab) {
        SearchTab.ALL -> songs.size + artists.size + albums.size + playlists.size
        SearchTab.SONGS -> songs.size
        SearchTab.ARTISTS -> artists.size
        SearchTab.ALBUMS -> albums.size
        SearchTab.PLAYLISTS -> playlists.size
    }

/**
 * The result restricted to one tab (other lists emptied). The All
 * tab returns the result unchanged.
 */
fun SearchResult.forTab(tab: SearchTab): SearchResult =
    when (tab) {
        SearchTab.ALL -> this
        SearchTab.SONGS -> copy(artists = emptyList(), albums = emptyList(), playlists = emptyList())
        SearchTab.ARTISTS -> copy(songs = emptyList(), albums = emptyList(), playlists = emptyList())
        SearchTab.ALBUMS -> copy(songs = emptyList(), artists = emptyList(), playlists = emptyList())
        SearchTab.PLAYLISTS -> copy(songs = emptyList(), artists = emptyList(), albums = emptyList())
    }

/** Tabs worth showing: All plus every tab that has results. */
fun SearchResult.availableTabs(): List<SearchTab> =
    SearchTab.entries.filter { it == SearchTab.ALL || countFor(it) > 0 }

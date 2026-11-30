package com.mozammil.verieon.model

/**
 * A single playable song (or music video) from a YouTube Music search.
 *
 * [durationSeconds] is null when the search response carries no duration —
 * in practice the InnerTube search results observed live (29 Nov 2026)
 * contain no duration at all, so callers must not assume it is present.
 * [album] is likewise null unless the response names an album.
 * [viewCount] is the play/view count exactly as the server phrases it
 * ("219M plays", "29M views") — kept separate from [artist] so a row
 * can show the count on its own line, never glued onto the last artist
 * name (Hotfix 2.2, Job 8). Null when the response carries no count.
 */
data class Track(
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String?,
    val durationSeconds: Long?,
    val thumbnailUrl: String?,
    val viewCount: String? = null,
)

data class ArtistResult(
    val browseId: String,
    val name: String,
    val thumbnailUrl: String?,
)

data class AlbumResult(
    val browseId: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String?,
)

data class SearchResult(
    val songs: List<Track>,
    val artists: List<ArtistResult>,
    val albums: List<AlbumResult>,
    /** Playlists (Slice 2.6, [PlaylistResult]): parsed from the
     *  "Playlist" type label. Defaulted so older call sites keep
     *  compiling. */
    val playlists: List<PlaylistResult> = emptyList(),
)

package com.mozammil.octave.model

/**
 * A single playable song (or music video) from a YouTube Music search.
 *
 * [durationSeconds] is null when the search response carries no duration —
 * in practice the InnerTube search results observed live (29 Nov 2026)
 * contain no duration at all, so callers must not assume it is present.
 * [album] is likewise null unless the response names an album.
 */
data class Track(
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String?,
    val durationSeconds: Long?,
    val thumbnailUrl: String?,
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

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

/**
 * One music-video result from a YouTube Music search (type label
 * "Video"). Same row shape as a song — videoId, title, artists,
 * duration, thumbnail, view count — but a video is NOT a song: it
 * opens in the Video tab, so it lives in its own list
 * ([SearchResult.videos]) instead of being folded into [SearchResult.songs].
 * [toTrack] converts it for the shared playback path (a video plays
 * through the same player as a song; the Video tab resolves the
 * video for the current track's videoId).
 */
data class VideoResult(
    val videoId: String,
    val title: String,
    val artist: String,
    val durationSeconds: Long?,
    val thumbnailUrl: String?,
    val viewCount: String? = null,
)

/** A video result as a playable track (shared playback path). */
fun VideoResult.toTrack(): Track = Track(
    videoId = videoId,
    title = title,
    artist = artist,
    album = null,
    durationSeconds = durationSeconds,
    thumbnailUrl = thumbnailUrl,
    viewCount = viewCount,
)

data class SearchResult(
    val songs: List<Track>,
    val artists: List<ArtistResult>,
    val albums: List<AlbumResult>,
    /** Playlists (Slice 2.6, [PlaylistResult]): parsed from the
     *  "Playlist" type label. Defaulted so older call sites keep
     *  compiling. */
    val playlists: List<PlaylistResult> = emptyList(),
    /** Music videos (Dec 2026, Videos search tab): parsed from the
     *  "Video" type label. Defaulted so older call sites keep
     *  compiling. */
    val videos: List<VideoResult> = emptyList(),
    /** The Top result (1 Dec 2026): YouTube's `musicCardShelfRenderer`
     *  card — the single best match, shown first on the All tab
     *  (YTM/Echo-style). Parsed only when it is a song (a watchable
     *  videoId); a Radio/artist card is skipped — those already
     *  appear in their own lists. Null when the response has no
     *  such card. Defaulted so older call sites keep compiling. */
    val topResult: Track? = null,
)

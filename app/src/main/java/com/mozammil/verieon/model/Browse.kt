package com.mozammil.verieon.model

/**
 * Browse models for InnerTube `/browse` pages (ARCHITECTURE.md §6.1).
 *
 * Shapes verified live from this VM (29 Nov 2026, curl, WEB_REMIX):
 * - Home (`FEmusic_home`): `singleColumnBrowseResultsRenderer → tabs →
 *   sectionListRenderer → contents[]` of `musicCarouselShelfRenderer`
 *   (header title + `musicTwoRowItemRenderer` items: playlists/albums)
 *   and `musicShelfRenderer` (song rows, `musicResponsiveListItemRenderer`).
 *   A `musicTastebuilderShelfRenderer` may also appear; it is skipped.
 * - Artist page: `header.musicImmersiveHeaderRenderer` (name, banner,
 *   monthly listeners) + sections: a `musicShelfRenderer` of top songs
 *   followed by `musicCarouselShelfRenderer`s (Albums, Singles & EPs, …).
 * - Album page: header in `tabs[0].content.sectionListRenderer` as a
 *   `musicResponsiveHeaderRenderer` (title, "Album • year" subtitle,
 *   artist strapline, "N songs • duration" second subtitle, cover) and
 *   the track list in `secondaryContents.sectionListRenderer` as a
 *   `musicShelfRenderer` (21 items observed; no thumbnails, no durations,
 *   no navigationEndpoint — the videoId lives in `playlistItemData`).
 *
 * Every parser is defensive (`opt*` everywhere): a malformed shelf or
 * item is skipped, never a crash, and a failed browse returns empty
 * shelves so the UI falls back to the static home.
 */

/** One card in a shelf. Either a playable song ([videoId] set) or a
 *  destination ([browseId] + [pageType] set: artist / album / playlist). */
data class ShelfItem(
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String?,
    val videoId: String? = null,
    val browseId: String? = null,
    val pageType: String? = null,
    /**
     * Real play/view count exactly as the server phrases it
     * ("219M plays", "12.4K plays") — null when the server did not
     * send one. Never invented: the ranked Charts list shows the
     * count column only when this is non-null. Two-row cards
     * (playlists / albums) never carry one.
     */
    val playCount: String? = null,
    /** Real duration in seconds, when the server sent one. */
    val durationSeconds: Long? = null,
    /**
     * Explicit badge on this card (fix/content-settings) — same
     * rule as [Track.explicit]: false when the server sent no badge.
     */
    val explicit: Boolean = false,
    /** True when this card is a video row, not a song row. */
    val isVideo: Boolean = false,
) {
    val isSong: Boolean get() = videoId != null
    val isArtist: Boolean get() = pageType == "MUSIC_PAGE_TYPE_ARTIST"
    val isAlbum: Boolean get() = pageType == "MUSIC_PAGE_TYPE_ALBUM"
    val isPlaylist: Boolean get() = pageType == "MUSIC_PAGE_TYPE_PLAYLIST"

    fun toTrack(): Track? {
        val id = videoId ?: return null
        return Track(
            videoId = id,
            title = title,
            artist = subtitle,
            album = null,
            durationSeconds = null,
            thumbnailUrl = thumbnailUrl,
            explicit = explicit,
            isVideo = isVideo,
        )
    }
}

/** One horizontal row on a browse page. */
data class Shelf(
    val title: String,
    val items: List<ShelfItem>,
)

/** The shelves of a browse page (home, artist "more" sections, …). */
data class BrowseResult(
    val shelves: List<Shelf>,
)

/** An artist page: header + top songs + the remaining shelves
 *  (Albums, Singles & EPs, Videos, …). */
data class ArtistDetail(
    val browseId: String,
    val name: String,
    val thumbnailUrl: String?,
    val monthlyListeners: String?,
    val description: String?,
    val topSongs: List<Track>,
    val shelves: List<Shelf>,
    /**
     * Subscriber count exactly as the server phrases it ("18.8M
     * subscribers", fix/content-settings) — null when the browse
     * response carries none, in which case the UI hides the row
     * rather than inventing a number.
     */
    val subscriberCount: String? = null,
)

/** An album page: header + track list (+ related shelves, if any). */
data class AlbumDetail(
    val browseId: String,
    val title: String,
    val artist: String,
    val artistBrowseId: String?,
    val info: String?,
    val thumbnailUrl: String?,
    val tracks: List<Track>,
    val shelves: List<Shelf>,
)

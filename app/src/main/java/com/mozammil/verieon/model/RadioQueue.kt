package com.mozammil.verieon.model

/**
 * One page of a YouTube Music "Up next" radio queue, from
 * `POST /next` (queue-echo-rea.md §3A).
 *
 * [tracks] is the playlist-panel page in server order — the first
 * item is normally the seed song itself (`selected = true` in the
 * response). [currentIndex] is the position of the seed inside
 * [tracks] (0 when the seed is not in the page, e.g. a continuation
 * page). [continuation] is the token for the next page, or null
 * when the radio ends here.
 *
 * Shape verified live from this VM on 30 Nov 2026 (curl,
 * WEB_REMIX): a plain `/next` with only a videoId returns just the
 * seed + an automix-preview row, while `/next` with
 * `playlistId = "RDAMVM" + videoId` returns a 50-item radio panel
 * (`isInfinite = true`, `numItemsToShow = 25`) plus a
 * `nextRadioContinuationData` token; paging that token returns
 * `continuationContents.playlistPanelContinuation` in the same
 * `playlistPanelVideoRenderer` row shape.
 */
data class RadioQueuePage(
    val tracks: List<Track>,
    val currentIndex: Int,
    val continuation: String?,
)

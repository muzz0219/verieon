package com.mozammil.verieon.domain.library

import com.mozammil.verieon.model.HistoryEntry
import com.mozammil.verieon.model.Track

/**
 * Auto-playlists (Library slice, after 2.6; ARCHITECTURE.md §2).
 *
 * Computed from real data only, and every playlist shows WHY a track
 * is in it — the reason string names the rule and the numbers behind
 * it. Pure logic, unit-tested on the JVM.
 *
 * Shipped (backing data exists):
 * - **My top 50** — most-played tracks from history, ranked by play
 *   count.
 * - **My bottom 50** — least-played tracks from history, ranked
 *   by play count ascending, excluding anything already in Top so
 *   the two lists never repeat a track.
 * - **Cached** — completed downloads; plays with no network.
 *
 * Deliberately NOT shipped (no backing data — inventing them would be
 * fake playlists):
 * - **Exported** — there is no export/backup feature yet (2.2
 *   follow-up), so no track has ever been exported.
 * - **Uploaded** — local-file scanning is Stage 3.4, not built, so no
 *   track has ever been uploaded from this device.
 */
data class AutoPlaylist(
    val id: String,
    val title: String,
    /** The rule, in plain words — shown under the title. */
    val reason: String,
    val tracks: List<Track>,
)

/** At most this many tracks per auto-playlist. */
const val AUTO_PLAYLIST_LIMIT = 50

fun buildAutoPlaylists(
    history: List<HistoryEntry>,
    downloadedTracks: List<Track>,
): List<AutoPlaylist> {
    val result = ArrayList<AutoPlaylist>()

    if (history.isNotEmpty()) {
        val ranked = history.sortedWith(
            compareByDescending<HistoryEntry> { it.playCount }
                .thenByDescending { it.playedAt },
        )
        val top = ranked.take(AUTO_PLAYLIST_LIMIT)
        result += AutoPlaylist(
            id = "top",
            title = "My top 50",
            reason = "Your most-played tracks — top track played " +
                "${top.first().playCount} " +
                if (top.first().playCount == 1) "time" else "times",
            tracks = top.map { it.track },
        )

        val topIds = top.map { it.track.videoId }.toSet()
        val bottom = history
            .filter { it.track.videoId !in topIds }
            .sortedWith(
                compareBy<HistoryEntry> { it.playCount }
                    .thenBy { it.playedAt },
            )
            .take(AUTO_PLAYLIST_LIMIT)
        if (bottom.isNotEmpty()) {
            val min = bottom.minOf { it.playCount }
            val max = bottom.maxOf { it.playCount }
            val range = if (min == max) "$min ${if (min == 1) "time" else "times"}"
            else "$min–$max times"
            result += AutoPlaylist(
                id = "bottom",
                title = "My bottom 50",
                reason = "Your least-played tracks — played $range",
                tracks = bottom.map { it.track },
            )
        }
    }

    if (downloadedTracks.isNotEmpty()) {
        result += AutoPlaylist(
            id = "cached",
            title = "Cached",
            reason = "Downloaded on this phone — plays with no network",
            tracks = downloadedTracks,
        )
    }

    return result
}

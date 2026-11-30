package com.mozammil.verieon.domain.content

import com.mozammil.verieon.data.local.BlockedArtistDao
import com.mozammil.verieon.data.local.DislikedSongDao
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.model.Shelf
import com.mozammil.verieon.model.ShelfItem
import com.mozammil.verieon.model.Track
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Content filtering (fix/content-settings, 1 Dec 2026 — Echo Content
 * #210 / #211 / #212 / #253 / #254, own code).
 *
 * One read of the prefs + the blocked/disliked tables produces a
 * [Snapshot]; every feed (search, home shelves, quick picks, Smart
 * Queue) filters through the same snapshot, so a blocked artist or
 * an explicit track vanishes everywhere at once. Items the server
 * did not tag are never hidden on a guess: a track without badge
 * data keeps showing.
 *
 * Artist matching for song rows is by NAME (case-insensitive):
 * InnerTube song rows carry no artist channel ID, only a name
 * string. Artist cards and the artist page itself match by
 * browseId exactly. The UI says the name match is approximate.
 */
@Singleton
class ContentFilter @Inject constructor(
    private val preferencesStore: PreferencesStore,
    private val blockedArtistDao: BlockedArtistDao,
    private val dislikedSongDao: DislikedSongDao,
) {

    /** One consistent read of every filter input. */
    data class Snapshot(
        val hideExplicit: Boolean,
        val hideVideoSongs: Boolean,
        val hideShorts: Boolean,
        val blockedNames: Set<String>,
        val blockedBrowseIds: Set<String>,
        val dislikedVideoIds: Set<String>,
    )

    suspend fun snapshot(): Snapshot {
        val hideExplicit = runCatching { preferencesStore.hideExplicit.first() }
            .getOrDefault(false)
        val hideVideoSongs = runCatching { preferencesStore.hideVideoSongs.first() }
            .getOrDefault(false)
        val hideShorts = runCatching { preferencesStore.hideShorts.first() }
            .getOrDefault(false)
        val blocked = runCatching { blockedArtistDao.getAllOnce() }
            .getOrDefault(emptyList())
        val disliked = runCatching { dislikedSongDao.getAllOnce() }
            .getOrDefault(emptyList())
        return Snapshot(
            hideExplicit = hideExplicit,
            hideVideoSongs = hideVideoSongs,
            hideShorts = hideShorts,
            blockedNames = blocked.map { it.name.trim().lowercase() }
                .filter { it.isNotEmpty() }.toSet(),
            blockedBrowseIds = blocked.mapNotNull { it.browseId }.toSet(),
            dislikedVideoIds = disliked.map { it.videoId }.toSet(),
        )
    }

    /** True when [track] survives every active filter. */
    fun keepTrack(track: Track, snapshot: Snapshot): Boolean {
        if (snapshot.hideExplicit && track.explicit) return false
        if (snapshot.hideVideoSongs && track.isVideo) return false
        if (track.videoId in snapshot.dislikedVideoIds) return false
        if (isBlockedArtistName(track.artist, snapshot)) return false
        return true
    }

    fun filterTracks(tracks: List<Track>, snapshot: Snapshot): List<Track> =
        tracks.filter { keepTrack(it, snapshot) }

    /** True when [item] survives every active filter. */
    fun keepShelfItem(item: ShelfItem, snapshot: Snapshot): Boolean {
        if (snapshot.hideExplicit && item.explicit) return false
        if (snapshot.hideVideoSongs && item.isVideo) return false
        val videoId = item.videoId
        if (videoId != null && videoId in snapshot.dislikedVideoIds) return false
        if (item.isArtist) {
            if (item.browseId != null && item.browseId in snapshot.blockedBrowseIds) {
                return false
            }
            if (item.title.trim().lowercase() in snapshot.blockedNames) return false
        } else {
            // Song/album/playlist card: the artist is the first
            // " • "-separated segment of the subtitle.
            val artist = item.subtitle.split("•").firstOrNull()
                ?.trim().orEmpty()
            if (artist.isNotEmpty() && isBlockedArtistName(artist, snapshot)) {
                return false
            }
        }
        return true
    }

    /**
     * Filter whole shelves: a Shorts shelf goes entirely when
     * hide-Shorts is on; inside a kept shelf, filtered-out items are
     * dropped; a shelf left empty is dropped too (no orphaned
     * heading above a blank row).
     */
    fun filterShelves(shelves: List<Shelf>, snapshot: Snapshot): List<Shelf> =
        shelves.mapNotNull { shelf ->
            if (snapshot.hideShorts && isShortsShelf(shelf.title)) return@mapNotNull null
            val items = shelf.items.filter { keepShelfItem(it, snapshot) }
            if (items.isEmpty()) null else shelf.copy(items = items)
        }

    /** Artist name (possibly "A, B" / "A & B") vs the blocked set. */
    fun isBlockedArtistName(artist: String, snapshot: Snapshot): Boolean {
        if (snapshot.blockedNames.isEmpty()) return false
        val names = artist.split(",", "&", "•", " and ")
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
        return names.any { it in snapshot.blockedNames }
    }

    companion object {
        /** A shelf whose title names Shorts ("Shorts", "Shorts for you"). */
        fun isShortsShelf(title: String): Boolean =
            title.contains("shorts", ignoreCase = true)

        /** The artist page's Videos shelf (exact title, case-insensitive). */
        fun isVideosShelf(title: String): Boolean =
            title.trim().equals("videos", ignoreCase = true)

        /** "Similar artists" / "Fans might also like" style shelves. */
        fun isSimilarArtistsShelf(title: String): Boolean {
            val t = title.trim().lowercase()
            return t == "similar artists" ||
                t == "fans might also like" ||
                t == "related artists" ||
                t == "you might also like"
        }
    }
}

package com.mozammil.verieon.domain.discovery

import com.mozammil.verieon.model.HistoryEntry
import com.mozammil.verieon.model.Shelf
import com.mozammil.verieon.model.ShelfItem
import com.mozammil.verieon.model.Track

/**
 * Rules-based "For you" (Slice 2.6, ARCHITECTURE.md §7.5).
 *
 * This is DETERMINISTIC RULES over the user's own on-device history
 * and likes — NOT AI, NOT a model, and the UI labels it as such
 * ("For you", never "AI picks"). Verieon Mind (Stage 3, §10) replaces
 * these rules behind the same [Shelf] contract; screens never change.
 *
 * Rules, in order — a shelf is built only when its rule has data:
 * 1. "Your most played" — history ranked by play count (ties: most
 *    recent first). Needs at least one track played twice.
 * 2. "Recently played" — history by recency. Needs 3+ tracks.
 * 3. "Because you liked <artist>" — the artist with the most liked
 *    tracks (needs 2+ liked tracks by one artist); the shelf holds
 *    those liked tracks.
 * 4. "More from <artist>" — the artist with the highest total play
 *    count in history (needs 2+ plays across their tracks); the
 *    shelf holds the user's own history tracks by that artist.
 *
 * Cold start (no history, no likes) yields no shelves at all — the
 * Home screen then shows charts and the quick picks instead of
 * inventing recommendations. Nothing here leaves the phone.
 */
object ForYouRules {

    const val MAX_SHELF_ITEMS = 20

    fun buildShelves(
        history: List<HistoryEntry>,
        liked: List<Track>,
    ): List<Shelf> {
        val shelves = mutableListOf<Shelf>()

        // 1. Most played (play count >= 2, so a single play is not
        //    "most played").
        val mostPlayed = history
            .filter { it.playCount >= 2 }
            .sortedWith(
                compareByDescending<HistoryEntry> { it.playCount }
                    .thenByDescending { it.playedAt },
            )
            .take(MAX_SHELF_ITEMS)
        if (mostPlayed.isNotEmpty()) {
            shelves.add(
                Shelf("Your most played", mostPlayed.map { it.track.toShelfItem() }),
            )
        }

        // 2. Recently played.
        val recent = history
            .sortedByDescending { it.playedAt }
            .take(MAX_SHELF_ITEMS)
        if (recent.size >= 3) {
            shelves.add(
                Shelf("Recently played", recent.map { it.track.toShelfItem() }),
            )
        }

        // 3. Because you liked <artist>: the most-liked artist.
        val likedByArtist = liked.groupBy { it.artist.trim() }
            .filter { it.key.isNotBlank() }
            .maxByOrNull { it.value.size }
        if (likedByArtist != null && likedByArtist.value.size >= 2) {
            shelves.add(
                Shelf(
                    "Because you liked ${likedByArtist.key}",
                    likedByArtist.value.take(MAX_SHELF_ITEMS).map { it.toShelfItem() },
                ),
            )
        }

        // 4. More from <artist>: highest total play count in history.
        val playsByArtist = history
            .groupBy { it.track.artist.trim() }
            .filter { it.key.isNotBlank() }
            .mapValues { entry -> entry.value.sumOf { it.playCount } }
            .maxByOrNull { it.value }
        if (playsByArtist != null && playsByArtist.value >= 2) {
            val artist = playsByArtist.key
            val tracks = history
                .filter { it.track.artist.trim() == artist }
                .sortedByDescending { it.playCount }
                .take(MAX_SHELF_ITEMS)
                .map { it.track.toShelfItem() }
            if (tracks.size >= 2) {
                shelves.add(Shelf("More from $artist", tracks))
            }
        }

        return shelves
    }

    private fun Track.toShelfItem(): ShelfItem =
        ShelfItem(
            title = title,
            subtitle = artist,
            thumbnailUrl = thumbnailUrl,
            videoId = videoId,
        )
}

package com.mozammil.octave.ui.playlist

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * Playlist detail shell (Slice 2.1, ARCHITECTURE.md §5). Playlists
 * themselves arrive in Slice 2.2 (Room v2 + LibraryRepository) — until
 * then this screen only names the section and says so honestly. No fake
 * tracks, no dead buttons.
 *
 * Special ids used by the Library sections: `liked`, `playlists`,
 * `downloads`, `history`. Any other id is a YouTube Music playlist
 * browseId (`VL…`) opened from a Home shelf.
 */
@HiltViewModel
class PlaylistViewModel @Inject constructor() : ViewModel() {

    fun titleFor(playlistId: String): String = when (playlistId) {
        "liked" -> "Liked Songs"
        "playlists" -> "Playlists"
        "downloads" -> "Downloads"
        "history" -> "History"
        else -> "Playlist"
    }

    fun messageFor(playlistId: String): String = when (playlistId) {
        "liked" -> "No liked songs yet. Liking songs arrives in the next " +
            "update — liked songs will live here."
        "playlists" -> "No playlists yet. Creating playlists and adding " +
            "songs to them arrives in the next update."
        "downloads" -> "No downloads yet. Offline downloads arrive in a " +
            "later update — downloaded songs will live here."
        "history" -> "No listening history yet. History recording arrives " +
            "in the next update — songs you play will show up here."
        else -> "YouTube Music playlists arrive in the next update. " +
            "This page will list the playlist's tracks with play-all."
    }
}

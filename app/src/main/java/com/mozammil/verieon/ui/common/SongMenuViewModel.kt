package com.mozammil.verieon.ui.common

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.repository.DownloadsRepository
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.model.DownloadItem
import com.mozammil.verieon.model.DownloadStatus
import com.mozammil.verieon.model.Playlist
import com.mozammil.verieon.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Shared song actions (Slice 2.2): like/unlike and add-to-playlist,
 * used by every screen that shows a [SongRow] via [SongOverflowMenu].
 * Scoped to the current navigation entry, so all rows on one screen
 * share one instance. Every call is guarded so a DB failure never
 * crashes the UI.
 */
@HiltViewModel
class SongMenuViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val downloadsRepository: DownloadsRepository,
) : ViewModel() {

    val playlists: StateFlow<List<Playlist>> = libraryRepository.playlists()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    fun isLiked(videoId: String): Flow<Boolean> = libraryRepository.isLiked(videoId)

    fun toggleLike(track: Track) {
        viewModelScope.launch {
            runCatching { libraryRepository.toggleLike(track) }
        }
    }

    fun addToPlaylist(playlistId: Long, track: Track) {
        viewModelScope.launch {
            runCatching { libraryRepository.addToPlaylist(playlistId, track) }
        }
    }

    suspend fun createPlaylistAndAdd(name: String, track: Track) {
        val id = libraryRepository.createPlaylist(name)
        libraryRepository.addToPlaylist(id, track)
    }

    fun removeFromPlaylist(playlistId: Long, videoId: String) {
        viewModelScope.launch {
            runCatching { libraryRepository.removeFromPlaylist(playlistId, videoId) }
        }
    }

    // --- Downloads (Slice 2.3) --------------------------------------

    fun downloadState(videoId: String): Flow<DownloadItem?> =
        downloadsRepository.downloadState(videoId)

    /**
     * The one download action for the menu: Download → (pause while
     * running) → resume → retry → remove when finished. The label
     * comes from the state, so the menu always says what tapping
     * will actually do.
     */
    fun downloadAction(track: Track, state: DownloadItem?) {
        viewModelScope.launch {
            runCatching {
                when (state?.status) {
                    DownloadStatus.COMPLETED -> downloadsRepository.remove(track.videoId)
                    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED ->
                        downloadsRepository.pause(track.videoId)
                    DownloadStatus.PAUSED -> downloadsRepository.resume(track.videoId)
                    DownloadStatus.FAILED -> downloadsRepository.retry(track.videoId)
                    null -> downloadsRepository.enqueue(track)
                }
            }
        }
    }
}

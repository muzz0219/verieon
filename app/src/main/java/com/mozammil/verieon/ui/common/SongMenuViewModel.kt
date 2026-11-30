package com.mozammil.verieon.ui.common

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.local.BlockedArtistDao
import com.mozammil.verieon.data.local.BlockedArtistEntity
import com.mozammil.verieon.data.local.DislikedSongDao
import com.mozammil.verieon.data.local.DislikedSongEntity
import com.mozammil.verieon.data.repository.DownloadsRepository
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.model.DownloadItem
import com.mozammil.verieon.model.DownloadStatus
import com.mozammil.verieon.model.Playlist
import com.mozammil.verieon.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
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
    private val playerManager: PlayerManager,
    private val blockedArtistDao: BlockedArtistDao,
    private val dislikedSongDao: DislikedSongDao,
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

    // --- Queue (redesign/queue-lyrics-queue) ---------------------------
    //
    // "Add to queue" / "Play next" for the shared overflow menu:
    // appends to the REAL player queue (PlayerManager.enqueue API),
    // never starts playback, never touches resolve. Guarded like
    // every other menu action so a failure never crashes the UI.

    /** Add [track] to the end of the queue. */
    fun enqueue(track: Track) {
        runCatching { playerManager.enqueue(track) }
    }

    /** Insert [track] right after the playing track. */
    fun enqueueNext(track: Track) {
        runCatching { playerManager.enqueueNext(track) }
    }

    suspend fun createPlaylistAndAdd(name: String, track: Track) {
        val id = libraryRepository.createPlaylist(name)
        libraryRepository.addToPlaylist(id, track)
    }

    // --- Block artist / dislike song (Content #253 / #254) ---------
    //
    // A song row carries only an artist NAME, so a block from here
    // is name-based (one row per artist on a multi-artist track).
    // The filter matches names case-insensitively; the artist page
    // itself is blocked by browseId (see ArtistViewModel).

    /** Artist names on [track], split the same way the filter splits them. */
    private fun artistNames(track: Track): List<String> =
        track.artist.split(",", "&", "•", " and ")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    /** True when any artist on [track] is blocked. */
    fun isArtistBlocked(track: Track): Flow<Boolean> =
        blockedArtistDao.getAll().map { blocked ->
            val names = blocked.map { it.name.trim().lowercase() }.toSet()
            artistNames(track).any { it.lowercase() in names }
        }

    fun blockArtist(track: Track) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            runCatching {
                for (name in artistNames(track)) {
                    blockedArtistDao.insert(
                        BlockedArtistEntity(
                            browseId = null,
                            name = name,
                            blockedAt = now,
                        ),
                    )
                }
            }
        }
    }

    fun unblockArtist(track: Track) {
        viewModelScope.launch {
            runCatching {
                for (name in artistNames(track)) {
                    blockedArtistDao.deleteByName(name)
                }
            }
        }
    }

    /** True when this song is disliked. */
    fun isDisliked(videoId: String): Flow<Boolean> = dislikedSongDao.isDisliked(videoId)

    fun dislikeSong(track: Track) {
        viewModelScope.launch {
            runCatching {
                dislikedSongDao.insert(
                    DislikedSongEntity(
                        videoId = track.videoId,
                        title = track.title,
                        artist = track.artist,
                        dislikedAt = System.currentTimeMillis(),
                    ),
                )
            }
        }
    }

    fun undislikeSong(track: Track) {
        viewModelScope.launch {
            runCatching { dislikedSongDao.delete(track.videoId) }
        }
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

package com.mozammil.verieon.ui.artist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.local.BlockedArtistDao
import com.mozammil.verieon.data.local.BlockedArtistEntity
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.repository.MusicRepository
import com.mozammil.verieon.domain.content.ContentFilter
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.model.ArtistDetail
import com.mozammil.verieon.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Artist page: header + top songs + albums/singles shelves (§5),
 * plus the Content settings that touch it (fix/content-settings,
 * 1 Dec 2026 — #215 subscriber count, #217 videos shelf, #218
 * background video, #253 blocked artists).
 */
@HiltViewModel
class ArtistViewModel @Inject constructor(
    private val repo: MusicRepository,
    private val playerManager: PlayerManager,
    private val contentFilter: ContentFilter,
    private val blockedArtistDao: BlockedArtistDao,
    private val preferencesStore: PreferencesStore,
) : ViewModel() {

    private val _detail = MutableStateFlow<ArtistDetail?>(null)
    val detail: StateFlow<ArtistDetail?> = _detail.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** True when this artist is blocked (#253): the page shows a notice, not songs. */
    private val _isBlocked = MutableStateFlow(false)
    val isBlocked: StateFlow<Boolean> = _isBlocked.asStateFlow()

    /** Show the subscriber-count row (#215). Default ON. */
    val showSubscriberCount: StateFlow<Boolean> =
        preferencesStore.showSubscriberCount.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = true,
        )

    /** Muted looping background-video URL (#218), or null (static banner). */
    private val _backgroundVideoUrl = MutableStateFlow<String?>(null)
    val backgroundVideoUrl: StateFlow<String?> = _backgroundVideoUrl.asStateFlow()

    fun load(browseId: String) {
        _isLoading.value = true
        _error.value = null
        _backgroundVideoUrl.value = null
        viewModelScope.launch {
            val filter = runCatching { contentFilter.snapshot() }.getOrNull()
            val showVideos = runCatching { preferencesStore.showArtistVideos.first() }
                .getOrDefault(true)
            repo.browseArtist(browseId)
                .onSuccess { loaded ->
                    // Blocked by browseId (page block) or by name
                    // (a block placed from one of their song rows).
                    _isBlocked.value = (
                        runCatching { blockedArtistDao.isBlockedOnce(browseId) }
                            .getOrDefault(false) ||
                            (filter != null && contentFilter.isBlockedArtistName(
                                loaded.name,
                                filter,
                            ))
                        )
                    val shelves = loaded.shelves.let { list ->
                        val filtered = if (filter == null) list
                        else contentFilter.filterShelves(list, filter)
                        if (showVideos) filtered
                        else filtered.filterNot { ContentFilter.isVideosShelf(it.title) }
                    }
                    val topSongs = if (filter == null) loaded.topSongs
                    else contentFilter.filterTracks(loaded.topSongs, filter)
                    _detail.value = loaded.copy(topSongs = topSongs, shelves = shelves)
                    // Background video (#218): the first video on the
                    // artist's Videos shelf, resolved to a combined
                    // stream. Any failure leaves the static banner.
                    val showBackground = runCatching {
                        preferencesStore.showArtistBackgroundVideo.first()
                    }.getOrDefault(false)
                    val videoId = if (!showBackground) null
                    else shelves.firstOrNull { ContentFilter.isVideosShelf(it.title) }
                        ?.items?.firstOrNull { it.videoId != null }?.videoId
                    _backgroundVideoUrl.value = videoId?.let { id ->
                        runCatching { repo.getVideoStreamUrl(id).getOrNull() }.getOrNull()
                    }
                }
                .onFailure { e ->
                    _error.value = e.message ?: "Could not load this artist"
                }
            _isLoading.value = false
        }
    }

    /** Block this artist (#253): name match for song rows, browseId for the page. */
    fun blockArtist() {
        val artist = _detail.value ?: return
        viewModelScope.launch {
            runCatching {
                blockedArtistDao.insert(
                    BlockedArtistEntity(
                        browseId = artist.browseId,
                        name = artist.name,
                        blockedAt = System.currentTimeMillis(),
                    ),
                )
            }
            _isBlocked.value = true
        }
    }

    fun unblockArtist() {
        val artist = _detail.value ?: return
        viewModelScope.launch {
            runCatching {
                blockedArtistDao.delete(artist.browseId)
                blockedArtistDao.deleteByName(artist.name)
            }
            _isBlocked.value = false
        }
    }

    fun playTrack(track: Track) = playerManager.playTrack(track)

    /** Tap a top song → queue the artist's top songs from that song. */
    fun playQueue(tracks: List<Track>, index: Int) = playerManager.playQueue(tracks, index)

    fun playAll(tracks: List<Track>) = playerManager.playQueue(tracks, 0)
}

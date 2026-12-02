package com.mozammil.verieon.ui.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.repository.DownloadsRepository
import com.mozammil.verieon.diagnostics.CacheStats
import com.mozammil.verieon.domain.downloads.BatteryOptimisation
import com.mozammil.verieon.domain.downloads.NetworkStatus
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.model.DownloadItem
import com.mozammil.verieon.model.DownloadStatus
import com.mozammil.verieon.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import android.content.Context
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Downloads screen state (Slice 2.3, ARCHITECTURE.md §5/§7.3).
 * The list comes from [DownloadsRepository]; storage numbers from
 * [CacheStats]; the toggles are the §9.1 download keys. The cache
 * alert is checked when the screen opens (R-CACHE).
 */
@HiltViewModel
class DownloadsViewModel @Inject constructor(
    private val downloadsRepository: DownloadsRepository,
    private val preferencesStore: PreferencesStore,
    private val playerManager: PlayerManager,
    private val networkStatus: NetworkStatus,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    val downloads: StateFlow<List<DownloadItem>> = downloadsRepository.downloads()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    /** Finished downloads, newest first — the playable list. */
    val completed: StateFlow<List<DownloadItem>> = downloads
        .map { items -> items.filter { it.status == DownloadStatus.COMPLETED } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    /** Everything still moving, waiting, paused or failed. */
    val active: StateFlow<List<DownloadItem>> = downloads
        .map { items -> items.filter { it.status != DownloadStatus.COMPLETED } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val hasFailed: StateFlow<Boolean> = downloads
        .map { items -> items.any { it.status == DownloadStatus.FAILED } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    val downloadOnWifiOnly: StateFlow<Boolean> = preferencesStore.downloadOnWifiOnly
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = true,
        )

    val smartDownloads: StateFlow<Boolean> = preferencesStore.smartDownloads
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    val cacheAlertEnabled: StateFlow<Boolean> = preferencesStore.cacheAlertEnabled
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    val cacheAlertThresholdMb: StateFlow<Long> = preferencesStore.cacheAlertThresholdMb
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 1024L,
        )

    val cacheSizeMb: StateFlow<Long> = preferencesStore.cacheSizeMb
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 1024L,
        )

    private val _storage = kotlinx.coroutines.flow.MutableStateFlow(CacheStats.Stats(0, 0, 0))
    val storage: StateFlow<CacheStats.Stats> = _storage

    /** True when the phone is online right now. */
    val isOnline: Boolean get() = networkStatus.isOnline()

    /** True when the system already leaves Verieon alone. */
    val isBatteryExempt: Boolean get() = BatteryOptimisation.isExempt(context)

    init {
        refreshStorage()
        viewModelScope.launch {
            runCatching { downloadsRepository.checkCacheAlert() }
        }
    }

    fun refreshStorage() {
        viewModelScope.launch {
            _storage.value = CacheStats.collect(context)
        }
    }

    fun playTrack(track: Track) = playerManager.playTrack(track)

    /** Tap a downloaded song → queue the whole downloads list from it. */
    fun playQueue(tracks: List<Track>, index: Int) = playerManager.playQueue(tracks, index)

    /** Play the whole downloads list from the first song. */
    fun playAll(tracks: List<Track>) = playerManager.playQueue(tracks, 0)

    /**
     * v1.2 queue work (Dec 2026): shuffle-play the whole
     * downloads list — the list itself is shuffled, then played
     * from the top.
     */
    fun playShuffled(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        playerManager.playQueue(tracks.shuffled(), 0)
    }

    /** Append the whole downloads list to the bottom of the queue. No autoplay. */
    fun enqueueAll(tracks: List<Track>) = playerManager.enqueueAll(tracks)

    /**
     * v1.2 queue work (Dec 2026): remove every download — the
     * existing safe path ([DownloadsRepository.clearAllDownloads]:
     * rows + files, in-flight copies stopped, never resurrects).
     * Called only behind the "Remove all" confirmation dialog.
     */
    fun removeAll() {
        viewModelScope.launch {
            runCatching { downloadsRepository.clearAllDownloads() }
            refreshStorage()
        }
    }

    fun pause(videoId: String) {
        viewModelScope.launch { runCatching { downloadsRepository.pause(videoId) } }
    }

    fun resume(videoId: String) {
        viewModelScope.launch { runCatching { downloadsRepository.resume(videoId) } }
    }

    fun remove(videoId: String) {
        viewModelScope.launch {
            runCatching { downloadsRepository.remove(videoId) }
            refreshStorage()
        }
    }

    fun retry(videoId: String) {
        viewModelScope.launch { runCatching { downloadsRepository.retry(videoId) } }
    }

    fun retryAllFailed() {
        viewModelScope.launch { runCatching { downloadsRepository.retryAllFailed() } }
    }

    fun clearStreamCache() {
        viewModelScope.launch {
            runCatching { downloadsRepository.clearStreamCache() }
            refreshStorage()
        }
    }

    fun setDownloadOnWifiOnly(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setDownloadOnWifiOnly(enabled) }
    }

    fun setSmartDownloads(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setSmartDownloads(enabled) }
    }

    fun setCacheAlertEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setCacheAlertEnabled(enabled) }
    }

    fun setCacheAlertThresholdMb(mb: Long) {
        viewModelScope.launch { preferencesStore.setCacheAlertThresholdMb(mb) }
    }

    /** The user saw the battery prompt — don't show it again on open. */
    fun markBatteryPrompted() {
        viewModelScope.launch { preferencesStore.setBatteryOptimisationPrompted(true) }
    }

    val batteryPrompted: StateFlow<Boolean> = preferencesStore.batteryOptimisationPrompted
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )
}

package com.mozammil.octave.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.octave.data.innertube.SearchRepository
import com.mozammil.octave.data.local.PreferencesStore
import com.mozammil.octave.data.local.RecentSearch
import com.mozammil.octave.data.local.RecentSearchDao
import com.mozammil.octave.model.SearchResult
import com.mozammil.octave.model.Track
import com.mozammil.octave.domain.player.PlayerManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val repo: SearchRepository,
    private val dao: RecentSearchDao,
    private val playerManager: PlayerManager,
    private val preferencesStore: PreferencesStore,
) : ViewModel() {

    /** Last submitted query (empty until the first search). */
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _results = MutableStateFlow<SearchResult?>(null)
    val results: StateFlow<SearchResult?> = _results.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun search(q: String) {
        val trimmed = q.trim()
        if (trimmed.isBlank()) return
        _query.value = trimmed
        _isLoading.value = true
        _error.value = null
        viewModelScope.launch {
            // Saving the recent search must never break the search
            // itself, so a DAO failure is swallowed here. The
            // pause_search_history setting (Slice 2.2) skips recording.
            try {
                if (!preferencesStore.pauseSearchHistory.first()) {
                    dao.insert(RecentSearch(query = trimmed, timestamp = System.currentTimeMillis()))
                }
            } catch (_: Exception) {
            }
            repo.search(trimmed)
                .onSuccess { _results.value = it }
                .onFailure { e ->
                    _error.value = e.message ?: "Search failed. Check your connection and try again."
                }
            _isLoading.value = false
        }
    }

    fun playTrack(track: Track) = playerManager.playTrack(track)

    fun playAll(songs: List<Track>) = playerManager.playQueue(songs, 0)
}

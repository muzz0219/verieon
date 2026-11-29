package com.mozammil.octave.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.octave.data.innertube.SearchRepository
import com.mozammil.octave.data.local.PreferencesStore
import com.mozammil.octave.data.local.RecentSearch
import com.mozammil.octave.data.local.RecentSearchDao
import com.mozammil.octave.domain.discovery.SearchTab
import com.mozammil.octave.domain.discovery.SuggestionRanking
import com.mozammil.octave.model.SearchResult
import com.mozammil.octave.model.Track
import com.mozammil.octave.domain.player.PlayerManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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

    /**
     * Find-by-lyric mode (Slice 2.4, §7.4): the remembered line
     * goes to YouTube Music search itself — LRCLib's `q` only
     * matches track/artist/album names, never lyric text. True
     * while the current results came from a lyric search; the
     * screen shows the "Lyric match?" chip and the snippet.
     */
    private val _lyricMode = MutableStateFlow(false)
    val lyricMode: StateFlow<Boolean> = _lyricMode.asStateFlow()

    /** The remembered line, shown as the snippet under each result. */
    private val _lyricLine = MutableStateFlow<String?>(null)
    val lyricLine: StateFlow<String?> = _lyricLine.asStateFlow()

    // --- Slice 2.6: search tabs + suggestions ----------------------
    /** The selected results tab (Songs / Albums / Artists / Playlists). */
    private val _selectedTab = MutableStateFlow(SearchTab.ALL)
    val selectedTab: StateFlow<SearchTab> = _selectedTab.asStateFlow()

    fun selectTab(tab: SearchTab) {
        _selectedTab.value = tab
    }

    /**
     * Ranked suggestions for the text being typed: matching recent
     * searches first, then YouTube Music's own completions
     * ([SuggestionRanking] — pure, unit-tested). Empty until the
     * user has typed 2+ characters.
     */
    private val _suggestions = MutableStateFlow<List<SuggestionRanking.RankedSuggestion>>(
        emptyList(),
    )
    val suggestions: StateFlow<List<SuggestionRanking.RankedSuggestion>> =
        _suggestions.asStateFlow()

    /** Top-result rows from the suggestions endpoint, if any. */
    private val _suggestionTopResults = MutableStateFlow<SearchResult?>(null)
    val suggestionTopResults: StateFlow<SearchResult?> = _suggestionTopResults.asStateFlow()

    private var suggestionJob: Job? = null

    /**
     * Fetch suggestions for the text being typed (debounced 300 ms;
     * a newer keystroke cancels the pending fetch). A failed fetch
     * still shows matching recent searches — the box never depends
     * on the suggestions endpoint.
     */
    fun fetchSuggestions(text: String) {
        suggestionJob?.cancel()
        if (text.trim().length < 2) {
            _suggestions.value = emptyList()
            _suggestionTopResults.value = null
            return
        }
        suggestionJob = viewModelScope.launch {
            delay(300)
            val trimmed = text.trim()
            val recents = runCatching {
                dao.getAll().first().map { it.query }
            }.getOrDefault(emptyList())
            repo.searchSuggestions(trimmed)
                .onSuccess { result ->
                    _suggestions.value = SuggestionRanking.rank(
                        trimmed,
                        recents,
                        result.suggestions,
                    )
                    _suggestionTopResults.value = result.topResults
                }
                .onFailure {
                    _suggestions.value = SuggestionRanking.rank(trimmed, recents, emptyList())
                    _suggestionTopResults.value = null
                }
        }
    }

    fun clearSuggestions() {
        suggestionJob?.cancel()
        _suggestions.value = emptyList()
        _suggestionTopResults.value = null
    }

    fun search(q: String) {
        _lyricMode.value = false
        _lyricLine.value = null
        runSearch(q)
    }

    /**
     * Search by a remembered lyric line. Same YouTube Music search,
     * flagged as a lyric search so the UI can say why each result
     * matched. If nothing comes back the screen says so — never a guess.
     */
    fun searchByLyric(line: String) {
        val trimmed = line.trim()
        if (trimmed.isBlank()) return
        _lyricMode.value = true
        _lyricLine.value = trimmed
        runSearch(trimmed)
    }

    fun exitLyricMode() {
        _lyricMode.value = false
        _lyricLine.value = null
    }

    private fun runSearch(q: String) {
        val trimmed = q.trim()
        if (trimmed.isBlank()) return
        _query.value = trimmed
        _isLoading.value = true
        _error.value = null
        clearSuggestions()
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

    /** Tap a result row → queue the whole results list from that song. */
    fun playQueue(tracks: List<Track>, index: Int) = playerManager.playQueue(tracks, index)

    fun playAll(songs: List<Track>) = playerManager.playQueue(songs, 0)
}

/**
 * The snippet under each find-by-lyric result: the remembered line
 * itself, so the user sees why the result matched. YouTube Music
 * search does not say which line matched, so the snippet is
 * labelled as the line searched for — never presented as a
 * confirmed lyric of that song.
 */
fun lyricMatchSnippet(line: String): String = "Lyric: \"$line\""

package com.mozammil.verieon.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.data.repository.MusicRepository
import com.mozammil.verieon.domain.discovery.ForYouRules
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.model.HistoryEntry
import com.mozammil.verieon.model.HomeShortcut
import com.mozammil.verieon.model.MoodCategory
import com.mozammil.verieon.model.MoodsAndGenres
import com.mozammil.verieon.model.Shelf
import com.mozammil.verieon.model.ShelfItem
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
 * Home: real shelves from InnerTube `/browse` (ARCHITECTURE.md §5).
 * A failed or empty browse is NOT an error state — the screen falls back
 * to the greeting + quick-pick chips, so Home always shows something.
 *
 * Slice 2.6 adds the discovery sections, each loading independently
 * so one slow page never blocks the rest: charts (with the country
 * the server actually served), new releases, moods & genres,
 * India shelves (the server's "Bollywood & Indian" category page),
 * rules-based "For you" (deterministic rules over on-device
 * history/likes — NOT AI), and the user's home shortcuts. The hero
 * quick picks (max 6) come from the same history/liked load:
 * most recent first, topped up with liked tracks.
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repo: MusicRepository,
    private val libraryRepository: LibraryRepository,
    private val preferencesStore: PreferencesStore,
    private val playerManager: PlayerManager,
) : ViewModel() {

    private val _shelves = MutableStateFlow<List<Shelf>>(emptyList())
    val shelves: StateFlow<List<Shelf>> = _shelves.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    // --- Slice 2.6: discovery sections (each independent) ---------
    private val _chartsShelves = MutableStateFlow<List<Shelf>>(emptyList())
    val chartsShelves: StateFlow<List<Shelf>> = _chartsShelves.asStateFlow()

    /** The country the charts server actually served ("United States"
     *  in the live response) — shown so charts are never mislabelled. */
    private val _chartsCountry = MutableStateFlow<String?>(null)
    val chartsCountry: StateFlow<String?> = _chartsCountry.asStateFlow()

    private val _newReleasesShelves = MutableStateFlow<List<Shelf>>(emptyList())
    val newReleasesShelves: StateFlow<List<Shelf>> = _newReleasesShelves.asStateFlow()

    private val _moods = MutableStateFlow(MoodsAndGenres(emptyList(), emptyList()))
    val moods: StateFlow<MoodsAndGenres> = _moods.asStateFlow()

    private val _indiaShelves = MutableStateFlow<List<Shelf>>(emptyList())
    val indiaShelves: StateFlow<List<Shelf>> = _indiaShelves.asStateFlow()

    /** The "Bollywood & Indian" category, for the India "See all" link. */
    private val _bollywoodCategory = MutableStateFlow<MoodCategory?>(null)
    val bollywoodCategory: StateFlow<MoodCategory?> = _bollywoodCategory.asStateFlow()

    /** Rules-based "For you" shelves (empty on a cold start). */
    private val _forYouShelves = MutableStateFlow<List<Shelf>>(emptyList())
    val forYouShelves: StateFlow<List<Shelf>> = _forYouShelves.asStateFlow()

    /** Hero quick picks: the most recent history tracks, topped up
     *  with liked tracks (never invented). Empty on a cold start. */
    private val _quickPicks = MutableStateFlow<List<ShelfItem>>(emptyList())
    val quickPicks: StateFlow<List<ShelfItem>> = _quickPicks.asStateFlow()

    /** The user's home shortcuts (up to 6, DataStore). */
    val shortcuts: StateFlow<List<HomeShortcut>> =
        preferencesStore.homeShortcuts.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    init {
        loadHome()
    }

    fun loadHome() {
        _isLoading.value = true
        viewModelScope.launch {
            repo.browseHome()
                .onSuccess { _shelves.value = it.shelves }
                .onFailure { _shelves.value = emptyList() }
            _isLoading.value = false
        }
        loadDiscovery()
    }

    /** Discovery sections load in parallel, each failing soft. */
    private fun loadDiscovery() {
        viewModelScope.launch {
            launch {
                repo.browseCharts()
                    .onSuccess {
                        _chartsShelves.value = it.shelves
                        _chartsCountry.value = it.country
                    }
            }
            launch {
                repo.browseNewReleases()
                    .onSuccess { _newReleasesShelves.value = it.shelves }
            }
            launch {
                repo.browseMoodsAndGenres()
                    .onSuccess {
                        _moods.value = it
                        _bollywoodCategory.value = it.bollywoodCategory()
                    }
            }
            launch {
                repo.browseIndiaShelves()
                    .onSuccess { _indiaShelves.value = it.shelves }
            }
            launch {
                val history = runCatching {
                    libraryRepository.historyEntries().first()
                }.getOrDefault(emptyList())
                val liked = runCatching {
                    libraryRepository.likedSongs().first()
                }.getOrDefault(emptyList())
                _forYouShelves.value = ForYouRules.buildShelves(history, liked)
                _quickPicks.value = buildQuickPicks(history, liked)
            }
        }
    }

    /** Resolve a category shortcut's live params, then navigate. */
    fun resolveCategory(name: String, onResolved: (MoodCategory) -> Unit) {
        viewModelScope.launch {
            repo.resolveCategory(name).onSuccess { onResolved(it) }
        }
    }

    /**
     * Queue a whole list and play the tapped item first: a tap must
     * build a queue, never a 1-item list (PlayerManager.playTrack
     * replaces the queue, so nothing played next). Home no longer
     * exposes playTrack at all, so the 1-item trap can't come back.
     */
    fun playQueue(tracks: List<Track>, index: Int) = playerManager.playQueue(tracks, index)

    /**
     * Hero quick picks (max [MAX_QUICK_PICKS]): most recent history
     * first, then liked tracks not already in the list. Pure on-device
     * data — a cold start yields an empty list, never invented picks.
     */
    private fun buildQuickPicks(
        history: List<HistoryEntry>,
        liked: List<Track>,
    ): List<ShelfItem> {
        val seen = mutableSetOf<String>()
        val picks = mutableListOf<ShelfItem>()
        for (entry in history.sortedByDescending { it.playedAt }) {
            if (seen.add(entry.track.videoId)) picks += entry.track.toShelfItem()
            if (picks.size >= MAX_QUICK_PICKS) break
        }
        if (picks.size < MAX_QUICK_PICKS) {
            for (track in liked) {
                if (seen.add(track.videoId)) picks += track.toShelfItem()
                if (picks.size >= MAX_QUICK_PICKS) break
            }
        }
        return picks
    }

    private fun Track.toShelfItem(): ShelfItem =
        ShelfItem(
            title = title,
            subtitle = artist,
            thumbnailUrl = thumbnailUrl,
            videoId = videoId,
        )

    companion object {
        const val MAX_QUICK_PICKS = 6
    }
}

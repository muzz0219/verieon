package com.mozammil.verieon.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.data.repository.MusicRepository
import com.mozammil.verieon.domain.content.ContentFilter
import com.mozammil.verieon.domain.discovery.ForYouRules
import com.mozammil.verieon.domain.discovery.PinnedQuickPicks
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.model.HistoryEntry
import com.mozammil.verieon.model.HomeShortcut
import com.mozammil.verieon.model.MoodCategory
import com.mozammil.verieon.model.MoodsAndGenres
import com.mozammil.verieon.model.QuickPicksSource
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
    private val contentFilter: ContentFilter,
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

    /** Show home hero carousel (#205). Default ON. */
    val showHomeHero: StateFlow<Boolean> = preferencesStore.showHomeHero.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    /** Randomize home section order per load (#204). Default OFF. */
    val randomizeHomeOrder: StateFlow<Boolean> =
        preferencesStore.randomizeHomeOrder.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    /**
     * Load counter, bumped on every [loadHome]: the screen keys its
     * section-order shuffle on this, so a refresh reshuffles while
     * the order stays stable within one load.
     */
    private val _homeRefreshNonce = MutableStateFlow(0)
    val homeRefreshNonce: StateFlow<Int> = _homeRefreshNonce.asStateFlow()

    init {
        loadHome()
    }

    fun loadHome() {
        _isLoading.value = true
        _homeRefreshNonce.value += 1
        viewModelScope.launch {
            val filter = runCatching { contentFilter.snapshot() }.getOrNull()
            repo.browseHome()
                .onSuccess { result ->
                    _shelves.value = if (filter == null) result.shelves
                    else contentFilter.filterShelves(result.shelves, filter)
                }
                .onFailure { _shelves.value = emptyList() }
            _isLoading.value = false
        }
        loadDiscovery()
    }

    /** Discovery sections load in parallel, each failing soft. */
    private fun loadDiscovery() {
        viewModelScope.launch {
            val filter = runCatching { contentFilter.snapshot() }.getOrNull()
            val showMoods = runCatching {
                preferencesStore.showMoodsGenres.first()
            }.getOrDefault(true)
            fun List<Shelf>.filtered(): List<Shelf> =
                if (filter == null) this
                else contentFilter.filterShelves(this, filter)
            launch {
                repo.browseCharts()
                    .onSuccess {
                        _chartsShelves.value = it.shelves.filtered()
                        _chartsCountry.value = it.country
                    }
            }
            launch {
                repo.browseNewReleases()
                    .onSuccess { _newReleasesShelves.value = it.shelves.filtered() }
            }
            launch {
                if (!showMoods) {
                    _moods.value = MoodsAndGenres(emptyList(), emptyList())
                    _bollywoodCategory.value = null
                } else {
                    repo.browseMoodsAndGenres()
                        .onSuccess {
                            _moods.value = it
                            _bollywoodCategory.value = it.bollywoodCategory()
                        }
                }
            }
            launch {
                repo.browseIndiaShelves()
                    .onSuccess { _indiaShelves.value = it.shelves.filtered() }
            }
            launch {
                val history = runCatching {
                    libraryRepository.historyEntries().first()
                }.getOrDefault(emptyList())
                val liked = runCatching {
                    libraryRepository.likedSongs().first()
                }.getOrDefault(emptyList())
                // Recommendation source (#201): the setting is read
                // in Settings (which shows "Spotify not connected —
                // using YouTube" until an account connects) and the
                // Spotify feed plugs into the For You path HERE at
                // merge time, via RecommendationSourceProvider. No
                // Spotify feed exists in this build, so the YouTube
                // rules run and the home never empties.
                _forYouShelves.value = ForYouRules.buildShelves(history, liked).filtered()
                _quickPicks.value = buildQuickPicks(history, liked, filter)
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
     * Hero quick picks (max [MAX_QUICK_PICKS]). Pinned picks (#203)
     * override the automatic list; otherwise the source (#202)
     * decides: Quick picks = most recent history first, topped up
     * with liked tracks; Last listen = history only, most recent
     * first. Pure on-device data — a cold start yields an empty
     * list, never invented picks. The content filter applies last,
     * so a blocked/disliked/explicit pick never shows.
     */
    private suspend fun buildQuickPicks(
        history: List<HistoryEntry>,
        liked: List<Track>,
        filter: ContentFilter.Snapshot?,
    ): List<ShelfItem> {
        val pinned = runCatching {
            PinnedQuickPicks.decode(preferencesStore.pinnedQuickPicks.first())
        }.getOrDefault(emptyList())
        val picks = if (pinned.isNotEmpty()) {
            pinned
        } else {
            val source = runCatching {
                preferencesStore.quickPicksSource.first()
            }.getOrDefault(QuickPicksSource.QUICK_PICKS)
            val seen = mutableSetOf<String>()
            val list = mutableListOf<ShelfItem>()
            for (entry in history.sortedByDescending { it.playedAt }) {
                if (seen.add(entry.track.videoId)) list += entry.track.toShelfItem()
                if (list.size >= MAX_QUICK_PICKS) break
            }
            if (source == QuickPicksSource.QUICK_PICKS && list.size < MAX_QUICK_PICKS) {
                for (track in liked) {
                    if (seen.add(track.videoId)) list += track.toShelfItem()
                    if (list.size >= MAX_QUICK_PICKS) break
                }
            }
            list
        }
        if (filter == null) return picks
        return picks.filter { contentFilter.keepShelfItem(it, filter) }
    }

    private fun Track.toShelfItem(): ShelfItem =
        ShelfItem(
            title = title,
            subtitle = artist,
            thumbnailUrl = thumbnailUrl,
            videoId = videoId,
            explicit = explicit,
            isVideo = isVideo,
        )

    companion object {
        const val MAX_QUICK_PICKS = 6
    }
}

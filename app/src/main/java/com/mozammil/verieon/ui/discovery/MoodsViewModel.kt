package com.mozammil.verieon.ui.discovery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.repository.MusicRepository
import com.mozammil.verieon.model.MoodCategory
import com.mozammil.verieon.model.MoodsAndGenres
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Moods & genres screen (Slice 2.6): the two grids of categories. */
@HiltViewModel
class MoodsViewModel @Inject constructor(
    private val repo: MusicRepository,
) : ViewModel() {

    private val _moods = MutableStateFlow(MoodsAndGenres(emptyList(), emptyList()))
    val moods: StateFlow<MoodsAndGenres> = _moods.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** Per-category cover art (1 Dec 2026): the moods page sends no
     *  artwork, but each category page's first item has a real
     *  thumbnail. Fetched lazily when a card becomes visible,
     *  cached in memory by (browseId, params). A failed fetch
     *  stores null so it is not retried on every recomposition. */
    private val _covers = MutableStateFlow<Map<String, String?>>(emptyMap())
    val covers: StateFlow<Map<String, String?>> = _covers.asStateFlow()

    fun loadCover(category: MoodCategory) {
        val key = "${category.browseId}:${category.params}"
        if (_covers.value.containsKey(key)) return
        viewModelScope.launch {
            repo.browseMoodCategory(category.browseId, category.params)
                .onSuccess { result ->
                    val url = result.shelves
                        .flatMap { it.items }
                        .firstOrNull { it.thumbnailUrl != null }
                        ?.thumbnailUrl
                    _covers.value = _covers.value + (key to url)
                }
                .onFailure {
                    _covers.value = _covers.value + (key to null)
                }
        }
    }

    init {
        load()
    }

    fun load() {
        _isLoading.value = true
        _error.value = null
        viewModelScope.launch {
            repo.browseMoodsAndGenres()
                .onSuccess { _moods.value = it }
                .onFailure { e ->
                    _error.value = e.message ?: "Could not load moods & genres"
                }
            _isLoading.value = false
        }
    }
}

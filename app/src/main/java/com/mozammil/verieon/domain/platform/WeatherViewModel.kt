package com.mozammil.verieon.domain.platform

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.local.PreferencesStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Weather overlay state for the player (fix/features-platform).
 *
 * Fetches ONLY while the overlay setting is on. Refreshes on
 * enable and every 15 minutes while the player is open; a failed
 * refresh keeps the last good reading (marked by its fetch time in
 * Settings) and never invents data. When the overlay is off, no
 * request is made at all.
 */
@HiltViewModel
class WeatherViewModel @Inject constructor(
    private val preferencesStore: PreferencesStore,
    private val weatherRepository: WeatherRepository,
) : ViewModel() {

    private val _state = MutableStateFlow<WeatherState>(WeatherState.Idle)
    val state: StateFlow<WeatherState> = _state.asStateFlow()

    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private var refreshJob: Job? = null

    init {
        viewModelScope.launch {
            preferencesStore.weatherOverlay.collect { on ->
                _enabled.value = on
                if (on) startRefreshing() else stopRefreshing()
            }
        }
    }

    fun refreshNow() {
        viewModelScope.launch { refreshOnce() }
    }

    private fun startRefreshing() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            while (true) {
                refreshOnce()
                delay(15 * 60 * 1000L)
            }
        }
    }

    private fun stopRefreshing() {
        refreshJob?.cancel()
        refreshJob = null
        _state.value = WeatherState.Idle
    }

    private suspend fun refreshOnce() {
        _state.value = WeatherState.Loading
        val apiKey = preferencesStore.weatherApiKey.first()
        val data = weatherRepository.fetchCurrent(apiKey)
        _state.value = if (data != null) {
            WeatherState.Available(data)
        } else {
            WeatherState.Unavailable(
                "Could not reach the weather service — check your connection and try again.",
            )
        }
    }
}

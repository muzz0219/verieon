package com.mozammil.octave.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.octave.data.local.PreferencesStore
import com.mozammil.octave.model.AudioQuality
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Settings (Slice 2.1, minimal but functional): data saver + accent
 * colour, both backed by DataStore via [PreferencesStore]. Every change
 * applies live — the accent re-themes the whole app at once. The full
 * settings surface (themes, player styles, layouts, gestures) lands in
 * Stage 3 (ARCHITECTURE.md §9).
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesStore: PreferencesStore,
) : ViewModel() {

    val dataSaver: StateFlow<Boolean> = preferencesStore.dataSaver.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    /** Stream quality (Slice 2.1b): High by default. */
    val audioQuality: StateFlow<AudioQuality> = preferencesStore.audioQuality.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AudioQuality.HIGH,
    )

    val accentColor: StateFlow<String> = preferencesStore.accentColor.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "deep_purple",
    )

    val pauseListenHistory: StateFlow<Boolean> = preferencesStore.pauseListenHistory.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    val pauseSearchHistory: StateFlow<Boolean> = preferencesStore.pauseSearchHistory.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    fun setDataSaver(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setDataSaver(enabled) }
    }

    fun setAudioQuality(quality: AudioQuality) {
        viewModelScope.launch { preferencesStore.setAudioQuality(quality) }
    }

    fun setAccentColor(accentKey: String) {
        viewModelScope.launch { preferencesStore.setAccentColor(accentKey) }
    }

    fun setPauseListenHistory(paused: Boolean) {
        viewModelScope.launch { preferencesStore.setPauseListenHistory(paused) }
    }

    fun setPauseSearchHistory(paused: Boolean) {
        viewModelScope.launch { preferencesStore.setPauseSearchHistory(paused) }
    }
}

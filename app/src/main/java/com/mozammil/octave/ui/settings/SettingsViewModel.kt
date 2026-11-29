package com.mozammil.octave.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.octave.data.local.PreferencesStore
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

    val accentColor: StateFlow<String> = preferencesStore.accentColor.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "deep_purple",
    )

    fun setDataSaver(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setDataSaver(enabled) }
    }

    fun setAccentColor(accentKey: String) {
        viewModelScope.launch { preferencesStore.setAccentColor(accentKey) }
    }
}

package com.mozammil.octave.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "octave_prefs",
)

@Singleton
class PreferencesStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val dataSaverKey = booleanPreferencesKey("data_saver")
    private val accentColorKey = stringPreferencesKey("accent_color")
    private val pauseListenHistoryKey = booleanPreferencesKey("pause_listen_history")
    private val pauseSearchHistoryKey = booleanPreferencesKey("pause_search_history")

    val dataSaver: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[dataSaverKey] ?: false
    }

    suspend fun setDataSaver(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[dataSaverKey] = enabled
        }
    }

    /** Accent colour key (ARCHITECTURE.md §6.4, Slice 2.1 plumbing).
     *  One of: deep_purple, teal, amber, rose, green, blue. */
    val accentColor: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[accentColorKey] ?: "deep_purple"
    }

    suspend fun setAccentColor(accentKey: String) {
        context.dataStore.edit { prefs ->
            prefs[accentColorKey] = accentKey
        }
    }

    /** Pause listening history (ARCHITECTURE.md §6.4, Slice 2.2).
     *  Default false — history is recorded. When on, no play, complete
     *  or skip is written to history or ai_events. */
    val pauseListenHistory: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[pauseListenHistoryKey] ?: false
    }

    suspend fun setPauseListenHistory(paused: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[pauseListenHistoryKey] = paused
        }
    }

    /** Pause search history (ARCHITECTURE.md §6.4, Slice 2.2).
     *  Default false — searches are recorded. When on, no query is
     *  written to recent_searches. */
    val pauseSearchHistory: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[pauseSearchHistoryKey] ?: false
    }

    suspend fun setPauseSearchHistory(paused: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[pauseSearchHistoryKey] = paused
        }
    }
}

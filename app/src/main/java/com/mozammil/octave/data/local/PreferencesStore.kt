package com.mozammil.octave.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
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

    val dataSaver: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[dataSaverKey] ?: false
    }

    suspend fun setDataSaver(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[dataSaverKey] = enabled
        }
    }
}

package com.mozammil.verieon.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.domain.discovery.HomeShortcuts
import com.mozammil.verieon.model.HomeShortcut
import com.mozammil.verieon.model.Playlist
import com.mozammil.verieon.model.ShortcutKind
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Home shortcuts config (R-SHORTCUTS, Slice 2.6): the user's row of
 * up to 6 one-tap destinations. Adding is a no-op at the cap or for
 * a duplicate destination ([HomeShortcuts] enforces both); removing
 * never touches the playlist or page itself.
 */
@HiltViewModel
class ShortcutsViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val preferencesStore: PreferencesStore,
) : ViewModel() {

    val shortcuts: StateFlow<List<HomeShortcut>> =
        preferencesStore.homeShortcuts.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val playlists: StateFlow<List<Playlist>> =
        libraryRepository.playlists().stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    /** The built-in browse destinations offered as shortcuts. */
    val builtInDestinations: List<HomeShortcut> = HomeShortcuts.BUILT_IN_DESTINATIONS

    fun addShortcut(shortcut: HomeShortcut) {
        viewModelScope.launch {
            val current = preferencesStore.homeShortcuts.first()
            preferencesStore.setHomeShortcuts(HomeShortcuts.add(current, shortcut))
        }
    }

    fun removeShortcut(shortcut: HomeShortcut) {
        viewModelScope.launch {
            val current = preferencesStore.homeShortcuts.first()
            preferencesStore.setHomeShortcuts(HomeShortcuts.remove(current, shortcut))
        }
    }

    /** Shortcut for one of the user's own playlists. */
    fun playlistShortcut(playlist: Playlist): HomeShortcut =
        HomeShortcut(
            kind = ShortcutKind.LOCAL_PLAYLIST,
            id = playlist.id.toString(),
            title = playlist.name,
        )

    fun isAdded(shortcut: HomeShortcut, current: List<HomeShortcut>): Boolean =
        current.any { it.kind == shortcut.kind && it.id == shortcut.id }
}

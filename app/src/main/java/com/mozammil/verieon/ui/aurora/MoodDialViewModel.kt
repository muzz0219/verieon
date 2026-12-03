package com.mozammil.verieon.ui.aurora

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.local.PreferencesStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Mood Dial state (redesign Stage 2, Aurora).
 *
 * The dial's offset is remembered PER MOOD tag (Focus, Workout,
 * Night) in DataStore, so the app learns "your Night is deep violet,
 * your Workout is ember gold". Switching the tag switches the
 * remembered offset with it; dragging the dial writes the new offset
 * for the current tag only. The offset is a StateFlow so Home and
 * the player shift the light in real time as you drag.
 *
 * Drags update a live in-memory offset (60 drag events a second
 * must not each rewrite DataStore); the offset is persisted when
 * the drag ends ([commitOffset]) or on a tap/snap ([setOffset]).
 */
@HiltViewModel
class MoodDialViewModel @Inject constructor(
    private val preferencesStore: PreferencesStore,
) : ViewModel() {

    /** The mood tag the dial is currently remembering for. */
    val tag: StateFlow<MoodTag> = preferencesStore.moodDialTag
        .map { MoodTag.fromKey(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = MoodTag.FOCUS,
        )

    /** Live drag offset, or null when not dragging. */
    private val liveOffset = MutableStateFlow<Float?>(null)

    /** The stored offset for the current tag. */
    private val storedOffset: StateFlow<Float> = tag
        .flatMapLatest { preferencesStore.moodDialOffset(it.key) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 0f,
        )

    /** The dial offset the app renders: the live drag, else stored. */
    val offset: StateFlow<Float> = combine(storedOffset, liveOffset) { stored, live ->
        live ?: stored
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 0f,
    )

    /** The named stop the current offset sits on. */
    val stop: StateFlow<MoodDialStop> = offset
        .map { stopForOffset(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = MoodDialStop.ARTWORK,
        )

    /** Switch the mood tag the dial remembers for. */
    fun setTag(next: MoodTag) {
        liveOffset.value = null
        viewModelScope.launch {
            preferencesStore.setMoodDialTag(next.key)
        }
    }

    /** Live drag position — updates the light now, persists later. */
    fun setOffsetLive(next: Float) {
        liveOffset.value = next.coerceIn(-1f, 1f)
    }

    /** End of a drag: persist the live position for the current tag. */
    fun commitOffset() {
        val next = liveOffset.value ?: return
        liveOffset.value = null
        viewModelScope.launch {
            preferencesStore.setMoodDialOffset(tag.value.key, next)
        }
    }

    /** Persist a position at once (tap / snap / reset). */
    fun setOffset(next: Float) {
        liveOffset.value = null
        viewModelScope.launch {
            preferencesStore.setMoodDialOffset(tag.value.key, next.coerceIn(-1f, 1f))
        }
    }

    /** Back to "From artwork" for the current tag. */
    fun resetToArtwork() = setOffset(0f)
}

package com.mozammil.verieon.ui.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Player-as-bottom-sheet state (ARCHITECTURE.md §2, Stage 2
 * follow-up; §5 navigation).
 *
 * The player is NOT a nav route any more: it is a
 * `ModalBottomSheet` hosted by `MainActivity`, and this holder is
 * the single source of truth for whether it is open. It lives on
 * the activity-scoped `MainViewModel` (not in a composable
 * `remember`), so a rotation never drops the sheet, and it is pure
 * Kotlin — no Compose, no Android framework — so the state machine
 * is unit-testable without Robolectric.
 *
 * Behaviour contract:
 * - [open] slides the sheet up from the mini-player.
 * - [collapse] slides it back down to the mini-player. The
 *   activity animates the sheet closed first and calls this when
 *   the animation finishes, so the sheet never vanishes mid-slide.
 * - [handleBack] is the back-press rule: when the sheet is open,
 *   Back collapses it and is consumed (the app never exits from
 *   the player); when it is closed, Back is not consumed here and
 *   the system/nav handles it as usual.
 */
class PlayerSheetState {

    private val _expanded = MutableStateFlow(false)

    /** True while the player sheet is open. */
    val expanded: StateFlow<Boolean> = _expanded.asStateFlow()

    /**
     * Which player tab the sheet opens on (Dec 2026, Videos search
     * tab): a video result opens the sheet on the Video tab, every
     * other opener uses the Song tab. [open] always sets it, so a
     * stale request can never leak into a later open.
     */
    private val _requestedTab = MutableStateFlow(PlayerTab.SONG)
    val requestedTab: StateFlow<PlayerTab> = _requestedTab.asStateFlow()

    /** Open the player sheet (tap the mini-player or a track row). */
    fun open(tab: PlayerTab = PlayerTab.SONG) {
        _requestedTab.value = tab
        _expanded.value = true
    }

    /** Close the player sheet back to the mini-player. */
    fun collapse() {
        _expanded.value = false
    }

    /**
     * Back-press handling. Returns true when the press was
     * consumed (the sheet was open and is now collapsed), false
     * when the sheet was already closed and the press belongs to
     * the caller (nav / system).
     */
    fun handleBack(): Boolean {
        return if (_expanded.value) {
            _expanded.value = false
            true
        } else {
            false
        }
    }
}

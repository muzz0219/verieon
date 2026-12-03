package com.mozammil.verieon.ui.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for [PlayerSheetState] — the player-as-bottom-sheet
 * state machine (ARCHITECTURE.md §2, Stage 2 follow-up).
 *
 * Pure Kotlin, no Robolectric: the holder has no Compose or Android
 * dependency, so these run on the plain JVM test task in CI.
 */
class PlayerSheetStateTest {

    @Test
    fun sheetStartsCollapsed() {
        val state = PlayerSheetState()
        assertFalse(state.expanded.value)
    }

    @Test
    fun openExpandsTheSheet() {
        val state = PlayerSheetState()
        state.open()
        assertTrue(state.expanded.value)
    }

    @Test
    fun collapseClosesTheSheet() {
        val state = PlayerSheetState()
        state.open()
        state.collapse()
        assertFalse(state.expanded.value)
    }

    @Test
    fun backCollapsesAnOpenSheetAndConsumesThePress() {
        val state = PlayerSheetState()
        state.open()
        assertTrue(state.handleBack())
        assertFalse(state.expanded.value)
    }

    @Test
    fun backPassesThroughWhenTheSheetIsClosed() {
        val state = PlayerSheetState()
        assertFalse(state.handleBack())
        assertFalse(state.expanded.value)
    }

    @Test
    fun openIsIdempotent() {
        val state = PlayerSheetState()
        state.open()
        state.open()
        assertTrue(state.expanded.value)
    }

    @Test
    fun collapseIsIdempotent() {
        val state = PlayerSheetState()
        state.collapse()
        state.collapse()
        assertFalse(state.expanded.value)
    }

    @Test
    fun reopenAfterBackWorks() {
        val state = PlayerSheetState()
        state.open()
        assertTrue(state.handleBack())
        state.open()
        assertTrue(state.expanded.value)
    }
}

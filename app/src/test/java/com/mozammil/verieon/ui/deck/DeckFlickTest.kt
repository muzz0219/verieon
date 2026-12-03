package com.mozammil.verieon.ui.deck

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Redesign Stage 3 — Deck flick grammar, fan reorder and the deal.
 *
 * Pure JVM tests: flick thresholds + direction → action mapping
 * per surface, fan reorder, "Deal me something" hand selection.
 */
class DeckFlickTest {

    private val threshold = 100f

    @Test
    fun `short drag commits nothing`() {
        assertEquals(FlickDirection.NONE, resolveFlickDirection(50f, 0f, threshold))
        assertEquals(FlickDirection.NONE, resolveFlickDirection(0f, -99f, threshold))
        assertEquals(FlickDirection.NONE, resolveFlickDirection(70f, 70f, threshold))
    }

    @Test
    fun `drag past the threshold resolves by dominant axis`() {
        assertEquals(FlickDirection.RIGHT, resolveFlickDirection(150f, 20f, threshold))
        assertEquals(FlickDirection.LEFT, resolveFlickDirection(-150f, 20f, threshold))
        assertEquals(FlickDirection.UP, resolveFlickDirection(20f, -150f, threshold))
        assertEquals(FlickDirection.DOWN, resolveFlickDirection(20f, 150f, threshold))
    }

    @Test
    fun `diagonal drag picks the longer axis`() {
        assertEquals(FlickDirection.RIGHT, resolveFlickDirection(200f, 120f, threshold))
        assertEquals(FlickDirection.DOWN, resolveFlickDirection(120f, 200f, threshold))
    }

    @Test
    fun `card surface maps right to play and down to dismiss`() {
        assertEquals(FlickAction.PLAY, deckActionFor(FlickDirection.RIGHT, FlickSurface.CARD))
        assertEquals(FlickAction.DISMISS, deckActionFor(FlickDirection.DOWN, FlickSurface.CARD))
        // No queue-insert API exists for Home/Search cards (Stage 3
        // is visuals only; PlayerManager is untouched), so left/up
        // are not offered there — the card springs home.
        assertEquals(FlickAction.NONE, deckActionFor(FlickDirection.LEFT, FlickSurface.CARD))
        assertEquals(FlickAction.NONE, deckActionFor(FlickDirection.UP, FlickSurface.CARD))
    }

    @Test
    fun `up next maps all four directions`() {
        assertEquals(FlickAction.PLAY_NEXT, deckActionFor(FlickDirection.RIGHT, FlickSurface.UP_NEXT))
        assertEquals(FlickAction.REMOVE, deckActionFor(FlickDirection.LEFT, FlickSurface.UP_NEXT))
        assertEquals(FlickAction.LIKE, deckActionFor(FlickDirection.UP, FlickSurface.UP_NEXT))
        assertEquals(FlickAction.MOVE_TO_END, deckActionFor(FlickDirection.DOWN, FlickSurface.UP_NEXT))
    }

    @Test
    fun `player fan maps horizontal flicks to track skips`() {
        assertEquals(FlickAction.NEXT_TRACK, deckActionFor(FlickDirection.LEFT, FlickSurface.PLAYER_FAN))
        assertEquals(FlickAction.PREVIOUS_TRACK, deckActionFor(FlickDirection.RIGHT, FlickSurface.PLAYER_FAN))
        assertEquals(FlickAction.LIKE, deckActionFor(FlickDirection.UP, FlickSurface.PLAYER_FAN))
        assertEquals(FlickAction.NONE, deckActionFor(FlickDirection.DOWN, FlickSurface.PLAYER_FAN))
    }

    @Test
    fun `resolve action end to end`() {
        assertEquals(
            FlickAction.PLAY_NEXT,
            resolveFlickAction(150f, 0f, threshold, FlickSurface.UP_NEXT),
        )
        assertEquals(
            FlickAction.NONE,
            resolveFlickAction(50f, 0f, threshold, FlickSurface.UP_NEXT),
        )
    }

    @Test
    fun `fan reorder moves the card to the drop target`() {
        val queue = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "c", "a", "d"), fanReorder(queue, 0, 2))
        assertEquals(listOf("a", "d", "b", "c"), fanReorder(queue, 3, 1))
        assertEquals(queue, fanReorder(queue, 1, 1))
        assertEquals(queue, fanReorder(queue, 0, 9))
        assertEquals(queue, fanReorder(queue, 9, 0))
    }

    @Test
    fun `deal deals a hand of five distinct picks`() {
        val candidates = (1..12).map { "song-$it" }
        val hand = dealHand(candidates, handSize = 5, seed = 42L)
        assertEquals(5, hand.size)
        assertEquals(hand.size, hand.toSet().size)
        assertTrue(candidates.containsAll(hand))
    }

    @Test
    fun `deal is deterministic for one seed`() {
        val candidates = (1..12).map { "song-$it" }
        assertEquals(
            dealHand(candidates, handSize = 5, seed = 7L),
            dealHand(candidates, handSize = 5, seed = 7L),
        )
    }

    @Test
    fun `deal dedupes by key and deals what exists`() {
        val candidates = listOf("a", "a", "b", "c")
        val hand = dealHand(candidates, handSize = 5, seed = 1L)
        assertEquals(3, hand.size)
        assertEquals(hand.size, hand.toSet().size)
        assertEquals(listOf("a"), dealHand(listOf("a"), handSize = 5, seed = 1L))
        assertTrue(dealHand(emptyList<String>(), handSize = 5, seed = 1L).isEmpty())
    }

    @Test
    fun `shelf cards tilt alternately`() {
        assertEquals(-1.5f, shelfCardRotation(0), 0.001f)
        assertEquals(1.5f, shelfCardRotation(1), 0.001f)
        assertEquals(-1.5f, shelfCardRotation(2), 0.001f)
        assertNotEquals(shelfCardRotation(0), shelfCardRotation(1))
    }

    @Test
    fun `deck spring is stiffness 300 damping 22`() {
        assertEquals(300f, DECK_SPRING_STIFFNESS, 0.001f)
        assertEquals(22f, DECK_SPRING_DAMPING, 0.001f)
        // dampingRatio = 22 / (2 * sqrt(300)) ≈ 0.635 — underdamped,
        // so cards overshoot slightly and settle.
        assertEquals(0.635f, deckDampingRatio(), 0.001f)
    }

    @Test
    fun `fan peek rotations are minus 8 minus 4 plus 4`() {
        assertEquals(listOf(-8f, -4f, 4f), FAN_PEEK_ROTATIONS_DEGREES)
    }
}

package com.mozammil.verieon.ui.deck

import kotlin.random.Random

/**
 * Deck flick + fan math (redesign Stage 3, Direction 3 — DECK).
 *
 * Pure JVM logic for the four-way flick grammar, the card fan and
 * "Deal me something" — no Compose runtime, so it is unit-tested
 * directly.
 *
 * The flick grammar (directions-spec.md, Direction 3):
 * - RIGHT = Play next (gold edge, "Next" label)
 * - LEFT  = Add to queue (violet edge, "Queue" label)
 * - UP    = Like (heart fills gold, card lifts with a spring)
 * - DOWN  = Dismiss / Not now (card drops away; hidden from this
 *   shelf for the day, never deleted)
 * Release past the threshold commits; release short springs home.
 *
 * Surfaces map directions to actions differently, because not every
 * surface can do every queue operation (PlayerManager has no
 * insert-after-current / add-to-queue call, and liking is only
 * defined for the currently playing track — Stage 3 is visuals
 * only, so no player-logic API was added):
 * - CARD (Home shelf / search result): RIGHT = Play the card,
 *   DOWN = Dismiss for the day; LEFT / UP are not offered.
 * - UP_NEXT (queue rows): RIGHT = Play next (move to just after
 *   the current track), LEFT = Remove, UP = Like (current row
 *   only), DOWN = Move to end ("not now" for a queued song).
 * - PLAYER_FAN (the player hand): LEFT = next track, RIGHT =
 *   previous track, UP = Like the current track; DOWN not offered.
 *
 * Own code only.
 */

/** One flick direction, resolved from a drag offset. */
enum class FlickDirection { RIGHT, LEFT, UP, DOWN, NONE }

/** An action a flick can commit to, per surface. */
enum class FlickAction {
    /** Play the card now. */
    PLAY,
    /** Move the song to just after the current track. */
    PLAY_NEXT,
    /** Queue the song at the end. */
    ADD_TO_QUEUE,
    /** Like the song (current track only). */
    LIKE,
    /** Hide from this shelf for the day, never deleted. */
    DISMISS,
    /** Remove from the queue. */
    REMOVE,
    /** Move to the end of the queue ("not now"). */
    MOVE_TO_END,
    /** Skip to the next track. */
    NEXT_TRACK,
    /** Back to the previous track. */
    PREVIOUS_TRACK,
    /** No action — the card springs home. */
    NONE,
}

/** Which surface the flick happened on — decides the mapping. */
enum class FlickSurface { CARD, UP_NEXT, PLAYER_FAN }

/** Flick commit threshold, in dp (converted to px at the call site). */
const val FLICK_THRESHOLD_DP = 96f

/** Spring physics for every card (directions-spec.md): stiffness ~300, damping ~22. */
const val DECK_SPRING_STIFFNESS = 300f
const val DECK_SPRING_DAMPING = 22f

/**
 * Damping ratio for Compose `spring(stiffness, dampingRatio)`.
 * dampingRatio = damping / (2 * sqrt(stiffness * mass)), mass = 1.
 */
fun deckDampingRatio(): Float =
    (DECK_SPRING_DAMPING / (2f * kotlin.math.sqrt(DECK_SPRING_STIFFNESS))).toFloat()

/**
 * Resolve a drag offset to a direction. The dominant axis wins;
 * a drag shorter than [thresholdPx] on both axes is [FlickDirection.NONE]
 * (release short of the threshold commits nothing).
 */
fun resolveFlickDirection(
    offsetX: Float,
    offsetY: Float,
    thresholdPx: Float,
): FlickDirection {
    val absX = kotlin.math.abs(offsetX)
    val absY = kotlin.math.abs(offsetY)
    if (maxOf(absX, absY) < thresholdPx) return FlickDirection.NONE
    return if (absX >= absY) {
        if (offsetX > 0f) FlickDirection.RIGHT else FlickDirection.LEFT
    } else {
        if (offsetY > 0f) FlickDirection.DOWN else FlickDirection.UP
    }
}

/**
 * Map a flick direction to the action for a surface. Directions a
 * surface cannot perform map to [FlickAction.NONE] — the card
 * springs home and no edge reveal is shown for them.
 */
fun deckActionFor(direction: FlickDirection, surface: FlickSurface): FlickAction =
    when (surface) {
        FlickSurface.CARD -> when (direction) {
            FlickDirection.RIGHT -> FlickAction.PLAY
            FlickDirection.DOWN -> FlickAction.DISMISS
            else -> FlickAction.NONE
        }
        FlickSurface.UP_NEXT -> when (direction) {
            FlickDirection.RIGHT -> FlickAction.PLAY_NEXT
            FlickDirection.LEFT -> FlickAction.REMOVE
            FlickDirection.UP -> FlickAction.LIKE
            FlickDirection.DOWN -> FlickAction.MOVE_TO_END
            FlickDirection.NONE -> FlickAction.NONE
        }
        FlickSurface.PLAYER_FAN -> when (direction) {
            FlickDirection.LEFT -> FlickAction.NEXT_TRACK
            FlickDirection.RIGHT -> FlickAction.PREVIOUS_TRACK
            FlickDirection.UP -> FlickAction.LIKE
            else -> FlickAction.NONE
        }
    }

/**
 * Resolve a drag straight to the action for a surface: direction
 * first, then the surface mapping. One call for the gesture
 * handler and for tests.
 */
fun resolveFlickAction(
    offsetX: Float,
    offsetY: Float,
    thresholdPx: Float,
    surface: FlickSurface,
): FlickAction =
    deckActionFor(resolveFlickDirection(offsetX, offsetY, thresholdPx), surface)

/**
 * Reorder the fan / queue by dragging a card out and dropping it on
 * another: move the item at [from] to [to]. Out-of-range indices
 * return the list unchanged.
 */
fun <T> fanReorder(items: List<T>, from: Int, to: Int): List<T> {
    if (from !in items.indices || to !in items.indices || from == to) return items
    val mutable = items.toMutableList()
    val item = mutable.removeAt(from)
    mutable.add(to, item)
    return mutable
}

/**
 * "Deal me something": deal a fresh hand of [handSize] cards from
 * the candidate picks — a shuffle, deduped by [key], never inventing
 * a track. The [seed] makes the deal reproducible in tests; the
 * screen passes a time-based seed so every tap deals a new hand.
 * Fewer candidates than [handSize] deals what exists.
 */
fun <T> dealHand(
    candidates: List<T>,
    handSize: Int = 5,
    seed: Long = 0L,
    key: (T) -> Any? = { it },
): List<T> {
    if (candidates.isEmpty() || handSize <= 0) return emptyList()
    val distinct = candidates.distinctBy(key)
    return distinct.shuffled(Random(seed)).take(handSize)
}

/** Fan rotations for the peek cards behind the top card. */
val FAN_PEEK_ROTATIONS_DEGREES: List<Float> = listOf(-8f, -4f, 4f)

/** Alternating shelf-card tilt, straightened on scroll-stop. */
fun shelfCardRotation(index: Int): Float = if (index % 2 == 0) -1.5f else 1.5f

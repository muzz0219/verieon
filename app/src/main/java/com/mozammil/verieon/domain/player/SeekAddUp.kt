package com.mozammil.verieon.domain.player

/**
 * Add-up seek (fix/player-audio, Echo #160).
 *
 * Repeated taps on a ±10 s button within [WINDOW_MS] keep adding
 * to the SAME pending target instead of re-reading the (barely
 * moved) playback position — three quick +10 s taps jump 30 s, not
 * 10 s three times. A tap after the window, or in the other
 * direction, starts fresh from the current position. Pure logic,
 * unit-tested; the caller clamps the target to the track bounds
 * ([PlayerManager.seekTo] does that).
 */
class SeekAddUp(
    private val stepMs: Long = 10_000L,
    private val windowMs: Long = 1_500L,
) {
    private var lastTargetMs: Long? = null
    private var lastTapAtMs: Long = 0L
    private var lastDirection: Int = 0

    /**
     * The seek target for a tap of [direction] (+1 forward, −1
     * back) at [nowMs], given the player's [currentPositionMs].
     */
    fun target(currentPositionMs: Long, direction: Int, nowMs: Long): Long {
        val dir = if (direction >= 0) 1 else -1
        val last = lastTargetMs
        val next = if (last != null && dir == lastDirection &&
            nowMs - lastTapAtMs <= windowMs
        ) {
            last + dir * stepMs
        } else {
            currentPositionMs + dir * stepMs
        }
        lastTargetMs = next
        lastTapAtMs = nowMs
        lastDirection = dir
        return next
    }

    /** A track change invalidates the pending target. */
    fun reset() {
        lastTargetMs = null
        lastDirection = 0
    }
}

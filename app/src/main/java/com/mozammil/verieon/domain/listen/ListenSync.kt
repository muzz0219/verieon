package com.mozammil.verieon.domain.listen

import com.mozammil.verieon.data.backend.RoomState
import kotlin.math.abs

/**
 * Listen Together sync math (integrations, 30 Nov 2026).
 *
 * Pure functions — unit-tested on the JVM, no Android, no player.
 * The model is the backend contract (API.md §2): the server holds
 * one canonical state per room (`basePositionMs` at
 * `baseServerTimeMs`); a client extrapolates where playback
 * should be right now, and only hard-seeks when it has drifted
 * further than the tolerance. Drift inside the window is
 * deliberately ignored — that is what stops the app from
 * constantly micro-seeking and stuttering (Echo's REA §6.3).
 */
object ListenSync {

    /**
     * Where playback should be right now, in ms.
     *
     * `nowMs` is the device clock; `clockOffsetMs` is the smoothed
     * server-minus-device offset estimated from `serverTime` on
     * incoming messages (`offset ≈ serverTime - deviceNow`).
     * Paused rooms sit exactly at `basePositionMs`.
     */
    fun targetPositionMs(
        state: RoomState,
        nowMs: Long,
        clockOffsetMs: Long,
    ): Long {
        if (state.status != "playing") return state.basePositionMs
        val serverNow = nowMs + clockOffsetMs
        return (state.basePositionMs + (serverNow - state.baseServerTimeMs))
            .coerceAtLeast(0L)
    }

    /** Signed drift: + means this device is ahead of the room. */
    fun driftMs(currentPositionMs: Long, targetPositionMs: Long): Long =
        currentPositionMs - targetPositionMs

    /** True only when the drift is outside the tolerance window. */
    fun needsResync(driftMs: Long, toleranceMs: Long): Boolean =
        abs(driftMs) > toleranceMs

    /**
     * Smooths a new clock-offset sample into the running estimate.
     * A plain average over the last few samples is enough — the
     * offset moves slowly, and one wild sample must not yank it.
     */
    fun smoothOffset(samples: List<Long>, newSample: Long, maxSamples: Int = 5): List<Long> =
        (samples + newSample).takeLast(maxSamples)

    fun medianOffset(samples: List<Long>): Long {
        if (samples.isEmpty()) return 0L
        val sorted = samples.sorted()
        return if (sorted.size % 2 == 1) {
            sorted[sorted.size / 2]
        } else {
            (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2
        }
    }
}

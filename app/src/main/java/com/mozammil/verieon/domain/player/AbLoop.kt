package com.mozammil.verieon.domain.player

/**
 * A-B loop state (Slice 2.5, §7.2): loop one section of a track for
 * dance / instrument / language practice. Pure Kotlin, unit-tested
 * in CI. PlayerManager checks [shouldLoopBack] on every position
 * poll and seeks to A when the position reaches B.
 *
 * Clears on track change — PlayerManager calls [clear] whenever a
 * new track starts.
 */
data class AbLoopState(
    val pointA: Long? = null,
    val pointB: Long? = null,
) {
    val isComplete: Boolean get() = pointA != null && pointB != null && pointB > pointA
    val isArmed: Boolean get() = pointA != null && pointB == null
    val isActive: Boolean get() = isComplete

    /** Set point A at [positionMs]; clears any old B (a new loop starts at A). */
    fun withPointA(positionMs: Long): AbLoopState =
        copy(pointA = positionMs.coerceAtLeast(0L), pointB = null)

    /**
     * Set point B at [positionMs]. Ignored when A is not set, or
     * when B is not after A (a zero-length loop would seek forever).
     */
    fun withPointB(positionMs: Long): AbLoopState {
        val a = pointA ?: return this
        if (positionMs <= a) return this
        return copy(pointB = positionMs)
    }

    /** True when the player has reached (or passed) B and must loop back to A. */
    fun shouldLoopBack(positionMs: Long): Boolean {
        if (!isComplete) return false
        return positionMs >= pointB!!
    }

    fun clear(): AbLoopState = AbLoopState()
}

package com.mozammil.verieon.domain.player

/**
 * Crossfade / AutoMix maths (fix/player-audio, Echo #136–#140).
 *
 * Pure functions, unit-tested — no Android calls, no player state.
 *
 * Honest scope note: Verieon plays through ONE stock ExoPlayer
 * (Hotfix 2.3 — the dual-player overlap a true sample-accurate
 * crossfade needs would be a second player + a session handoff,
 * untestable on a phone from here and a regression risk to the
 * verified playback path). What ships is a fade transition: the
 * outgoing track fades out over the crossfade duration and the
 * incoming track fades in over the same length. The Settings row
 * says exactly that ("fades out, then fades in") — it never claims
 * an overlap. AutoMix is the same fade path with an auto-picked
 * duration; beat analysis is unavailable in this build, so it
 * always reports the regular-crossfade fallback (Echo itself falls
 * back the same way when its analysis is unclear).
 */

/** Volume factor for the outgoing track: 1.0 until the fade window, then linear to 0. */
fun crossfadeOutFactor(positionMs: Long, durationMs: Long, fadeMs: Long): Float {
    if (durationMs <= 0L || fadeMs <= 0L) return 1.0f
    val fadeStart = (durationMs - fadeMs).coerceAtLeast(0L)
    if (positionMs <= fadeStart) return 1.0f
    val remaining = (durationMs - positionMs).coerceAtLeast(0L)
    return (remaining.toFloat() / fadeMs.toFloat()).coerceIn(0f, 1f)
}

/** Volume factor for the incoming track: 0 at the boundary, linear to 1.0 over the fade. */
fun crossfadeInFactor(elapsedSinceTransitionMs: Long, fadeMs: Long): Float {
    if (fadeMs <= 0L) return 1.0f
    if (elapsedSinceTransitionMs <= 0L) return 0f
    return (elapsedSinceTransitionMs.toFloat() / fadeMs.toFloat()).coerceIn(0f, 1f)
}

/**
 * AutoMix duration for a track: 10% of its length, clamped to
 * 3–8 s. A 3-minute song gets 8 s (capped); a 40-second clip gets
 * 4 s. Pure, unit-tested.
 */
fun automixDurationMs(trackDurationMs: Long): Long {
    if (trackDurationMs <= 0L) return 5_000L
    return (trackDurationMs / 10).coerceIn(3_000L, 8_000L)
}

/** The AutoMix debug overlay's state (Echo #140). */
data class AutomixDebugInfo(
    /** "Off" / "Crossfade" / "AutoMix". */
    val mode: String,
    /** The fade length actually in use, in ms. */
    val durationMs: Long,
    /** Beat-grid analysis is not available in this build — always false, stated honestly. */
    val beatAnalysisAvailable: Boolean = false,
    /** Why the regular crossfade is in use instead of a beat-matched mix. */
    val fallbackReason: String =
        "Beat analysis unavailable in this build — regular crossfade",
    /** How many upcoming tracks are preloaded right now. */
    val preloadedCount: Int = 0,
    /** True while a fade is actually running. */
    val crossfadeActive: Boolean = false,
)

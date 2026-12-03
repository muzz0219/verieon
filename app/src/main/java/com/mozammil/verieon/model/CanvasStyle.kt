package com.mozammil.verieon.model

/**
 * Canvas animation style for the player (fix/features-platform,
 * 1 Dec 2026 — Echo §1.6 "Canvas animations" parity, own code).
 *
 * The canvas is a real animated [androidx.compose.foundation.Canvas]
 * in the player, driven by playback state: it moves while playing
 * and settles when paused. It is NOT audio-reactive — Verieon has
 * no live audio analyser wired to the player — and it never claims
 * to be: the motion follows the play/pause state and the song's
 * artwork colour, not the waveform.
 */
enum class CanvasStyle(val key: String) {
    /** Slow-drifting glowing orbs in the song's colours. */
    ORBS("orbs"),

    /** Vertical bars that rise and fall while playing. */
    BARS("bars"),

    /** Wide soft aurora bands drifting slowly — never thin lines. */
    AURORA_FLOW("aurora_flow"),

    /** Tiny glowing fireflies wandering and twinkling. */
    FIREFLIES("fireflies"),

    /** Slow-drifting mist blobs, low alpha. */
    SMOKE("smoke");

    companion object {
        fun fromKey(key: String?): CanvasStyle =
            entries.firstOrNull { it.key == key } ?: ORBS

        /**
         * The motion a skin gets, from the user's kept picks (2 Dec
         * 2026 — Aurora Flow, Fireflies, Smoke). Only where it
         * matches the skin; null means "leave the skin as it is"
         * (the user's global canvas style applies). Aurora gets
         * Aurora Flow and Frost gets Smoke by his order; Orbit and
         * Vinyl Flow also take Aurora Flow (aurora in space /
         * flowing bands), Deck takes Smoke (smoky lounge),
         * Concert Stage takes Fireflies (crowd lights). Neon Grid,
         * Clean Light, Waveform Live, Retro Cassette and Spotify
         * Minimal get none of the three — nothing matched there,
         * and his order was: if it doesn't match, don't apply it.
         */
        fun motionForSkin(skinKey: String): CanvasStyle? = when (skinKey) {
            "aurora", "orbit", "vinyl_flow" -> AURORA_FLOW
            "frost", "deck" -> SMOKE
            "concert_stage" -> FIREFLIES
            else -> null
        }
    }
}

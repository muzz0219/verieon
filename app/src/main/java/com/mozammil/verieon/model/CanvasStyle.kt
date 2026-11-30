package com.mozammil.verieon.model

/**
 * Canvas animation style for the player + album page
 * (fix/content-settings, 1 Dec 2026 — Echo §1.6 "Canvas animations"
 * parity, own code; same keys as the features-platform track so the
 * merge keeps one copy).
 *
 * The canvas is a real animated [androidx.compose.foundation.Canvas],
 * driven by playback state: it moves while playing and settles when
 * paused. It is NOT audio-reactive — Verieon has no live audio
 * analyser wired to the player — and it never claims to be: the
 * motion follows the play/pause state and the song's artwork colour,
 * not the waveform.
 */
enum class CanvasStyle(val key: String) {
    /** Flowing sine waves across the bottom + top bands. */
    WAVES("waves"),

    /** Slow-drifting glowing orbs in the song's colours. */
    ORBS("orbs"),

    /** Vertical bars that rise and fall while playing. */
    BARS("bars");

    companion object {
        fun fromKey(key: String?): CanvasStyle =
            entries.firstOrNull { it.key == key } ?: WAVES
    }
}

package com.mozammil.verieon.model

/**
 * Stream source (Slice F, R-STREAM — ARCHITECTURE.md §9.5, replaces
 * dropped setting #134). Which stream the resolver is allowed to
 * take. Default is [AUTO] — the verified two-pass resolve, unchanged.
 *
 * - [AUTO]: two-pass, best first (Pass 1: audio-only from any
 *   client; Pass 2: combined itag 18/22 only if no client served
 *   audio-only). This is the behaviour verified on the phone.
 * - [BEST_QUALITY]: Opus-only (itag 251). If no client serves an
 *   Opus stream for the song, playback fails HONESTLY with a plain
 *   message — it never silently falls back to AAC or combined.
 * - [COMPATIBILITY]: combined itag 18 first (weak networks / picky
 *   clients), audio-only only when no client served a combined
 *   stream. Per-client results are visible in Diagnostics either way.
 */
enum class StreamSource(val key: String) {
    AUTO("auto"),
    BEST_QUALITY("best_quality"),
    COMPATIBILITY("compatibility");

    companion object {
        fun fromKey(key: String?): StreamSource =
            entries.firstOrNull { it.key == key } ?: AUTO
    }
}

package com.mozammil.verieon.model

/**
 * Stream quality mode (ARCHITECTURE.md §6.1/§9.1, Slice 2.1b).
 *
 * - [HIGH]: always the highest-bitrate audio-only format YouTube
 *   serves for the track.
 * - [AUTO]: the highest-bitrate audio-only format, unless Data Saver
 *   is on — then the lowest audio-only format.
 * - [BEST]: "Best available" (Integrations leftover, 1 Dec 2026 —
 *   the real YouTube-side outcome of the 320 kbps extension
 *   setting): instead of taking the FIRST client's audio-only
 *   stream, every client in the chain is tried and the
 *   highest-bitrate audio-only stream any of them served wins.
 *   A later client sometimes serves itag 141 (~256 kbps AAC) or
 *   251 (~160 kbps Opus) where the first client only served 140
 *   (~128 kbps AAC). Costs one resolve pass over the whole chain,
 *   so a song can take a second longer to start. Only changes
 *   behaviour in [StreamSource.AUTO] mode; BEST_QUALITY and
 *   COMPATIBILITY keep their own rules.
 *
 * Default is [HIGH]. Stored in DataStore as [key].
 *
 * Honest ceiling: without login the realistic ceiling is Opus 251
 * (~130–160 kbps); itag 141 (~256 kbps AAC) is probably
 * Premium-only and unverified. There is no lossless stream —
 * "best" means the best YouTube serves. YouTube serves no
 * 320 kbps or lossless audio at all; those need a self-hosted
 * extension audio server (see Extensions in Settings).
 */
enum class AudioQuality(val key: String) {
    HIGH("high"),
    AUTO("auto"),
    BEST("best");

    companion object {
        fun fromKey(key: String?): AudioQuality =
            entries.firstOrNull { it.key == key } ?: HIGH
    }
}

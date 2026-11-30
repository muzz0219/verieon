package com.mozammil.verieon.model

/**
 * Stream quality mode (ARCHITECTURE.md §6.1/§9.1, Slice 2.1b).
 *
 * - [HIGH]: always the highest-bitrate audio-only format YouTube
 *   serves for the track.
 * - [AUTO]: the highest-bitrate audio-only format, unless Data Saver
 *   is on — then the lowest audio-only format.
 *
 * Default is [HIGH]. Stored in DataStore as [key].
 *
 * Honest ceiling: without login the realistic ceiling is Opus 251
 * (~130–160 kbps); itag 141 (~256 kbps AAC) is probably
 * Premium-only and unverified. There is no lossless stream —
 * "best" means the best YouTube serves.
 */
enum class AudioQuality(val key: String) {
    HIGH("high"),
    AUTO("auto");

    companion object {
        fun fromKey(key: String?): AudioQuality =
            entries.firstOrNull { it.key == key } ?: HIGH
    }
}

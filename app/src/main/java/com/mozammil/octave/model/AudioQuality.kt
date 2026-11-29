package com.mozammil.octave.model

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
 * Honest ceiling: YouTube Music tops out around 256 kbps AAC
 * (itag 141) / ~160 kbps Opus (itag 251). There is no lossless
 * stream — "best" means the best YouTube serves.
 */
enum class AudioQuality(val key: String) {
    HIGH("high"),
    AUTO("auto");

    companion object {
        fun fromKey(key: String?): AudioQuality =
            entries.firstOrNull { it.key == key } ?: HIGH
    }
}

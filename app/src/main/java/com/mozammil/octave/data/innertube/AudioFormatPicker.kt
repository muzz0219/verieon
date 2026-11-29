package com.mozammil.octave.data.innertube

import com.mozammil.octave.model.AudioQuality

/**
 * One stream format from InnerTube `streamingData`, reduced to the
 * fields format selection needs. Pure data — no `org.json` here so
 * this ranking is unit-testable on the JVM (ARCHITECTURE.md §12.2).
 *
 * [mimeType] is the full value, e.g. `audio/mp4; codecs="mp4a.40.2"`.
 * Known itags: 141 AAC ~256 kbps, 251 Opus ~160 kbps, 140 AAC
 * ~128 kbps (audio-only); 18/22 are combined video+audio.
 */
data class StreamFormat(
    val itag: Int,
    val mimeType: String,
    val bitrate: Long,
    val url: String,
)

/** The two halves of a format pick: best audio-only, best combined. */
data class FormatPick(
    val audioOnly: StreamFormat?,
    val combined: StreamFormat?,
)

/**
 * Format ranking (ARCHITECTURE.md §6.1, Slice 2.1b).
 *
 * Audio-only first, highest bitrate — plain bitrate order gives
 * itag 141 (~256 kbps) > 251 (~160 kbps) > 140 (~128 kbps).
 * Combined formats (itag 18/22) are only a fallback. Quality mode:
 * HIGH always takes the highest bitrate; AUTO takes the highest
 * unless Data Saver is on, then the lowest. `signatureCipher`-only
 * entries never reach here — they carry no direct URL and are
 * dropped when the [StreamFormat] list is built.
 */
object AudioFormatPicker {

    fun pick(
        formats: List<StreamFormat>,
        quality: AudioQuality,
        dataSaver: Boolean,
    ): FormatPick =
        FormatPick(
            audioOnly = pickAudioOnly(formats, quality, dataSaver),
            combined = pickCombined(formats, quality, dataSaver),
        )

    fun pickAudioOnly(
        formats: List<StreamFormat>,
        quality: AudioQuality,
        dataSaver: Boolean,
    ): StreamFormat? {
        val audioOnly = formats.filter {
            it.url.isNotBlank() && it.mimeType.startsWith("audio/")
        }
        if (audioOnly.isEmpty()) return null
        return if (quality == AudioQuality.AUTO && dataSaver) {
            audioOnly.minByOrNull { it.bitrate }
        } else {
            audioOnly.maxByOrNull { it.bitrate }
        }
    }

    fun pickCombined(
        formats: List<StreamFormat>,
        quality: AudioQuality,
        dataSaver: Boolean,
    ): StreamFormat? {
        val combined = formats.filter {
            it.url.isNotBlank() && it.mimeType.startsWith("video/")
        }
        if (combined.isEmpty()) return null
        return if (quality == AudioQuality.AUTO && dataSaver) {
            combined.minByOrNull { it.bitrate }
        } else {
            combined.maxByOrNull { it.bitrate }
        }
    }

    /**
     * The better of two remembered combined fallbacks, under the
     * same quality rule (highest wins, unless AUTO + Data Saver).
     */
    fun betterCombined(
        current: StreamFormat?,
        candidate: StreamFormat,
        quality: AudioQuality,
        dataSaver: Boolean,
    ): StreamFormat {
        if (current == null) return candidate
        return if (quality == AudioQuality.AUTO && dataSaver) {
            if (candidate.bitrate < current.bitrate) candidate else current
        } else {
            if (candidate.bitrate > current.bitrate) candidate else current
        }
    }

    /**
     * Legacy behaviour (pre-2.1b): best audio-only, else the lightest
     * combined format. Used only as the safety net when the new
     * path finds nothing at all — playback must never regress.
     */
    fun legacyPick(formats: List<StreamFormat>): StreamFormat? {
        val withUrl = formats.filter { it.url.isNotBlank() }
        val audioOnly = withUrl.filter { it.mimeType.startsWith("audio/") }
        audioOnly.maxByOrNull { it.bitrate }?.let { return it }
        return withUrl.minByOrNull { it.bitrate }
    }
}

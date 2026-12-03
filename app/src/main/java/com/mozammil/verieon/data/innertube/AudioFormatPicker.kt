package com.mozammil.verieon.data.innertube

import com.mozammil.verieon.model.AudioQuality

/**
 * One stream format from InnerTube `streamingData`, reduced to the
 * fields format selection needs. Pure data — no `org.json` here so
 * this ranking is unit-testable on the JVM (ARCHITECTURE.md §12.2).
 *
 * [mimeType] is the full value, e.g. `audio/mp4; codecs="mp4a.40.2"`.
 * Known itags: 141 AAC ~256 kbps, 251 Opus ~160 kbps, 140 AAC
 * ~128 kbps (audio-only); 18/22 are combined video+audio.
 *
 * Practical ranking (Slice 2.1c — what is actually served, not the
 * theoretical ladder): the picker takes the max bitrate among the
 * formats a client actually serves. In practice that is usually
 * itag 251 Opus (~160 kbps), then itag 140 AAC (128 kbps). Itag 141
 * (~256 kbps AAC) is taken only when a response actually serves it —
 * it is probably Premium-only, so a no-login client rarely sees it.
 * Max-bitrate is still the correct rule: when 141 IS served it wins
 * on bitrate, exactly as it should. Nothing here hard-codes a
 * preference for 251 or 140 over 141.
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
 * A resolved stream: the winning format plus the client identity
 * that served it. Threaded to the player (its User-Agent goes on
 * the ExoPlayer DataSource) and to the UI (the itag/codec/bitrate
 * line in Now Playing) — ARCHITECTURE.md §6.1, Slice 2.1c.
 *
 * Hotfix 2.3 — the handoff is ONE immutable object: the URL, its
 * itag, its client and its User-Agent travel together and are never
 * split across a shared mutable field. [expiresAtMs] is the
 * stream's expiry (from the /player response's `expiresInSeconds`,
 * Echo's `streamExpiresInSeconds = 21600` default); 0 means
 * unknown, which the stream cache treats as already expired — a
 * prefetched URL is never served stale.
 */
data class ResolvedStream(
    val url: String,
    val format: StreamFormat,
    val clientName: String,
    val userAgent: String,
    val expiresAtMs: Long = 0L,
) {
    /** True when the stream is expired at [nowMs] (0 = unknown = expired). */
    fun isExpired(nowMs: Long): Boolean = nowMs >= expiresAtMs
}

/** Codec name from the mimeType's codecs parameter, e.g. "Opus" / "AAC". */
fun StreamFormat.codecName(): String {
    val codecs = Regex("codecs=\"([^\"]+)\"")
        .find(mimeType)?.groupValues?.getOrNull(1).orEmpty()
    return when {
        codecs.contains("opus", ignoreCase = true) -> "Opus"
        codecs.contains("mp4a", ignoreCase = true) -> "AAC"
        mimeType.startsWith("audio/webm") -> "Opus"
        mimeType.startsWith("audio/mp4") -> "AAC"
        else -> "Audio"
    }
}

/**
 * "Opus 251 · ~160 kbps" — the line Now Playing shows when
 * `show_codec` is on (ARCHITECTURE.md §9.1, Slice 2.1c).
 */
fun StreamFormat.displayLabel(): String =
    "${codecName()} $itag · ~${bitrate / 1_000} kbps"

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
 *
 * Quality ceiling (fix/player-audio, Echo #131/#132): [maxBitrateBps]
 * caps the bitrate the picker may take — the highest format at or
 * under the ceiling wins. When no served format fits under the
 * ceiling, the lowest is taken instead of failing: a ceiling must
 * never turn into "cannot play". Null means no cap.
 */
object AudioFormatPicker {

    fun pick(
        formats: List<StreamFormat>,
        quality: AudioQuality,
        dataSaver: Boolean,
        maxBitrateBps: Long? = null,
    ): FormatPick =
        FormatPick(
            audioOnly = pickAudioOnly(formats, quality, dataSaver, maxBitrateBps),
            combined = pickCombined(formats, quality, dataSaver, maxBitrateBps),
        )

    fun pickAudioOnly(
        formats: List<StreamFormat>,
        quality: AudioQuality,
        dataSaver: Boolean,
        maxBitrateBps: Long? = null,
    ): StreamFormat? {
        val audioOnly = formats.filter {
            it.url.isNotBlank() && it.mimeType.startsWith("audio/")
        }
        if (audioOnly.isEmpty()) return null
        val capped = applyCeiling(audioOnly, maxBitrateBps)
        return if (quality == AudioQuality.AUTO && dataSaver) {
            capped.minByOrNull { it.bitrate }
        } else {
            capped.maxByOrNull { it.bitrate }
        }
    }

    fun pickCombined(
        formats: List<StreamFormat>,
        quality: AudioQuality,
        dataSaver: Boolean,
        maxBitrateBps: Long? = null,
    ): StreamFormat? {
        val combined = formats.filter {
            it.url.isNotBlank() && it.mimeType.startsWith("video/")
        }
        if (combined.isEmpty()) return null
        val capped = applyCeiling(combined, maxBitrateBps)
        return if (quality == AudioQuality.AUTO && dataSaver) {
            capped.minByOrNull { it.bitrate }
        } else {
            capped.maxByOrNull { it.bitrate }
        }
    }

    /**
     * The ceiling filter: formats at or under [maxBitrateBps] win;
     * when none fits, the single lowest format is returned so the
     * track still plays instead of failing. Pure, unit-tested.
     */
    fun applyCeiling(
        formats: List<StreamFormat>,
        maxBitrateBps: Long?,
    ): List<StreamFormat> {
        if (maxBitrateBps == null) return formats
        val under = formats.filter { it.bitrate <= maxBitrateBps }
        if (under.isNotEmpty()) return under
        val lowest = formats.minByOrNull { it.bitrate } ?: return formats
        return listOf(lowest)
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

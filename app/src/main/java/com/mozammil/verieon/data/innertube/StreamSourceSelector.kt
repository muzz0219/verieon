package com.mozammil.verieon.data.innertube

import com.mozammil.verieon.model.AudioQuality
import com.mozammil.verieon.model.StreamSource

/**
 * Stream-source selection (Slice F, R-STREAM — ARCHITECTURE.md §9.5).
 *
 * Pure state machine over one resolve run: the resolver feeds it each
 * client's [FormatPick] in chain order and it decides whether that
 * client wins now, or the chain should keep going. [fallback] is
 * called after every client has been tried. The legacy safety net
 * (first direct URL wins) is NOT part of this class — the caller
 * applies it only for modes that allow it (AUTO, COMPATIBILITY;
 * never BEST_QUALITY, which fails honestly).
 *
 * - AUTO: exactly the verified 2.1b behaviour — first audio-only
 *   wins (pass-1); combined is remembered and taken only if no
 *   client served audio-only (pass-2). With quality [AudioQuality.BEST]
 *   ("Best available", Integrations leftover 1 Dec 2026) the chain
 *   is NOT stopped by the first audio-only stream: the best
 *   audio-only format across ALL clients is remembered (pass
 *   "best") and wins at the end of the chain, so a later client
 *   serving itag 141 (~256 kbps) beats an earlier client's 140
 *   (~128 kbps). Combined is still remembered as the fallback when
 *   no client served audio-only. BEST ignores Data Saver (it always
 *   takes the highest bitrate — if data matters, use Auto).
 * - BEST_QUALITY: only an Opus audio-only stream wins (pass-1).
 *   Anything else is remembered as nothing — no combined, no AAC.
 *   BEST quality does not change this mode.
 * - COMPATIBILITY: a combined stream wins at once, preferring
 *   itag 18 (pass-2); audio-only is remembered and taken only if
 *   no client served combined. BEST quality does not change this mode.
 */
class StreamSourceSelector(
    private val mode: StreamSource,
    private val quality: AudioQuality,
    private val dataSaver: Boolean,
    /** Quality ceiling in bps (Echo #131/#132); null = no cap. */
    private val maxBitrateBps: Long? = null,
) {
    /** A win: the format to play, which pass it came from, who served it. */
    data class Win(val format: StreamFormat, val pass: String, val clientName: String)

    /**
     * What this client's attempt looked like, for the Diagnostics
     * attempt log. One of "audio-only" | "combined-only" |
     * "no-formats" | "no-opus-audio" | "error" (error is recorded
     * by the caller, not here).
     */
    data class ConsiderResult(val win: Win?, val attemptResult: String)

    private var bestCombined: Win? = null
    private var bestAudioOnly: Win? = null

    /** Feed one client's formats; returns a win when the chain stops here. */
    fun consider(formats: List<StreamFormat>, clientName: String): ConsiderResult {
        val pick = AudioFormatPicker.pick(formats, quality, dataSaver, maxBitrateBps)
        return when (mode) {
            StreamSource.AUTO -> {
                if (quality == AudioQuality.BEST) {
                    // Best available: never stop at the first
                    // audio-only stream — remember the best one
                    // across the whole chain and win at the end.
                    // A later client may serve a higher bitrate.
                    pick.audioOnly?.let { audio ->
                        val current = bestAudioOnly?.format
                        val better = if (current == null) {
                            audio
                        } else {
                            AudioFormatPicker.betterCombined(
                                current, audio, quality, dataSaver,
                            )
                        }
                        if (current == null || better === audio) {
                            bestAudioOnly = Win(audio, "best", clientName)
                        }
                    }
                    pick.combined?.let { combined ->
                        val current = bestCombined?.format
                        val better = if (current == null) {
                            combined
                        } else {
                            AudioFormatPicker.betterCombined(
                                current, combined, quality, dataSaver,
                            )
                        }
                        if (current == null || better === combined) {
                            bestCombined = Win(combined, "pass-2", clientName)
                        }
                    }
                    val result = when {
                        pick.audioOnly != null -> "audio-only"
                        pick.combined != null -> "combined-only"
                        else -> "no-formats"
                    }
                    return ConsiderResult(null, result)
                }
                pick.audioOnly?.let {
                    return ConsiderResult(Win(it, "pass-1", clientName), "audio-only")
                }
                pick.combined?.let { combined ->
                    val current = bestCombined?.format
                    val better = if (current == null) {
                        combined
                    } else {
                        AudioFormatPicker.betterCombined(
                            current, combined, quality, dataSaver,
                        )
                    }
                    if (current == null || better === combined) {
                        bestCombined = Win(combined, "pass-2", clientName)
                    }
                    return ConsiderResult(null, "combined-only")
                }
                ConsiderResult(null, "no-formats")
            }
            StreamSource.BEST_QUALITY -> {
                val opus = pick.audioOnly?.takeIf { it.isOpus() }
                if (opus != null) {
                    return ConsiderResult(Win(opus, "pass-1", clientName), "audio-only")
                }
                // Audio but no Opus, or combined only: keep going,
                // remember nothing. The honest failure comes at the end.
                val hadAudio = pick.audioOnly != null
                ConsiderResult(null, if (hadAudio) "no-opus-audio" else "no-formats")
            }
            StreamSource.COMPATIBILITY -> {
                // Combined first, preferring itag 18 (the lightest
                // combined stream — most likely to play anywhere);
                // the first client serving any combined stream wins,
                // so playback starts instead of waiting for a later
                // client that might serve 18.
                val combined18 = formats
                    .filter { it.itag == 18 && it.url.isNotBlank() }
                    .maxByOrNull { it.bitrate }
                val combined = combined18 ?: pick.combined
                combined?.let {
                    return ConsiderResult(Win(it, "pass-2", clientName), "combined-only")
                }
                pick.audioOnly?.let { audio ->
                    val current = bestAudioOnly?.format
                    val better = if (current == null) {
                        audio
                    } else {
                        AudioFormatPicker.betterCombined(
                            current, audio, quality, dataSaver,
                        )
                    }
                    if (current == null || better === audio) {
                        bestAudioOnly = Win(audio, "pass-1", clientName)
                    }
                    return ConsiderResult(null, "audio-only")
                }
                ConsiderResult(null, "no-formats")
            }
        }
    }

    /** End-of-chain fallback: the remembered format, if any. */
    fun fallback(): Win? = when (mode) {
        // BEST quality remembers the best audio-only stream in
        // bestAudioOnly (pass "best"); plain AUTO never writes it,
        // so this is identical to before for HIGH/AUTO quality.
        StreamSource.AUTO -> bestAudioOnly ?: bestCombined
        StreamSource.BEST_QUALITY -> null
        StreamSource.COMPATIBILITY -> bestAudioOnly
    }

    /** Whether the caller's legacy safety net may run after [fallback]. */
    val allowLegacyFallback: Boolean
        get() = mode != StreamSource.BEST_QUALITY
}

/** True when this format is Opus audio (mime carries opus). */
fun StreamFormat.isOpus(): Boolean =
    mimeType.contains("opus", ignoreCase = true) ||
        mimeType.startsWith("audio/webm")

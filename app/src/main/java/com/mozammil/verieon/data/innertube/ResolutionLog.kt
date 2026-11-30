package com.mozammil.verieon.data.innertube

/**
 * Per-client resolution attempts, for Playback Diagnostics
 * (ARCHITECTURE.md §6.1.1, Slice 2.1c). The resolver records one
 * [ResolutionRecord] per [InnerTubeClient.getResolvedStream] call:
 * every client tried, its result, HTTP status / error, how long it
 * took, and whether the outcome was Pass 1 (audio-only), Pass 2
 * (combined fallback) or the legacy safety net.
 *
 * In-memory only — a ring buffer of the last 50 resolutions. The
 * Diagnostics screen (Slice F) reads them via [ResolutionLog.snapshot].
 * Nothing is persisted, nothing is uploaded (Rule 0.1).
 */
data class ResolutionAttempt(
    /** Client identity tried, e.g. "VISIONOS". */
    val client: String,
    /** "audio-only" | "combined-only" | "no-formats" | "error" | "excluded". */
    val result: String,
    /** HTTP status when the failure carried one, else null. */
    val httpStatus: Int?,
    /** Failure message, if any. */
    val error: String?,
    /** How long this client's /player attempt took. */
    val durationMs: Long,
    /** "pass-1" for the audio-only pass; "failed" when the client errored. */
    val pass: String,
    // --- Hotfix 2.3: the RAW /player outcome per client (Echo's
    // describeResponse — playability status/reason, streamingData,
    // format counts, SABR-only flag). Null when the attempt never
    // got a response (transport failure) or predates 2.3.
    /** Playability status, e.g. "OK" / "LOGIN_REQUIRED" / "ERROR". */
    val playabilityStatus: String? = null,
    /** Playability reason, e.g. "Sign in to confirm you're not a bot". */
    val playabilityReason: String? = null,
    /** False when the response carried no streamingData at all. */
    val hasStreamingData: Boolean? = null,
    /** Audio-only formats served (adaptiveFormats + formats). */
    val audioFormatCount: Int? = null,
    /** Adaptive formats served. */
    val adaptiveFormatCount: Int? = null,
    /** True when the response had neither direct URLs nor ciphers (SABR-only). */
    val sabrOnly: Boolean? = null,
) {
    /**
     * One human line for Diagnostics, e.g.
     * "OK · streaming data yes · 12 audio / 18 adaptive" or
     * "LOGIN_REQUIRED — Sign in to confirm you're not a bot · no
     * streaming data · SABR-only". Null when nothing was recorded.
     */
    fun outcomeSummary(): String? {
        if (playabilityStatus == null && hasStreamingData == null) return null
        return buildString {
            append(playabilityStatus ?: "—")
            playabilityReason?.takeIf { it.isNotBlank() }?.let { append(" — $it") }
            hasStreamingData?.let { append(if (it) " · streaming data yes" else " · no streaming data") }
            if (audioFormatCount != null || adaptiveFormatCount != null) {
                append(" · ${audioFormatCount ?: 0} audio / ${adaptiveFormatCount ?: 0} adaptive")
            }
            if (sabrOnly == true) append(" · SABR-only")
        }
    }
}

data class ResolutionRecord(
    val videoId: String,
    val recordedAtMs: Long,
    val attempts: List<ResolutionAttempt>,
    /** Client that won, or null when nothing resolved. */
    val winnerClient: String?,
    /** Winning format, or null when nothing resolved. */
    val winnerFormat: StreamFormat?,
    /** "pass-1" | "pass-2" | "legacy" | "failed". */
    val winnerPass: String,
)

/** Thread-safe ring buffer (last 50 records) of resolution attempts. */
object ResolutionLog {
    private const val MAX_RECORDS = 50
    private val records = ArrayDeque<ResolutionRecord>()

    @Synchronized
    fun record(record: ResolutionRecord) {
        records.addLast(record)
        while (records.size > MAX_RECORDS) records.removeFirst()
    }

    /** Newest last. A copy — callers cannot mutate the buffer. */
    @Synchronized
    fun snapshot(): List<ResolutionRecord> = records.toList()

    @Synchronized
    fun clear() {
        records.clear()
    }
}

package com.mozammil.verieon.domain.player

import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource

/**
 * Hotfix 2.3 — classified playback recovery (Echo's `onPlayerError`
 * taxonomy, `MusicService.kt:3930-4060`, behaviour only, own code).
 *
 * Order matters, and 429/503 pacing is checked FIRST — before the
 * retry budget, before the renderer branch — because a paced host
 * used to surface as "unplayable" on a track that played fine a
 * minute later (Echo's own comment on `handleRateLimitedError`).
 *
 * Pure Kotlin (only Media3 error-code constants are touched),
 * unit-tested in CI — no Android framework calls here.
 */
enum class PlaybackFailureKind {
    /** 429 / 503 — the host is pacing us. Back off, never spend budget. */
    RATE_LIMITED,

    /** Decoder / AudioTrack init failure — transient device state. */
    RENDERER,

    /** HTTP 403 — the stream URL expired or was refused. Re-resolve. */
    EXPIRED_URL,

    /** Network / source failure (timeout, unreachable, bad status). */
    CONNECTION,

    /** Anything else. */
    GENERIC,
}

object PlaybackRecovery {

    /**
     * HTTP status carried anywhere in the cause chain: a Media3
     * [HttpDataSource.InvalidResponseCodeException] first, then a
     * "HTTP nnn" fragment in any message. Null when no status is
     * visible — the failure is not an HTTP failure.
     */
    fun httpStatus(cause: Throwable?): Int? {
        var current = cause
        while (current != null) {
            if (current is HttpDataSource.InvalidResponseCodeException) {
                return current.responseCode
            }
            val message = current.message
            if (message != null) {
                Regex("HTTP (\\d{3})").find(message)
                    ?.groupValues?.getOrNull(1)?.toIntOrNull()
                    ?.let { return it }
            }
            current = current.cause
        }
        return null
    }

    /** True for a 429 / 503 anywhere in the cause chain. */
    fun isRateLimited(errorCode: Int, cause: Throwable?): Boolean {
        val status = httpStatus(cause)
        if (status == 429 || status == 503) return true
        // A bare BAD_HTTP_STATUS with no visible code cannot be
        // proven to be pacing — it is not rate-limited.
        return false
    }

    /** True for a 403 anywhere in the cause chain (expired/refused URL). */
    fun isExpiredUrl(errorCode: Int, cause: Throwable?): Boolean =
        httpStatus(cause) == 403

    /**
     * Classify a player error, Echo's order: pacing first, then
     * renderer, then expired URL, then connection, then generic.
     */
    fun classify(errorCode: Int, cause: Throwable?): PlaybackFailureKind = when {
        isRateLimited(errorCode, cause) -> PlaybackFailureKind.RATE_LIMITED
        PlaybackErrors.isRendererError(errorCode) -> PlaybackFailureKind.RENDERER
        isExpiredUrl(errorCode, cause) -> PlaybackFailureKind.EXPIRED_URL
        PlaybackErrors.isConnectionError(errorCode, cause) -> PlaybackFailureKind.CONNECTION
        else -> PlaybackFailureKind.GENERIC
    }

    /**
     * The Media3 error-code name for [errorCode] ("IO_BAD_HTTP_STATUS"),
     * or the bare number when the code is not in the known set.
     * Only codes that exist in Media3 1.4.1 are listed (all still
     * exist in 1.7.1 — constants are not removed).
     */
    fun errorCodeName(errorCode: Int): String = when (errorCode) {
        PlaybackException.ERROR_CODE_UNSPECIFIED -> "UNSPECIFIED"
        PlaybackException.ERROR_CODE_REMOTE_ERROR -> "REMOTE_ERROR"
        PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> "BEHIND_LIVE_WINDOW"
        PlaybackException.ERROR_CODE_TIMEOUT -> "TIMEOUT"
        PlaybackException.ERROR_CODE_FAILED_RUNTIME_CHECK -> "FAILED_RUNTIME_CHECK"
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED -> "IO_UNSPECIFIED"
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ->
            "IO_NETWORK_CONNECTION_FAILED"
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
            "IO_NETWORK_CONNECTION_TIMEOUT"
        PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE ->
            "IO_INVALID_HTTP_CONTENT_TYPE"
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "IO_BAD_HTTP_STATUS"
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "IO_FILE_NOT_FOUND"
        PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> "IO_NO_PERMISSION"
        PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED ->
            "IO_CLEARTEXT_NOT_PERMITTED"
        PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ->
            "IO_READ_POSITION_OUT_OF_RANGE"
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED -> "DECODER_INIT_FAILED"
        PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED -> "DECODER_QUERY_FAILED"
        PlaybackException.ERROR_CODE_DECODING_FAILED -> "DECODING_FAILED"
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ->
            "DECODING_FORMAT_EXCEEDS_CAPABILITIES"
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ->
            "DECODING_FORMAT_UNSUPPORTED"
        PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ->
            "AUDIO_TRACK_INIT_FAILED"
        PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ->
            "AUDIO_TRACK_WRITE_FAILED"
        PlaybackException.ERROR_CODE_DRM_UNSPECIFIED -> "DRM_UNSPECIFIED"
        PlaybackException.ERROR_CODE_DRM_SCHEME_UNSUPPORTED -> "DRM_SCHEME_UNSUPPORTED"
        PlaybackException.ERROR_CODE_DRM_PROVISIONING_FAILED ->
            "DRM_PROVISIONING_FAILED"
        PlaybackException.ERROR_CODE_DRM_CONTENT_ERROR -> "DRM_CONTENT_ERROR"
        PlaybackException.ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED ->
            "DRM_LICENSE_ACQUISITION_FAILED"
        PlaybackException.ERROR_CODE_DRM_DISALLOWED_OPERATION ->
            "DRM_DISALLOWED_OPERATION"
        PlaybackException.ERROR_CODE_DRM_SYSTEM_ERROR -> "DRM_SYSTEM_ERROR"
        PlaybackException.ERROR_CODE_DRM_DEVICE_REVOKED -> "DRM_DEVICE_REVOKED"
        PlaybackException.ERROR_CODE_DRM_LICENSE_EXPIRED -> "DRM_LICENSE_EXPIRED"
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ->
            "PARSING_CONTAINER_MALFORMED"
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ->
            "PARSING_MANIFEST_MALFORMED"
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ->
            "PARSING_CONTAINER_UNSUPPORTED"
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED ->
            "PARSING_MANIFEST_UNSUPPORTED"
        else -> errorCode.toString()
    }

    /** "Code: IO_BAD_HTTP_STATUS (2004)" — the line the player screen shows. */
    fun formatErrorCode(errorCode: Int): String =
        "Code: ${errorCodeName(errorCode)} ($errorCode)"
}

/**
 * Hotfix 2.3 — the retry budgets (Echo: `MAX_RETRY_PER_SONG = 3`,
 * pacing backoff 3 s / 6 s / 12 s / 24 s, `MAX_CONSECUTIVE_ERR = 5`).
 * Pure state machine, unit-tested in CI.
 *
 * - Per-song budget: 3 attempts at 1 s / 2 s / 4 s. A renderer
 *   recovery uses a fixed 3 s delay but still consumes the budget
 *   (Echo checks the budget before classifying).
 * - Pacing budget: 4 attempts at 3 s / 6 s / 12 s / 24 s. Pacing
 *   retries NEVER consume the per-song budget.
 * - `onReady()` resets everything: a track that plays again has a
 *   fresh budget, and the consecutive-failure count clears.
 */
class RecoveryBudget(
    private val maxPerSongAttempts: Int = MAX_PER_SONG_ATTEMPTS,
    private val maxPacingAttempts: Int = MAX_PACING_ATTEMPTS,
    private val maxConsecutiveFailures: Int = MAX_CONSECUTIVE_FAILURES,
) {
    var perSongAttempts: Int = 0
        private set
    var pacingAttempts: Int = 0
        private set
    var consecutiveFailures: Int = 0
        private set

    /** A track is playing again — every budget resets. */
    fun onReady() {
        perSongAttempts = 0
        pacingAttempts = 0
        consecutiveFailures = 0
    }

    /**
     * Next per-song retry delay, or null when the budget is spent.
     * [fixedMs] overrides the 1 s / 2 s / 4 s ladder (renderer
     * recovery: fixed 3 s, Echo `RETRY_DELAY_MS * 3`).
     */
    fun nextRetryDelayMs(fixedMs: Long? = null): Long? {
        if (perSongAttempts >= maxPerSongAttempts) return null
        perSongAttempts++
        return fixedMs ?: (RETRY_BASE_MS shl (perSongAttempts - 1))
    }

    /** Next pacing retry delay, or null when the pacing budget is spent. */
    fun nextPacingDelayMs(): Long? {
        if (pacingAttempts >= maxPacingAttempts) return null
        val delay = minOf(PACING_BASE_MS shl pacingAttempts, PACING_CAP_MS)
        pacingAttempts++
        return delay
    }

    /**
     * A final failure (budget spent, error shown, player stopped).
     * Returns false once too many tracks have failed in a row —
     * the caller stops either way; the count is the tripwire that
     * a poisoned queue never advances through silently.
     */
    fun recordFinalFailure(): Boolean {
        consecutiveFailures++
        return consecutiveFailures < maxConsecutiveFailures
    }

    companion object {
        const val MAX_PER_SONG_ATTEMPTS = 3
        const val RETRY_BASE_MS = 1000L
        const val MAX_PACING_ATTEMPTS = 4
        const val PACING_BASE_MS = 3000L
        const val PACING_CAP_MS = 24000L
        const val MAX_CONSECUTIVE_FAILURES = 5
    }
}

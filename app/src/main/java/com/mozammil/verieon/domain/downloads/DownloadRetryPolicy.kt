package com.mozammil.verieon.domain.downloads

/**
 * Automatic retry policy (boss order 12 Dec 2026: "Retry wla
 * error ni hona chahiye"). Downloads retry themselves with
 * backoff and resume when the network returns; a transient
 * failure NEVER parks a song in a manual-retry pile. Only a
 * truly unavailable song (deleted/private/region-locked after
 * every attempt) may show FAILED with a clear reason.
 */
object DownloadRetryPolicy {

    /** Attempts per run before waiting for the network to change. */
    const val MAX_ATTEMPTS = 5

    /** Backoff before attempt [attempt] (1-based retry number). */
    fun delayMs(retryNumber: Int): Long = when (retryNumber) {
        1 -> 2_000L
        2 -> 5_000L
        3 -> 10_000L
        4 -> 20_000L
        else -> 30_000L
    }

    /** Delay before a silently re-queued transient failure runs again. */
    const val REQUEUE_DELAY_MS = 60_000L

    /**
     * Permanent = retrying the same song cannot help: the video
     * is gone/private/age-or-region locked. Everything else
     * (timeouts, stalls, 5xx, 403 from an expired stream URL,
     * incomplete bodies) is transient and self-heals.
     */
    fun isPermanent(errorMessage: String?): Boolean {
        val raw = errorMessage.orEmpty().lowercase()
        return listOf(
            "http 404",
            "http 410",
            "video unavailable",
            "private video",
            "age-restricted",
            "age restricted",
            "not available in your country",
            "removed by the uploader",
            "account associated with this video has been terminated",
        ).any { raw.contains(it) }
    }

    /** Status a song lands in after [MAX_ATTEMPTS] failures. */
    fun exhaustedIsFailure(errorMessage: String?): Boolean =
        isPermanent(errorMessage)
}

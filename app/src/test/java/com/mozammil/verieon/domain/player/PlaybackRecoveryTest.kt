package com.mozammil.verieon.domain.player

import android.net.Uri
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Hotfix 2.3 — classified playback recovery (Echo's `onPlayerError`
 * taxonomy, behaviour only, own code): pacing is checked first, a
 * 403 is an expired URL, renderer failures are their own kind, and
 * the retry budgets are a 1 s / 2 s / 4 s ladder plus a 3 s / 6 s /
 * 12 s / 24 s pacing ladder that never spends the per-song budget.
 *
 * Robolectric because one test constructs a real
 * [HttpDataSource.InvalidResponseCodeException], which carries a
 * [DataSpec] (android.net.Uri).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaybackRecoveryTest {

    private fun statusException(code: Int): HttpDataSource.InvalidResponseCodeException {
        val spec = DataSpec.Builder()
            .setUri(Uri.parse("https://example.googlevideo.com/videoplayback?x=1"))
            .build()
        return HttpDataSource.InvalidResponseCodeException(
            code,
            /* responseMessage= */ null,
            /* cause= */ null,
            /* headerFields= */ emptyMap(),
            spec,
            /* responseBody= */ ByteArray(0),
        )
    }

    @Test
    fun `http status from InvalidResponseCodeException`() {
        assertEquals(429, PlaybackRecovery.httpStatus(statusException(429)))
        assertEquals(503, PlaybackRecovery.httpStatus(statusException(503)))
        assertEquals(403, PlaybackRecovery.httpStatus(statusException(403)))
    }

    @Test
    fun `http status from HTTP nnn message fragment`() {
        assertEquals(
            503,
            PlaybackRecovery.httpStatus(IOException("HTTP 503 Service Unavailable")),
        )
        assertEquals(
            429,
            PlaybackRecovery.httpStatus(IOException("request failed: HTTP 429")),
        )
    }

    @Test
    fun `http status from a nested cause`() {
        val wrapped = IOException("outer", IOException("HTTP 403 Forbidden"))
        assertEquals(403, PlaybackRecovery.httpStatus(wrapped))
    }

    @Test
    fun `http status null when no status is visible`() {
        assertNull(PlaybackRecovery.httpStatus(IOException("connection reset")))
        assertNull(PlaybackRecovery.httpStatus(null))
    }

    @Test
    fun `rate limited on 429 and 503 only`() {
        val badStatus = PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
        assertTrue(PlaybackRecovery.isRateLimited(badStatus, statusException(429)))
        assertTrue(PlaybackRecovery.isRateLimited(badStatus, statusException(503)))
        assertFalse(PlaybackRecovery.isRateLimited(badStatus, statusException(403)))
        assertFalse(
            PlaybackRecovery.isRateLimited(badStatus, IOException("HTTP 404 Not Found")),
        )
        // A bare BAD_HTTP_STATUS with no visible code is NOT pacing.
        assertFalse(PlaybackRecovery.isRateLimited(badStatus, IOException("bad status")))
    }

    @Test
    fun `expired url on 403 only`() {
        val badStatus = PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
        assertTrue(PlaybackRecovery.isExpiredUrl(badStatus, statusException(403)))
        assertFalse(PlaybackRecovery.isExpiredUrl(badStatus, statusException(429)))
    }

    @Test
    fun `classify checks pacing before renderer`() {
        // A decoder failure on a paced host is pacing, not a renderer bug.
        assertEquals(
            PlaybackFailureKind.RATE_LIMITED,
            PlaybackRecovery.classify(
                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                statusException(429),
            ),
        )
    }

    @Test
    fun `classify renderer failures`() {
        assertEquals(
            PlaybackFailureKind.RENDERER,
            PlaybackRecovery.classify(
                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                null,
            ),
        )
        assertEquals(
            PlaybackFailureKind.RENDERER,
            PlaybackRecovery.classify(
                PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
                null,
            ),
        )
    }

    @Test
    fun `classify 403 as expired url`() {
        assertEquals(
            PlaybackFailureKind.EXPIRED_URL,
            PlaybackRecovery.classify(
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                statusException(403),
            ),
        )
    }

    @Test
    fun `classify network failures as connection`() {
        assertEquals(
            PlaybackFailureKind.CONNECTION,
            PlaybackRecovery.classify(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                null,
            ),
        )
        assertEquals(
            PlaybackFailureKind.CONNECTION,
            PlaybackRecovery.classify(
                PlaybackException.ERROR_CODE_TIMEOUT,
                IOException("timeout"),
            ),
        )
    }

    @Test
    fun `classify anything else as generic`() {
        assertEquals(
            PlaybackFailureKind.GENERIC,
            PlaybackRecovery.classify(
                PlaybackException.ERROR_CODE_UNSPECIFIED,
                null,
            ),
        )
    }

    @Test
    fun `error code name and format`() {
        assertEquals(
            "Code: IO_BAD_HTTP_STATUS (2004)",
            PlaybackRecovery.formatErrorCode(
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            ),
        )
        assertEquals(
            "Code: DECODER_INIT_FAILED (4001)",
            PlaybackRecovery.formatErrorCode(
                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            ),
        )
        // Unknown codes show the bare number — never a crash, never blank.
        assertEquals("Code: 99999 (99999)", PlaybackRecovery.formatErrorCode(99999))
    }

    @Test
    fun `per-song budget is a 1s 2s 4s ladder then spent`() {
        val budget = RecoveryBudget()
        assertEquals(1000L, budget.nextRetryDelayMs())
        assertEquals(2000L, budget.nextRetryDelayMs())
        assertEquals(4000L, budget.nextRetryDelayMs())
        assertNull(budget.nextRetryDelayMs())
    }

    @Test
    fun `renderer recovery uses a fixed 3s delay but still spends budget`() {
        val budget = RecoveryBudget()
        assertEquals(3000L, budget.nextRetryDelayMs(fixedMs = 3000L))
        assertEquals(3000L, budget.nextRetryDelayMs(fixedMs = 3000L))
        assertEquals(3000L, budget.nextRetryDelayMs(fixedMs = 3000L))
        assertNull(budget.nextRetryDelayMs(fixedMs = 3000L))
    }

    @Test
    fun `pacing budget is 3s 6s 12s 24s then spent`() {
        val budget = RecoveryBudget()
        assertEquals(3000L, budget.nextPacingDelayMs())
        assertEquals(6000L, budget.nextPacingDelayMs())
        assertEquals(12000L, budget.nextPacingDelayMs())
        assertEquals(24000L, budget.nextPacingDelayMs())
        assertNull(budget.nextPacingDelayMs())
    }

    @Test
    fun `pacing retries never consume the per-song budget`() {
        val budget = RecoveryBudget()
        repeat(4) { budget.nextPacingDelayMs() }
        assertNull(budget.nextPacingDelayMs())
        // Per-song budget is untouched: still a full 1 s / 2 s / 4 s.
        assertEquals(1000L, budget.nextRetryDelayMs())
        assertEquals(2000L, budget.nextRetryDelayMs())
        assertEquals(4000L, budget.nextRetryDelayMs())
        assertNull(budget.nextRetryDelayMs())
    }

    @Test
    fun `onReady resets every budget`() {
        val budget = RecoveryBudget()
        budget.nextRetryDelayMs()
        budget.nextPacingDelayMs()
        budget.recordFinalFailure()
        budget.onReady()
        assertEquals(1000L, budget.nextRetryDelayMs())
        assertEquals(3000L, budget.nextPacingDelayMs())
        assertTrue(budget.recordFinalFailure())
    }

    @Test
    fun `recordFinalFailure trips after five consecutive failures`() {
        val budget = RecoveryBudget()
        assertTrue(budget.recordFinalFailure())
        assertTrue(budget.recordFinalFailure())
        assertTrue(budget.recordFinalFailure())
        assertTrue(budget.recordFinalFailure())
        assertFalse(budget.recordFinalFailure())
    }
}

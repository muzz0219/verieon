package com.mozammil.verieon.domain.player

import androidx.media3.common.PlaybackException
import java.io.IOException
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Hotfix 2.2 — a cancelled coroutine is never an error, and no raw
 * exception text ever reaches the player screen.
 *
 * Regression test for the screenshot string "StandaloneCoroutine was
 * cancelled": that is a CancellationException message, and it must
 * map to null (nothing to show), not to a displayed error.
 *
 * The player-error mapping is tested through the (errorCode, cause)
 * overloads: constructing a real PlaybackException calls
 * SystemClock.elapsedRealtime(), which throws in plain JVM unit
 * tests — the PlaybackException overload in production is a thin
 * adapter over exactly this mapping.
 */
class PlaybackErrorsTest {

    @Test
    fun `cancellation maps to null - never displayed`() {
        assertNull(
            PlaybackErrors.humanMessage(
                CancellationException("StandaloneCoroutine was cancelled"),
            ),
        )
    }

    @Test
    fun `no raw exception text ever leaks into a shown message`() {
        val messages = listOf(
            PlaybackErrors.humanMessage(RuntimeException("StandaloneCoroutine was cancelled")),
            PlaybackErrors.humanMessage(IOException("timeout reading response")),
            PlaybackErrors.humanMessage(IllegalStateException("No streaming data (VISIONOS)")),
            PlaybackErrors.humanMessage(null),
            PlaybackErrors.humanMessageForPlayerError(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                IOException("reset"),
            ),
            PlaybackErrors.humanMessageForPlayerError(
                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                null,
            ),
        )
        for (message in messages) {
            assertTrue(message != null)
            assertFalse(message!!.contains("StandaloneCoroutine"))
            assertFalse(message.contains("Exception"))
        }
    }

    @Test
    fun `io failure maps to the connection sentence`() {
        assertEquals(
            PlaybackErrors.CONNECTION_MESSAGE,
            PlaybackErrors.humanMessage(IOException("Connection reset")),
        )
    }

    @Test
    fun `offline sentence passes through untouched`() {
        assertEquals(
            PlaybackErrors.OFFLINE_MESSAGE,
            PlaybackErrors.humanMessage(
                IllegalStateException(PlaybackErrors.OFFLINE_MESSAGE),
            ),
        )
    }

    @Test
    fun `renderer errors are deterministic - no retry`() {
        assertTrue(
            PlaybackErrors.isRendererError(
                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            ),
        )
        assertTrue(
            PlaybackErrors.isRendererError(
                PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
            ),
        )
        assertTrue(
            PlaybackErrors.isRendererError(
                PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED,
            ),
        )
        assertFalse(
            PlaybackErrors.isRendererError(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            ),
        )
    }

    @Test
    fun `renderer error maps to the device sentence`() {
        assertEquals(
            PlaybackErrors.DEVICE_MESSAGE,
            PlaybackErrors.humanMessageForPlayerError(
                PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
                null,
            ),
        )
    }

    @Test
    fun `network player error maps to the connection sentence`() {
        assertEquals(
            PlaybackErrors.CONNECTION_MESSAGE,
            PlaybackErrors.humanMessageForPlayerError(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                IOException("timeout"),
            ),
        )
    }
}

package com.mozammil.verieon.domain.player

import androidx.media3.common.PlaybackException
import java.io.IOException
import kotlinx.coroutines.CancellationException

/**
 * Hotfix 2.2 — human words for playback failures, and the rule that
 * a cancelled coroutine is NEVER an error.
 *
 * Root cause (Mode 1, proven from code — see PlayerManager):
 * the retry job is cancelled by a later [PlayerManager.playAt]
 * (`retryJob?.cancel()`), and the old `catch (e: Exception)` in
 * `playResolved` turned the resulting `CancellationException` into
 * the user-visible error — the literal string "StandaloneCoroutine
 * was cancelled" in the screenshot. A superseded job is not a
 * failure: it must die silently, and a real failure must say what
 * happened in plain words, never a raw exception class name.
 *
 * Pure Kotlin (only the Media3 error-code constants are touched),
 * unit-tested in CI — no Android framework calls here.
 */
object PlaybackErrors {

    /** Our own human sentences — the ONLY raw messages ever shown. */
    const val OFFLINE_MESSAGE = "You're offline — this song isn't downloaded"
    const val RETRYING_MESSAGE = "Connection hiccup — retrying…"

    const val CONNECTION_MESSAGE =
        "Couldn't load this song — check your connection and try again"
    const val LOAD_FAILED_MESSAGE = "Couldn't load this song — tap to retry"
    const val START_FAILED_MESSAGE = "Couldn't start playback — tap to retry"
    const val DEVICE_MESSAGE =
        "This song won't play on this device — try another song"

    /**
     * Human message for [cause], or null when there is nothing to
     * show. A [CancellationException] returns null — the job was
     * superseded (a newer play, a skip, a retry cancel), not failed.
     * Any other cause maps to a fixed human sentence by category;
     * the raw exception message is never returned, so no class name
     * or stack text can ever reach the player screen.
     */
    fun humanMessage(cause: Throwable?): String? {
        if (cause is CancellationException) return null
        if (cause == null) return START_FAILED_MESSAGE
        // Our own sentences pass through untouched.
        val raw = cause.message
        if (raw == OFFLINE_MESSAGE || raw == RETRYING_MESSAGE) return raw
        return when (cause) {
            is IOException -> CONNECTION_MESSAGE
            is IllegalStateException -> {
                // The resolve path wraps total failure in an
                // IllegalStateException whose message names the
                // last transport error — that is still a load
                // failure, not something to show raw.
                if (raw != null && looksLikeTransportFailure(raw)) {
                    CONNECTION_MESSAGE
                } else {
                    LOAD_FAILED_MESSAGE
                }
            }
            else -> START_FAILED_MESSAGE
        }
    }

    /** Human message for an ExoPlayer [PlaybackException]. Never null. */
    fun humanMessageForPlayerError(error: PlaybackException): String =
        humanMessageForPlayerError(error.errorCode, error.cause)

    /** Same mapping, over the code + cause — pure, unit-testable on the JVM. */
    fun humanMessageForPlayerError(errorCode: Int, cause: Throwable?): String {
        if (isConnectionError(errorCode, cause)) return CONNECTION_MESSAGE
        if (isRendererError(errorCode)) return DEVICE_MESSAGE
        return START_FAILED_MESSAGE
    }

    /**
     * True for a failure the retry-with-backoff loop should NOT burn
     * attempts on: a decoder / audio-track init failure is
     * deterministic for this device + format — re-resolving the same
     * stream three times just shows "retrying…" and then fails the
     * same way. Network / source errors keep the existing retry.
     */
    fun isRendererError(errorCode: Int): Boolean = when (errorCode) {
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
        PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
        PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED -> true
        else -> false
    }

    /** True when the player error is (probably) the network / source. */
    fun isConnectionError(error: PlaybackException): Boolean =
        isConnectionError(error.errorCode, error.cause)

    /** Same check, over the code + cause — pure, unit-testable on the JVM. */
    fun isConnectionError(errorCode: Int, cause: Throwable?): Boolean {
        if (cause is IOException) return true
        return when (errorCode) {
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
            PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
            PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE -> true
            else -> false
        }
    }

    private fun looksLikeTransportFailure(message: String): Boolean {
        val lower = message.lowercase()
        return "http " in lower || "timeout" in lower ||
            "connection" in lower || "network" in lower ||
            "unreachable" in lower || "eof" in lower
    }
}

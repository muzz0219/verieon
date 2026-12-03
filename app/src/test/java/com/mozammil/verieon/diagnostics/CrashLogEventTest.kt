package com.mozammil.verieon.diagnostics

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Hotfix 2.2 — [CrashLog.recordEvent] appends non-fatal playback
 * failures to the Diagnostics log (separate separator, same capped
 * file) so a silent failure still leaves a record the user can
 * share. Pure JVM: the formatter and the file append are tested
 * here; the thin Context-taking `recordEvent` wrapper just calls
 * them inside a runCatching.
 */
class CrashLogEventTest {

    @Test
    fun `formatEventReport carries tag detail and cause`() {
        val report = CrashLog.formatEventReport(
            tag = "playback:resolve",
            detail = "track=abc123 stream=<unresolved>",
            throwable = IllegalStateException("Could not load this song"),
            timestampMs = 1_700_000_000_000L,
        )
        assertTrue(report.contains("playback:resolve"))
        assertTrue(report.contains("track=abc123"))
        assertTrue(report.contains("IllegalStateException"))
        assertFalse(report.contains("--- crash ---"))
    }

    @Test
    fun `formatEventReport without a cause is still a complete entry`() {
        val report = CrashLog.formatEventReport(
            tag = "playback:resolve:empty",
            detail = "track=abc123 resolved=false",
            throwable = null,
            timestampMs = 1_700_000_000_000L,
        )
        assertTrue(report.contains("playback:resolve:empty"))
        assertTrue(report.contains("track=abc123"))
    }

    @Test
    fun `event appends use their own separator in the shared file`() {
        val file = File.createTempFile("octave-crash-log", ".txt")
        try {
            CrashLog.writeCrashReport(file, "first crash\n")
            CrashLog.writeCrashReport(
                file,
                CrashLog.formatEventReport(
                    tag = "playback:playerError",
                    detail = "track=abc123 itag=251 errorCode=3001",
                    throwable = null,
                    timestampMs = 1_700_000_000_000L,
                ),
                separator = "\n--- playback event ---\n",
            )
            val text = file.readText()
            assertTrue(text.contains("first crash"))
            assertTrue(text.contains("playback:playerError"))
            assertTrue(text.contains("itag=251"))
            assertTrue(text.contains("--- playback event ---"))
            assertTrue(text.contains("--- crash ---"))
        } finally {
            file.delete()
        }
    }
}

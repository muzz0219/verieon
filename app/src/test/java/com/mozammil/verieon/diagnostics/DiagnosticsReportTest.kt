package com.mozammil.verieon.diagnostics

import com.mozammil.verieon.data.innertube.ResolutionAttempt
import com.mozammil.verieon.data.innertube.ResolutionRecord
import com.mozammil.verieon.data.innertube.StreamFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Hotfix 2.3 — the "Copy report" text (extracted as pure logic so
 * it is unit-testable): the crash log MUST be in the report — the
 * 2.2 report omitted it entirely — with the last event line up
 * front, and each resolve attempt's raw /player outcome.
 */
class DiagnosticsReportTest {

    private fun report(crashLog: String?) = DiagnosticsReport.build(
        versionName = "1.0",
        versionCode = 1L,
        gitCommit = "abc1234",
        buildDate = "2026-11-30",
        sliceName = "2.3",
        signingFingerprint = "AA:BB",
        clientConfig = "bundled config",
        httpProtocol = "h2",
        servicesSummary = "All services up",
        resolutions = listOf(
            ResolutionRecord(
                videoId = "abc123",
                recordedAtMs = 1_000L,
                attempts = listOf(
                    ResolutionAttempt(
                        client = "VISIONOS",
                        result = "ok",
                        httpStatus = null,
                        error = null,
                        pass = "pass-1",
                        durationMs = 184L,
                        playabilityStatus = "OK",
                        hasStreamingData = true,
                        audioFormatCount = 12,
                        adaptiveFormatCount = 18,
                    ),
                ),
                winnerClient = "VISIONOS",
                winnerFormat = StreamFormat(
                    itag = 251,
                    mimeType = "audio/webm; codecs=\"opus\"",
                    bitrate = 136_000L,
                    url = "https://example.googlevideo.com/a",
                ),
                winnerPass = "pass-1",
            ),
        ),
        bluetoothInfo = "No Bluetooth audio device connected",
        offloadInfo = "Off (player opts out — Echo default). Output 48000 Hz, 192 frames/buffer.",
        crashLog = crashLog,
    )

    @Test
    fun `crash log is included with last event line`() {
        val log = "--- playback event ---\n" +
            "Playback event — 2026-11-30 04:00:00 [play]\n" +
            "about to play abc123 itag 251\n"
        val text = report(log)
        assertTrue(text.contains("Crash log:"))
        assertTrue(
            text.contains(
                "Last event: Playback event — 2026-11-30 04:00:00 [play]",
            ),
        )
        assertTrue(text.contains("about to play abc123 itag 251"))
    }

    @Test
    fun `empty crash log says no crashes recorded`() {
        val text = report(null)
        assertTrue(text.contains("Crash log:"))
        assertTrue(text.contains("No crashes recorded."))
        assertFalse(text.contains("Last event:"))
    }

    @Test
    fun `resolve attempt outcome is in the report`() {
        val text = report(null)
        assertTrue(text.contains("VISIONOS: ok (pass-1, 184 ms)"))
        assertTrue(text.contains("OK · streaming data yes · 12 audio / 18 adaptive"))
    }

    @Test
    fun `CrashLog lastEventLine picks the newest header`() {
        val log = "--- crash ---\n" +
            "Verieon crash — 2026-11-29 10:00:00\n" +
            "java.lang.RuntimeException: boom\n" +
            "--- playback event ---\n" +
            "Playback event — 2026-11-30 04:00:00 [play]\n" +
            "about to play abc123 itag 251\n"
        assertEquals(
            "Playback event — 2026-11-30 04:00:00 [play]",
            CrashLog.lastEventLine(log),
        )
        assertNull(CrashLog.lastEventLine(null))
        assertNull(CrashLog.lastEventLine(""))
    }

    @Test
    fun `CrashLog tail keeps the newest entries`() {
        val log = "a".repeat(5000)
        val tail = CrashLog.tail(log)
        assertTrue(tail.startsWith("… earlier entries trimmed …"))
        assertTrue(tail.length <= 4000 + 40)
        assertTrue(tail.endsWith("a".repeat(100)))
        assertEquals("short", CrashLog.tail("short"))
        assertEquals("", CrashLog.tail(null))
    }
}

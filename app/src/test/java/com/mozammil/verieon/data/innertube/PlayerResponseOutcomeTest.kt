package com.mozammil.verieon.data.innertube

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Hotfix 2.3 — the raw /player outcome recorded per client for
 * Diagnostics: playability status + reason, streamingData presence,
 * format counts, the SABR-only flag, and the 6-hour expiry default.
 */
class PlayerResponseOutcomeTest {

    @Test
    fun `OK response with direct urls`() {
        val root = JSONObject(
            """
            {
              "playabilityStatus": {"status": "OK"},
              "streamingData": {
                "expiresInSeconds": "18000",
                "adaptiveFormats": [
                  {"itag": 251, "mimeType": "audio/webm; codecs=\"opus\"", "url": "https://example.googlevideo.com/a"},
                  {"itag": 140, "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "signatureCipher": "s=abc&url=https://example.googlevideo.com/b"}
                ],
                "formats": [
                  {"itag": 18, "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"", "url": "https://example.googlevideo.com/c"}
                ]
              }
            }
            """.trimIndent(),
        )
        val outcome = InnerTubeParsers.describePlayerResponse(root)
        assertEquals("OK", outcome.playabilityStatus)
        assertNull(outcome.playabilityReason)
        assertTrue(outcome.hasStreamingData)
        assertEquals(2, outcome.audioFormatCount)
        assertEquals(2, outcome.adaptiveFormatCount)
        assertEquals(2, outcome.directUrlCount)
        assertEquals(1, outcome.cipherCount)
        assertFalse(outcome.sabrOnly)
        assertEquals(18_000L, outcome.expiresInSeconds)
    }

    @Test
    fun `LOGIN_REQUIRED without streaming data`() {
        val root = JSONObject(
            """
            {
              "playabilityStatus": {
                "status": "LOGIN_REQUIRED",
                "reason": "Sign in to confirm you're not a bot"
              }
            }
            """.trimIndent(),
        )
        val outcome = InnerTubeParsers.describePlayerResponse(root)
        assertEquals("LOGIN_REQUIRED", outcome.playabilityStatus)
        assertEquals("Sign in to confirm you're not a bot", outcome.playabilityReason)
        assertFalse(outcome.hasStreamingData)
        assertEquals(0, outcome.audioFormatCount)
        assertEquals(0, outcome.adaptiveFormatCount)
        assertEquals(0, outcome.directUrlCount)
        assertEquals(0, outcome.cipherCount)
        assertFalse(outcome.sabrOnly)
        assertEquals(21600L, outcome.expiresInSeconds)
    }

    @Test
    fun `SABR-only when formats carry neither urls nor ciphers`() {
        val root = JSONObject(
            """
            {
              "playabilityStatus": {"status": "OK"},
              "streamingData": {
                "adaptiveFormats": [
                  {"itag": 251, "mimeType": "audio/webm; codecs=\"opus\""},
                  {"itag": 140, "mimeType": "audio/mp4; codecs=\"mp4a.40.2\""}
                ]
              }
            }
            """.trimIndent(),
        )
        val outcome = InnerTubeParsers.describePlayerResponse(root)
        assertTrue(outcome.hasStreamingData)
        assertEquals(2, outcome.audioFormatCount)
        assertEquals(0, outcome.directUrlCount)
        assertEquals(0, outcome.cipherCount)
        assertTrue(outcome.sabrOnly)
        // No expiresInSeconds served: Echo's 6-hour default.
        assertEquals(21600L, outcome.expiresInSeconds)
    }

    @Test
    fun `empty response is not SABR-only`() {
        val outcome = InnerTubeParsers.describePlayerResponse(JSONObject("{}"))
        assertNull(outcome.playabilityStatus)
        assertFalse(outcome.hasStreamingData)
        assertFalse(outcome.sabrOnly)
        assertEquals(21600L, outcome.expiresInSeconds)
    }

    @Test
    fun `zero expiry falls back to the 6-hour default`() {
        // A present-but-zero expiresInSeconds would mint streams
        // that are born expired (isExpired is true at once) — the
        // video picker then offers nothing and the player sits
        // black with no error. Treat it like a missing value.
        val root = JSONObject(
            """
            {
              "playabilityStatus": {"status": "OK"},
              "streamingData": {
                "expiresInSeconds": 0,
                "formats": [
                  {"itag": 18, "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"", "url": "https://example.googlevideo.com/c"}
                ]
              }
            }
            """.trimIndent(),
        )
        val outcome = InnerTubeParsers.describePlayerResponse(root)
        assertEquals(21600L, outcome.expiresInSeconds)
    }

    @Test
    fun `negative expiry falls back to the 6-hour default`() {
        val root = JSONObject(
            """
            {
              "playabilityStatus": {"status": "OK"},
              "streamingData": {
                "expiresInSeconds": -5,
                "formats": [
                  {"itag": 18, "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"", "url": "https://example.googlevideo.com/c"}
                ]
              }
            }
            """.trimIndent(),
        )
        val outcome = InnerTubeParsers.describePlayerResponse(root)
        assertEquals(21600L, outcome.expiresInSeconds)
    }

    @Test
    fun `outcomeSummary renders the human line`() {
        val ok = ResolutionAttempt(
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
        )
        assertEquals(
            "OK · streaming data yes · 12 audio / 18 adaptive",
            ok.outcomeSummary(),
        )
        val login = ResolutionAttempt(
            client = "ANDROID",
            result = "failed",
            httpStatus = null,
            error = null,
            pass = "pass-1",
            durationMs = 210L,
            playabilityStatus = "LOGIN_REQUIRED",
            playabilityReason = "Sign in to confirm you're not a bot",
            hasStreamingData = false,
            sabrOnly = false,
        )
        assertEquals(
            "LOGIN_REQUIRED — Sign in to confirm you're not a bot · no streaming data",
            login.outcomeSummary(),
        )
        val sabr = ResolutionAttempt(
            client = "WEB_REMIX",
            result = "failed",
            httpStatus = null,
            error = null,
            pass = "pass-1",
            durationMs = 300L,
            playabilityStatus = "OK",
            hasStreamingData = true,
            audioFormatCount = 4,
            adaptiveFormatCount = 4,
            sabrOnly = true,
        )
        assertEquals(
            "OK · streaming data yes · 4 audio / 4 adaptive · SABR-only",
            sabr.outcomeSummary(),
        )
        // Nothing recorded: no line.
        val blank = ResolutionAttempt(
            client = "TVHTML5",
            result = "failed",
            httpStatus = null,
            error = null,
            pass = "pass-1",
            durationMs = 100L,
        )
        assertNull(blank.outcomeSummary())
    }
}

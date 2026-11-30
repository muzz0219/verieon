package com.mozammil.verieon.data.innertube

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * Ring-buffer tests for the resolution-attempt log (Slice 2.1c,
 * ARCHITECTURE.md §6.1.1). Pure in-memory behaviour — no network,
 * no Android framework.
 */
class ResolutionLogTest {

    @Before
    fun setUp() {
        ResolutionLog.clear()
    }

    @After
    fun tearDown() {
        ResolutionLog.clear()
    }

    private fun record(videoId: String) {
        ResolutionLog.record(
            ResolutionRecord(
                videoId = videoId,
                recordedAtMs = 0L,
                attempts = listOf(
                    ResolutionAttempt(
                        client = "VISIONOS",
                        result = "audio-only",
                        httpStatus = null,
                        error = null,
                        durationMs = 120L,
                        pass = "pass-1",
                    ),
                ),
                winnerClient = "VISIONOS",
                winnerFormat = StreamFormat(
                    251,
                    "audio/webm; codecs=\"opus\"",
                    160_000,
                    "url-251",
                ),
                winnerPass = "pass-1",
            ),
        )
    }

    @Test
    fun snapshotReturnsRecordsInOrder() {
        record("video-a")
        record("video-b")
        val snapshot = ResolutionLog.snapshot()
        assertEquals(2, snapshot.size)
        assertEquals("video-a", snapshot[0].videoId)
        assertEquals("video-b", snapshot[1].videoId)
        assertEquals("pass-1", snapshot[0].winnerPass)
        assertEquals(251, snapshot[0].winnerFormat?.itag)
    }

    @Test
    fun ringBufferKeepsOnlyLastFifty() {
        repeat(55) { i -> record("video-$i") }
        val snapshot = ResolutionLog.snapshot()
        assertEquals(50, snapshot.size)
        assertEquals("video-5", snapshot.first().videoId)
        assertEquals("video-54", snapshot.last().videoId)
    }
}

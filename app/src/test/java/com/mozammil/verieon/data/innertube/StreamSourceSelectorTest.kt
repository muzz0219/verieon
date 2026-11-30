package com.mozammil.verieon.data.innertube

import com.mozammil.verieon.model.AudioQuality
import com.mozammil.verieon.model.StreamSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Stream-source selection tests (Slice F, R-STREAM — ARCHITECTURE.md §9.5).
 * AUTO must reproduce the verified 2.1b behaviour exactly; BEST_QUALITY
 * must fail honestly instead of silently serving AAC or combined.
 */
class StreamSourceSelectorTest {

    private fun opus251() = StreamFormat(
        itag = 251,
        mimeType = "audio/webm; codecs=\"opus\"",
        bitrate = 160_000L,
        url = "https://example.com/251",
    )

    private fun aac140() = StreamFormat(
        itag = 140,
        mimeType = "audio/mp4; codecs=\"mp4a.40.2\"",
        bitrate = 128_000L,
        url = "https://example.com/140",
    )

    private fun combined18() = StreamFormat(
        itag = 18,
        mimeType = "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"",
        bitrate = 96_000L,
        url = "https://example.com/18",
    )

    private fun selector(mode: StreamSource) =
        StreamSourceSelector(mode, AudioQuality.HIGH, dataSaver = false)

    @Test
    fun autoWinsAudioOnlyOnFirstClient() {
        val result = selector(StreamSource.AUTO)
            .consider(listOf(opus251(), aac140(), combined18()), "VISIONOS")
        assertEquals(251, result.win?.format?.itag)
        assertEquals("pass-1", result.win?.pass)
        assertEquals("VISIONOS", result.win?.clientName)
        assertEquals("audio-only", result.attemptResult)
    }

    @Test
    fun autoRemembersCombinedAndFallsBackAfterChain() {
        val sel = selector(StreamSource.AUTO)
        val first = sel.consider(listOf(combined18()), "VISIONOS")
        assertNull(first.win)
        assertEquals("combined-only", first.attemptResult)

        // A later client with no formats changes nothing.
        val second = sel.consider(emptyList(), "ANDROID_VR")
        assertNull(second.win)
        assertEquals("no-formats", second.attemptResult)

        val fallback = sel.fallback()
        assertEquals(18, fallback?.format?.itag)
        assertEquals("pass-2", fallback?.pass)
        assertEquals("VISIONOS", fallback?.clientName)
        assertTrue(sel.allowLegacyFallback)
    }

    @Test
    fun autoWithNoFormatsAnywhereHasNoFallback() {
        val sel = selector(StreamSource.AUTO)
        sel.consider(emptyList(), "VISIONOS")
        assertNull(sel.fallback())
    }

    @Test
    fun bestQualityWinsOpusOnly() {
        val result = selector(StreamSource.BEST_QUALITY)
            .consider(listOf(opus251(), aac140()), "VISIONOS")
        assertEquals(251, result.win?.format?.itag)
        assertEquals("audio-only", result.attemptResult)
    }

    @Test
    fun bestQualityRejectsAacAndCombinedHonestly() {
        val sel = selector(StreamSource.BEST_QUALITY)
        val aac = sel.consider(listOf(aac140()), "VISIONOS")
        assertNull(aac.win)
        assertEquals("no-opus-audio", aac.attemptResult)

        val combined = sel.consider(listOf(combined18()), "ANDROID_VR")
        assertNull(combined.win)
        assertEquals("no-formats", combined.attemptResult)

        assertNull(sel.fallback())
        assertFalse(sel.allowLegacyFallback)
    }

    @Test
    fun compatibilityWinsCombinedPreferringItag18() {
        val sel = selector(StreamSource.COMPATIBILITY)
        val result = sel.consider(listOf(opus251(), combined18()), "VISIONOS")
        assertEquals(18, result.win?.format?.itag)
        assertEquals("pass-2", result.win?.pass)
        assertEquals("combined-only", result.attemptResult)
    }

    @Test
    fun compatibilityFallsBackToAudioOnly() {
        val sel = selector(StreamSource.COMPATIBILITY)
        val first = sel.consider(listOf(opus251()), "VISIONOS")
        assertNull(first.win)
        assertEquals("audio-only", first.attemptResult)

        val fallback = sel.fallback()
        assertEquals(251, fallback?.format?.itag)
        assertEquals("pass-1", fallback?.pass)
        assertTrue(sel.allowLegacyFallback)
    }
}

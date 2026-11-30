package com.mozammil.verieon.data.innertube

import com.mozammil.verieon.model.AudioQuality
import com.mozammil.verieon.model.StreamSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * "Best available" quality (Integrations leftover, 1 Dec 2026 —
 * the real YouTube-side outcome of the 320 kbps extension
 * setting): AUTO mode tries every client and the highest-bitrate
 * audio-only stream wins, instead of the first client's.
 */
class StreamSourceSelectorBestTest {

    private fun opus251() = StreamFormat(
        itag = 251,
        mimeType = "audio/webm; codecs=\"opus\"",
        bitrate = 160_000L,
        url = "https://example.com/251",
    )

    private fun aac141() = StreamFormat(
        itag = 141,
        mimeType = "audio/mp4; codecs=\"mp4a.40.2\"",
        bitrate = 256_000L,
        url = "https://example.com/141",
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

    private fun bestSelector() =
        StreamSourceSelector(StreamSource.AUTO, AudioQuality.BEST, dataSaver = false)

    @Test
    fun bestDoesNotStopAtFirstAudioOnly() {
        val sel = bestSelector()
        // First client serves only 128 kbps AAC: no win yet.
        val first = sel.consider(listOf(aac140()), "VISIONOS")
        assertNull(first.win)
        assertEquals("audio-only", first.attemptResult)
        // A later client serves 160 kbps Opus: still no win yet.
        val second = sel.consider(listOf(opus251()), "ANDROID_VR")
        assertNull(second.win)
        // End of chain: the best audio-only stream wins.
        val fallback = sel.fallback()
        assertEquals(251, fallback?.format?.itag)
        assertEquals("best", fallback?.pass)
        assertEquals("ANDROID_VR", fallback?.clientName)
    }

    @Test
    fun bestTakesHighestBitrateAcrossClients() {
        val sel = bestSelector()
        sel.consider(listOf(opus251()), "VISIONOS")
        sel.consider(listOf(aac141()), "ANDROID_VR")
        val fallback = sel.fallback()
        assertEquals(141, fallback?.format?.itag)
        assertEquals("best", fallback?.pass)
    }

    @Test
    fun bestFallsBackToCombinedWhenNoAudioAnywhere() {
        val sel = bestSelector()
        sel.consider(listOf(combined18()), "VISIONOS")
        sel.consider(emptyList(), "ANDROID_VR")
        val fallback = sel.fallback()
        assertEquals(18, fallback?.format?.itag)
        assertEquals("pass-2", fallback?.pass)
    }

    @Test
    fun bestQualityDoesNotChangeBestQualityMode() {
        // BEST_QUALITY stays Opus-only even with BEST quality.
        val sel = StreamSourceSelector(
            StreamSource.BEST_QUALITY,
            AudioQuality.BEST,
            dataSaver = false,
        )
        val result = sel.consider(listOf(aac140(), opus251()), "VISIONOS")
        assertEquals(251, result.win?.format?.itag)
        assertEquals("pass-1", result.win?.pass)
    }

    @Test
    fun audioQualityFromKey() {
        assertEquals(AudioQuality.BEST, AudioQuality.fromKey("best"))
        assertEquals(AudioQuality.HIGH, AudioQuality.fromKey("high"))
        assertEquals(AudioQuality.AUTO, AudioQuality.fromKey("auto"))
        // Unknown stored values resolve to HIGH, as before.
        assertEquals(AudioQuality.HIGH, AudioQuality.fromKey("nope"))
        assertEquals(AudioQuality.HIGH, AudioQuality.fromKey(null))
    }
}

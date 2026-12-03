package com.mozammil.verieon.data.innertube

import com.mozammil.verieon.model.AudioQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Format-ranking tests (ARCHITECTURE.md §6.1/§12.2, Slice 2.1b).
 * Pure ranking on [StreamFormat] — no network, no Android framework.
 * Note: CI does not run unit tests yet (`assembleDebug` only);
 * `testDebugUnitTest` in CI lands in Slice F.
 */
class AudioFormatPickerTest {

    private val itag141 = StreamFormat(141, "audio/mp4; codecs=\"mp4a.40.2\"", 256_000, "url-141")
    private val itag251 = StreamFormat(251, "audio/webm; codecs=\"opus\"", 160_000, "url-251")
    private val itag140 = StreamFormat(140, "audio/mp4; codecs=\"mp4a.40.2\"", 128_000, "url-140")
    private val itag18 = StreamFormat(18, "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"", 96_000, "url-18")
    private val itag22 = StreamFormat(22, "video/mp4; codecs=\"avc1.64001F, mp4a.40.2\"", 192_000, "url-22")
    private val cipherOnly = StreamFormat(251, "audio/webm; codecs=\"opus\"", 160_000, "")

    @Test
    fun highPicksHighestBitrateAudioOnly() {
        val pick = AudioFormatPicker.pick(
            listOf(itag140, itag251, itag141, itag18),
            AudioQuality.HIGH, dataSaver = false,
        )
        assertEquals(itag141, pick.audioOnly)
    }

    @Test
    fun combinedIsOnlyAFallback() {
        val pick = AudioFormatPicker.pick(
            listOf(itag141, itag18, itag22),
            AudioQuality.HIGH, dataSaver = false,
        )
        assertEquals(itag141, pick.audioOnly)
        assertEquals(itag22, pick.combined)
    }

    @Test
    fun combinedOnlyClientYieldsCombinedNotAudio() {
        val pick = AudioFormatPicker.pick(
            listOf(itag18, itag22),
            AudioQuality.HIGH, dataSaver = false,
        )
        assertNull(pick.audioOnly)
        assertEquals(itag22, pick.combined)
    }

    @Test
    fun autoWithDataSaverPicksLowestAudioOnly() {
        val pick = AudioFormatPicker.pick(
            listOf(itag141, itag251, itag140),
            AudioQuality.AUTO, dataSaver = true,
        )
        assertEquals(itag140, pick.audioOnly)
    }

    @Test
    fun autoWithoutDataSaverPicksHighest() {
        val pick = AudioFormatPicker.pick(
            listOf(itag140, itag251, itag141),
            AudioQuality.AUTO, dataSaver = false,
        )
        assertEquals(itag141, pick.audioOnly)
    }

    @Test
    fun entriesWithoutDirectUrlAreSkipped() {
        val pick = AudioFormatPicker.pick(
            listOf(cipherOnly, itag140),
            AudioQuality.HIGH, dataSaver = false,
        )
        assertEquals(itag140, pick.audioOnly)
    }

    @Test
    fun legacyPickPrefersAudioThenLightestCombined() {
        assertEquals(
            itag141,
            AudioFormatPicker.legacyPick(listOf(itag18, itag141, itag22)),
        )
        assertEquals(
            itag18,
            AudioFormatPicker.legacyPick(listOf(itag22, itag18)),
        )
        assertNull(AudioFormatPicker.legacyPick(listOf(cipherOnly)))
    }

    @Test
    fun betterCombinedKeepsHighestUnlessDataSaver() {
        assertEquals(
            itag22,
            AudioFormatPicker.betterCombined(itag18, itag22, AudioQuality.HIGH, false),
        )
        assertEquals(
            itag18,
            AudioFormatPicker.betterCombined(itag22, itag18, AudioQuality.AUTO, true),
        )
    }

    @Test
    fun displayLabelShowsCodecItagAndBitrate() {
        // Slice 2.1c: the line Now Playing shows when show_codec is on.
        assertEquals("Opus 251 · ~160 kbps", itag251.displayLabel())
        assertEquals("AAC 140 · ~128 kbps", itag140.displayLabel())
        assertEquals("AAC 141 · ~256 kbps", itag141.displayLabel())
        assertEquals("AAC 18 · ~96 kbps", itag18.displayLabel())
    }
}

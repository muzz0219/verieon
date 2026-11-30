package com.mozammil.verieon.domain.player

import com.mozammil.verieon.data.innertube.AudioFormatPicker
import com.mozammil.verieon.data.innertube.StreamFormat
import com.mozammil.verieon.model.AudioQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Player & Audio settings tests (fix/player-audio, Echo #131–#160).
 * Pure logic — no network, no Android framework, no player.
 */
class PlayerAudioSettingsTest {

    private val itag141 = StreamFormat(141, "audio/mp4; codecs=\"mp4a.40.2\"", 256_000, "url-141")
    private val itag251 = StreamFormat(251, "audio/webm; codecs=\"opus\"", 160_000, "url-251")
    private val itag140 = StreamFormat(140, "audio/mp4; codecs=\"mp4a.40.2\"", 128_000, "url-140")
    private val itag139 = StreamFormat(139, "audio/mp4; codecs=\"mp4a.40.2\"", 48_000, "url-139")

    // --- Quality ceilings (#131/#132) ---

    @Test
    fun ceilingKeepsOnlyFormatsAtOrUnderTheCap() {
        val capped = AudioFormatPicker.applyCeiling(
            listOf(itag141, itag251, itag140), 128_000,
        )
        assertEquals(listOf(itag140), capped)
    }

    @Test
    fun noCeilingKeepsEverything() {
        val formats = listOf(itag141, itag251, itag140)
        assertEquals(formats, AudioFormatPicker.applyCeiling(formats, null))
    }

    @Test
    fun ceilingBelowEveryFormatStillPlaysTheLowest() {
        // A ceiling must never block playback: when nothing fits,
        // the single lowest format is returned.
        val capped = AudioFormatPicker.applyCeiling(
            listOf(itag141, itag251), 64_000,
        )
        assertEquals(listOf(itag251), capped)
    }

    @Test
    fun pickHonoursTheCeiling() {
        val pick = AudioFormatPicker.pick(
            listOf(itag141, itag251, itag140),
            AudioQuality.HIGH, dataSaver = false, maxBitrateBps = 128_000,
        )
        assertEquals(itag140, pick.audioOnly)
    }

    // --- Crossfade maths (#136/#137) ---

    @Test
    fun fadeOutIsFullVolumeBeforeTheFadeWindow() {
        assertEquals(1.0f, crossfadeOutFactor(100_000, 180_000, 10_000))
    }

    @Test
    fun fadeOutIsHalfwayHalfwayThroughTheWindow() {
        assertEquals(0.5f, crossfadeOutFactor(175_000, 180_000, 10_000))
    }

    @Test
    fun fadeOutReachesSilenceAtTheEnd() {
        assertEquals(0.0f, crossfadeOutFactor(180_000, 180_000, 10_000))
    }

    @Test
    fun fadeOutWithNoFadeLengthIsFullVolume() {
        assertEquals(1.0f, crossfadeOutFactor(179_000, 180_000, 0))
    }

    @Test
    fun fadeInStartsSilentAndReachesFullVolume() {
        assertEquals(0.0f, crossfadeInFactor(0, 5_000))
        assertEquals(0.5f, crossfadeInFactor(2_500, 5_000))
        assertEquals(1.0f, crossfadeInFactor(5_000, 5_000))
        assertEquals(1.0f, crossfadeInFactor(9_999, 5_000))
    }

    // --- AutoMix duration (#139) ---

    @Test
    fun automixDurationIsTenPercentClampedToThreeToEightSeconds() {
        assertEquals(8_000L, automixDurationMs(180_000)) // 3-min song: capped
        assertEquals(4_000L, automixDurationMs(40_000)) // 40 s clip: 10%
        assertEquals(3_000L, automixDurationMs(20_000)) // 20 s clip: floored
        assertEquals(5_000L, automixDurationMs(0)) // unknown length: default
    }

    @Test
    fun automixDebugInfoIsHonestAboutBeatAnalysis() {
        // Beat analysis is unavailable in this build — the debug
        // info must say so, never claim a beat-matched mix.
        val info = AutomixDebugInfo(mode = "AutoMix", durationMs = 5_000)
        assertTrue(!info.beatAnalysisAvailable)
        assertTrue(info.fallbackReason.isNotBlank())
    }

    // --- Seek add-up (#160) ---

    @Test
    fun firstTapStepsTenSecondsFromTheCurrentPosition() {
        val seek = SeekAddUp()
        assertEquals(70_000L, seek.target(currentPositionMs = 60_000, direction = 1, nowMs = 1_000))
    }

    @Test
    fun quickRepeatTapsKeepAddingToTheSameTarget() {
        val seek = SeekAddUp()
        assertEquals(70_000L, seek.target(60_000, 1, 1_000))
        // The player has barely moved (60_100) — the second tap
        // still adds to the pending 70 s target, not to 60_100.
        assertEquals(80_000L, seek.target(60_100, 1, 1_400))
        assertEquals(90_000L, seek.target(60_200, 1, 1_800))
    }

    @Test
    fun tapAfterTheWindowStartsFreshFromTheCurrentPosition() {
        val seek = SeekAddUp()
        assertEquals(70_000L, seek.target(60_000, 1, 1_000))
        // 3 s later — past the 1.5 s window — a fresh target.
        assertEquals(75_000L, seek.target(65_000, 1, 4_000))
    }

    @Test
    fun oppositeDirectionStartsFresh() {
        val seek = SeekAddUp()
        assertEquals(70_000L, seek.target(60_000, 1, 1_000))
        assertEquals(50_000L, seek.target(60_000, -1, 1_200))
    }

    @Test
    fun resetInvalidatesThePendingTarget() {
        val seek = SeekAddUp()
        assertEquals(70_000L, seek.target(60_000, 1, 1_000))
        seek.reset()
        assertEquals(80_000L, seek.target(70_000, 1, 1_200))
    }

    @Test
    fun backTapsAddUpToo() {
        val seek = SeekAddUp()
        assertEquals(50_000L, seek.target(60_000, -1, 1_000))
        assertEquals(40_000L, seek.target(59_900, -1, 1_300))
    }
}

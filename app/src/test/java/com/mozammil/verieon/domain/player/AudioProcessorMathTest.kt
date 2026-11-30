package com.mozammil.verieon.domain.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Slice 2.5: the DSP maths behind the three audio processors. */
class AudioProcessorMathTest {

    @Test
    fun `silence rms is zero for digital silence`() {
        assertEquals(0f, SilenceSkipMath.rms(ShortArray(4410), 4410))
    }

    @Test
    fun `silence rms is near full scale for a maxed-out chunk`() {
        val chunk = ShortArray(4410) { 32767 }
        val rms = SilenceSkipMath.rms(chunk, 4410)
        assertTrue(rms > 0.9f)
    }

    @Test
    fun `silence rms of a quiet chunk is below the threshold`() {
        val chunk = ShortArray(4410) { 50 }
        assertTrue(SilenceSkipMath.rms(chunk, 4410) < SilenceSkipMath.SILENCE_THRESHOLD)
    }

    @Test
    fun `silence rms of a loud chunk is above the threshold`() {
        val chunk = ShortArray(4410) { 8000 }
        assertTrue(SilenceSkipMath.rms(chunk, 4410) > SilenceSkipMath.SILENCE_THRESHOLD)
    }

    @Test
    fun `fade mode waits longer than instant mode`() {
        assertTrue(
            SilenceSkipMath.minSilenceMs(SkipSilenceMode.FADE) >
                SilenceSkipMath.minSilenceMs(SkipSilenceMode.INSTANT),
        )
    }

    @Test
    fun `zero width leaves stereo untouched`() {
        val (l, r) = StereoWidenMath.processPair(10000, 2000, 0.0f)
        assertEquals(10000.toShort(), l)
        assertEquals(2000.toShort(), r)
    }

    @Test
    fun `full width doubles the side signal`() {
        // mid = 6000, side = 4000 → widened side 8000 → L 14000, R −2000.
        val (l, r) = StereoWidenMath.processPair(10000, 2000, 1.0f)
        assertEquals(14000.toShort(), l)
        assertEquals((-2000).toShort(), r)
    }

    @Test
    fun `identical channels stay identical at any width`() {
        val (l, r) = StereoWidenMath.processPair(5000, 5000, 1.0f)
        assertEquals(5000.toShort(), l)
        assertEquals(5000.toShort(), r)
    }

    @Test
    fun `widener clamps to 16-bit range`() {
        val (l, r) = StereoWidenMath.processPair(30000, -30000, 1.0f)
        assertEquals(32767.toShort(), l)
        assertEquals((-32768).toShort(), r)
    }

    @Test
    fun `compressor passes quiet signals at unity`() {
        assertEquals(1.0f, CompressorMath.targetGain(0.05f))
        assertEquals(1.0f, CompressorMath.targetGain(CompressorMath.THRESHOLD_LINEAR))
    }

    @Test
    fun `compressor reduces gain above the threshold`() {
        val gain = CompressorMath.targetGain(0.9f)
        assertTrue(gain < 1.0f)
        assertTrue(gain > 0f)
        // Louder input → more reduction.
        assertTrue(CompressorMath.targetGain(0.9f) < CompressorMath.targetGain(0.3f))
    }

    @Test
    fun `compressor state attenuates a sustained loud tone`() {
        val state = CompressorState(sampleRate = 44100)
        var settled = 0.0f
        repeat(20000) { settled = state.process(0.9f) }
        // Settled (after the attack time) the loud tone is compressed
        // well below the raw 0.9, even with the +3 dB makeup. The
        // first samples pass nearly untouched — that is what attack
        // time means — so the settled value is the assertion, not the max.
        assertTrue(settled < 0.5f)
        assertTrue(settled > 0.1f)
    }

    @Test
    fun `compressor state passes a quiet tone with makeup only`() {
        val state = CompressorState(sampleRate = 44100)
        var last = 0.0f
        repeat(20000) { last = state.process(0.05f) }
        // Quiet stays quiet: makeup (+3 dB) but no compression.
        assertTrue(last > 0.04f && last < 0.09f)
    }
}

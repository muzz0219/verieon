package com.mozammil.verieon.domain.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Slice 2.5: EQ presets resample to any band count; the per-song document round-trips. */
class EqPresetsTest {

    @Test
    fun `flat is zero at every band count`() {
        listOf(1, 3, 5, 7).forEach { count ->
            assertEquals(List(count) { 0 }, EqPresets.gainsForBandCount("flat", count))
        }
    }

    @Test
    fun `bass boosts the low bands and cuts the top`() {
        val gains = EqPresets.gainsForBandCount("bass", 5)
        assertEquals(listOf(900, 600, 0, -200, -300), gains)
    }

    @Test
    fun `treble boosts the high bands`() {
        val gains = EqPresets.gainsForBandCount("treble", 5)
        assertEquals(listOf(-300, -200, 0, 500, 800), gains)
    }

    @Test
    fun `vocal lifts the mids`() {
        val gains = EqPresets.gainsForBandCount("vocal", 5)
        assertEquals(listOf(-400, 0, 500, 600, 100), gains)
    }

    @Test
    fun `the same curve resamples to 3 bands`() {
        // Positions 0, 0.5, 1.0 of the bass curve: 900, 0, -300.
        assertEquals(listOf(900, 0, -300), EqPresets.gainsForBandCount("bass", 3))
    }

    @Test
    fun `a single band is always flat`() {
        assertEquals(listOf(0), EqPresets.gainsForBandCount("bass", 1))
    }

    @Test
    fun `unknown preset falls back to flat`() {
        assertEquals(listOf(0, 0, 0), EqPresets.gainsForBandCount("nope", 3))
    }

    @Test
    fun `gain clamping respects the device range`() {
        assertEquals(1500.toShort(), EqPresets.clampGain(9000, (-1500).toShort(), 1500.toShort()))
        assertEquals((-1500).toShort(), EqPresets.clampGain(-9000, (-1500).toShort(), 1500.toShort()))
        assertEquals(300.toShort(), EqPresets.clampGain(300, (-1500).toShort(), 1500.toShort()))
    }

    @Test
    fun `eq state json round-trips`() {
        val state = EqState(
            preset = "bass",
            bands = listOf(900, 600, 0, -200, -300),
            bassBoost = 500,
            speed = 1.25f,
        )
        val decoded = EqStateJson.decode(EqStateJson.encode(state))
        assertEquals(state, decoded)
    }

    @Test
    fun `malformed or versioned-out documents decode to null`() {
        assertNull(EqStateJson.decode(null))
        assertNull(EqStateJson.decode(""))
        assertNull(EqStateJson.decode("not json"))
        assertNull(EqStateJson.decode("""{"v":99,"preset":"flat"}"""))
    }

    @Test
    fun `speed is clamped to 0_5 to 2_0 in the document`() {
        val decoded = EqStateJson.decode(EqStateJson.encode(EqState(speed = 5.0f)))
        assertEquals(2.0f, decoded?.speed)
        val slow = EqStateJson.decode(EqStateJson.encode(EqState(speed = 0.1f)))
        assertEquals(0.5f, slow?.speed)
    }

    @Test
    fun `preset display names are English`() {
        assertEquals("Bass Boost", EqPresets.displayName("bass"))
        assertEquals("Flat", EqPresets.displayName("flat"))
        assertTrue(EqPresets.PRESET_IDS.contains("custom"))
    }
}

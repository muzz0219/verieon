package com.mozammil.verieon.domain.player

import com.mozammil.verieon.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Slice 2.5: queue persistence codec + focus-sound synthesis. */
class QueueCodecTest {

    private val tracks = listOf(
        Track("vid1", "Song One", "Artist A", "Album X", 200L, "https://example.com/a.jpg"),
        Track("vid2", "Song Two", "Artist B", null, null, null),
    )

    @Test
    fun `queue codec round-trips`() {
        val encoded = QueueCodec.encode(tracks, 1, 42_000L, 1_700_000_000_000L)
        val decoded = QueueCodec.decode(encoded)
        assertEquals(tracks, decoded?.tracks)
        assertEquals(1, decoded?.index)
        assertEquals(42_000L, decoded?.positionMs)
    }

    @Test
    fun `queue codec clamps an out-of-range index`() {
        val encoded = QueueCodec.encode(tracks, 99, 0L, 0L)
        assertEquals(1, QueueCodec.decode(encoded)?.index)
    }

    @Test
    fun `restored index clamp keeps a valid index`() {
        assertEquals(1, clampRestoredIndex(1, 3))
        assertEquals(0, clampRestoredIndex(0, 3))
    }

    @Test
    fun `restored index clamp pulls an out-of-range index back`() {
        assertEquals(2, clampRestoredIndex(99, 3))
        assertEquals(0, clampRestoredIndex(-5, 3))
    }

    @Test
    fun `restored index clamp on an empty queue is zero`() {
        assertEquals(0, clampRestoredIndex(0, 0))
        assertEquals(0, clampRestoredIndex(7, 0))
    }

    @Test
    fun `malformed queue documents decode to null`() {
        assertNull(QueueCodec.decode(null))
        assertNull(QueueCodec.decode(""))
        assertNull(QueueCodec.decode("not json"))
        assertNull(QueueCodec.decode("""{"tracks":[]}"""))
        assertNull(QueueCodec.decode("""{"tracks":[{"title":"no id"}]}"""))
    }
}

class FocusSoundGeneratorTest {

    @Test
    fun `generation is deterministic`() {
        val first = FocusSoundGenerator.generate(FocusSound.RAIN)
        val second = FocusSoundGenerator.generate(FocusSound.RAIN)
        assertTrue(first.contentEquals(second))
    }

    @Test
    fun `every sound is 8 seconds of mono 16-bit PCM`() {
        FocusSound.values().forEach { sound ->
            val samples = FocusSoundGenerator.generate(sound)
            assertEquals(FocusSoundGenerator.SAMPLE_RATE * FocusSoundGenerator.DURATION_SECONDS, samples.size)
        }
    }

    @Test
    fun `the three sounds are different from each other`() {
        val rain = FocusSoundGenerator.generate(FocusSound.RAIN)
        val white = FocusSoundGenerator.generate(FocusSound.WHITE_NOISE)
        val brown = FocusSoundGenerator.generate(FocusSound.BROWN_NOISE)
        assertTrue(!rain.contentEquals(white))
        assertTrue(!rain.contentEquals(brown))
        assertTrue(!white.contentEquals(brown))
    }

    @Test
    fun `brown noise is quieter on average than white noise`() {
        // Brown noise is low-passed by construction; its RMS is lower.
        fun rms(samples: ShortArray): Double {
            var sum = 0.0
            samples.forEach { sum += (it / 32768.0) * (it / 32768.0) }
            return kotlin.math.sqrt(sum / samples.size)
        }
        val whiteRms = rms(FocusSoundGenerator.generate(FocusSound.WHITE_NOISE))
        val brownRms = rms(FocusSoundGenerator.generate(FocusSound.BROWN_NOISE))
        assertTrue(brownRms < whiteRms)
    }

    @Test
    fun `wav output has a valid RIFF header`() {
        val file = File.createTempFile("focus-test", ".wav")
        try {
            FocusSoundGenerator.writeWav(file, FocusSoundGenerator.generate(FocusSound.RAIN))
            val bytes = file.readBytes()
            assertEquals("RIFF", String(bytes.sliceArray(0..3), Charsets.US_ASCII))
            assertEquals("WAVE", String(bytes.sliceArray(8..11), Charsets.US_ASCII))
            // Sample rate field at offset 24, little-endian.
            val sampleRate = (bytes[24].toInt() and 0xFF) or
                ((bytes[25].toInt() and 0xFF) shl 8) or
                ((bytes[26].toInt() and 0xFF) shl 16) or
                ((bytes[27].toInt() and 0xFF) shl 24)
            assertEquals(FocusSoundGenerator.SAMPLE_RATE, sampleRate)
            assertEquals(44 + FocusSoundGenerator.SAMPLE_RATE * FocusSoundGenerator.DURATION_SECONDS * 2, bytes.size)
        } finally {
            file.delete()
        }
    }
}

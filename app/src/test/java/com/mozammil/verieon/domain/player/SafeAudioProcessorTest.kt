package com.mozammil.verieon.domain.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Hotfix 2.1 — [SafeAudioProcessor] guards.
 *
 * A processor runs on ExoPlayer's render thread, where an uncaught
 * throw kills the whole app process. These tests drive the wrapper
 * with a deliberately throwing fake processor and with the real
 * processors: a throw anywhere must never escape, the failed
 * processor must go passthrough (audio keeps flowing), and it must
 * stay dead afterwards.
 *
 * Pure JVM: the processors and the wrapper touch no Android
 * framework code, only media3-common types and java.nio buffers.
 */
class SafeAudioProcessorTest {

    /** A controllable delegate: throws where told, passthrough otherwise. */
    private class ThrowingAudioProcessor : AudioProcessor {
        var active: Boolean = true
        var throwOnConfigure = false
        var throwOnIsActive = false
        var throwOnQueueInput = false
        var throwOnQueueEndOfStream = false
        var throwOnGetOutput = false
        var throwOnIsEnded = false
        var throwOnFlush = false
        var throwOnReset = false

        private var outputBuffer: ByteBuffer = AudioProcessor.EMPTY_BUFFER
        private var inputEnded = false

        override fun configure(inputAudioFormat: AudioFormat): AudioFormat {
            if (throwOnConfigure) throw RuntimeException("boom configure")
            return inputAudioFormat
        }

        override fun isActive(): Boolean {
            if (throwOnIsActive) throw RuntimeException("boom isActive")
            return active
        }

        override fun queueInput(inputBuffer: ByteBuffer) {
            if (throwOnQueueInput) throw RuntimeException("boom queueInput")
            val out = ByteBuffer.allocate(inputBuffer.remaining())
            out.put(inputBuffer)
            out.flip()
            outputBuffer = out
        }

        override fun queueEndOfStream() {
            if (throwOnQueueEndOfStream) throw RuntimeException("boom queueEndOfStream")
            inputEnded = true
        }

        override fun getOutput(): ByteBuffer {
            if (throwOnGetOutput) throw RuntimeException("boom getOutput")
            val out = outputBuffer
            outputBuffer = AudioProcessor.EMPTY_BUFFER
            return out
        }

        override fun isEnded(): Boolean {
            if (throwOnIsEnded) throw RuntimeException("boom isEnded")
            return inputEnded && outputBuffer === AudioProcessor.EMPTY_BUFFER
        }

        override fun flush() {
            if (throwOnFlush) throw RuntimeException("boom flush")
            outputBuffer = AudioProcessor.EMPTY_BUFFER
            inputEnded = false
        }

        override fun reset() {
            if (throwOnReset) throw RuntimeException("boom reset")
            flush()
        }
    }

    private fun pcm16Buffer(vararg samples: Short): ByteBuffer {
        val buf = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        samples.forEach { buf.putShort(it) }
        buf.flip()
        return buf
    }

    private fun shortsOf(buffer: ByteBuffer): List<Short> {
        val dup = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        return buildList { while (dup.remaining() >= 2) add(dup.short) }
    }

    // Media3 AudioFormat constructor order is (sampleRate, channelCount,
    // encoding) — NOT (encoding, sampleRate, channelCount). The old
    // order built sampleRate=2, channelCount=48000, so the real
    // processors' isActive() (which checks encoding + channelCount==2)
    // returned false and the widener test failed at isActive().
    private val pcm16Stereo48k = AudioFormat(48000, 2, C.ENCODING_PCM_16BIT)

    @Test
    fun `healthy delegate passes audio through unchanged`() {
        val safe = SafeAudioProcessor(ThrowingAudioProcessor())
        assertEquals(pcm16Stereo48k, safe.configure(pcm16Stereo48k))
        assertTrue(safe.isActive())
        val input = pcm16Buffer(1000, -1000, 2000, -2000)
        safe.queueInput(input)
        assertEquals(listOf(1000.toShort(), (-1000).toShort(), 2000.toShort(), (-2000).toShort()), shortsOf(safe.getOutput()))
        assertFalse(safe.failed)
    }

    @Test
    fun `healthy delegate inactivity is honoured`() {
        val delegate = ThrowingAudioProcessor().apply { active = false }
        val safe = SafeAudioProcessor(delegate)
        safe.configure(pcm16Stereo48k)
        assertFalse(safe.isActive())
        assertFalse(safe.failed)
    }

    @Test
    fun `configure throwing deactivates and returns the input format`() {
        val delegate = ThrowingAudioProcessor().apply { throwOnConfigure = true }
        val safe = SafeAudioProcessor(delegate)
        assertEquals(pcm16Stereo48k, safe.configure(pcm16Stereo48k))
        assertTrue(safe.failed)
        assertFalse(safe.isActive())
        // Failed means passthrough: the bytes still reach the output.
        val input = pcm16Buffer(1000, -1000)
        safe.queueInput(input)
        assertEquals(listOf(1000.toShort(), (-1000).toShort()), shortsOf(safe.getOutput()))
    }

    @Test
    fun `queueInput throwing switches to passthrough without throwing`() {
        val delegate = ThrowingAudioProcessor().apply { throwOnQueueInput = true }
        val safe = SafeAudioProcessor(delegate)
        safe.configure(pcm16Stereo48k)
        assertTrue(safe.isActive())
        val input = pcm16Buffer(1000, -1000, 3000)
        safe.queueInput(input)
        assertTrue(safe.failed)
        assertFalse(safe.isActive())
        assertEquals(listOf(1000.toShort(), (-1000).toShort(), 3000.toShort()), shortsOf(safe.getOutput()))
        // The input is fully consumed, so the chain never stalls.
        assertEquals(0, input.remaining())
    }

    @Test
    fun `isActive throwing deactivates`() {
        val delegate = ThrowingAudioProcessor().apply { throwOnIsActive = true }
        val safe = SafeAudioProcessor(delegate)
        safe.configure(pcm16Stereo48k)
        assertFalse(safe.isActive())
        assertTrue(safe.failed)
    }

    @Test
    fun `every other method throwing never escapes`() {
        val delegate = ThrowingAudioProcessor().apply {
            throwOnQueueEndOfStream = true
            throwOnGetOutput = true
            throwOnIsEnded = true
            throwOnFlush = true
            throwOnReset = true
        }
        val safe = SafeAudioProcessor(delegate)
        safe.configure(pcm16Stereo48k)
        safe.queueInput(pcm16Buffer(1000))
        // getOutput throws in the delegate: empty buffer, failed set.
        assertEquals(0, safe.getOutput().remaining())
        assertTrue(safe.failed)
        safe.queueEndOfStream()
        assertTrue(safe.isEnded())
        safe.flush()
        safe.reset()
        assertTrue(safe.failed)
    }

    @Test
    fun `failed processor stays failed after flush`() {
        val delegate = ThrowingAudioProcessor().apply { throwOnQueueInput = true }
        val safe = SafeAudioProcessor(delegate)
        safe.configure(pcm16Stereo48k)
        safe.queueInput(pcm16Buffer(1000))
        assertTrue(safe.failed)
        safe.flush()
        assertTrue(safe.failed)
        assertFalse(safe.isActive())
        // Still passthrough after the flush.
        safe.queueInput(pcm16Buffer(2000))
        assertEquals(listOf(2000.toShort()), shortsOf(safe.getOutput()))
    }

    @Test
    fun `real widener survives the wrapper and widens`() {
        val widener = StereoWidenerAudioProcessor().apply {
            enabled = true
            width = 1.0f
        }
        val safe = SafeAudioProcessor(widener)
        assertEquals(pcm16Stereo48k, safe.configure(pcm16Stereo48k))
        assertTrue(safe.isActive())
        val input = pcm16Buffer(10000, 2000)
        safe.queueInput(input)
        // mid = 6000, side = 4000 → widened side 8000 → L 14000, R −2000.
        assertEquals(listOf(14000.toShort(), (-2000).toShort()), shortsOf(safe.getOutput()))
        assertEquals(0, input.remaining())
        assertFalse(safe.failed)
    }

    @Test
    fun `real silence processor consumes its input and passes short silence through`() {
        val silence = SilenceSkipAudioProcessor().apply { mode = SkipSilenceMode.FADE }
        val safe = SafeAudioProcessor(silence)
        assertEquals(pcm16Stereo48k, safe.configure(pcm16Stereo48k))
        assertTrue(safe.isActive())
        // 100 ms of digital silence: below the 500 ms FADE threshold,
        // so it passes through untouched.
        val input = pcm16Buffer(*ShortArray(4800))
        safe.queueInput(input)
        assertEquals(0, input.remaining())
        assertEquals(4800, shortsOf(safe.getOutput()).size)
        assertFalse(safe.failed)
    }

    @Test
    fun `real night mode survives the wrapper`() {
        val night = NightModeAudioProcessor().apply { enabled = true }
        val safe = SafeAudioProcessor(night)
        assertEquals(pcm16Stereo48k, safe.configure(pcm16Stereo48k))
        assertTrue(safe.isActive())
        val input = pcm16Buffer(*ShortArray(480) { 30000 })
        safe.queueInput(input)
        val out = shortsOf(safe.getOutput())
        assertEquals(480, out.size)
        assertTrue(out.all { it.toInt() in -32768..32767 })
        assertTrue(out.any { it != 0.toShort() })
        assertEquals(0, input.remaining())
        assertFalse(safe.failed)
    }
}

package com.mozammil.verieon.domain.player

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Media3 AudioProcessors for Slice 2.5 (ARCHITECTURE.md §7.2) —
 * Verieon's own DSP, written from first principles, no copied code:
 *
 * - [SilenceSkipAudioProcessor] — R-SILENCE: drops silent stretches
 *   (Fade ramps the gain down/up over 30 ms so a cut never clicks;
 *   Instant cuts as soon as the silence is confirmed).
 * - [StereoWidenerAudioProcessor] — R-SPATIAL: mid/side stereo
 *   widening. Wide settings can collapse on a phone speaker (mono)
 *   — the UI says so.
 * - [NightModeAudioProcessor] — Night mode: a gentle peak
 *   compressor (threshold −18 dBFS, ratio 4:1) so loud peaks do not
 *   wake the house at night.
 *
 * All three operate on 16-bit PCM only and report inactive for any
 * other encoding, so ExoPlayer bypasses them entirely. All three
 * default OFF — the chain is byte-identical to the pre-2.5 path
 * until the user turns a feature on, so none of them can break
 * normal playback. The pure maths lives in [SilenceSkipMath],
 * [StereoWidenMath] and [CompressorMath] and is unit-tested in CI.
 *
 * Deviation note (§7.2 suggested LoudnessEnhancer /
 * DynamicsProcessing for night mode): LoudnessEnhancer only boosts
 * gain — it cannot compress peaks — and the DynamicsProcessing
 * config surface is fragmented across devices, so the honest
 * compressor is this own-code processor, the same approach §9.5
 * already prescribes for R-SPATIAL's biquad filters.
 */

enum class SkipSilenceMode { OFF, FADE, INSTANT }

// ---------------------------------------------------------------------------
// SafeAudioProcessor — a DSP failure must never kill playback
// ---------------------------------------------------------------------------

/**
 * Hotfix 2.1 — armour around one [AudioProcessor].
 *
 * A processor runs on ExoPlayer's render thread, and an uncaught
 * throw there kills the whole app process instantly — there is no
 * `onPlayerError` for it, no retry, no error state. That is the
 * shape of the Stage 2 crash (every song, straight to the home
 * screen): *something* in the first-play audio path throws, and
 * nothing anywhere catches it.
 *
 * This wrapper makes that failure mode impossible for the wrapped
 * processor: every [AudioProcessor] method is guarded, and the
 * first throw permanently deactivates the processor — from then on
 * it is a byte-identical passthrough (input bytes copied straight
 * to the output) that reports inactive, so the chain skips it on
 * the next configure and the audio keeps flowing. The feature
 * silently disables itself; the music never stops for it.
 *
 * The deactivation is sticky for the wrapper's lifetime (one
 * player): a processor that threw once is not retried on the next
 * buffer or the next track — the wrapper catches everything
 * anyway, but a known-bad processor earns no second chance inside
 * one session.
 *
 * `Throwable` (not just `Exception`) is caught on purpose: on the
 * render thread even an [Error] from a processor bug would
 * otherwise be a process death, and a dead DSP feature is always
 * preferable to a dead app.
 */
class SafeAudioProcessor(private val delegate: AudioProcessor) : AudioProcessor {

    /** True once the delegate has thrown; the wrapper is passthrough from then on. */
    @Volatile
    var failed: Boolean = false
        private set

    private var passthroughBuffer: ByteBuffer = AudioProcessor.EMPTY_BUFFER
    private var inputEnded = false

    override fun configure(inputAudioFormat: AudioFormat): AudioFormat {
        if (failed) return inputAudioFormat
        return try {
            delegate.configure(inputAudioFormat)
        } catch (_: Throwable) {
            fail()
            // Inactive processors must return the input format
            // unchanged — the chain treats us as passthrough.
            inputAudioFormat
        }
    }

    override fun isActive(): Boolean {
        if (failed) return false
        return try {
            delegate.isActive()
        } catch (_: Throwable) {
            fail()
            false
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!failed) {
            try {
                delegate.queueInput(inputBuffer)
                return
            } catch (_: Throwable) {
                // The delegate may have half-consumed the buffer;
                // fall through to passthrough with what remains.
                fail()
            }
        }
        // Failed (or just failed): passthrough, never throw. The
        // copy consumes the input, so the pipeline never stalls.
        try {
            val copy = ByteBuffer.allocate(inputBuffer.remaining())
            copy.put(inputBuffer)
            copy.flip()
            passthroughBuffer = copy
        } catch (_: Throwable) {
            // Even the copy failed: consume the input so the chain
            // keeps moving; this one buffer is silence.
            inputBuffer.position(inputBuffer.limit())
            passthroughBuffer = AudioProcessor.EMPTY_BUFFER
        }
    }

    override fun queueEndOfStream() {
        inputEnded = true
        if (!failed) {
            try {
                delegate.queueEndOfStream()
            } catch (_: Throwable) {
                fail()
            }
        }
    }

    override fun getOutput(): ByteBuffer {
        if (failed) {
            val out = passthroughBuffer
            passthroughBuffer = AudioProcessor.EMPTY_BUFFER
            return out
        }
        return try {
            delegate.getOutput()
        } catch (_: Throwable) {
            fail()
            AudioProcessor.EMPTY_BUFFER
        }
    }

    override fun isEnded(): Boolean {
        if (failed) return inputEnded && passthroughBuffer === AudioProcessor.EMPTY_BUFFER
        return try {
            delegate.isEnded()
        } catch (_: Throwable) {
            fail()
            inputEnded
        }
    }

    override fun flush() {
        inputEnded = false
        passthroughBuffer = AudioProcessor.EMPTY_BUFFER
        if (!failed) {
            try {
                delegate.flush()
            } catch (_: Throwable) {
                fail()
            }
        }
    }

    override fun reset() {
        inputEnded = false
        passthroughBuffer = AudioProcessor.EMPTY_BUFFER
        if (!failed) {
            try {
                delegate.reset()
            } catch (_: Throwable) {
                fail()
            }
        }
    }

    private fun fail() {
        failed = true
        passthroughBuffer = AudioProcessor.EMPTY_BUFFER
    }
}

// ---------------------------------------------------------------------------
// Renderers factory — wires the processors into the audio sink
// ---------------------------------------------------------------------------

/**
 * Renderers factory that wires Verieon's DSP into the audio sink
 * (Slice 2.5). Media3's extension point for this is
 * [DefaultRenderersFactory.buildAudioSink]: the sink is a
 * [DefaultAudioSink] built with the factory defaults (float-output
 * and playback-params flags forwarded untouched) plus our
 * processors. `DefaultAudioSink.Builder.setAudioProcessors` takes
 * one [Array] — not vararg — in Media3 1.4.1, and
 * `ExoPlayer.Builder` has no `setAudioSink`, so this override is
 * the only route. Setting processors also auto-disables audio
 * offload, which is the documented behaviour for an effects chain
 * (ARCHITECTURE.md §6.1.1).
 *
 * The processor *instances* are shared with PlayerManager, which
 * flips their `enabled` flags live from the settings — the sink
 * reads the same objects, so no rebuild is needed when a feature
 * toggles. Each instance is wrapped in a [SafeAudioProcessor]
 * here (the wrapper delegates to the same object, so the live
 * flag flips still work) — a processor that throws on this
 * device deactivates itself instead of killing the process.
 *
 * Hotfix 2.1 — [buildAudioSink] never throws. The sink is built in
 * three steps, each guarded: the custom sink with the DSP chain,
 * then a plain [DefaultAudioSink] with no processors at all, then
 * whatever [DefaultRenderersFactory] itself would have built. Only
 * if all three fail does it return null (the framework's "no sink"
 * signal) — playback then continues without audio output rather
 * than dying at player-build time.
 *
 * `open` + a `public` [buildAudioSink] so tests can subclass the
 * factory and drive the fallback chain directly (the Media3 base
 * declares the method `protected`; widening it changes nothing at
 * runtime — ExoPlayer calls it the same way).
 */
open class OctaveRenderersFactory(
    context: Context,
    private val audioProcessors: Array<AudioProcessor>,
) : DefaultRenderersFactory(context) {

    /** The sink's processors, each armoured by [SafeAudioProcessor]. */
    private val safeProcessors: Array<AudioProcessor> =
        audioProcessors.map { SafeAudioProcessor(it) }.toTypedArray()

    public override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioOutputPlaybackParameters: Boolean,
    ): AudioSink? {
        try {
            return buildCustomSink(
                context,
                enableFloatOutput,
                enableAudioOutputPlaybackParameters,
            )
        } catch (_: Throwable) {
            // The DSP sink must never take playback down with it.
        }
        try {
            return buildPlainSink(
                context,
                enableFloatOutput,
                enableAudioOutputPlaybackParameters,
            )
        } catch (_: Throwable) {
            // Even the plain sink failed; try the stock factory sink.
        }
        return try {
            super.buildAudioSink(
                context,
                enableFloatOutput,
                enableAudioOutputPlaybackParameters,
            )
        } catch (_: Throwable) {
            // Last resort: null is the framework's "no sink" signal.
            null
        }
    }

    /** Seam for tests: the DSP sink. Production builds it from [safeProcessors]. */
    protected open fun buildCustomSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioOutputPlaybackParameters: Boolean,
    ): AudioSink =
        DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enableFloatOutput)
            // Media3 1.4.1 name for the playback-params flag (renamed
            // to setEnableAudioOutputPlaybackParameters in later
            // versions).
            .setEnableAudioTrackPlaybackParams(enableAudioOutputPlaybackParameters)
            .setAudioProcessors(safeProcessors)
            .build()

    /** Seam for tests: the same sink with no processors at all. */
    protected open fun buildPlainSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioOutputPlaybackParameters: Boolean,
    ): AudioSink =
        DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioTrackPlaybackParams(enableAudioOutputPlaybackParameters)
            .build()
}

// ---------------------------------------------------------------------------
// Silence skip
// ---------------------------------------------------------------------------

object SilenceSkipMath {
    /** RMS below this (linear, 1.0 = full scale) counts as silence (~−48 dBFS). */
    const val SILENCE_THRESHOLD = 0.004f

    /** Silence must last this long before anything is dropped (ms). */
    fun minSilenceMs(mode: SkipSilenceMode): Long = when (mode) {
        SkipSilenceMode.FADE -> 500L
        SkipSilenceMode.INSTANT -> 250L
        SkipSilenceMode.OFF -> Long.MAX_VALUE
    }

    /** Fade ramp length for FADE mode (ms). */
    const val FADE_MS = 30L

    /** RMS of 16-bit PCM samples (each in −32768..32767). */
    fun rms(samples: ShortArray, count: Int): Float {
        if (count <= 0) return 0f
        var sum = 0.0
        for (i in 0 until count) {
            val s = samples[i].toDouble() / 32768.0
            sum += s * s
        }
        return kotlin.math.sqrt(sum / count).toFloat()
    }
}

private enum class SilenceState { SOUNDING, FADING_OUT, SILENT, FADING_IN }

/**
 * Drops silent stretches of 16-bit PCM. Chunked at 10 ms so the
 * state machine reacts quickly without per-sample overhead.
 */
class SilenceSkipAudioProcessor : AudioProcessor {
    var mode: SkipSilenceMode = SkipSilenceMode.OFF
        set(value) {
            field = value
            if (value == SkipSilenceMode.OFF) resetState()
        }

    private var inputFormat: AudioFormat = AudioFormat.NOT_SET
    private var outputBuffer: ByteBuffer = AudioProcessor.EMPTY_BUFFER
    private var inputEnded = false
    private var state = SilenceState.SOUNDING
    private var silentMs: Long = 0L
    private var fadePositionMs: Long = 0L

    private fun resetState() {
        state = SilenceState.SOUNDING
        silentMs = 0L
        fadePositionMs = 0L
    }

    override fun configure(inputAudioFormat: AudioFormat): AudioFormat {
        inputFormat = inputAudioFormat
        resetState()
        return inputAudioFormat
    }

    override fun isActive(): Boolean =
        mode != SkipSilenceMode.OFF &&
            inputFormat.encoding == C.ENCODING_PCM_16BIT

    override fun queueInput(inputBuffer: ByteBuffer) {
        val input = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val bytesRemaining = input.remaining()
        if (bytesRemaining == 0) return
        val out = ByteBuffer.allocate(bytesRemaining).order(ByteOrder.LITTLE_ENDIAN)
        val sampleRate = inputFormat.sampleRate.takeIf { it > 0 } ?: 44100
        val channels = inputFormat.channelCount.takeIf { it > 0 } ?: 2
        val chunkFrames = (sampleRate / 100).coerceAtLeast(1) // 10 ms
        val chunkSamples = chunkFrames * channels
        val chunk = ShortArray(chunkSamples)
        while (input.remaining() >= 2) {
            // Read one 10 ms chunk (or the tail).
            val take = min(chunkSamples, input.remaining() / 2)
            for (i in 0 until take) chunk[i] = input.short
            val rms = SilenceSkipMath.rms(chunk, take)
            val isSilent = rms < SilenceSkipMath.SILENCE_THRESHOLD
            val chunkMs = (take * 1000L) / (sampleRate.toLong() * channels)
            when (state) {
                SilenceState.SOUNDING -> {
                    if (isSilent) {
                        silentMs += chunkMs
                        if (silentMs >= SilenceSkipMath.minSilenceMs(mode)) {
                            // Confirmed silence: drop this chunk and
                            // move on (Instant), or ramp out (Fade).
                            if (mode == SkipSilenceMode.FADE) {
                                state = SilenceState.FADING_OUT
                                fadePositionMs = 0L
                                writeChunk(out, chunk, take, fadeGain(0L))
                            } else {
                                state = SilenceState.SILENT
                            }
                        } else {
                            writeChunk(out, chunk, take, 1.0f)
                        }
                    } else {
                        silentMs = 0L
                        writeChunk(out, chunk, take, 1.0f)
                    }
                }
                SilenceState.FADING_OUT -> {
                    if (!isSilent) {
                        state = SilenceState.SOUNDING
                        silentMs = 0L
                        writeChunk(out, chunk, take, 1.0f)
                    } else {
                        fadePositionMs += chunkMs
                        val gain = fadeGain(fadePositionMs)
                        if (gain <= 0f) {
                            state = SilenceState.SILENT
                        } else {
                            writeChunk(out, chunk, take, gain)
                        }
                    }
                }
                SilenceState.SILENT -> {
                    if (!isSilent) {
                        if (mode == SkipSilenceMode.FADE) {
                            state = SilenceState.FADING_IN
                            fadePositionMs = 0L
                            writeChunk(out, chunk, take, 0.0f)
                        } else {
                            state = SilenceState.SOUNDING
                            silentMs = 0L
                            writeChunk(out, chunk, take, 1.0f)
                        }
                    }
                    // Silent chunks are dropped.
                }
                SilenceState.FADING_IN -> {
                    if (isSilent) {
                        state = SilenceState.SILENT
                    } else {
                        fadePositionMs += chunkMs
                        val gain = 1.0f - fadeGain(fadePositionMs)
                        writeChunk(out, chunk, take, gain.coerceIn(0f, 1f))
                        if (fadePositionMs >= SilenceSkipMath.FADE_MS) {
                            state = SilenceState.SOUNDING
                            silentMs = 0L
                        }
                    }
                }
            }
        }
        out.flip()
        outputBuffer = out
        // Hotfix 2.1 — Media3 AudioProcessor contract: consume the
        // whole input buffer. We read through a duplicate, so the
        // original's position never advanced; a chain that re-offers
        // (or rejects) unconsumed input would stall or throw.
        inputBuffer.position(inputBuffer.limit())
    }

    /** Fade-out gain: 1.0 at position 0 → 0.0 at FADE_MS. */
    private fun fadeGain(positionMs: Long): Float =
        (1.0f - positionMs.toFloat() / SilenceSkipMath.FADE_MS).coerceIn(0f, 1.0f)

    private fun writeChunk(out: ByteBuffer, chunk: ShortArray, count: Int, gain: Float) {
        for (i in 0 until count) {
            val scaled = (chunk[i] * gain).toInt().coerceIn(-32768, 32767)
            out.putShort(scaled.toShort())
        }
    }

    override fun queueEndOfStream() {
        inputEnded = true
    }

    override fun getOutput(): ByteBuffer {
        val out = outputBuffer
        outputBuffer = AudioProcessor.EMPTY_BUFFER
        return out
    }

    override fun isEnded(): Boolean = inputEnded && outputBuffer === AudioProcessor.EMPTY_BUFFER

    override fun flush() {
        outputBuffer = AudioProcessor.EMPTY_BUFFER
        inputEnded = false
        resetState()
    }

    override fun reset() {
        flush()
        inputFormat = AudioFormat.NOT_SET
    }
}

// ---------------------------------------------------------------------------
// Stereo widener (R-SPATIAL)
// ---------------------------------------------------------------------------

object StereoWidenMath {
    /**
     * Mid/side widening for one stereo sample pair. [width] 0.0 =
     * untouched, 1.0 = side signal doubled. Returns (left, right).
     */
    fun processPair(left: Short, right: Short, width: Float): Pair<Short, Short> {
        val mid = (left + right) / 2.0f
        val side = (left - right) / 2.0f
        val widenedSide = side * (1.0f + width.coerceIn(0f, 1f))
        val newLeft = (mid + widenedSide).toInt().coerceIn(-32768, 32767).toShort()
        val newRight = (mid - widenedSide).toInt().coerceIn(-32768, 32767).toShort()
        return newLeft to newRight
    }
}

class StereoWidenerAudioProcessor : AudioProcessor {
    var enabled: Boolean = false
    /** Widening amount 0.0–1.0 (UI slider 0–100 maps here). */
    var width: Float = 0.5f

    private var inputFormat: AudioFormat = AudioFormat.NOT_SET
    private var outputBuffer: ByteBuffer = AudioProcessor.EMPTY_BUFFER
    private var inputEnded = false

    override fun configure(inputAudioFormat: AudioFormat): AudioFormat {
        inputFormat = inputAudioFormat
        return inputAudioFormat
    }

    override fun isActive(): Boolean =
        enabled && inputFormat.encoding == C.ENCODING_PCM_16BIT &&
            inputFormat.channelCount == 2

    override fun queueInput(inputBuffer: ByteBuffer) {
        val input = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val out = ByteBuffer.allocate(input.remaining()).order(ByteOrder.LITTLE_ENDIAN)
        while (input.remaining() >= 4) {
            val (l, r) = StereoWidenMath.processPair(input.short, input.short, width)
            out.putShort(l)
            out.putShort(r)
        }
        // An odd trailing half-sample cannot happen for stereo PCM;
        // copy any leftover bytes through untouched.
        while (input.hasRemaining()) out.put(input.get())
        out.flip()
        outputBuffer = out
        // Hotfix 2.1 — Media3 AudioProcessor contract: consume the
        // whole input buffer (read through a duplicate above).
        inputBuffer.position(inputBuffer.limit())
    }

    override fun queueEndOfStream() {
        inputEnded = true
    }

    override fun getOutput(): ByteBuffer {
        val out = outputBuffer
        outputBuffer = AudioProcessor.EMPTY_BUFFER
        return out
    }

    override fun isEnded(): Boolean = inputEnded && outputBuffer === AudioProcessor.EMPTY_BUFFER

    override fun flush() {
        outputBuffer = AudioProcessor.EMPTY_BUFFER
        inputEnded = false
    }

    override fun reset() {
        flush()
        inputFormat = AudioFormat.NOT_SET
    }
}

// ---------------------------------------------------------------------------
// Night-mode compressor
// ---------------------------------------------------------------------------

object CompressorMath {
    /** Threshold: −18 dBFS in linear amplitude. */
    const val THRESHOLD_LINEAR = 0.1259f
    /** Ratio 4:1 — 4 dB over the threshold comes out as 1 dB. */
    const val RATIO = 4.0f
    /** Make-up gain +3 dB, so quiet parts stay audible. */
    const val MAKEUP_GAIN = 1.4125f

    /**
     * Target gain for a sample at [level] (0.0–1.0 linear). 1.0
     * below the threshold; reduced above it, following the ratio.
     */
    fun targetGain(level: Float): Float {
        if (level <= THRESHOLD_LINEAR) return 1.0f
        val over = level / THRESHOLD_LINEAR
        val compressed = THRESHOLD_LINEAR * over.pow(1.0f / RATIO)
        return (compressed / level).coerceIn(0f, 1f)
    }

    /** One-pole smoothing coefficient for a time constant in ms at [sampleRate]. */
    fun smoothingCoeff(timeMs: Float, sampleRate: Int): Float {
        if (timeMs <= 0f || sampleRate <= 0) return 1.0f
        val tau = timeMs / 1000f
        return 1.0f - kotlin.math.exp(-1.0f / (sampleRate * tau)).toFloat()
    }
}

/** Per-stream compressor state (envelope + smoothed gain). */
class CompressorState(private val sampleRate: Int) {
    private var envelope = 0.0f
    private var gain = 1.0f
    private val attackCoeff = CompressorMath.smoothingCoeff(5f, sampleRate)
    private val releaseCoeff = CompressorMath.smoothingCoeff(150f, sampleRate)

    /** Process one sample (linear −1.0..1.0), return the compressed sample. */
    fun process(sample: Float): Float {
        val level = abs(sample)
        // Envelope: fast attack, slow release.
        envelope = if (level > envelope) {
            envelope + (level - envelope) * max(attackCoeff, 0.2f)
        } else {
            envelope + (level - envelope) * releaseCoeff
        }
        val target = CompressorMath.targetGain(envelope)
        val coeff = if (target < gain) attackCoeff else releaseCoeff
        gain += (target - gain) * coeff
        return (sample * gain * CompressorMath.MAKEUP_GAIN)
            .coerceIn(-1.0f, 1.0f)
    }

    fun reset() {
        envelope = 0.0f
        gain = 1.0f
    }
}

class NightModeAudioProcessor : AudioProcessor {
    var enabled: Boolean = false

    private var inputFormat: AudioFormat = AudioFormat.NOT_SET
    private var outputBuffer: ByteBuffer = AudioProcessor.EMPTY_BUFFER
    private var inputEnded = false
    private var compressor: CompressorState? = null

    override fun configure(inputAudioFormat: AudioFormat): AudioFormat {
        inputFormat = inputAudioFormat
        compressor = CompressorState(inputAudioFormat.sampleRate.takeIf { it > 0 } ?: 44100)
        return inputAudioFormat
    }

    override fun isActive(): Boolean =
        enabled && inputFormat.encoding == C.ENCODING_PCM_16BIT

    override fun queueInput(inputBuffer: ByteBuffer) {
        val input = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val out = ByteBuffer.allocate(input.remaining()).order(ByteOrder.LITTLE_ENDIAN)
        val comp = compressor
        if (comp == null) {
            while (input.hasRemaining()) out.put(input.get())
        } else {
            while (input.remaining() >= 2) {
                val sample = input.short / 32768.0f
                val processed = (comp.process(sample) * 32767.0f)
                    .toInt().coerceIn(-32768, 32767).toShort()
                out.putShort(processed)
            }
            while (input.hasRemaining()) out.put(input.get())
        }
        out.flip()
        outputBuffer = out
        // Hotfix 2.1 — Media3 AudioProcessor contract: consume the
        // whole input buffer (read through a duplicate above).
        inputBuffer.position(inputBuffer.limit())
    }

    override fun queueEndOfStream() {
        inputEnded = true
    }

    override fun getOutput(): ByteBuffer {
        val out = outputBuffer
        outputBuffer = AudioProcessor.EMPTY_BUFFER
        return out
    }

    override fun isEnded(): Boolean = inputEnded && outputBuffer === AudioProcessor.EMPTY_BUFFER

    override fun flush() {
        outputBuffer = AudioProcessor.EMPTY_BUFFER
        inputEnded = false
        compressor?.reset()
    }

    override fun reset() {
        flush()
        inputFormat = AudioFormat.NOT_SET
        compressor = null
    }
}

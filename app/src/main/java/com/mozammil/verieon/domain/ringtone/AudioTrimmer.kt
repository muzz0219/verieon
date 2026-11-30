package com.mozammil.verieon.domain.ringtone

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

/**
 * Real audio trimming (own code).
 *
 * Downloads in Verieon are Opus-in-WebM (itag 251), AAC-in-MP4
 * (itag 140) or MP4 video (itag 18/22) — so a trim cannot be a
 * byte-slice: the trimmer decodes the chosen range to PCM with
 * [MediaCodec] and re-encodes it as AAC into a new `.m4a` file
 * ([MediaMuxer], MP4 container). The output is a real, standalone
 * audio file the system ringtone picker can play — never just a
 * pair of timestamps.
 *
 * The same decode pass powers the waveform: [computePeaks] decodes
 * the whole file once and returns one RMS level per bucket.
 * Nothing here touches playback code or the player service.
 */
object AudioTrimmer {

    sealed interface TrimResult {
        /** [file] is the finished .m4a, [durationMs] its length. */
        data class Success(val file: File, val durationMs: Long) : TrimResult

        /** The trim could not be produced; [message] is user-facing. */
        data class Failed(val message: String) : TrimResult
    }

    private const val DEQUEUE_TIMEOUT_US = 10_000L
    private const val AAC_BITRATE = 128_000

    /**
     * Length of [file] in milliseconds, or null when the file cannot
     * be read / has no duration. Never throws.
     */
    fun probeDurationMs(file: File): Long? {
        if (!file.exists()) return null
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.path)
            retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION,
            )?.toLongOrNull()?.takeIf { it > 0 }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * One RMS level (0..1) per bucket across the whole file, for the
     * waveform. Returns null when the file cannot be decoded at all.
     * Decoding is bounded by the file itself; a 5-minute song decodes
     * in about a second on a modern phone.
     */
    fun computePeaks(file: File, buckets: Int): FloatArray? {
        val durationMs = probeDurationMs(file) ?: return null
        val sums = DoubleArray(buckets)
        val counts = LongArray(buckets)
        val ok = decodePcmFrames(
            file = file,
            startUs = 0L,
            endUs = durationMs * 1_000L,
        ) { buffer, ptsUs, sampleRate ->
            val bucket = ((ptsUs / 1_000L).toFloat() / durationMs * buckets)
                .toInt().coerceIn(0, buckets - 1)
            var i = buffer.position()
            val end = buffer.limit()
            while (i + 1 < end) {
                val sample = buffer.getShort(i).toDouble() / Short.MAX_VALUE
                sums[bucket] += sample * sample
                counts[bucket]++
                i += 2
            }
        }
        if (!ok) return null
        var max = 0.0
        val peaks = FloatArray(buckets) { index ->
            val count = counts[index]
            val rms = if (count > 0) kotlin.math.sqrt(sums[index] / count) else 0.0
            if (rms > max) max = rms
            rms.toFloat()
        }
        if (max <= 0.0) return peaks
        for (i in peaks.indices) peaks[i] = (peaks[i] / max).toFloat()
        return peaks
    }

    /**
     * Decode [startMs]..[endMs] of [input] to AAC and write [output]
     * (.m4a). The range is clamped by the caller ([RingtoneRules]).
     * [onProgress] gets 0..1 as the decode advances. Never throws —
     * every failure comes back as [TrimResult.Failed] with a
     * user-facing reason.
     */
    fun trimToAac(
        input: File,
        startMs: Long,
        endMs: Long,
        output: File,
        onProgress: ((Float) -> Unit)? = null,
    ): TrimResult {
        if (!input.exists()) {
            return TrimResult.Failed("The audio file is no longer on this phone.")
        }
        if (endMs <= startMs) {
            return TrimResult.Failed("Pick a segment at least a second long.")
        }
        val startUs = startMs * 1_000L
        val endUs = endMs * 1_000L
        output.parentFile?.mkdirs()
        runCatching { if (output.exists()) output.delete() }

        var muxer: MediaMuxer? = null
        var encoder: MediaCodec? = null
        var muxerTrack = -1
        var muxerStarted = false
        var encoderOutputEosSeen = false
        try {
            // The encoder's sample rate / channels come from the
            // source track — re-encoding at the source rate avoids a
            // resample the phone would otherwise have to do.
            val sourceFormat = readAudioFormat(input)
                ?: return TrimResult.Failed(
                    "Couldn't read this audio file — it may be damaged or in a format this phone can't play.",
                )
            val sampleRate = sourceFormat.getInteger(
                MediaFormat.KEY_SAMPLE_RATE,
            )
            val channelCount = sourceFormat.getInteger(
                MediaFormat.KEY_CHANNEL_COUNT,
            )
            encoder = MediaCodec.createEncoderByType(
                MediaFormat.MIMETYPE_AUDIO_AAC,
            )
            val encoderFormat = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC,
                sampleRate,
                channelCount,
            ).apply {
                setInteger(MediaFormat.KEY_BIT_RATE, AAC_BITRATE)
                setInteger(
                    MediaFormat.KEY_AAC_PROFILE,
                    android.media.MediaCodecInfo.CodecProfileLevel.AACObjectLC,
                )
            }
            encoder.configure(encoderFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()
            muxer = MediaMuxer(output.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            fun drainEncoder(endOfStream: Boolean) {
                val info = MediaCodec.BufferInfo()
                while (true) {
                    val outIndex = encoder!!.dequeueOutputBuffer(info, DEQUEUE_TIMEOUT_US)
                    when {
                        outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (muxerTrack < 0) {
                                muxerTrack = muxer!!.addTrack(encoder.outputFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        outIndex >= 0 -> {
                            val outBuffer = encoder.getOutputBuffer(outIndex)
                            if (outBuffer != null && info.size > 0 && muxerStarted) {
                                // Skip codec-config buffers — the
                                // muxer writes those itself.
                                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                                    muxer!!.writeSampleData(muxerTrack, outBuffer, info)
                                }
                            }
                            encoder.releaseOutputBuffer(outIndex, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                encoderOutputEosSeen = true
                                return
                            }
                        }
                        else -> return // TRY_AGAIN_LATER
                    }
                    if (!endOfStream && outIndex < 0) return
                }
            }

            val decoded = decodePcmFrames(
                file = input,
                startUs = startUs,
                endUs = endUs,
            ) { pcm, ptsUs, _ ->
                val relativePtsUs = (ptsUs - startUs).coerceAtLeast(0L)
                onProgress?.invoke(
                    ((ptsUs - startUs).toFloat() / (endUs - startUs)).coerceIn(0f, 1f),
                )
                var offset = pcm.position()
                val end = pcm.limit()
                while (offset < end) {
                    val inIndex = encoder.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                    if (inIndex < 0) {
                        drainEncoder(endOfStream = false)
                        continue
                    }
                    val inBuffer = encoder.getInputBuffer(inIndex)!!
                    inBuffer.clear()
                    val chunk = minOf(inBuffer.remaining(), end - offset)
                    val slice = pcm.duplicate()
                    slice.position(offset)
                    slice.limit(offset + chunk)
                    inBuffer.put(slice)
                    encoder.queueInputBuffer(
                        inIndex, 0, chunk, relativePtsUs, 0,
                    )
                    offset += chunk
                }
                drainEncoder(endOfStream = false)
            }
            if (!decoded) {
                return TrimResult.Failed(
                    "Couldn't decode this audio file — it may be damaged or in a format this phone can't play.",
                )
            }
            // Flush the encoder: EOS in, drain until EOS out.
            val inIndex = encoder.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
            if (inIndex >= 0) {
                encoder.queueInputBuffer(
                    inIndex, 0, 0, (endUs - startUs).coerceAtLeast(0L),
                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                )
            }
            drainEncoder(endOfStream = true)
            if (!encoderOutputEosSeen) {
                // Some encoders need a second drain pass after EOS.
                drainEncoder(endOfStream = true)
            }
            onProgress?.invoke(1f)
            val writtenMs = probeDurationMs(output)
            return TrimResult.Success(output, writtenMs ?: (endMs - startMs))
        } catch (e: Exception) {
            runCatching { output.delete() }
            return TrimResult.Failed(
                "Trimming failed (${e.message ?: "unknown error"}). Try a shorter segment.",
            )
        } finally {
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
        }
    }

    /** The first audio track's [MediaFormat], or null. Never throws. */
    private fun readAudioFormat(file: File): MediaFormat? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.path)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) return format
            }
            null
        } catch (_: Exception) {
            null
        } finally {
            runCatching { extractor.release() }
        }
    }

    /**
     * Decode [startUs]..[endUs] of [file] to 16-bit PCM, calling
     * [onPcmFrame] for every decoded frame whose presentation time
     * is inside the range. Returns false when the file cannot be
     * decoded at all. The callback receives the decoder's output
     * buffer (position..limit is the frame), its presentation time
     * in microseconds, and the PCM sample rate.
     */
    private fun decodePcmFrames(
        file: File,
        startUs: Long,
        endUs: Long,
        onPcmFrame: (buffer: ByteBuffer, ptsUs: Long, sampleRate: Int) -> Unit,
    ): Boolean {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(file.path)
            var audioTrack = -1
            var mime: String? = null
            var sampleRate = 44_100
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val trackMime = format.getString(MediaFormat.KEY_MIME)
                if (trackMime?.startsWith("audio/") == true) {
                    audioTrack = i
                    mime = trackMime
                    sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    break
                }
            }
            if (audioTrack < 0 || mime == null) return false
            extractor.selectTrack(audioTrack)
            if (startUs > 0) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }
            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(
                extractor.getTrackFormat(audioTrack), null, null, 0,
            )
            decoder.start()

            val info = MediaCodec.BufferInfo()
            var inputEos = false
            var outputEos = false
            var sawFrame = false
            while (!outputEos) {
                if (!inputEos) {
                    val inIndex = decoder.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                    if (inIndex >= 0) {
                        val inBuffer = decoder.getInputBuffer(inIndex)!!
                        val sampleSize = extractor.readSampleData(inBuffer, 0)
                        if (sampleSize < 0) {
                            decoder.queueInputBuffer(
                                inIndex, 0, 0, 0,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                            )
                            inputEos = true
                        } else {
                            val ptsUs = extractor.sampleTime
                            if (ptsUs > endUs) {
                                // Past the range: stop feeding, EOS.
                                decoder.queueInputBuffer(
                                    inIndex, 0, 0, 0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                )
                                inputEos = true
                            } else {
                                decoder.queueInputBuffer(inIndex, 0, sampleSize, ptsUs, 0)
                                extractor.advance()
                            }
                        }
                    }
                }
                val outIndex = decoder.dequeueOutputBuffer(info, DEQUEUE_TIMEOUT_US)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        // PCM format (sample rate / channels) — the
                        // extractor format already gave us the rate;
                        // nothing to do here.
                    }
                    outIndex >= 0 -> {
                        val outBuffer = decoder.getOutputBuffer(outIndex)
                        if (outBuffer != null && info.size > 0 &&
                            info.presentationTimeUs >= startUs
                        ) {
                            sawFrame = true
                            // Slice to the valid region — the raw
                            // output buffer's position/limit are NOT
                            // the frame; info.offset/info.size are.
                            val frame = outBuffer.duplicate()
                            frame.position(info.offset)
                            frame.limit(info.offset + info.size)
                            onPcmFrame(frame, info.presentationTimeUs, sampleRate)
                        }
                        decoder.releaseOutputBuffer(outIndex, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            outputEos = true
                        }
                    }
                    // TRY_AGAIN_LATER: loop again; the input side
                    // will keep feeding (or is already EOS).
                }
            }
            return sawFrame
        } catch (_: Exception) {
            return false
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { extractor.release() }
        }
    }
}

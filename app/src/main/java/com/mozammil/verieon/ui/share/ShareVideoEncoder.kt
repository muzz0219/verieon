package com.mozammil.verieon.ui.share

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.view.Surface
import com.mozammil.verieon.data.innertube.InnerTubeClient
import com.mozammil.verieon.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import kotlin.coroutines.coroutineContext

/**
 * Renders the 15-second share video (fix/share-as-card, redirected
 * 1 Dec 2026): 1080x1920 AVC video + a 15-SECOND AUDIO PREVIEW.
 *
 * Honest limit (also stated in [ShareVideoGenerator]): the audio is
 * a 15-second preview only, never the full song, and no audio is
 * hosted anywhere. The preview is cut from the same stream the app
 * already plays for that track: [InnerTubeClient.getResolvedStream]
 * resolves the URL, the first ~15 seconds are downloaded (capped at
 * 2 MB), decoded to PCM and re-encoded as AAC — AAC so the file
 * plays everywhere (Instagram, WhatsApp, Snapchat), whatever codec
 * YouTube served (Opus 251 or AAC 140/141).
 *
 * Video path: MediaCodec AVC encoder with an input Surface. Frames
 * are drawn with the plain Canvas API ([ShareVideoGenerator.drawShareVideoFrame])
 * via `surface.lockCanvas()` / `unlockCanvasAndPost()` — no OpenGL
 * needed for a mostly-static card. Frames are paced in real time
 * (30 fps): the encoder timestamps buffers at queue time, so an
 * unpaced loop would produce a shorter video. Total render ≈ 15 s.
 *
 * Failure is honest: any step failing (no stream, no audio, no
 * encoder) returns null and the sheet shows an error — a silent
 * video is never passed off as the real thing.
 *
 * NOTE: the encode path cannot run in unit tests (no MediaCodec on
 * the JVM) and cannot run in this VM (no encoder) — the phone test
 * is the verdict for the actual MP4.
 */
object ShareVideoEncoder {

    private const val VIDEO_MIME = "video/avc"
    private const val AUDIO_MIME = "audio/mp4a-latm"
    private const val VIDEO_BITRATE = 8_000_000
    private const val AUDIO_BITRATE = 128_000
    private const val MAX_AUDIO_US = 15_000_000L
    private const val MAX_AUDIO_BYTES = 2L * 1024 * 1024
    private const val AAC_PROFILE_LC = MediaCodecInfo.CodecProfileLevel.AACObjectLC

    private data class AudioSample(val bytes: ByteArray, val ptsUs: Long, val flags: Int)

    private data class PreparedAudio(
        val samples: List<AudioSample>,
        val format: MediaFormat,
    )

    suspend fun generate(
        context: Context,
        track: Track,
        innerTubeClient: InnerTubeClient,
        onProgress: (Float) -> Unit,
    ): File? {
        return try {
            val fonts = ShareVideoGenerator.loadFonts(context)
            onProgress(0.02f)
            val art = ShareVideoGenerator.loadArtwork(context, track)
            onProgress(0.05f)

            val resolved = innerTubeClient.getResolvedStream(track.videoId)
                .getOrNull() ?: return null
            onProgress(0.10f)
            val audio = prepareAudio(context, resolved.url, resolved.userAgent)
                ?: return null
            onProgress(0.15f)

            encodeVideo(context, track, art, fonts, audio) { p ->
                onProgress(0.15f + 0.85f * p)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    // ---------- Audio: download -> decode -> AAC ----------

    private suspend fun prepareAudio(
        context: Context,
        streamUrl: String,
        userAgent: String,
    ): PreparedAudio? {
        val tmpAudio = File(context.cacheDir, "share-videos/audio-tmp.bin").apply {
            parentFile?.mkdirs()
        }
        try {
            if (!downloadAudio(streamUrl, userAgent, tmpAudio)) return null
            coroutineContext.ensureActive()
            val pcm = decodeToPcm(tmpAudio) ?: return null
            coroutineContext.ensureActive()
            return encodeAac(pcm.first, pcm.second, pcm.third)
        } finally {
            tmpAudio.delete()
        }
    }

    /** Downloads the head of the stream (enough for 15 s) with the resolved client's User-Agent. */
    private fun downloadAudio(url: String, userAgent: String, dest: File): Boolean {
        return try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                setRequestProperty("User-Agent", userAgent)
                connectTimeout = 15_000
                readTimeout = 15_000
                instanceFollowRedirects = true
            }
            conn.connect()
            if (conn.responseCode !in 200..299) return false
            conn.inputStream.use { input ->
                dest.outputStream().use { output ->
                    val buf = ByteArray(8192)
                    var total = 0L
                    while (total <= MAX_AUDIO_BYTES) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        total += n
                    }
                }
            }
            dest.length() > 0
        } catch (_: Exception) {
            false
        }
    }

    /** Decodes the downloaded container (WebM/Opus or MP4/AAC) to raw PCM. Returns (pcm, sampleRate, channels). */
    private fun decodeToPcm(file: File): Triple<ByteArray, Int, Int>? {
        val extractor = MediaExtractor()
        val decoder: MediaCodec
        try {
            extractor.setDataSource(file.path)
            var trackIndex = -1
            var mime: String? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val m = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (m.startsWith("audio/")) {
                    trackIndex = i
                    mime = m
                    break
                }
            }
            if (trackIndex < 0 || mime == null) return null
            extractor.selectTrack(trackIndex)
            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(extractor.getTrackFormat(trackIndex), null, null, 0)
            decoder.start()
        } catch (_: Exception) {
            runCatching { extractor.release() }
            return null
        }
        val pcmOut = ByteArrayOutputStream()
        var sampleRate = 0
        var channels = 0
        try {
            var extractorDone = false
            var decoderDone = false
            val info = MediaCodec.BufferInfo()
            while (!decoderDone) {
                if (!extractorDone) {
                    val inIndex = decoder.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val buffer = decoder.getInputBuffer(inIndex)!!
                        val sampleSize = extractor.readSampleData(buffer, 0)
                        if (sampleSize < 0 || extractor.sampleTime >= MAX_AUDIO_US) {
                            decoder.queueInputBuffer(
                                inIndex, 0, 0, 0,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                            )
                            extractorDone = true
                        } else {
                            decoder.queueInputBuffer(
                                inIndex, 0, sampleSize, extractor.sampleTime, 0,
                            )
                            extractor.advance()
                        }
                    }
                }
                when (val outIndex = decoder.dequeueOutputBuffer(info, 10_000)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val format = decoder.outputFormat
                        sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                    MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        // No output yet — keep waiting; the input side
                        // is either feeding or already at EOS.
                    }
                    else -> {
                        if (outIndex >= 0) {
                            val outBuffer = decoder.getOutputBuffer(outIndex)!!
                            if (info.size > 0 &&
                                info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
                            ) {
                                val bytes = ByteArray(info.size)
                                outBuffer.position(info.offset)
                                outBuffer.limit(info.offset + info.size)
                                outBuffer.get(bytes)
                                pcmOut.write(bytes)
                            }
                            decoder.releaseOutputBuffer(outIndex, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                decoderDone = true
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
            return null
        } finally {
            runCatching { decoder.stop() }
            runCatching { decoder.release() }
            runCatching { extractor.release() }
        }
        if (pcmOut.size() == 0 || sampleRate <= 0 || channels <= 0) return null
        return Triple(pcmOut.toByteArray(), sampleRate, channels)
    }

    /** Re-encodes raw PCM as AAC (universal playback) and collects the samples with presentation times. */
    private fun encodeAac(pcm: ByteArray, sampleRate: Int, channels: Int): PreparedAudio? {
        val format = MediaFormat.createAudioFormat(AUDIO_MIME, sampleRate, channels).apply {
            setInteger(MediaFormat.KEY_BIT_RATE, AUDIO_BITRATE)
            setInteger(MediaFormat.KEY_AAC_PROFILE, AAC_PROFILE_LC)
        }
        val encoder = try {
            MediaCodec.createEncoderByType(AUDIO_MIME).apply {
                configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }
        } catch (_: Exception) {
            return null
        }
        val samples = mutableListOf<AudioSample>()
        var aacFormat: MediaFormat? = null
        val frameBytes = 2 * channels
        var pcmOffset = 0
        var framesFed = 0L
        var inputEos = false
        var outputEos = false
        val info = MediaCodec.BufferInfo()
        try {
            while (!outputEos) {
                if (!inputEos) {
                    val inIndex = encoder.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val buffer = encoder.getInputBuffer(inIndex)!!
                        val remaining = pcm.size - pcmOffset
                        if (remaining <= 0) {
                            encoder.queueInputBuffer(
                                inIndex, 0, 0, 0,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                            )
                            inputEos = true
                        } else {
                            val take = minOf(remaining, buffer.capacity(), 8192)
                            val aligned = take - (take % frameBytes)
                            if (aligned <= 0) {
                                encoder.queueInputBuffer(
                                    inIndex, 0, 0, 0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                )
                                inputEos = true
                            } else {
                                buffer.put(pcm, pcmOffset, aligned)
                                val ptsUs = framesFed * 1_000_000L / sampleRate
                                encoder.queueInputBuffer(inIndex, 0, aligned, ptsUs, 0)
                                framesFed += aligned / frameBytes
                                pcmOffset += aligned
                            }
                        }
                    }
                }
                when (val outIndex = encoder.dequeueOutputBuffer(info, 10_000)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        aacFormat = encoder.outputFormat
                    }
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    else -> {
                        if (outIndex >= 0) {
                            val outBuffer = encoder.getOutputBuffer(outIndex)!!
                            if (info.size > 0 &&
                                info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
                            ) {
                                val bytes = ByteArray(info.size)
                                outBuffer.position(info.offset)
                                outBuffer.limit(info.offset + info.size)
                                outBuffer.get(bytes)
                                samples.add(AudioSample(bytes, info.presentationTimeUs, info.flags))
                            }
                            encoder.releaseOutputBuffer(outIndex, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                outputEos = true
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
            return null
        } finally {
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
        }
        val outFormat = aacFormat ?: return null
        if (samples.isEmpty()) return null
        return PreparedAudio(samples, outFormat)
    }

    // ---------- Video: Canvas frames -> AVC -> MP4 ----------

    private suspend fun encodeVideo(
        context: Context,
        track: Track,
        art: Bitmap?,
        fonts: ShareVideoGenerator.ShareVideoFonts,
        audio: PreparedAudio,
        onProgress: (Float) -> Unit,
    ): File? {
        val outFile = ShareVideoGenerator.shareVideoFile(context, track.videoId)
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var surface: Surface? = null
        var muxerStarted = false
        try {
            val videoFormat = MediaFormat.createVideoFormat(
                VIDEO_MIME, ShareVideoGenerator.WIDTH, ShareVideoGenerator.HEIGHT,
            ).apply {
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface,
                )
                setInteger(MediaFormat.KEY_BIT_RATE, VIDEO_BITRATE)
                setInteger(MediaFormat.KEY_FRAME_RATE, ShareVideoGenerator.FRAME_RATE)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            encoder = MediaCodec.createEncoderByType(VIDEO_MIME)
            encoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            surface = encoder.createInputSurface()
            val inputSurface = surface ?: return null
            encoder.start()

            muxer = MediaMuxer(outFile.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var videoTrack = -1
            var audioTrack = -1
            val pendingVideo = mutableListOf<Pair<MediaCodec.BufferInfo, ByteArray>>()
            val info = MediaCodec.BufferInfo()

            fun drainVideo(timeoutUs: Long): Boolean {
                var sawEos = false
                while (true) {
                    val outIndex = encoder!!.dequeueOutputBuffer(info, timeoutUs)
                    when (outIndex) {
                        MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            videoTrack = muxer!!.addTrack(encoder.outputFormat)
                            audioTrack = muxer.addTrack(audio.format)
                            muxer.start()
                            muxerStarted = true
                            for ((pendingInfo, pendingBytes) in pendingVideo) {
                                muxer.writeSampleData(
                                    videoTrack, ByteBuffer.wrap(pendingBytes), pendingInfo,
                                )
                            }
                            pendingVideo.clear()
                        }
                        MediaCodec.INFO_TRY_AGAIN_LATER -> return sawEos
                        else -> {
                            if (outIndex < 0) return sawEos
                            val outBuffer = encoder.getOutputBuffer(outIndex)!!
                            if (info.size > 0 &&
                                info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
                            ) {
                                val bytes = ByteArray(info.size)
                                outBuffer.position(info.offset)
                                outBuffer.limit(info.offset + info.size)
                                outBuffer.get(bytes)
                                val copy = MediaCodec.BufferInfo().apply {
                                    set(0, bytes.size, info.presentationTimeUs, info.flags)
                                }
                                if (muxerStarted) {
                                    muxer!!.writeSampleData(videoTrack, ByteBuffer.wrap(bytes), copy)
                                } else {
                                    pendingVideo.add(copy to bytes)
                                }
                            }
                            encoder.releaseOutputBuffer(outIndex, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                sawEos = true
                                return sawEos
                            }
                        }
                    }
                }
            }

            // Render 450 frames, paced in real time (see the class doc).
            val startNs = System.nanoTime()
            val totalFrames = ShareVideoGenerator.TOTAL_FRAMES
            for (frame in 0 until totalFrames) {
                coroutineContext.ensureActive()
                // Surface.lockCanvas has no no-arg overload — the
                // dirty Rect is null (the whole frame is redrawn).
                val canvas = inputSurface.lockCanvas(null)
                try {
                    ShareVideoGenerator.drawShareVideoFrame(
                        canvas, art, track, fonts,
                        frame.toFloat() / (totalFrames - 1),
                    )
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }
                drainVideo(0)
                onProgress((frame + 1).toFloat() / totalFrames)
                val targetNs = startNs + (frame + 1) * 1_000_000_000L / ShareVideoGenerator.FRAME_RATE
                val sleepMs = (targetNs - System.nanoTime()) / 1_000_000L
                if (sleepMs > 0) delay(sleepMs)
            }
            encoder!!.signalEndOfInputStream()
            // Drain the tail until the encoder's EOS (bounded rounds).
            var tailEos = false
            var tailRounds = 0
            while (!tailEos && tailRounds++ < 200) {
                tailEos = drainVideo(10_000)
            }

            // Audio samples go last (per-track order is what the
            // muxer requires; the timestamps keep them in sync).
            if (muxerStarted) {
                for (sample in audio.samples) {
                    val sampleInfo = MediaCodec.BufferInfo().apply {
                        set(0, sample.bytes.size, sample.ptsUs, sample.flags)
                    }
                    muxer.writeSampleData(audioTrack, ByteBuffer.wrap(sample.bytes), sampleInfo)
                }
            } else {
                return null
            }
            return outFile
        } catch (e: CancellationException) {
            outFile.delete()
            throw e
        } catch (_: Exception) {
            outFile.delete()
            return null
        } finally {
            runCatching { surface?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }
}

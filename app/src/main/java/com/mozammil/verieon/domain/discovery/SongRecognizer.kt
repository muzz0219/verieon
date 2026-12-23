package com.mozammil.verieon.domain.discovery

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File

/**
 * Echo Find recorder + matcher (Echo REA §3.8, own code).
 *
 * The mic records a short clip (AAC in an .m4a file in the app's
 * cache dir, deleted right after the upload), the clip is sent to
 * AudD — the recognition service — and AudD's answer is parsed by
 * [parseAudDResponse]. The clip is never kept, never sent anywhere
 * else, and never recorded without the user tapping Listen (the
 * screen states this before the mic starts).
 *
 * Call order: [startListening] → (user hears the pulsing UI, live
 * [amplitude] bars) → [stopAndRecognize] with the user's AudD key.
 * [cancel] abandons a listen without uploading anything.
 *
 * Plain class (no @Inject — the default [auddUrl] argument is one
 * Hilt cannot provide, same shape as LrcLibClient); AppModule
 * provides the singleton.
 */
class SongRecognizer(
    private val okHttpClient: OkHttpClient,
    private val auddUrl: String = AUDD_URL,
) {
    companion object {
        const val AUDD_URL = "https://api.audd.io/"
        /** A listen longer than this is auto-stopped by the caller; the clip itself caps here. */
        const val MAX_CLIP_MS = 15_000L
    }

    private var recorder: MediaRecorder? = null
    private var clipFile: File? = null
    private var startedAtMs: Long = 0L
    private var amplitudeJob: Job? = null
    private var scopeJob = kotlinx.coroutines.SupervisorJob()
    private val scope get() = CoroutineScope(scopeJob + Dispatchers.Main)

    private val _amplitude = MutableStateFlow(0f)
    /** Live mic level 0..1 while listening (MediaRecorder.maxAmplitude, polled). */
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    /**
     * Start the mic. Returns false when the recorder could not
     * start (mic busy, permission revoked mid-flow) — the caller
     * shows the failure, never a fake listening state.
     */
    fun startListening(context: Context): Boolean {
        if (_isListening.value) return true
        if (!scopeJob.isActive) scopeJob = kotlinx.coroutines.SupervisorJob()
        return try {
            val file = File(context.cacheDir, "verieon-find-${System.currentTimeMillis()}.m4a")
            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setAudioSamplingRate(44100)
            rec.setAudioEncodingBitRate(128_000)
            rec.setOutputFile(file.absolutePath)
            rec.prepare()
            rec.start()
            recorder = rec
            clipFile = file
            startedAtMs = System.currentTimeMillis()
            _isListening.value = true
            amplitudeJob = scope.launch {
                while (_isListening.value) {
                    val peak = runCatching { rec.maxAmplitude }.getOrDefault(0)
                    _amplitude.value = (peak / 32767f).coerceIn(0f, 1f)
                    delay(100)
                }
            }
            true
        } catch (_: Exception) {
            releaseRecorder()
            false
        }
    }

    /**
     * Stop the mic and ask AudD what it heard. [apiKey] blank →
     * [RecognitionFailure.NoApiKey] (the clip is deleted, nothing
     * is uploaded). A clip shorter than ~2 s → [RecognitionFailure.TooShort].
     */
    suspend fun stopAndRecognize(apiKey: String): Result<RecognitionMatch?> =
        withContext(Dispatchers.IO) {
            val file = clipFile
            val elapsed = System.currentTimeMillis() - startedAtMs
            stopRecorder()
            try {
                if (apiKey.isBlank()) {
                    return@withContext Result.failure(
                        IllegalStateException(RecognitionFailure.NoApiKey.message),
                    )
                }
                if (file == null || !file.exists() || file.length() == 0L || elapsed < 2_000L) {
                    return@withContext Result.failure(
                        IllegalStateException(RecognitionFailure.TooShort.message),
                    )
                }
                val body = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("api_token", apiKey.trim())
                    .addFormDataPart(
                        "file", file.name,
                        file.asRequestBody("audio/mp4".toMediaType()),
                    )
                    .build()
                val request = Request.Builder().url(auddUrl).post(body).build()
                val response = runCatching { okHttpClient.newCall(request).execute() }
                    .getOrElse { cause ->
                        return@withContext Result.failure(
                            IllegalStateException(
                                RecognitionFailure.ServiceError(
                                    cause.message ?: "network error",
                                ).message,
                            ),
                        )
                    }
                response.use { resp ->
                    val text = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException(
                                RecognitionFailure.ServiceError("HTTP ${resp.code}").message,
                            ),
                        )
                    }
                    val parsed = parseAudDResponse(text)
                    parsed.fold(
                        onSuccess = { match ->
                            if (match == null) {
                                Result.failure(
                                    IllegalStateException(RecognitionFailure.NoMatch.message),
                                )
                            } else {
                                Result.success(match)
                            }
                        },
                        onFailure = { cause ->
                            Result.failure(
                                IllegalStateException(
                                    RecognitionFailure.ServiceError(
                                        cause.message ?: "bad reply",
                                    ).message,
                                ),
                            )
                        },
                    )
                }
            } finally {
                runCatching { file?.delete() }
                clipFile = null
            }
        }

    /** Abandon a listen: stop the mic, delete the clip, upload nothing. */
    fun cancel() {
        scopeJob.cancel()
        stopRecorder()
        runCatching { clipFile?.delete() }
        clipFile = null
    }

    private fun stopRecorder() {
        amplitudeJob?.cancel()
        amplitudeJob = null
        _amplitude.value = 0f
        _isListening.value = false
        val rec = recorder
        recorder = null
        if (rec != null) {
            runCatching { rec.stop() }
            runCatching { rec.release() }
        }
    }

    private fun releaseRecorder() {
        amplitudeJob?.cancel()
        amplitudeJob = null
        _amplitude.value = 0f
        _isListening.value = false
        runCatching { recorder?.release() }
        recorder = null
    }
}

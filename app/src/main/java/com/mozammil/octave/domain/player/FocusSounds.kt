package com.mozammil.octave.domain.player

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Focus & sleep sounds (N5, §7.2 / FEATURES.md): built-in, generated on-device. */
enum class FocusSound(val label: String) {
    RAIN("Rain"),
    WHITE_NOISE("White noise"),
    BROWN_NOISE("Brown noise"),
}

/** One mixer layer: which sound, playing or not, and its volume 0.0–1.0. */
data class FocusLayerState(
    val sound: FocusSound,
    val playing: Boolean = false,
    val volume: Float = 0.5f,
)

/**
 * Pure PCM synthesis for the focus sounds — no network, no bundled
 * audio files, no paid key. Every sound is a deterministic 8-second
 * loop (seeded Random), generated once and cached as a WAV file, so
 * the generator cost is paid once per install.
 *
 * - Rain: white noise through a one-pole low-pass + a slow amplitude
 *   wobble (the patter), plus a faint higher "drizzle" layer.
 * - White noise: flat random.
 * - Brown noise: integrated noise (leaky integrator) — deep, soft.
 *
 * The loop seam is crossfaded (last 100 ms blended into the first
 * 100 ms) so the 8-second loop does not click.
 */
object FocusSoundGenerator {
    const val SAMPLE_RATE = 22050
    const val DURATION_SECONDS = 8
    const val SEED = 42L
    const val CROSSFADE_MS = 100

    /** Generate [sound] as 16-bit mono PCM samples. Deterministic for a given sound. */
    fun generate(sound: FocusSound): ShortArray {
        val count = SAMPLE_RATE * DURATION_SECONDS
        val random = Random(SEED + sound.ordinal)
        val out = ShortArray(count)
        var brown = 0.0
        var lowpassed = 0.0
        for (i in 0 until count) {
            val white = random.nextFloat() * 2f - 1f
            val t = i.toDouble() / SAMPLE_RATE
            val sample = when (sound) {
                FocusSound.WHITE_NOISE -> white * 0.5f
                FocusSound.BROWN_NOISE -> {
                    // Leaky integrator: brown noise is the integral
                    // of white noise, kept from wandering off.
                    brown = (brown + 0.02 * white) / 1.02
                    (brown * 3.5f).toFloat().coerceIn(-1f, 1f) * 0.8f
                }
                FocusSound.RAIN -> {
                    // One-pole low-pass on the noise (rain is
                    // mostly low-frequency patter) + a slow wobble
                    // + a faint high drizzle.
                    lowpassed += 0.08 * (white - lowpassed)
                    val wobble = 0.75f + 0.25f * sin(2.0 * PI * 0.4 * t).toFloat()
                    val drizzle = white * 0.08f
                    ((lowpassed * 1.6f + drizzle) * wobble).coerceIn(-1f, 1f) * 0.7f
                }
            }
            out[i] = (sample * 32767f).toInt().coerceIn(-32768, 32767).toShort()
        }
        // Crossfade the seam: blend the last CROSSFADE_MS into the
        // first CROSSFADE_MS so the loop point is inaudible.
        val fadeSamples = SAMPLE_RATE * CROSSFADE_MS / 1000
        for (i in 0 until fadeSamples) {
            val t = i.toFloat() / fadeSamples
            val head = out[i] / 32768f
            val tail = out[count - fadeSamples + i] / 32768f
            out[i] = ((head * t + tail * (1f - t)) * 32767f)
                .toInt().coerceIn(-32768, 32767).toShort()
        }
        return out
    }

    /** Write [samples] as a 16-bit mono WAV file. */
    fun writeWav(file: File, samples: ShortArray) {
        val bytes = ByteArray(samples.size * 2)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(samples)
        val dataSize = bytes.size
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + dataSize)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16) // PCM chunk size
        header.putShort(1) // PCM format
        header.putShort(1) // mono
        header.putInt(SAMPLE_RATE)
        header.putInt(SAMPLE_RATE * 2) // byte rate
        header.putShort(2) // block align
        header.putShort(16) // bits per sample
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataSize)
        FileOutputStream(file).use { out ->
            out.write(header.array())
            out.write(bytes)
        }
    }
}

/**
 * Plays the focus sounds through their own looping players —
 * independent of the music player, so rain can play under a song
 * or on its own, and the sleep timer stops both. Volume is per
 * layer (the mixer). Files are generated on first use into the app
 * cache; nothing is downloaded.
 */
@Singleton
class FocusSoundPlayer @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _layers = MutableStateFlow(
        FocusSound.values().map { FocusLayerState(it) },
    )
    val layers: StateFlow<List<FocusLayerState>> = _layers.asStateFlow()

    private val players = mutableMapOf<FocusSound, ExoPlayer>()
    private val generating = mutableSetOf<FocusSound>()

    /** Toggle one sound on/off. */
    fun toggle(sound: FocusSound) {
        val layer = _layers.value.first { it.sound == sound }
        if (layer.playing) stop(sound) else play(sound)
    }

    /** Set one layer's volume (0.0–1.0). */
    fun setVolume(sound: FocusSound, volume: Float) {
        val v = volume.coerceIn(0f, 1f)
        _layers.value = _layers.value.map {
            if (it.sound == sound) it.copy(volume = v) else it
        }
        players[sound]?.volume = v
    }

    /** Stop every focus sound. Called by the sleep timer on finish. */
    fun stopAll() {
        FocusSound.values().forEach { stop(it) }
    }

    fun isAnyPlaying(): Boolean = _layers.value.any { it.playing }

    private fun play(sound: FocusSound) {
        val layer = _layers.value.first { it.sound == sound }
        _layers.value = _layers.value.map {
            if (it.sound == sound) it.copy(playing = true) else it
        }
        scope.launch {
            val file = withContext(Dispatchers.IO) { wavFile(sound) } ?: run {
                _layers.value = _layers.value.map {
                    if (it.sound == sound) it.copy(playing = false) else it
                }
                return@launch
            }
            val player = players.getOrPut(sound) {
                ExoPlayer.Builder(context).build().apply {
                    repeatMode = Player.REPEAT_MODE_ONE
                }
            }
            player.setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(file)))
            player.volume = layer.volume
            player.prepare()
            player.play()
        }
    }

    private fun stop(sound: FocusSound) {
        players[sound]?.let {
            it.stop()
            it.clearMediaItems()
        }
        _layers.value = _layers.value.map {
            if (it.sound == sound) it.copy(playing = false) else it
        }
    }

    /** The cached WAV for [sound], generating it on first use. */
    private fun wavFile(sound: FocusSound): File? {
        return try {
            val dir = File(context.cacheDir, "focus_sounds").apply { mkdirs() }
            val file = File(dir, "${sound.name.lowercase()}.wav")
            if (!file.exists() || file.length() == 0L) {
                val samples = FocusSoundGenerator.generate(sound)
                FocusSoundGenerator.writeWav(file, samples)
            }
            file
        } catch (_: Exception) {
            null
        }
    }

    fun release() {
        players.values.forEach { it.release() }
        players.clear()
    }
}

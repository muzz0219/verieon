package com.mozammil.verieon.domain.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.local.TrackEqDao
import com.mozammil.verieon.data.local.TrackEqEntity
import com.mozammil.verieon.model.LoudnessPreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** One EQ band as the UI shows it: centre frequency + level range. */
data class EqBand(
    val index: Int,
    /** Centre frequency in Hz. */
    val centerFreqHz: Int,
    /** Current level in millibels. */
    val levelMillibels: Int,
    val minLevelMillibels: Int,
    val maxLevelMillibels: Int,
)

/**
 * Full equalizer (Slice 2.5, ARCHITECTURE.md §7.2) — REPLACES the
 * Now Playing placeholder dialog ("lands in Slice 2.5").
 *
 * Own code over the first-party `android.media.audiofx` effects:
 * [Equalizer] for the bands, [BassBoost] for bass, applied to the
 * player's audio session. Bands are built from
 * `Equalizer.getNumberOfBands()` — never hard-coded to 5 — and
 * presets are curves resampled to that band count
 * ([EqPresets]). Playback speed goes through ExoPlayer
 * [androidx.media3.common.PlaybackParameters] with pitch preserved;
 * PlayerManager applies [speed] to the player.
 *
 * **Re-attach:** the effects belong to an audio session id, so
 * [attach] is called again whenever the session id changes
 * (PlayerManager's `onAudioSessionIdChanged`) — the old effects are
 * released first and the current state re-applied to the new ones.
 *
 * **Never breaks playback:** every effect call is wrapped — a
 * device without the effects (or one that throws on creation) just
 * reports [supported] = false and the UI says so; playback is
 * untouched. When EQ is off globally, no effect is ever created.
 *
 * **Per-song memory:** "Remember EQ for this song" stores the
 * preset + band levels + bass boost + speed in `track_eq`
 * (Room v6). [applyForTrack] restores it on track change; without
 * a stored row the global preset applies and speed returns to 1×.
 */
@Singleton
class EqualizerManager @Inject constructor(
    private val trackEqDao: TrackEqDao,
    private val preferencesStore: PreferencesStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _supported = MutableStateFlow(false)
    /** False on devices whose audio effects cannot be created. */
    val supported: StateFlow<Boolean> = _supported.asStateFlow()

    private val _bands = MutableStateFlow<List<EqBand>>(emptyList())
    /** Bands of the attached Equalizer; empty until attached. */
    val bands: StateFlow<List<EqBand>> = _bands.asStateFlow()

    private val _preset = MutableStateFlow("flat")
    val preset: StateFlow<String> = _preset.asStateFlow()

    private val _bassBoost = MutableStateFlow(0)
    /** BassBoost strength, 0–1000. */
    val bassBoost: StateFlow<Int> = _bassBoost.asStateFlow()

    private val _speed = MutableStateFlow(1.0f)
    /** Playback speed, 0.5–2.0. PlayerManager applies it to the player. */
    val speed: StateFlow<Float> = _speed.asStateFlow()

    private val _eqEnabled = MutableStateFlow(false)
    val eqEnabled: StateFlow<Boolean> = _eqEnabled.asStateFlow()

    private val _nightMode = MutableStateFlow(false)
    val nightMode: StateFlow<Boolean> = _nightMode.asStateFlow()

    private val _rememberForSong = MutableStateFlow(false)
    /** True when the current track has a stored row in `track_eq`. */
    val rememberForSong: StateFlow<Boolean> = _rememberForSong.asStateFlow()

    private var equalizer: Equalizer? = null
    private var bassBoostEffect: BassBoost? = null
    private var audioSessionId: Int = 0
    private var currentVideoId: String? = null
    private var bandCount: Int = 0
    private var minLevel: Short = 0
    private var maxLevel: Short = 0

    // --- Player & Audio (fix/player-audio, Echo #148/#149/#152) -----
    // Audio normalisation is a LoudnessEnhancer on the same audio
    // session — the first-party effect whose target gain IS Echo's
    // loudness preset (Quiet −600 / Normal 0 / Loud +300 /
    // Aggressive +700 mB). It is independent of the EQ switch: it
    // applies when normalisation is on, even with the EQ off.
    // USB-DAC bit-perfect bypass drops EVERY effect (EQ, bass,
    // loudness) — a bit-perfect path has no processing in it.
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var normalizationOn = false
    private var loudnessPreset = LoudnessPreset.NORMAL
    private var usbDacBypass = false

    /** True while the LoudnessEnhancer is actually attached. */
    private val _normalizationApplied = MutableStateFlow(false)
    val normalizationApplied: StateFlow<Boolean> = _normalizationApplied.asStateFlow()

    init {
        scope.launch {
            _eqEnabled.value = preferencesStore.eqEnabled.first()
            _preset.value = preferencesStore.eqPreset.first()
            _nightMode.value = preferencesStore.nightMode.first()
        }
        scope.launch {
            preferencesStore.audioNormalization.collect { value ->
                normalizationOn = value
                applyNormalization()
            }
        }
        scope.launch {
            preferencesStore.loudnessPreset.collect { preset ->
                loudnessPreset = preset
                applyNormalization()
            }
        }
    }

    /**
     * USB-DAC bit-perfect bypass (Echo #152): with a DAC connected
     * and the toggle on, every effect is dropped and none is
     * created until the bypass lifts — then the session re-attaches
     * from scratch.
     */
    fun setUsbDacBypass(active: Boolean) {
        if (usbDacBypass == active) return
        usbDacBypass = active
        if (active) {
            releaseEffects()
            _supported.value = false
            _bands.value = emptyList()
        } else {
            attach(audioSessionId)
        }
    }

    /**
     * (Re-)create or drop the LoudnessEnhancer for the current
     * session + preset. Safe to call any time: no session, bypass
     * active, or normalisation off all mean "no effect". A device
     * whose LoudnessEnhancer throws just reports not-applied —
     * playback is untouched.
     */
    private fun applyNormalization() {
        if (!normalizationOn || audioSessionId == 0 || usbDacBypass) {
            releaseLoudness()
            return
        }
        try {
            val enhancer = loudnessEnhancer ?: LoudnessEnhancer(audioSessionId).also {
                loudnessEnhancer = it
            }
            enhancer.setTargetGain(loudnessPreset.targetGainMb)
            enhancer.enabled = true
            _normalizationApplied.value = true
        } catch (_: Exception) {
            releaseLoudness()
        }
    }

    private fun releaseLoudness() {
        try {
            loudnessEnhancer?.enabled = false
        } catch (_: Exception) {
        }
        try {
            loudnessEnhancer?.release()
        } catch (_: Exception) {
        }
        loudnessEnhancer = null
        _normalizationApplied.value = false
    }

    /**
     * (Re-)attach the effects to [sessionId]. Safe to call with
     * session id 0 (nothing created yet) and repeatedly with the
     * same id. The old effects are always released first.
     *
     * Normalisation is independent of the EQ switch: with the EQ
     * off, no Equalizer is created, but the LoudnessEnhancer still
     * attaches when normalisation is on. With the USB-DAC bypass
     * active, nothing is created at all.
     */
    fun attach(sessionId: Int) {
        audioSessionId = sessionId
        releaseEffects()
        if (sessionId == 0 || usbDacBypass) {
            _supported.value = false
            _bands.value = emptyList()
            return
        }
        if (!_eqEnabled.value) {
            _supported.value = false
            _bands.value = emptyList()
            applyNormalization()
            return
        }
        try {
            val eq = Equalizer(0, sessionId)
            bandCount = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            minLevel = range[0]
            maxLevel = range[1]
            val bands = (0 until bandCount).map { band ->
                EqBand(
                    index = band,
                    centerFreqHz = (eq.getCenterFreq(band.toShort()) / 1000).toInt(),
                    levelMillibels = eq.getBandLevel(band.toShort()).toInt(),
                    minLevelMillibels = minLevel.toInt(),
                    maxLevelMillibels = maxLevel.toInt(),
                )
            }
            equalizer = eq
            bassBoostEffect = try {
                BassBoost(0, sessionId)
            } catch (_: Exception) {
                null // Bass boost is a nicety; EQ works without it.
            }
            _supported.value = true
            _bands.value = bands
            applyCurrentToEffects()
            eq.enabled = true
            bassBoostEffect?.let {
                it.setStrength(_bassBoost.value.toShort())
                it.enabled = true
            }
            applyNormalization()
        } catch (_: Exception) {
            // Unsupported device / no effects: never crash, never
            // touch playback. The UI reads `supported` and says so.
            releaseEffects()
            _supported.value = false
            _bands.value = emptyList()
        }
    }

    /** Global EQ on/off (§9.1 `eq_enabled`, default OFF). */
    fun setEnabled(enabled: Boolean) {
        _eqEnabled.value = enabled
        scope.launch { preferencesStore.setEqEnabled(enabled) }
        if (enabled) attach(audioSessionId) else {
            releaseEffects()
            // The EQ going off must not kill normalisation — it is
            // its own effect on the same session.
            applyNormalization()
        }
    }

    /** Apply a preset curve, resampled to this device's band count. */
    fun applyPreset(presetId: String) {
        val id = if (presetId in EqPresets.PRESET_IDS) presetId else "flat"
        _preset.value = id
        scope.launch { preferencesStore.setEqPreset(id) }
        val gains = if (bandCount > 0) EqPresets.gainsForBandCount(id, bandCount) else emptyList()
        applyBandLevels(gains)
        saveCurrentForSong()
    }

    /** Move one band slider — the preset becomes "custom". */
    fun setBandLevel(bandIndex: Int, levelMillibels: Int) {
        if (bandIndex !in 0 until bandCount) return
        _preset.value = "custom"
        val current = _bands.value.toMutableList()
        if (bandIndex !in current.indices) return
        current[bandIndex] = current[bandIndex].copy(
            levelMillibels = levelMillibels.coerceIn(minLevel.toInt(), maxLevel.toInt()),
        )
        _bands.value = current
        applyBandLevels(current.map { it.levelMillibels })
        saveCurrentForSong()
    }

    /** BassBoost strength 0–1000. */
    fun setBassBoost(strength: Int) {
        _bassBoost.value = strength.coerceIn(0, 1000)
        try {
            bassBoostEffect?.setStrength(_bassBoost.value.toShort())
        } catch (_: Exception) {
            // Effect gone (session changed); re-attach re-applies.
        }
        saveCurrentForSong()
    }

    /** Playback speed 0.5–2.0, pitch preserved by the player. */
    fun setSpeed(speed: Float) {
        _speed.value = speed.coerceIn(0.5f, 2.0f)
        saveCurrentForSong()
    }

    /** Night mode toggle (§9.1 `night_mode`) — applied by PlayerManager to the compressor. */
    fun setNightMode(enabled: Boolean) {
        _nightMode.value = enabled
        scope.launch { preferencesStore.setNightMode(enabled) }
    }

    /**
     * Load (or clear) the per-song EQ for [videoId]. Called by
     * PlayerManager on every track change. A stored row wins;
     * otherwise the global preset applies and speed returns to 1×.
     */
    fun applyForTrack(videoId: String?) {
        currentVideoId = videoId
        if (videoId == null) {
            _rememberForSong.value = false
            return
        }
        scope.launch {
            val stored = try {
                EqStateJson.decode(trackEqDao.get(videoId)?.presetOrBands)
            } catch (_: Exception) {
                null
            }
            if (stored == null) {
                _rememberForSong.value = false
                _speed.value = 1.0f
                // No stored row: the previous song's bass boost must
                // not leak into this one.
                _bassBoost.value = 0
                try {
                    bassBoostEffect?.setStrength(0)
                } catch (_: Exception) {
                }
                val gains = if (bandCount > 0) {
                    EqPresets.gainsForBandCount(_preset.value, bandCount)
                } else {
                    emptyList()
                }
                applyBandLevels(gains)
                return@launch
            }
            _rememberForSong.value = true
            _preset.value = stored.preset
            _bassBoost.value = stored.bassBoost
            _speed.value = stored.speed
            val gains = if (stored.bands.size == bandCount && bandCount > 0) {
                stored.bands
            } else {
                // Different band count than the storing device — the
                // stored levels would land on the wrong bands, so
                // fall back to the preset curve.
                if (bandCount > 0) EqPresets.gainsForBandCount(stored.preset, bandCount) else emptyList()
            }
            applyBandLevels(gains)
            try {
                bassBoostEffect?.setStrength(_bassBoost.value.toShort())
            } catch (_: Exception) {
            }
        }
    }

    /**
     * "Remember EQ for this song": on saves the current state to
     * `track_eq` now; off deletes the row so the track goes back to
     * the global preset next time.
     */
    fun setRememberForSong(remember: Boolean) {
        val videoId = currentVideoId ?: return
        _rememberForSong.value = remember
        scope.launch {
            if (remember) {
                try {
                    trackEqDao.upsert(TrackEqEntity(videoId, EqStateJson.encode(currentState())))
                } catch (_: Exception) {
                }
            } else {
                try {
                    trackEqDao.delete(videoId)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun currentState(): EqState = EqState(
        preset = _preset.value,
        bands = _bands.value.map { it.levelMillibels },
        bassBoost = _bassBoost.value,
        speed = _speed.value,
    )

    private fun saveCurrentForSong() {
        val videoId = currentVideoId ?: return
        if (!_rememberForSong.value) return
        scope.launch {
            try {
                trackEqDao.upsert(TrackEqEntity(videoId, EqStateJson.encode(currentState())))
            } catch (_: Exception) {
            }
        }
    }

    private fun applyBandLevels(levels: List<Int>) {
        val eq = equalizer ?: return
        val current = _bands.value
        val updated = current.mapIndexed { index, band ->
            val level = levels.getOrNull(index)?.let {
                EqPresets.clampGain(it, minLevel, maxLevel).toInt()
            } ?: band.levelMillibels
            band.copy(levelMillibels = level)
        }
        _bands.value = updated
        applyCurrentToEffects()
    }

    private fun applyCurrentToEffects() {
        val eq = equalizer ?: return
        _bands.value.forEach { band ->
            try {
                eq.setBandLevel(
                    band.index.toShort(),
                    EqPresets.clampGain(band.levelMillibels, minLevel, maxLevel),
                )
            } catch (_: Exception) {
                // One band failing must not break the rest (or playback).
            }
        }
    }

    private fun releaseEffects() {
        try {
            equalizer?.enabled = false
        } catch (_: Exception) {
        }
        try {
            bassBoostEffect?.enabled = false
        } catch (_: Exception) {
        }
        try {
            equalizer?.release()
        } catch (_: Exception) {
        }
        try {
            bassBoostEffect?.release()
        } catch (_: Exception) {
        }
        equalizer = null
        bassBoostEffect = null
        releaseLoudness()
        if (!_eqEnabled.value) {
            _bands.value = emptyList()
        }
    }

    fun release() {
        releaseEffects()
    }
}

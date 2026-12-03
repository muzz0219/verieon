package com.mozammil.verieon.domain.player

import com.mozammil.verieon.data.local.PreferencesStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Sleep-timer duration choices (Slice 2.5, §7.2). */
enum class SleepTimerDuration(val minutes: Int?, val label: String) {
    OFF(null, "Off"),
    MIN_15(15, "15 min"),
    MIN_30(30, "30 min"),
    MIN_45(45, "45 min"),
    MIN_60(60, "60 min"),
    END_OF_TRACK(null, "End of track"),
}

/** What the UI shows for a running timer. Pure data, computed by [SleepTimerMath]. */
data class SleepTimerState(
    val duration: SleepTimerDuration = SleepTimerDuration.OFF,
    /** Milliseconds left until the timer fires (0 when off). */
    val remainingMs: Long = 0L,
    /** True while the volume is fading (the last `fadeOutSeconds`). */
    val isFading: Boolean = false,
    /** 1.0 = full volume, 0.0 = silent — the fade multiplier. */
    val fadeVolume: Float = 1.0f,
    /** True during the last minute — shake-to-extend is armed. */
    val shakeArmed: Boolean = false,
)

/**
 * Pure sleep-timer maths — no clock, no coroutines — unit-tested in CI.
 *
 * The volume fades linearly over the last [fadeOutSeconds] of the
 * timer, then the player pauses. `fadeVolume` is the multiplier the
 * player applies to its volume.
 */
object SleepTimerMath {

    fun compute(
        duration: SleepTimerDuration,
        remainingMs: Long,
        fadeOutSeconds: Int,
    ): SleepTimerState {
        if (duration == SleepTimerDuration.OFF) {
            return SleepTimerState(duration = SleepTimerDuration.OFF)
        }
        val fadeMs = fadeOutSeconds * 1000L
        val isFading = duration != SleepTimerDuration.END_OF_TRACK &&
            remainingMs in 1..fadeMs
        val fadeVolume = if (isFading) {
            (remainingMs.toFloat() / fadeMs).coerceIn(0f, 1f)
        } else {
            1.0f
        }
        return SleepTimerState(
            duration = duration,
            remainingMs = remainingMs.coerceAtLeast(0L),
            isFading = isFading,
            fadeVolume = fadeVolume,
            shakeArmed = duration != SleepTimerDuration.END_OF_TRACK &&
                remainingMs in 1..60_000L,
        )
    }
}

/**
 * Sleep timer (Slice 2.5, §7.2): 15/30/45/60 min or end-of-track;
 * volume fades over the last `fade_out_seconds` (default 30) then
 * pauses. The timer lives in this app-scoped singleton, so it
 * survives backgrounding — the foreground playback service keeps
 * the process alive while music plays, and the countdown runs on
 * its own coroutine, not on any screen.
 *
 * [onFade] reports the volume multiplier while fading;
 * [onFinish] fires once when the timer expires (PlayerManager
 * pauses and restores full volume). Both are set by PlayerManager;
 * the UI only reads [state] and calls [start]/[cancel]/[extend].
 *
 * Shake-to-extend (+10 min) is wired by PlayerManager through
 * [extendBy10] — it only acts while [SleepTimerState.shakeArmed]
 * is true, i.e. during the last minute.
 */
@Singleton
class SleepTimer @Inject constructor(
    private val preferencesStore: PreferencesStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _state = MutableStateFlow(SleepTimerState())
    val state: StateFlow<SleepTimerState> = _state.asStateFlow()

    /** Set by PlayerManager: volume multiplier during the fade. */
    var onFade: ((Float) -> Unit)? = null

    /** Set by PlayerManager: pause playback when the timer fires. */
    var onFinish: (() -> Unit)? = null

    private var tickJob: kotlinx.coroutines.Job? = null
    private var deadlineMs: Long = 0L
    private var fadeOutSeconds: Int = 30

    init {
        scope.launch {
            fadeOutSeconds = preferencesStore.fadeOutSeconds.first()
        }
    }

    /** Start (or restart) the timer. OFF cancels. */
    fun start(duration: SleepTimerDuration) {
        cancel()
        if (duration == SleepTimerDuration.OFF) return
        scope.launch {
            fadeOutSeconds = preferencesStore.fadeOutSeconds.first()
            if (duration == SleepTimerDuration.END_OF_TRACK) {
                _state.value = SleepTimerState(duration = duration, remainingMs = -1L)
                return@launch
            }
            val totalMs = (duration.minutes ?: 0) * 60_000L
            deadlineMs = System.currentTimeMillis() + totalMs
            tickJob = scope.launch {
                while (true) {
                    val remaining = deadlineMs - System.currentTimeMillis()
                    if (remaining <= 0L) {
                        finish()
                        return@launch
                    }
                    val computed = SleepTimerMath.compute(duration, remaining, fadeOutSeconds)
                    _state.value = computed
                    onFade?.invoke(computed.fadeVolume)
                    delay(1000L)
                }
            }
        }
    }

    /** Cancel the timer and restore full volume. */
    fun cancel() {
        tickJob?.cancel()
        tickJob = null
        _state.value = SleepTimerState()
        onFade?.invoke(1.0f)
    }

    /**
     * Shake-to-extend: +10 minutes, only during the last minute
     * (when [SleepTimerState.shakeArmed] is true). Called by the
     * shake detector; a no-op at any other time.
     */
    fun extendBy10() {
        val current = _state.value
        if (!current.shakeArmed) return
        deadlineMs += 10 * 60_000L
        val remaining = deadlineMs - System.currentTimeMillis()
        _state.value = SleepTimerMath.compute(current.duration, remaining, fadeOutSeconds)
    }

    /**
     * The current track ended while the timer was in end-of-track
     * mode — the timer fires instead of advancing the queue.
     * PlayerManager calls this from its track-end path and skips
     * the normal advance when it returns true.
     */
    fun onTrackEnded(): Boolean {
        if (_state.value.duration != SleepTimerDuration.END_OF_TRACK) return false
        finish()
        return true
    }

    private fun finish() {
        tickJob?.cancel()
        tickJob = null
        _state.value = SleepTimerState()
        onFade?.invoke(1.0f)
        onFinish?.invoke()
    }
}

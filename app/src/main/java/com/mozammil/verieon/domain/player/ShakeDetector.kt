package com.mozammil.verieon.domain.player

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sqrt

/**
 * Pure shake maths — unit-tested in CI. A shake is a sharp
 * acceleration spike: the magnitude of the (gravity-subtracted)
 * acceleration vector crossing [SHAKE_THRESHOLD_G]. The threshold
 * is deliberately high (2.7 g) so walking, a bumpy bus ride or
 * turning over in bed does not fire it — the spec calls for
 * threshold-testing on the phone (beat-echo X8).
 */
object ShakeMath {
    const val SHAKE_THRESHOLD_G = 2.7f
    const val SHAKE_DEBOUNCE_MS = 1500L

    /** True when this accelerometer sample is a shake spike. */
    fun isShake(x: Float, y: Float, z: Float): Boolean {
        // Subtract gravity (~1 g on the dominant axis) by removing
        // the magnitude's gravity component.
        val magnitude = sqrt(x * x + y * y + z * z)
        return magnitude - SensorManager.GRAVITY_EARTH >= SHAKE_THRESHOLD_G
    }
}

/**
 * Shake-to-extend for the sleep timer (Slice 2.5, §7.2): during the
 * last minute of a running timer, a firm shake of the phone adds
 * 10 minutes. First-party accelerometer API only, no library.
 *
 * Opt-in: PlayerManager only registers the listener while the
 * timer is armed in its last minute AND the `shake_to_extend_timer`
 * setting is on. The listener is unregistered the moment the
 * timer ends or is cancelled, so the sensor never runs all night.
 */
@Singleton
class ShakeDetector @Inject constructor(
    @ApplicationContext private val context: Context,
) : SensorEventListener {

    /** Called once per detected shake (debounced). Set by PlayerManager. */
    var onShake: (() -> Unit)? = null

    private val sensorManager: SensorManager? =
        context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelerometer: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var listening = false
    private var lastShakeMs: Long = 0L

    fun start() {
        if (listening || accelerometer == null) return
        sensorManager?.registerListener(
            this,
            accelerometer,
            SensorManager.SENSOR_DELAY_NORMAL,
        )
        listening = true
    }

    fun stop() {
        if (!listening) return
        sensorManager?.unregisterListener(this)
        listening = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val now = System.currentTimeMillis()
        if (now - lastShakeMs < ShakeMath.SHAKE_DEBOUNCE_MS) return
        if (ShakeMath.isShake(event.values[0], event.values[1], event.values[2])) {
            lastShakeMs = now
            onShake?.invoke()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}

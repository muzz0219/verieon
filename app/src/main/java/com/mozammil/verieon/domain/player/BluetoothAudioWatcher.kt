package com.mozammil.verieon.domain.player

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bluetooth disconnect pause + auto-resume (Slice 2.5, §7.2 P9).
 *
 * Headphone unplug is already covered by ExoPlayer's
 * `setHandleAudioBecomingNoisy(true)` (2.1c). Bluetooth disconnect
 * needs its own watcher: an [android.media.AudioDeviceCallback]
 * (first-party, no Bluetooth permission needed — it reports audio
 * routes, not device discovery).
 *
 * - A2DP device removed while playing → pause, remember that *we*
 *   paused for Bluetooth ([pausedByBluetooth] = true).
 * - A2DP device added while [pausedByBluetooth] and the
 *   `resume_on_bluetooth` setting is on → resume.
 * - Auto-resume defaults OFF (§9.1): a reconnect never surprises
 *   the user with music unless they asked for it.
 *
 * [onPauseForBluetooth] / [onResumeForBluetooth] are set by
 * PlayerManager; this class only watches the route.
 */
@Singleton
class BluetoothAudioWatcher @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    var onPauseForBluetooth: (() -> Unit)? = null
    var onResumeForBluetooth: (() -> Unit)? = null

    /** True when the last pause was caused by a Bluetooth disconnect. */
    var pausedByBluetooth: Boolean = false
        private set

    private val audioManager: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            if (addedDevices.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }) {
                if (pausedByBluetooth) {
                    pausedByBluetooth = false
                    onResumeForBluetooth?.invoke()
                }
            }
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            if (removedDevices.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }) {
                pausedByBluetooth = true
                onPauseForBluetooth?.invoke()
            }
        }
    }

    fun start() {
        audioManager?.registerAudioDeviceCallback(callback, null)
    }

    fun stop() {
        audioManager?.unregisterAudioDeviceCallback(callback)
    }

    /** The user pressed play (or a track started) — not a Bluetooth pause any more. */
    fun clearPausedFlag() {
        pausedByBluetooth = false
    }
}

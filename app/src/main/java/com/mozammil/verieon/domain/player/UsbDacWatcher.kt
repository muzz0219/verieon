package com.mozammil.verieon.domain.player

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * USB-DAC watcher (fix/player-audio, Echo #152).
 *
 * Reports whether a USB audio device (a USB DAC over OTG, or a
 * USB headset) is connected right now, via [AudioDeviceCallback] —
 * first-party, no permission needed. [onUsbDacChanged] fires on
 * every connect/disconnect; [isConnected] / [deviceName] read the
 * current state on demand. The watcher only reports; the
 * `usb_dac_bit_perfect` setting gates whether PlayerManager acts
 * on it (DSP bypass + volume lock).
 *
 * Honest scope: this is the app-side half of bit-perfect — it
 * detects the DAC and keeps the signal path clean. The native
 * UAC1/UAC2 driver bypass Echo ships is not in this build (it
 * needs a native USB audio driver; the Android mixer still sits
 * between the app and the DAC), and the Settings row says so.
 */
@Singleton
class UsbDacWatcher @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    var onUsbDacChanged: ((connected: Boolean, deviceName: String?) -> Unit)? = null

    private val audioManager: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            if (addedDevices.any { it.isUsbAudio() }) {
                onUsbDacChanged?.invoke(true, currentDeviceName())
            }
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            if (removedDevices.any { it.isUsbAudio() }) {
                val connected = isConnected()
                onUsbDacChanged?.invoke(connected, currentDeviceName())
            }
        }
    }

    private fun AudioDeviceInfo.isUsbAudio(): Boolean =
        type == AudioDeviceInfo.TYPE_USB_DEVICE ||
            type == AudioDeviceInfo.TYPE_USB_HEADSET

    /** True when a USB audio device is connected right now. */
    fun isConnected(): Boolean =
        audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            ?.any { it.isUsbAudio() } == true

    /** The connected USB device's product name, or null when none. */
    fun currentDeviceName(): String? =
        audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            ?.firstOrNull { it.isUsbAudio() }
            ?.productName?.toString()

    fun start() {
        audioManager?.registerAudioDeviceCallback(callback, null)
        // Report the initial state so the player knows on launch.
        onUsbDacChanged?.invoke(isConnected(), currentDeviceName())
    }

    fun stop() {
        audioManager?.unregisterAudioDeviceCallback(callback)
    }
}

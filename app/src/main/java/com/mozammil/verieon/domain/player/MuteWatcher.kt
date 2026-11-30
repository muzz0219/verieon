package com.mozammil.verieon.domain.player

import android.content.Context
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pause-on-mute watcher (fix/player-audio, Echo #171).
 *
 * There is no volume-change broadcast, so this watches the music
 * stream volume through a [ContentObserver] on the system settings
 * URI — the standard first-party route, no permission needed. When
 * the music volume hits 0 while playing, [onMuted] fires once per
 * mute (re-arming when the volume comes back above 0, so un-muting
 * and re-muting pauses again). The watcher only reports; the
 * `pause_on_mute` setting gates whether PlayerManager acts on it.
 */
@Singleton
class MuteWatcher @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    var onMuted: (() -> Unit)? = null

    private val audioManager: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    /** True once a mute has been reported, until the volume returns. */
    private var muteReported = false

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            checkNow()
        }
    }

    /** True when the music stream volume is 0 right now. */
    fun isMuted(): Boolean =
        (audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 1) == 0

    /** Evaluate the current volume and fire [onMuted] on a fresh mute. */
    fun checkNow() {
        if (isMuted()) {
            if (!muteReported) {
                muteReported = true
                onMuted?.invoke()
            }
        } else {
            muteReported = false
        }
    }

    fun start() {
        runCatching {
            context.contentResolver.registerContentObserver(
                Settings.System.getUriFor("volume_music"),
                false,
                observer,
            )
        }
        checkNow()
    }

    fun stop() {
        runCatching { context.contentResolver.unregisterContentObserver(observer) }
    }
}

package com.mozammil.octave.domain.player

import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * MediaSessionService exposing the [PlayerManager]'s ExoPlayer to the
 * system (notification, lock screen, Bluetooth, Assistant).
 *
 * The service is started by the system / MediaSession, never from
 * PlayerManager. It does NOT own the player: on destroy it closes the
 * MediaSession only and leaves the player to PlayerManager.
 */
@AndroidEntryPoint
class PlaybackService : MediaSessionService() {

    @Inject
    lateinit var playerManager: PlayerManager

    private var mediaSession: MediaSession? = null

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession ?: MediaSession.Builder(this, playerManager.player)
            .setId("octave_session")
            .build()
            .also { mediaSession = it }

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }
}

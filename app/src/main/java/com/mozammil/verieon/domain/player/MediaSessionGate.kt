package com.mozammil.verieon.domain.player

/**
 * Slice 2.3d — the "connect once" state machine behind the eager
 * MediaSession.
 *
 * Problem (phone-verified): nothing in the app ever created a
 * MediaController, so [PlaybackService.onGetSession] only built the
 * MediaSession lazily when an *external* controller connected. During
 * normal playback no active session existed, so the system Quick
 * Settings tile said "Not playing" while a song was playing.
 *
 * Fix: [PlayerManager] connects its own MediaController to the
 * service the first time playback starts (which triggers
 * `onGetSession` and registers the session with the system). The
 * controller is then kept for the app lifetime — the QS tile, lock
 * screen and notification keep showing the paused track with working
 * controls, and the session stays available for resume. This class
 * is the pure, unit-tested decision part: connect exactly once per
 * session lifetime, never on a pause, never twice.
 *
 * The Android part (building the controller) lives in
 * [PlayerManager.ensureMediaSession] — it calls
 * [onPlayingChanged] and only builds when this returns true.
 * A failed build resets the flag via [onSessionReleased] so a
 * later play retries instead of silently giving up forever.
 */
class MediaSessionGate {

    /** True once a controller connection has been requested. */
    var sessionRequested: Boolean = false
        private set

    /**
     * Call on every playing-state change. Returns true only on the
     * first transition to playing — the one moment a controller
     * connection should be issued.
     */
    fun onPlayingChanged(isPlaying: Boolean): Boolean {
        if (isPlaying && !sessionRequested) {
            sessionRequested = true
            return true
        }
        return false
    }

    /** Call when the controller connection failed or was released. */
    fun onSessionReleased() {
        sessionRequested = false
    }
}

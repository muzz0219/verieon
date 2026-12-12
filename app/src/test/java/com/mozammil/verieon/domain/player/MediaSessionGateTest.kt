package com.mozammil.verieon.domain.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Slice 2.3d: the eager-MediaSession gate connects exactly once. */
class MediaSessionGateTest {

    @Test
    fun `first transition to playing requests a session`() {
        val gate = MediaSessionGate()
        assertTrue(gate.onPlayingChanged(true))
        assertTrue(gate.sessionRequested)
    }

    @Test
    fun `later playing transitions do not request again`() {
        val gate = MediaSessionGate()
        assertTrue(gate.onPlayingChanged(true))
        assertFalse(gate.onPlayingChanged(true))
        assertFalse(gate.onPlayingChanged(true))
    }

    @Test
    fun `pause never requests a session`() {
        val gate = MediaSessionGate()
        assertFalse(gate.onPlayingChanged(false))
        assertFalse(gate.sessionRequested)
    }

    @Test
    fun `pause then play still requests only once`() {
        val gate = MediaSessionGate()
        assertFalse(gate.onPlayingChanged(false))
        assertTrue(gate.onPlayingChanged(true))
        assertFalse(gate.onPlayingChanged(false))
        assertFalse(gate.onPlayingChanged(true))
    }

    @Test
    fun `release resets so the next play retries`() {
        val gate = MediaSessionGate()
        assertTrue(gate.onPlayingChanged(true))
        gate.onSessionReleased()
        assertFalse(gate.sessionRequested)
        assertTrue(gate.onPlayingChanged(true))
    }

    // QS-player regression (12 Dec 2026): play -> service death
    // (disconnect / onDestroy resets the gate) -> play again must
    // issue a SECOND connect, or the QS tile stays "Not playing"
    // until process death.
    @Test
    fun `play service death play reconnects`() {
        val gate = MediaSessionGate()
        assertTrue(gate.onPlayingChanged(true)) // first play: connect
        gate.onSessionReleased() // service died / controller disconnected
        assertTrue(gate.onPlayingChanged(true)) // next play: reconnect
        assertFalse(gate.onPlayingChanged(true)) // still exactly once
    }

    @Test
    fun `service death while paused then play reconnects`() {
        val gate = MediaSessionGate()
        assertTrue(gate.onPlayingChanged(true))
        assertFalse(gate.onPlayingChanged(false)) // pause: no disconnect
        gate.onSessionReleased() // OEM kill while paused
        assertFalse(gate.onPlayingChanged(false)) // still paused: no connect
        assertTrue(gate.onPlayingChanged(true)) // play: reconnect
    }

    @Test
    fun `double release is safe and reconnect stays exactly once`() {
        val gate = MediaSessionGate()
        assertTrue(gate.onPlayingChanged(true))
        gate.onSessionReleased() // onDisconnected
        gate.onSessionReleased() // onDestroy callback right after
        assertTrue(gate.onPlayingChanged(true))
        assertFalse(gate.onPlayingChanged(true))
    }
}

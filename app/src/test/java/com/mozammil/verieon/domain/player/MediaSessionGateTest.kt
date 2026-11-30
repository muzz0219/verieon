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
}

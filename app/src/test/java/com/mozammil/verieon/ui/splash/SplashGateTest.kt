package com.mozammil.verieon.ui.splash

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Intro-once-per-process gate (1 Dec 2026): first call shows, rest do not. */
class SplashGateTest {

    @Test
    fun consumeReturnsTrueOncePerProcess() {
        // No other test touches the gate, so the first call here is
        // the process's first call.
        assertTrue(SplashGate.consume())
        assertFalse(SplashGate.consume())
        assertFalse(SplashGate.consume())
    }
}

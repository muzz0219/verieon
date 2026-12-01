package com.mozammil.verieon.diagnostics

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Update-popup-once-per-process gate (1 Dec 2026): first call shows, rest do not. */
class UpdatePopupGateTest {

    @Test
    fun consumeReturnsTrueOncePerProcess() {
        // No other test touches the gate, so the first call here is
        // the process's first call.
        assertTrue(UpdatePopupGate.consume())
        assertFalse(UpdatePopupGate.consume())
        assertFalse(UpdatePopupGate.consume())
    }
}

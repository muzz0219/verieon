package com.mozammil.verieon.domain.player

import androidx.media3.common.C
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Hotfix 2.5 (Claude's patch, folded in) — the player must never
 * die with a SecurityException for a missing WAKE_LOCK permission:
 * [PlayerManager.buildStockPlayer] picks the wake mode at runtime
 * from the permission state. Pure JVM: the selection itself is a
 * pure function of the grant flag.
 */
class PlayerWakeModeTest {

    @Test
    fun `granted WAKE_LOCK uses the network wake lock`() {
        assertEquals(C.WAKE_MODE_NETWORK, PlayerManager.wakeModeFor(true))
    }

    @Test
    fun `missing WAKE_LOCK runs without a wake lock instead of dying`() {
        assertEquals(C.WAKE_MODE_NONE, PlayerManager.wakeModeFor(false))
    }
}

package com.mozammil.verieon.diagnostics

/**
 * Update-popup-once-per-process gate (1 Dec 2026, user order).
 *
 * When a new build drops, the app shows ONE center popup on open
 * with the changelog and an "Update now" button. If the user exits
 * it with the back button (or taps Later), the popup is gone — it
 * comes back only on the next FRESH start, never on a reopen from
 * Recents in the same process. Same process-scoped pattern as
 * [com.mozammil.verieon.ui.splash.SplashGate]: a fresh process
 * resets the flag, so a fully-closed-and-reopened app shows the
 * popup again while the update is still pending.
 */
object UpdatePopupGate {
    @Volatile
    private var shownInThisProcess: Boolean = false

    /**
     * True only the first time it is called in this process; every
     * later call in the same process returns false. Marks the popup
     * as shown immediately, so dismissing it can never re-show it
     * in this process.
     */
    @Synchronized
    fun consume(): Boolean {
        if (shownInThisProcess) return false
        shownInThisProcess = true
        return true
    }

    /**
     * Give the gate back when the check itself failed (network
     * down at launch): a failed check must not spend the one
     * popup chance for the whole process (boss report 17 Dec).
     */
    @Synchronized
    fun release() {
        shownInThisProcess = false
    }
}

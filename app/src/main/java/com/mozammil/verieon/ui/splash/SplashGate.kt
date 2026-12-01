package com.mozammil.verieon.ui.splash

/**
 * Intro-once-per-process gate (1 Dec 2026, user order).
 *
 * The glow-bloom intro plays ONCE per process — a true fresh start.
 * Reopening the app from Recents, or a new MainActivity in the same
 * process while music is playing, must NOT replay it. The old code
 * kept the flag in activity-scoped `remember`, so EVERY new activity
 * instance replayed the intro even though the process (and the
 * music) never died.
 *
 * A fresh process still plays it once: this flag lives in the
 * process, so a process death resets it — exactly the "pura app
 * close hokr open hoga tb ayega" case the user allows. Warm resume
 * (composition alive) never reaches here — showSplash is already
 * false — so this gate only changes the new-activity case.
 */
object SplashGate {
    @Volatile
    private var shownInThisProcess: Boolean = false

    /**
     * True only the first time it is called in this process; every
     * later call in the same process returns false. Marks the intro
     * as shown immediately (not when the animation finishes), so a
     * config change mid-intro cannot replay it either.
     */
    @Synchronized
    fun consume(): Boolean {
        if (shownInThisProcess) return false
        shownInThisProcess = true
        return true
    }
}

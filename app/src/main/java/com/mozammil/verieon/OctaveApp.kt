package com.mozammil.verieon

import android.app.Application
import android.os.SystemClock
import com.mozammil.verieon.diagnostics.CrashLog
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class OctaveApp : Application() {

    companion object {
        /**
         * App start, in elapsed-realtime ms (Content #260 — the
         * Service status screen computes uptime from this).
         */
        var startedAtMs: Long = 0L
            private set
    }

    override fun onCreate() {
        super.onCreate()
        startedAtMs = SystemClock.elapsedRealtime()
        // Slice F: local crash log (no SDK, no network). The handler
        // chains to the previous one, so the app still crashes
        // normally — the log is a record, not a swallow.
        CrashLog.install(this)
    }
}

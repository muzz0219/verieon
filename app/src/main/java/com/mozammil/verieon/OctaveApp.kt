package com.mozammil.verieon

import android.app.Application
import com.mozammil.verieon.diagnostics.CrashLog
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class OctaveApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Slice F: local crash log (no SDK, no network). The handler
        // chains to the previous one, so the app still crashes
        // normally — the log is a record, not a swallow.
        CrashLog.install(this)
    }
}

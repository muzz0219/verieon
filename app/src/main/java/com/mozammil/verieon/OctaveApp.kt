package com.mozammil.verieon

import android.app.Application
import com.mozammil.verieon.diagnostics.AutoUpdateCheckEntryPoint
import com.mozammil.verieon.diagnostics.CrashLog
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Entry point so the Application can reach the update scheduler. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface OctaveAppEntryPoint {
    fun autoUpdateCheckScheduler(): com.mozammil.verieon.diagnostics.AutoUpdateCheckScheduler
}

@HiltAndroidApp
class OctaveApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Slice F: local crash log (no SDK, no network). The handler
        // chains to the previous one, so the app still crashes
        // normally — the log is a record, not a swallow.
        CrashLog.install(this)
        // Update / About (Echo §9.13 #291): re-arm the daily auto
        // update check on every app start (alarms do not survive a
        // reboot) and run the app-start backstop check when the last
        // one is over a day old.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching {
                val entry = EntryPointAccessors.fromApplication(
                    this@OctaveApp,
                    OctaveAppEntryPoint::class.java,
                )
                val scheduler = entry.autoUpdateCheckScheduler()
                scheduler.scheduleFromSettings()
                scheduler.runCheckIfDue()
            }
        }
    }
}

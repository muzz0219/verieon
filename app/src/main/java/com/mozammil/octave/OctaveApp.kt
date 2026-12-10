package com.mozammil.octave

import android.app.Application
import com.mozammil.octave.diagnostics.CrashLog
import com.mozammil.octave.domain.notifications.NotificationScheduler
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Hilt entry point so the Application can reach the scheduler. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface OctaveAppEntryPoint {
    fun notificationScheduler(): NotificationScheduler
}

@HiltAndroidApp
class OctaveApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // Slice F: local crash log (no SDK, no network). The handler
        // chains to the previous one, so the app still crashes
        // normally — the log is a record, not a swallow.
        CrashLog.install(this)
        // Push notifications: re-arm the five daily slots on every
        // start (covers the force-stop case; alarms die on force-stop
        // and only the next start brings them back). No-op when the
        // user turned notifications off. Best-effort, never a crash.
        appScope.launch {
            runCatching {
                val entry = EntryPointAccessors.fromApplication(
                    this@OctaveApp,
                    OctaveAppEntryPoint::class.java,
                )
                entry.notificationScheduler().scheduleDaily()
            }
        }
    }
}

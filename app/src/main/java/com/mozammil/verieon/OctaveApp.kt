package com.mozammil.verieon

import android.app.Application
import com.mozammil.verieon.data.integrations.ListenBrainzScrobbleObserver
import com.mozammil.verieon.diagnostics.CrashLog
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.components.SingletonComponent

/** Hilt entry point so Application.onCreate can reach the singleton. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface ListenBrainzEntryPoint {
    fun listenBrainzScrobbleObserver(): ListenBrainzScrobbleObserver
}

@HiltAndroidApp
class OctaveApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Slice F: local crash log (no SDK, no network). The handler
        // chains to the previous one, so the app still crashes
        // normally — the log is a record, not a swallow.
        CrashLog.install(this)

        // Integrations leftover (1 Dec 2026): start the ListenBrainz
        // scrobble observer. It does nothing until the user turns
        // ListenBrainz scrobbling on and saves a token — and it
        // never touches playback, so it cannot break a play.
        val entryPoint = EntryPointAccessors.fromApplication(
            this,
            ListenBrainzEntryPoint::class.java,
        )
        entryPoint.listenBrainzScrobbleObserver().start()
    }
}

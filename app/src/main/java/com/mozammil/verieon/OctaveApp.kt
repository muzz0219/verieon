package com.mozammil.verieon

import android.app.Application
import com.mozammil.verieon.data.integrations.AccountRepository
import com.mozammil.verieon.data.integrations.LastFmScrobbleObserver
import com.mozammil.verieon.diagnostics.CrashLog
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Hilt entry point so Application.onCreate can reach the singletons. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface IntegrationsEntryPoint {
    fun lastFmScrobbleObserver(): LastFmScrobbleObserver
    fun accountRepository(): AccountRepository
}

@HiltAndroidApp
class OctaveApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Slice F: local crash log (no SDK, no network). The handler
        // chains to the previous one, so the app still crashes
        // normally — the log is a record, not a swallow.
        CrashLog.install(this)

        // Integrations hub (1 Dec 2026): start the Last.fm scrobble
        // observer (it does nothing until a Last.fm login exists)
        // and apply the stored YouTube Music session, if the user
        // chose "use login for browsing". Neither touches playback.
        val entryPoint = EntryPointAccessors.fromApplication(
            this,
            IntegrationsEntryPoint::class.java,
        )
        entryPoint.lastFmScrobbleObserver().start()
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { entryPoint.accountRepository().applyYtmSession() }
        }
    }
}

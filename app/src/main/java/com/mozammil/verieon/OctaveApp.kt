package com.mozammil.verieon

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import com.mozammil.verieon.data.cache.ImageCache
import com.mozammil.verieon.data.integrations.AccountRepository
import com.mozammil.verieon.data.integrations.LastFmScrobbleObserver
import com.mozammil.verieon.data.integrations.ListenBrainzScrobbleObserver
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.diagnostics.CrashLog
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** Hilt entry point so Application.onCreate can reach the singletons. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface IntegrationsEntryPoint {
    fun lastFmScrobbleObserver(): LastFmScrobbleObserver
    fun accountRepository(): AccountRepository
}

/** Hilt entry point so Application code can reach the singletons. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface PrivacyBackupEntryPoint {
    fun preferencesStore(): PreferencesStore
}

/** Hilt entry point so Application.onCreate can reach the singleton. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface ListenBrainzEntryPoint {
    fun listenBrainzScrobbleObserver(): ListenBrainzScrobbleObserver
}

/** Entry point so the Application can reach the update scheduler. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface OctaveAppEntryPoint {
    fun autoUpdateCheckScheduler(): com.mozammil.verieon.diagnostics.AutoUpdateCheckScheduler
}

/** Entry point so the Application can reach the notification scheduler. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface NotificationsAppEntryPoint {
    fun notificationScheduler(): com.mozammil.verieon.domain.notifications.NotificationScheduler
}

@HiltAndroidApp
class OctaveApp : Application(), ImageLoaderFactory {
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
        // Integrations leftover (1 Dec 2026): start the ListenBrainz
        // scrobble observer. It does nothing until the user turns
        // ListenBrainz scrobbling on and saves a token — and it
        // never touches playback, so it cannot break a play.
        val listenBrainzEntryPoint = EntryPointAccessors.fromApplication(
            this,
            ListenBrainzEntryPoint::class.java,
        )
        listenBrainzEntryPoint.listenBrainzScrobbleObserver().start()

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

        // Push notifications: re-arm the five daily slots on every
        // start (covers the force-stop case; alarms die on force-stop
        // and only the next start brings them back). No-op when the
        // user turned notifications off. Best-effort, never a crash.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching {
                val entry = EntryPointAccessors.fromApplication(
                    this@OctaveApp,
                    NotificationsAppEntryPoint::class.java,
                )
                entry.notificationScheduler().scheduleDaily()
            }
        }
    }

    /**
     * Coil's ImageLoader (Echo #269, fix/privacy-backup): the one
     * place artwork caching is configured. The disk cache lives in
     * `cacheDir/image_cache` (Coil's default location) and is capped
     * at the user's "Max image cache size" setting (default 256 MB).
     * The cap is read once, when the loader is first built — a
     * change applies on the next start, exactly like the
     * stream-cache cap in OctaveCache. A failed read falls back to
     * the default instead of breaking every image in the app.
     */
    override fun newImageLoader(): ImageLoader {
        val maxMb = runCatching {
            val store = EntryPointAccessors.fromApplication(
                this,
                PrivacyBackupEntryPoint::class.java,
            ).preferencesStore()
            runBlocking { kotlinx.coroutines.withTimeoutOrNull(1_500) { store.maxImageCacheMb.first() } } ?: ImageCache.DEFAULT_MAX_IMAGE_CACHE_MB
        }.getOrDefault(ImageCache.DEFAULT_MAX_IMAGE_CACHE_MB)
        return ImageLoader.Builder(this)
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve(ImageCache.IMAGE_CACHE_DIR_NAME))
                    .maxSizeBytes((maxMb.coerceIn(64, 2048) * 1_000_000L))
                    .build()
            }
            .build()
    }
}

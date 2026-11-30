package com.mozammil.verieon

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import com.mozammil.verieon.data.cache.ImageCache
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.diagnostics.CrashLog
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** Hilt entry point so Application code can reach the singletons. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface PrivacyBackupEntryPoint {
    fun preferencesStore(): PreferencesStore
}

@HiltAndroidApp
class OctaveApp : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        // Slice F: local crash log (no SDK, no network). The handler
        // chains to the previous one, so the app still crashes
        // normally — the log is a record, not a swallow.
        CrashLog.install(this)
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
            runBlocking { store.maxImageCacheMb.first() }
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

package com.mozammil.verieon.domain.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import com.mozammil.verieon.data.cache.DownloadFileNames
import com.mozammil.verieon.data.cache.OctaveCache
import com.mozammil.verieon.data.cache.OctaveDataSourceFactory
import com.mozammil.verieon.data.innertube.ResolvedStream
import com.mozammil.verieon.data.innertube.SearchRepository
import com.mozammil.verieon.data.innertube.StreamFormat
import com.mozammil.verieon.data.repository.DownloadsRepository
import com.mozammil.verieon.diagnostics.CrashLog
import com.mozammil.verieon.domain.downloads.NetworkStatus
import com.mozammil.verieon.model.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/**
 * Hotfix 2.3 — expiry-checked in-memory stream cache (Echo's
 * `songUrlCache`, behaviour only, own code).
 *
 * One entry per videoId: the resolved stream plus its expiry. A
 * prefetched URL is served only while unexpired; an expired entry
 * is dropped and the track re-resolves on demand. The byte cache
 * ([OctaveCache.streamCache]) is separate — this cache only holds
 * the *URL*, never bytes. Thread-safe: the resolver reads it on
 * ExoPlayer's loader thread while prefetch writes it from a
 * coroutine.
 */
class ResolvedStreamCache {
    private val cache = mutableMapOf<String, ResolvedStream>()

    /** Store [stream] for [videoId] (the stream carries its own expiry). */
    @Synchronized
    fun put(videoId: String, stream: ResolvedStream) {
        cache[videoId] = stream
    }

    /**
     * The fresh stream for [videoId], or null when nothing is cached
     * or the cached stream is expired (expired entries are dropped).
     */
    @Synchronized
    fun get(videoId: String, nowMs: Long = System.currentTimeMillis()): ResolvedStream? {
        val stream = cache[videoId] ?: return null
        if (stream.isExpired(nowMs)) {
            cache.remove(videoId)
            return null
        }
        return stream
    }

    /** Forget the cached stream for [videoId] (403 / retry: re-resolve fresh). */
    @Synchronized
    fun clear(videoId: String) {
        cache.remove(videoId)
    }

    @Synchronized
    fun clearAll() {
        cache.clear()
    }
}

/**
 * Hotfix 2.3 — the lazy stream resolver (Echo's `ResolvingDataSource`
 * shape, `MusicService.kt:4538-4540` + `ResolvedStream.kt`,
 * behaviour only, own code).
 *
 * The player NEVER sees a stream URL up front. Every MediaItem
 * carries only a seed URI (`https://music.youtube.com/watch?v=<id>`)
 * and `customCacheKey = videoId`; when ExoPlayer needs bytes, it
 * opens this DataSource on its own loader thread, and the resolver
 * below runs — synchronously, `runBlocking(Dispatchers.IO)`, exactly
 * as Echo's does — and returns a DataSpec with the real URL and the
 * headers minted for that URL.
 *
 * The old path resolved in a cancellable coroutine and fed a direct
 * googlevideo URL, with the client's User-Agent in a SHARED MUTABLE
 * field the next resolve could overwrite mid-play. That whole shape
 * is gone: the resolved URL + its headers + its itag travel together
 * in ONE immutable [ResolvedStream], the headers ride on the
 * DataSpec (never a shared field), and there is no coroutine between
 * the user tapping and the first audio frame — so nothing can be
 * cancelled mid-play.
 *
 * Order inside [resolveDataSpec], Echo's order:
 * 1. Local files pass through untouched (a downloaded track never
 *    resolves a URL — the offline rule, Slice 2.3 §7.1).
 * 2. A fresh, unexpired cached stream is reused (expiry-checked).
 * 3. Otherwise the stream is fetched on the spot; a failure is a
 *    typed [PlaybackException] (network → CONNECTION_FAILED,
 *    timeout → TIMEOUT, anything else → REMOTE_ERROR), which Media3
 *    delivers to `onPlayerError` as a classified, retryable player
 *    error — never a crash, never silence.
 *
 * A resolve failure can therefore never hand the player an
 * unresolved stream: the DataSource either returns a valid spec or
 * throws, by construction (Echo §9).
 */
@OptIn(UnstableApi::class)
class StreamResolver(
    private val context: Context,
    private val searchRepository: SearchRepository,
    private val downloadsRepository: DownloadsRepository,
    private val networkStatus: NetworkStatus,
    /** The track behind a videoId (for the downloaded-file bitrate line). */
    private val trackFor: (String) -> Track? = { null },
    /**
     * Extension-audio resolver (Integrations leftover, 1 Dec 2026).
     * Null = extensions are not wired in (tests / old call sites).
     * When present AND the user turned "Prefer Extension Audio" on
     * AND at least one extension server is enabled, the server gets
     * the first try for the stream; any failure falls through to
     * YouTube below. Default state (toggle off, no servers) never
     * reaches it, so default playback is unchanged.
     */
    private val extensionAudioResolver: com.mozammil.verieon.data.integrations.ExtensionAudioResolver? = null,
) : ResolvingDataSource.Resolver {

    /** Expiry-checked URL cache, shared with prefetch. */
    val streamCache = ResolvedStreamCache()

    /** Called (loader thread) whenever a stream resolves — the player shows it. */
    var onResolved: ((String, ResolvedStream) -> Unit)? = null

    override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
        val uri = dataSpec.uri
        // Local files pass through untouched.
        if (uri.scheme == "file" || uri.scheme == "content") return dataSpec
        // An already-resolved googlevideo URL passes through
        // (defensive — the player is only fed seed URIs now).
        if (uri.host?.endsWith("googlevideo.com") == true) return dataSpec
        // The mediaId is the videoId (customCacheKey); the seed URI
        // carries it in `v=` as a fallback.
        val videoId = dataSpec.key?.takeIf { it.isNotBlank() }
            ?: uri.getQueryParameter("v")?.takeIf { it.isNotBlank() }
            ?: throw PlaybackException(
                "No media id",
                null,
                PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            )
        // Dec 2026 (playback-stall fix): resolve-started breadcrumb.
        // A stuck resolve used to leave NO line at all between "play
        // requested" and "about to play", so a stall was only provable
        // from a missing line. With this line, Diagnostics shows
        // "resolving <id>" with no matching "about to play <id>" and
        // the stall is pinned to the resolve instead of inferred.
        CrashLog.recordEvent(context, "play", "resolving $videoId", null)
        val resolved = runBlocking(Dispatchers.IO) { resolveStream(videoId) }
        // Pre-play breadcrumb (Hotfix 2.3 §8a): a crash that leaves
        // no stack still leaves a last-known step in the log.
        CrashLog.recordEvent(
            context,
            "play",
            "about to play $videoId itag ${resolved.format.itag} " +
                "${resolved.format.mimeType} client=${resolved.clientName}",
            null,
        )
        onResolved?.invoke(videoId, resolved)
        // Echo's ResolvedStream.resolve: the real URL + the headers
        // minted for it, on THIS spec — never a shared field.
        val headers = dataSpec.httpRequestHeaders +
            ("User-Agent" to resolved.userAgent)
        return dataSpec.buildUpon()
            .setUri(resolved.url)
            .setHttpRequestHeaders(headers)
            .build()
    }

    /**
     * Resolve [videoId] to a stream (suspending; called on the loader
     * thread via runBlocking). Downloaded file first, fresh cache
     * second, network last. Throws [PlaybackException] on failure.
     */
    suspend fun resolveStream(videoId: String): ResolvedStream {
        // 1. A downloaded file wins — never resolve a URL for it.
        val local = runCatching { downloadsRepository.localDownloadFor(videoId) }
            .getOrNull()
        if (local?.file != null) {
            return downloadedStream(videoId, local)
        }
        // 2. A fresh cached stream (expiry-checked) — no network.
        streamCache.get(videoId)?.let { return it }
        // 3. Honest offline state: no network and nothing downloaded.
        if (!networkStatus.isOnline()) {
            throw PlaybackException(
                "You're offline — this song isn't downloaded",
                null,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            )
        }
        // 3b. Extension audio (Integrations leftover, 1 Dec 2026):
        // a configured server gets the first try when "Prefer
        // Extension Audio" is on. Any failure falls through to
        // YouTube below — an extension can never break playback.
        extensionAudioResolver?.resolve(videoId)?.let { extension ->
            streamCache.put(videoId, extension)
            return extension
        }
        // 4. Fetch on the spot.
        val result = searchRepository.getResolvedStream(videoId)
        val resolved = result.getOrElse { cause ->
            throw toPlaybackException(cause)
        }
        if (resolved.url.isBlank()) {
            throw PlaybackException(
                "Couldn't load this song",
                null,
                PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            )
        }
        streamCache.put(videoId, resolved)
        return resolved
    }

    /**
     * Prefetch the stream for [videoId] into the cache (bounded,
     * one item, caller-owned grace period — Echo's
     * `preloadUpcomingItems`). A failure is silent: the track just
     * resolves normally when it plays. Returns the stream, or null.
     */
    suspend fun prefetch(videoId: String): ResolvedStream? {
        if (streamCache.get(videoId) != null) return streamCache.get(videoId)
        return runCatching { resolveStream(videoId) }.getOrNull()
    }

    /** Refuse [clientName] for [videoId] for 10 minutes (403 path). */
    fun excludeClientForTrack(videoId: String, clientName: String?) {
        if (clientName.isNullOrBlank()) return
        searchRepository.excludeClient(videoId, clientName)
    }

    /** The media source factory the player is built with. */
    fun mediaSourceFactory(octaveCache: OctaveCache): ResolvingDataSource.Factory {
        // Neutral default UA — the per-URL UA rides on the DataSpec.
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Verieon/1.0 (Android)")
        val upstream = OctaveDataSourceFactory(context, octaveCache, httpFactory)
        return ResolvingDataSource.Factory(upstream, this)
    }

    /** A downloaded file as a ResolvedStream (bitrate = size / duration). */
    private fun downloadedStream(
        videoId: String,
        local: com.mozammil.verieon.model.DownloadItem,
    ): ResolvedStream {
        val file = local.file ?: throw PlaybackException(
            "Downloaded file is gone",
            null,
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
        )
        val track = trackFor(videoId)
        val durationSeconds = track?.durationSeconds ?: 0L
        val bitrate = if (durationSeconds > 0) file.length() * 8 / durationSeconds else 0L
        // Local files never expire — but they are NOT put in the URL
        // cache, so a deleted download can never be served stale.
        return ResolvedStream(
            url = Uri.fromFile(file).toString(),
            format = StreamFormat(
                itag = local.itag,
                mimeType = DownloadFileNames.mimeTypeForItag(local.itag),
                bitrate = bitrate,
                url = Uri.fromFile(file).toString(),
            ),
            clientName = "Downloaded",
            userAgent = "",
            expiresAtMs = Long.MAX_VALUE,
        )
    }

    /** Map a resolve failure to the typed player error Echo uses. */
    private fun toPlaybackException(cause: Throwable): PlaybackException {
        val code = when (cause) {
            is SocketTimeoutException ->
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
            is IOException ->
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
            else -> PlaybackException.ERROR_CODE_REMOTE_ERROR
        }
        return PlaybackException(cause.message, cause, code)
    }
}

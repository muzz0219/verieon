package com.mozammil.verieon.data.cache

import android.content.Context
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ContentDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.FileDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource

/**
 * The player's single DataSource (Slice 2.3): one factory, three paths.
 *
 * - `file://` URIs (downloaded tracks) go straight to [FileDataSource]
 *   — a local file must never pass through the HTTP cache.
 * - `content://` URIs (device files — Echo §1.4 local media,
 *   fix/features-discovery) go straight to [ContentDataSource] —
 *   the HTTP cache cannot serve them either (its upstream is
 *   HTTP-only), and the resolver passes them through untouched.
 * - `http(s)://` URIs (streams) go through a [CacheDataSource] over
 *   the one [OctaveCache.streamCache], keyed by videoId+itag, with the
 *   resolving client's User-Agent on the upstream HTTP source.
 *
 * [CacheDataSource] cannot serve file URIs (its upstream is HTTP-only),
 * so the split has to happen here — a single factory cannot just wrap
 * everything in the cache.
 */
@UnstableApi
class OctaveDataSource(
    private val context: Context,
    private val octaveCache: OctaveCache,
    private val upstreamFactory: DataSource.Factory,
) : DataSource {

    private var delegate: DataSource? = null
    private val listeners = mutableListOf<TransferListener>()

    override fun addTransferListener(transferListener: TransferListener) {
        listeners += transferListener
        delegate?.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val chosen: DataSource =
            if (dataSpec.uri.scheme == "file") {
                FileDataSource()
            } else if (dataSpec.uri.scheme == "content") {
                // Local media (fix/features-discovery): a device file
                // read through its MediaStore content URI. Never
                // cached — the file is already on the phone.
                ContentDataSource(context)
            } else {
                // Hotfix 2.2 — a corrupt / unreadable stream cache
                // must never kill a play (the update case: the old
                // install's cache index). Fall back to the upstream
                // source directly — same URL, same User-Agent, just
                // no caching for this stream.
                try {
                    CacheDataSource.Factory()
                        .setCache(octaveCache.streamCache)
                        .setUpstreamDataSourceFactory(upstreamFactory)
                        .setCacheKeyFactory(VideoIdItagCacheKeyFactory)
                        .createDataSource()
                } catch (_: Throwable) {
                    upstreamFactory.createDataSource()
                }
            }
        listeners.forEach { chosen.addTransferListener(it) }
        delegate = chosen
        return chosen.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        delegate?.read(buffer, offset, length) ?: -1

    override fun getUri(): Uri? = delegate?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        delegate?.responseHeaders ?: emptyMap()

    override fun close() {
        delegate?.close()
        delegate = null
    }
}

/** Builds [OctaveDataSource]s for the player's media source factory. */
@UnstableApi
class OctaveDataSourceFactory(
    private val context: Context,
    private val octaveCache: OctaveCache,
    private val upstreamFactory: DataSource.Factory,
) : DataSource.Factory {
    override fun createDataSource(): DataSource =
        OctaveDataSource(context, octaveCache, upstreamFactory)
}

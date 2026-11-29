package com.mozammil.octave.data.repository

import com.mozammil.octave.data.innertube.InnerTubeClient
import com.mozammil.octave.model.AlbumDetail
import com.mozammil.octave.model.ArtistDetail
import com.mozammil.octave.model.BrowseResult
import com.mozammil.octave.model.SearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Music content: search, browse pages, and stream URLs
 * (ARCHITECTURE.md §6.2). Wraps [InnerTubeClient]; all work runs on
 * [Dispatchers.IO] and failures are wrapped in [Result] — except
 * [browseHome], which returns empty shelves instead of failing so the
 * Home screen can fall back to its static greeting and quick picks.
 *
 * The older [com.mozammil.octave.data.innertube.SearchRepository] stays
 * in place for [com.mozammil.octave.domain.player.PlayerManager]
 * (stream URLs only); this repository is the one screens use.
 */
interface MusicRepository {
    suspend fun search(query: String): Result<SearchResult>
    suspend fun browseHome(): Result<BrowseResult>
    suspend fun browseArtist(browseId: String): Result<ArtistDetail>
    suspend fun browseAlbum(browseId: String): Result<AlbumDetail>
    suspend fun getStreamUrl(videoId: String): Result<String>
}

class InnerTubeMusicRepository @Inject constructor(
    private val client: InnerTubeClient,
) : MusicRepository {

    override suspend fun search(query: String): Result<SearchResult> =
        withContext(Dispatchers.IO) {
            runCatching { client.search(query) }
        }

    override suspend fun browseHome(): Result<BrowseResult> =
        withContext(Dispatchers.IO) {
            runCatching { client.browseHome() }
        }

    override suspend fun browseArtist(browseId: String): Result<ArtistDetail> =
        withContext(Dispatchers.IO) {
            runCatching {
                client.browseArtist(browseId)
                    ?: throw IllegalStateException("Could not load this artist")
            }
        }

    override suspend fun browseAlbum(browseId: String): Result<AlbumDetail> =
        withContext(Dispatchers.IO) {
            runCatching {
                client.browseAlbum(browseId)
                    ?: throw IllegalStateException("Could not load this album")
            }
        }

    override suspend fun getStreamUrl(videoId: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching { client.getStreamUrl(videoId) }.getOrElse { e ->
                Result.failure(e)
            }
        }
}

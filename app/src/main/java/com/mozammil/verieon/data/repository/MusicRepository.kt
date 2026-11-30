package com.mozammil.verieon.data.repository

import com.mozammil.verieon.data.innertube.InnerTubeClient
import com.mozammil.verieon.model.AlbumDetail
import com.mozammil.verieon.model.ArtistDetail
import com.mozammil.verieon.model.BrowseResult
import com.mozammil.verieon.model.ChartsResult
import com.mozammil.verieon.model.MoodCategory
import com.mozammil.verieon.model.MoodsAndGenres
import com.mozammil.verieon.model.PlaylistDetail
import com.mozammil.verieon.model.SearchResult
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
 * The older [com.mozammil.verieon.data.innertube.SearchRepository] stays
 * in place for [com.mozammil.verieon.domain.player.PlayerManager]
 * (stream URLs only); this repository is the one screens use.
 */
interface MusicRepository {
    suspend fun search(query: String): Result<SearchResult>
    suspend fun browseHome(): Result<BrowseResult>
    suspend fun browseArtist(browseId: String): Result<ArtistDetail>
    suspend fun browseAlbum(browseId: String): Result<AlbumDetail>
    suspend fun getStreamUrl(videoId: String): Result<String>

    /**
     * Combined video stream URL (#218, artist background video only).
     * Never feeds the audio player.
     */
    suspend fun getVideoStreamUrl(videoId: String): Result<String>

    /** Charts page + the country the server served (Slice 2.6). */
    suspend fun browseCharts(): Result<ChartsResult>

    /** Moods & genres page: the two grids of category buttons. */
    suspend fun browseMoodsAndGenres(): Result<MoodsAndGenres>

    /** One mood/genre category page (server-issued params). */
    suspend fun browseMoodCategory(browseId: String, params: String): Result<BrowseResult>

    /** New releases page. */
    suspend fun browseNewReleases(): Result<BrowseResult>

    /** Any single-column browse page by browseId (+ optional params). */
    suspend fun browseGeneric(browseId: String, params: String? = null): Result<BrowseResult>

    /** A YouTube Music playlist page (`VL…` browseId). */
    suspend fun browsePlaylist(browseId: String): Result<PlaylistDetail>

    /** One mood/genre category, found live by name. */
    suspend fun resolveCategory(name: String): Result<MoodCategory>

    /**
     * India shelves (Slice 2.6, §7.5): the server's own
     * "Bollywood & Indian" category page, requested with `gl=IN`
     * context. Additive only — these shelves join the Home feed;
     * they never narrow the catalogue (Rule 0.11). Empty shelves
     * when the category is not listed or the page fails to parse.
     */
    suspend fun browseIndiaShelves(): Result<BrowseResult>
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

    override suspend fun getVideoStreamUrl(videoId: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching { client.getVideoStreamUrl(videoId) }.getOrElse { e ->
                Result.failure(e)
            }
        }

    override suspend fun browseCharts(): Result<ChartsResult> =
        withContext(Dispatchers.IO) {
            runCatching { client.browseCharts() }
        }

    override suspend fun browseMoodsAndGenres(): Result<MoodsAndGenres> =
        withContext(Dispatchers.IO) {
            runCatching { client.browseMoodsAndGenres() }
        }

    override suspend fun browseMoodCategory(
        browseId: String,
        params: String,
    ): Result<BrowseResult> =
        withContext(Dispatchers.IO) {
            runCatching { client.browseMoodCategory(browseId, params) }
        }

    override suspend fun browseNewReleases(): Result<BrowseResult> =
        withContext(Dispatchers.IO) {
            runCatching { client.browseNewReleases() }
        }

    override suspend fun browseGeneric(
        browseId: String,
        params: String?,
    ): Result<BrowseResult> =
        withContext(Dispatchers.IO) {
            runCatching { client.browseGeneric(browseId, params) }
        }

    override suspend fun browsePlaylist(browseId: String): Result<PlaylistDetail> =
        withContext(Dispatchers.IO) {
            runCatching {
                client.browsePlaylist(browseId)
                    ?: throw IllegalStateException("Could not load this playlist")
            }
        }

    override suspend fun resolveCategory(name: String): Result<MoodCategory> =
        withContext(Dispatchers.IO) {
            runCatching {
                client.findMoodCategory(name)
                    ?: throw IllegalStateException("Could not find “$name”")
            }
        }

    override suspend fun browseIndiaShelves(): Result<BrowseResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val moods = client.browseMoodsAndGenres(gl = "IN")
                val bollywood = moods.bollywoodCategory()
                    ?: return@runCatching BrowseResult(emptyList())
                client.browseMoodCategory(bollywood.browseId, bollywood.params, gl = "IN")
            }
        }
}

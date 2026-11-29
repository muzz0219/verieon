package com.mozammil.octave.data.innertube

import com.mozammil.octave.model.SearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * [SearchRepository] backed by [InnerTubeClient]. All work runs on
 * [Dispatchers.IO] and any failure is wrapped in [Result.failure],
 * so callers never see a thrown exception from here.
 */
class InnerTubeSearchRepository @Inject constructor(
    private val client: InnerTubeClient,
) : SearchRepository {

    override suspend fun search(query: String): Result<SearchResult> =
        withContext(Dispatchers.IO) {
            runCatching { client.search(query) }
        }

    override suspend fun getStreamUrl(videoId: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching { client.getStreamUrl(videoId) }.getOrElse { e ->
                Result.failure(e)
            }
        }

    override suspend fun getResolvedStream(videoId: String): Result<ResolvedStream> =
        withContext(Dispatchers.IO) {
            runCatching { client.getResolvedStream(videoId) }.getOrElse { e ->
                Result.failure(e)
            }
        }

    override fun resolutionHistory(): List<ResolutionRecord> =
        client.resolutionHistory()
}

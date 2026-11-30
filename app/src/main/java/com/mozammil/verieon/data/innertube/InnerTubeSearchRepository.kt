package com.mozammil.verieon.data.innertube

import com.mozammil.verieon.model.RadioQueuePage
import com.mozammil.verieon.model.SearchResult
import com.mozammil.verieon.model.SearchSuggestions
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

    override suspend fun searchSuggestions(query: String): Result<SearchSuggestions> =
        withContext(Dispatchers.IO) {
            runCatching { client.getSearchSuggestions(query) }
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

    override suspend fun getVideoStream(videoId: String): Result<ResolvedStream> =
        withContext(Dispatchers.IO) {
            runCatching { client.getVideoStream(videoId) }.getOrElse { e ->
                Result.failure(e)
            }
        }

    override suspend fun getVideoStreams(videoId: String): Result<VideoStreams> =
        withContext(Dispatchers.IO) {
            runCatching { client.getVideoStreams(videoId) }.getOrElse { e ->
                Result.failure(e)
            }
        }

    override suspend fun getRadioQueue(videoId: String): Result<RadioQueuePage?> =
        withContext(Dispatchers.IO) {
            runCatching { client.getNext(videoId) }
        }

    override suspend fun getRadioQueuePage(continuation: String): Result<RadioQueuePage?> =
        withContext(Dispatchers.IO) {
            runCatching { client.getNextPage(continuation) }
        }

    override fun resolutionHistory(): List<ResolutionRecord> =
        client.resolutionHistory()

    override fun excludeClient(videoId: String, clientName: String) {
        client.excludeClient(videoId, clientName)
    }
}

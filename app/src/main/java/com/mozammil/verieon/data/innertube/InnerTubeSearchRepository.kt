package com.mozammil.verieon.data.innertube

import com.mozammil.verieon.model.RadioQueuePage
import com.mozammil.verieon.model.SearchResult
import com.mozammil.verieon.model.SearchSuggestions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.net.SocketTimeoutException
import javax.inject.Inject

/**
 * [SearchRepository] backed by [InnerTubeClient]. All work runs on
 * [Dispatchers.IO] and any failure is wrapped in [Result.failure],
 * so callers never see a thrown exception from here.
 *
 * Resolve timeout (v1.2 fix, Dec 2026): the client chain tries
 * every identity in turn and each `/player` call is bounded only by
 * the 30 s socket timeout, so on a degraded connection a resolve
 * could grind for minutes — the player sat at 0:00/0:00 (its
 * loader thread blocks in `runBlocking` on the resolve) and a
 * download sat at 0 B, neither failing nor progressing. The whole
 * resolve is now capped at [RESOLVE_TIMEOUT_MS]; a timeout fails
 * as a plain [SocketTimeoutException], which the downloader retries
 * once with a fresh resolve and the player surfaces as a typed
 * TIMEOUT error through its existing error path.
 */
class InnerTubeSearchRepository @Inject constructor(
    private val client: InnerTubeClient,
) : SearchRepository {

    companion object {
        /**
         * One slow client attempt (~30 s socket timeout) plus room
         * for a second try; a pathological multi-minute hang
         * becomes a sub-minute failure instead.
         */
        const val RESOLVE_TIMEOUT_MS = 45_000L
    }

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
            try {
                withTimeout(RESOLVE_TIMEOUT_MS) { client.getResolvedStream(videoId) }
            } catch (e: TimeoutCancellationException) {
                Result.failure(SocketTimeoutException("Resolve timed out"))
            } catch (e: CancellationException) {
                // A genuine cancellation of the caller — never
                // swallow it into a failure result.
                throw e
            } catch (e: Exception) {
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

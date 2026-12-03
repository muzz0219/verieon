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

    /**
     * Bound any resolve at [RESOLVE_TIMEOUT_MS] (Dec 2026,
     * playback-stall fix): the client chain tries every identity
     * in turn and a slow `/player` call used to grind for minutes
     * with no error. A timeout fails as a plain
     * [SocketTimeoutException], which the downloader retries once
     * with a fresh resolve and the player surfaces as a typed
     * TIMEOUT error through its existing error path. Genuine
     * cancellation of the caller is never swallowed into a failure.
     *
     * Note the cap only works because the HTTP layer is
     * cancellable now ([InnerTubeClient] executes via `Call.enqueue`
     * with `invokeOnCancellation { call.cancel() }`); a blocking
     * `execute()` could never observe the timeout.
     */
    private suspend fun <T> cappedResolve(block: suspend () -> Result<T>): Result<T> =
        withContext(Dispatchers.IO) {
            try {
                withTimeout(RESOLVE_TIMEOUT_MS) { block() }
            } catch (e: TimeoutCancellationException) {
                Result.failure(SocketTimeoutException("Resolve timed out"))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    override suspend fun getStreamUrl(videoId: String): Result<String> =
        cappedResolve { client.getStreamUrl(videoId) }

    override suspend fun getResolvedStream(videoId: String): Result<ResolvedStream> =
        cappedResolve { client.getResolvedStream(videoId) }

    override suspend fun getVideoStream(videoId: String): Result<ResolvedStream> =
        cappedResolve { client.getVideoStream(videoId) }

    override suspend fun getVideoStreams(videoId: String): Result<VideoStreams> =
        cappedResolve { client.getVideoStreams(videoId) }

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

package com.mozammil.verieon.data.innertube

import com.mozammil.verieon.model.RadioQueuePage
import com.mozammil.verieon.model.SearchResult
import com.mozammil.verieon.model.SearchSuggestions

interface SearchRepository {
    suspend fun search(query: String): Result<SearchResult>
    suspend fun getStreamUrl(videoId: String): Result<String>

    /**
     * Search suggestions (Slice 2.6): text completions + top-result
     * rows for [query] from `/music/get_search_suggestions`.
     * Never fails the search box — an empty result on any error.
     */
    suspend fun searchSuggestions(query: String): Result<SearchSuggestions>

    /**
     * Resolve a stream keeping the winning format and the client
     * identity that served it (Slice 2.1c): the player sends the
     * resolving client's User-Agent, and Now Playing shows the
     * itag/codec/bitrate. [getStreamUrl] is the same resolution
     * reduced to the URL.
     */
    suspend fun getResolvedStream(videoId: String): Result<ResolvedStream>

    /**
     * Resolve a music-video stream for the Video tab (Dec 2026):
     * the official video's progressive combined stream (itag 22 /
     * 18, video + audio in one URL). Failure means this song has no
     * playable video — the UI shows that honestly, never a broken
     * player.
     */
    suspend fun getVideoStream(videoId: String): Result<ResolvedStream>

    /**
     * Resolve BOTH progressive video streams for [videoId]
     * (Hotfix 1, Dec 2026 — the quality picker): itag 22 (720p)
     * and itag 18 (360p) from the first client yielding either.
     * Failure means this song has no playable video.
     */
    suspend fun getVideoStreams(videoId: String): Result<VideoStreams>

    /**
     * Radio queue for [videoId] from `POST /next` (queue-echo-rea.md
     * §3A): the tapped song plus YouTube Music's own related songs.
     * Null page (never a throw) when no attempt yields a usable
     * radio — the caller falls back to just the tapped track.
     */
    suspend fun getRadioQueue(videoId: String): Result<RadioQueuePage?>

    /**
     * The next radio page for a [continuation] token from a previous
     * radio page. Null page when the token is blank or the fetch
     * yields nothing usable.
     */
    suspend fun getRadioQueuePage(continuation: String): Result<RadioQueuePage?>

    /** Last 50 resolutions, for Playback Diagnostics (Slice F). */
    fun resolutionHistory(): List<ResolutionRecord>

    /**
     * Hotfix 2.3 — refuse [clientName] for [videoId] for 10 minutes
     * (Echo's window after a 403 names the URL that client minted).
     * The next resolve of that track tries the remaining clients.
     */
    fun excludeClient(videoId: String, clientName: String)
}

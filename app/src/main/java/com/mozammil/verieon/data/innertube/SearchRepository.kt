package com.mozammil.verieon.data.innertube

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

    /** Last 50 resolutions, for Playback Diagnostics (Slice F). */
    fun resolutionHistory(): List<ResolutionRecord>

    /**
     * Hotfix 2.3 — refuse [clientName] for [videoId] for 10 minutes
     * (Echo's window after a 403 names the URL that client minted).
     * The next resolve of that track tries the remaining clients.
     */
    fun excludeClient(videoId: String, clientName: String)
}

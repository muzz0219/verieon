package com.mozammil.octave.data.innertube

import com.mozammil.octave.model.SearchResult
import com.mozammil.octave.model.SearchSuggestions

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
}

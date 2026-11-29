package com.mozammil.octave.data.innertube

import com.mozammil.octave.model.SearchResult

interface SearchRepository {
    suspend fun search(query: String): Result<SearchResult>
    suspend fun getStreamUrl(videoId: String): Result<String>
}

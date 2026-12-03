package com.mozammil.verieon.data.lyrics

import com.mozammil.verieon.data.lrclib.LrcLibClient
import com.mozammil.verieon.model.LyricsData

/**
 * LRCLib behind the [LyricsProvider] interface — a thin wrapper
 * over the existing [LrcLibClient] (Slice 2.4), so the chain treats
 * the first provider exactly like the other eight.
 */
class LrcLibLyricsProvider(
    private val client: LrcLibClient,
) : LyricsProvider {
    override val id: String = LyricsProviders.LRCLIB
    override val displayName: String = "LRCLib"

    override suspend fun fetch(request: LyricsRequest): Result<LyricsData?> =
        client.fetchLyrics(request.artist, request.title)
}

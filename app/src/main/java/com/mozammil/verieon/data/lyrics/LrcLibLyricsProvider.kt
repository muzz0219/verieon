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
        // The track duration (seconds, from the queue entry) pins
        // /api/get to this recording — a wrong version/edit that
        // shares the title can no longer win the exact lookup.
        // Null duration behaves exactly as before (no param sent).
        client.fetchLyrics(request.artist, request.title, request.durationSeconds)
}

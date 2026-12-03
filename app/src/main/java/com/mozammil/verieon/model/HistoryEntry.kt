package com.mozammil.verieon.model

/**
 * One row of listening history with its play count attached.
 *
 * [Track] alone cannot rank "most played" — the count lives on the
 * `history` table, not on the track — so the History and Stats screens
 * (Slice 2.3e) read history through this instead of [Track]. Ordered
 * by `playedAt` desc by the DAO; callers sort by [playCount] when
 * they need a ranking.
 */
data class HistoryEntry(
    val track: Track,
    val playCount: Int,
    val playedAt: Long,
    /**
     * True when the track's most recent play ran to completion
     * (Smart Queue taste signal — defaults false so older call
     * sites keep compiling).
     */
    val completed: Boolean = false,
)

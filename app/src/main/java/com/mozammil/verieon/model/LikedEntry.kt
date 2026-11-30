package com.mozammil.verieon.model

/**
 * One liked song with the date it was liked attached.
 *
 * [Track] alone cannot sort by "date added" — the timestamp lives on
 * the `liked_tracks` table — so the Library tabs (Library slice,
 * after 2.6) read likes through this instead of [Track]. Mirrors
 * [HistoryEntry].
 */
data class LikedEntry(
    val track: Track,
    val likedAt: Long,
)

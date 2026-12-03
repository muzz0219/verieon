package com.mozammil.verieon.model

/**
 * A user-created playlist (ARCHITECTURE.md §6.3, Slice 2.2).
 * [trackCount] comes from the DAO's JOIN — it is not a stored column.
 */
data class Playlist(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val trackCount: Int = 0,
)

package com.mozammil.verieon.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Blocked artists + disliked songs (fix/content-settings, 1 Dec 2026
 * — Echo Content #253 / #254, own code, Room tables as the
 * Verieon-idiomatic equivalent of Echo's string sets).
 *
 * A blocked artist is keyed by BOTH its channel browseId (exact —
 * used for the artist page itself and for artist cards, which carry
 * a browseId) and its display name (used for song rows, which carry
 * only an artist name string — InnerTube search results do not put
 * an artist channel ID on a song row). Name matching is
 * case-insensitive and is documented as approximate in the UI:
 * two different artists sharing a name are both hidden.
 *
 * A disliked song is keyed by videoId, with title/artist kept for
 * display in the management screen.
 */

@Entity(tableName = "blocked_artists")
data class BlockedArtistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /**
     * Artist channel browseId (e.g. "UC…") — set when the block
     * comes from the artist page itself. Null when the block comes
     * from a song row, which carries only a name.
     */
    val browseId: String?,
    /** Display name, for song-row matching + the list UI. */
    val name: String,
    val blockedAt: Long,
)

@Entity(tableName = "disliked_songs")
data class DislikedSongEntity(
    @PrimaryKey val videoId: String,
    val title: String,
    val artist: String,
    val dislikedAt: Long,
)

@Dao
interface BlockedArtistDao {

    @Query("SELECT * FROM blocked_artists ORDER BY blockedAt DESC")
    fun getAll(): Flow<List<BlockedArtistEntity>>

    @Query("SELECT * FROM blocked_artists ORDER BY blockedAt DESC")
    suspend fun getAllOnce(): List<BlockedArtistEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM blocked_artists WHERE browseId = :browseId)")
    fun isBlocked(browseId: String): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM blocked_artists WHERE browseId = :browseId)")
    suspend fun isBlockedOnce(browseId: String): Boolean

    /** Exact-name check (case-insensitive) for song-row blocks. */
    @Query("SELECT EXISTS(SELECT 1 FROM blocked_artists WHERE lower(name) = lower(:name))")
    suspend fun isBlockedByNameOnce(name: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(artist: BlockedArtistEntity)

    @Query("DELETE FROM blocked_artists WHERE browseId = :browseId")
    suspend fun delete(browseId: String)

    /** Remove every row for this name (song-row block + page block). */
    @Query("DELETE FROM blocked_artists WHERE lower(name) = lower(:name)")
    suspend fun deleteByName(name: String)

    @Query("DELETE FROM blocked_artists WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM blocked_artists")
    suspend fun deleteAll()
}

@Dao
interface DislikedSongDao {

    @Query("SELECT * FROM disliked_songs ORDER BY dislikedAt DESC")
    fun getAll(): Flow<List<DislikedSongEntity>>

    @Query("SELECT * FROM disliked_songs ORDER BY dislikedAt DESC")
    suspend fun getAllOnce(): List<DislikedSongEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM disliked_songs WHERE videoId = :videoId)")
    fun isDisliked(videoId: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(song: DislikedSongEntity)

    @Query("DELETE FROM disliked_songs WHERE videoId = :videoId")
    suspend fun delete(videoId: String)

    @Query("DELETE FROM disliked_songs")
    suspend fun deleteAll()
}

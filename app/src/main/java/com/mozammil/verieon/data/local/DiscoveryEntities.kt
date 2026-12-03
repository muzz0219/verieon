package com.mozammil.verieon.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Room v8 (fix/features-discovery): Echo Find recognition history
 * + local-media play counts. New tables only — no existing table
 * changes, so the migration is two CREATE TABLEs.
 */

/**
 * One recognised song (Echo Find history, §2.3 "Recognition
 * screens" — the matched result card + history list). [videoId]
 * is the resolved catalogue track when the match was played, or
 * null when it was only recognised, never resolved.
 */
@Entity(tableName = "recognitions")
data class RecognitionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val artist: String,
    val album: String?,
    val matchedAt: Long,
    val videoId: String?,
)

/**
 * Local-media play counts (Echo §1.4 local media). One row per
 * device file, keyed by its MediaStore id. Streaming history is
 * never polluted with local files (they have no videoId to
 * resolve); Music DNA reads this table for the local half of the
 * profile, and Local Mix orders by it.
 */
@Entity(tableName = "local_plays")
data class LocalPlayEntity(
    @PrimaryKey val mediaId: Long,
    val playCount: Int,
    val lastPlayedAt: Long,
)

@Dao
interface RecognitionDao {
    @Query("SELECT * FROM recognitions ORDER BY matchedAt DESC LIMIT 100")
    fun getAll(): Flow<List<RecognitionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: RecognitionEntity): Long

    @Query("UPDATE recognitions SET videoId = :videoId WHERE id = :id")
    suspend fun setVideoId(id: Long, videoId: String)

    @Query("DELETE FROM recognitions WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM recognitions")
    suspend fun deleteAll()
}

@Dao
interface LocalPlayDao {
    @Query("SELECT * FROM local_plays")
    fun getAll(): Flow<List<LocalPlayEntity>>

    @Query("SELECT * FROM local_plays WHERE mediaId = :mediaId")
    suspend fun get(mediaId: Long): LocalPlayEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: LocalPlayEntity)
}

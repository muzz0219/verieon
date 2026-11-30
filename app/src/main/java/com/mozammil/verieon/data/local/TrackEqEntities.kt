package com.mozammil.verieon.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

// ---------------------------------------------------------------------------
// Room v6 per-song EQ memory (ARCHITECTURE.md §6.3, Slice 2.5).
//
// One row per track. `presetOrBands` is a small JSON document (see
// [com.mozammil.verieon.domain.player.EqStateJson]) holding the preset
// name (or "custom"), the per-band levels in millibels, the bass-boost
// strength and the per-song playback speed — everything the EQ screen
// needs to restore exactly what the user set for this song. The
// column keeps its §6.3 name even though the document now also
// carries bass boost and speed (beat-echo A3: remember speed per
// song); the JSON shape is versioned inside the document itself.
//
// A row exists only while "Remember EQ for this song" is on for that
// track; turning it off deletes the row, so absence = not remembered.
// ---------------------------------------------------------------------------

@Entity(tableName = "track_eq")
data class TrackEqEntity(
    @PrimaryKey val videoId: String,
    val presetOrBands: String,
)

@Dao
interface TrackEqDao {

    @Query("SELECT * FROM track_eq WHERE videoId = :videoId")
    suspend fun get(videoId: String): TrackEqEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TrackEqEntity)

    @Query("DELETE FROM track_eq WHERE videoId = :videoId")
    suspend fun delete(videoId: String)
}

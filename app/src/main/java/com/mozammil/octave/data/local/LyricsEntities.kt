package com.mozammil.octave.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

// ---------------------------------------------------------------------------
// Room v4 lyrics table (ARCHITECTURE.md §6.3, Slice 2.4).
// One row per track, fetched once: the synced LRC text and/or the
// plain lyrics from LRCLib, plus the derived texts — Hindi/English
// translations and the romanized copy — each cached the first time
// it is produced, so a track never pays for the same fetch or
// translation twice. `translatedHi` / `translatedEn` hold
// newline-joined translated lines in the same order as the source
// lines (synced lines first, plain lines when there is no sync),
// so the UI can pair each translation with its original line.
// `romanized` holds the romanized text in the same shape as its
// source: LRC text when the source was synced (timestamps kept, so
// the romanized view stays in sync), plain lines otherwise.
// ---------------------------------------------------------------------------

@Entity(tableName = "lyrics")
data class LyricsEntity(
    @PrimaryKey val videoId: String,
    /** Raw synced LRC text from LRCLib, null when only plain lyrics exist. */
    val syncedLrc: String?,
    /** Plain (unsynced) lyrics, null when only synced lyrics exist. */
    val plainText: String?,
    /** Hindi translation (newline-joined lines), null until translated. */
    val translatedHi: String?,
    /** English translation (newline-joined lines), null until translated. */
    val translatedEn: String?,
    /** Romanized lyrics (LRC text or plain lines), null until romanized. */
    val romanized: String?,
    /** Where the lyrics came from ("lrclib"). */
    val provider: String,
    /** Epoch ms of the first fetch. */
    val fetchedAt: Long,
)

@Dao
interface LyricsDao {

    @Query("SELECT * FROM lyrics WHERE videoId = :videoId")
    suspend fun get(videoId: String): LyricsEntity?

    @Query("SELECT * FROM lyrics WHERE videoId = :videoId")
    fun getFlow(videoId: String): Flow<LyricsEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: LyricsEntity)

    @Query("UPDATE lyrics SET translatedHi = :translated WHERE videoId = :videoId")
    suspend fun setTranslatedHi(videoId: String, translated: String)

    @Query("UPDATE lyrics SET translatedEn = :translated WHERE videoId = :videoId")
    suspend fun setTranslatedEn(videoId: String, translated: String)

    @Query("UPDATE lyrics SET romanized = :romanized WHERE videoId = :videoId")
    suspend fun setRomanized(videoId: String, romanized: String)

    @Query("DELETE FROM lyrics WHERE videoId = :videoId")
    suspend fun delete(videoId: String)
}

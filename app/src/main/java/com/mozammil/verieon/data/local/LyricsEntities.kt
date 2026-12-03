package com.mozammil.verieon.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

// ---------------------------------------------------------------------------
// Room v7 lyrics table (ARCHITECTURE.md §6.3, Slice 2.4).
// One row per track, fetched once: the synced LRC text and/or the
// plain lyrics from the lyrics provider chain, plus the derived
// Hindi/English translations — each cached the first time it is
// produced, so a track never pays for the same fetch or translation
// twice.
// `translatedHi` / `translatedEn` hold newline-joined translated
// lines in the same order as the source lines (synced lines first,
// plain lines when there is no sync), so the UI can pair each
// translation with its original line.
// `romanized` holds the newline-joined FULL romanization of the
// source lines (every script, via ICU on-device) in the same
// order; the per-language toggles are applied at display time, so
// changing a toggle never needs a re-fetch. (v5 dropped this
// column when romanization was cancelled on 30 Nov 2026; v7
// re-adds it — MIGRATION_6_7 is a plain ADD COLUMN, so every
// existing row survives with `romanized` = null until the track
// is romanized once.)
// `attribution` holds a source credit line when the provider
// requires one (Unison), shown under the lyrics, never inside
// the lyric lines.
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
    /** Full romanization (newline-joined lines), null until romanized. */
    val romanized: String? = null,
    /** Where the lyrics came from ("lrclib"). */
    val provider: String,
    /** Source credit line (Unison), null when the provider needs none. */
    val attribution: String? = null,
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

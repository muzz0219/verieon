package com.mozammil.verieon.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "recent_searches")
data class RecentSearch(
    @PrimaryKey val query: String,
    val timestamp: Long,
)

@Dao
interface RecentSearchDao {

    @Query("SELECT * FROM recent_searches ORDER BY timestamp DESC LIMIT 10")
    fun getAll(): Flow<List<RecentSearch>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(search: RecentSearch)

    @Query("DELETE FROM recent_searches")
    suspend fun deleteAll()
}

/**
 * Room v6 (Slice 2.5, ARCHITECTURE.md §6.3): recent searches + the
 * library tables (liked_tracks, playlists, playlist_tracks, history)
 * and the write-only ai_events log for Verieon Mind (§10), plus the
 * `downloads` table (offline files) and the `lyrics` table (lyrics
 * + cached translations, fetched once), plus the `track_eq`
 * table (per-song EQ memory, Slice 2.5).
 *
 * v9 (lyrics providers + romanization, 1 Dec 2026): the `lyrics`
 * table gains `romanized` (re-added — v5 dropped it) and
 * `attribution` (Unison credit). See [MIGRATION_8_9].
 *
 * Every version bump ships a real [Migration] — never
 * fallbackToDestructiveMigration in a released build.
 *
 * Room v7 (queue rebuild, 30 Nov 2026): the `not_interested`
 * table — Brain exclusions ("Not Interested" from the queue
 * sheet), one row per rejected song.
 *
 * Room v8 (Echo Connect, 1 Dec 2026): the `echo_paired_devices`
 * and `echo_sync_log` tables — paired LAN peers (one shared token
 * per pairing) and the timestamped sync history.
 * Room v10 (fix/features-discovery): the `recognitions` table
 * (Echo Find history) and the `local_plays` table (local-media
 * play counts) — new tables only, no existing table changes.
 * Renumbered at merge time (1 Dec 2026): the discovery
 * tables were MIGRATION_7_8 on their branch, but the merged
 * tree was already at v9, so they ship as 9 → 10.
 */
@Database(
    entities = [
        RecentSearch::class,
        LikedTrackEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
        HistoryEntity::class,
        AiEventEntity::class,
        NotInterestedEntity::class,
        DownloadEntity::class,
        LyricsEntity::class,
        TrackEqEntity::class,
        EchoPairedDeviceEntity::class,
        EchoSyncLogEntity::class,
        RecognitionEntity::class,
        LocalPlayEntity::class,
    ],
    version = 10,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun recentSearchDao(): RecentSearchDao
    abstract fun likedTrackDao(): LikedTrackDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun historyDao(): HistoryDao
    abstract fun aiEventDao(): AiEventDao
    abstract fun notInterestedDao(): NotInterestedDao
    abstract fun downloadDao(): DownloadDao
    abstract fun lyricsDao(): LyricsDao
    abstract fun trackEqDao(): TrackEqDao
    abstract fun echoPairedDeviceDao(): EchoPairedDeviceDao
    abstract fun echoSyncLogDao(): EchoSyncLogDao
    abstract fun recognitionDao(): RecognitionDao
    abstract fun localPlayDao(): LocalPlayDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `liked_tracks` (" +
                        "`videoId` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                        "`artist` TEXT NOT NULL, `album` TEXT, `thumbnailUrl` TEXT, " +
                        "`durationSeconds` INTEGER, `likedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`videoId`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `playlists` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `playlist_tracks` (" +
                        "`playlistId` INTEGER NOT NULL, `videoId` TEXT NOT NULL, " +
                        "`position` INTEGER NOT NULL, `title` TEXT NOT NULL, " +
                        "`artist` TEXT NOT NULL, `album` TEXT, `thumbnailUrl` TEXT, " +
                        "`durationSeconds` INTEGER, `addedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`playlistId`, `videoId`), " +
                        "FOREIGN KEY(`playlistId`) REFERENCES `playlists`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_playlist_tracks_playlistId` " +
                        "ON `playlist_tracks` (`playlistId`)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `history` (" +
                        "`videoId` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                        "`artist` TEXT NOT NULL, `album` TEXT, `thumbnailUrl` TEXT, " +
                        "`durationSeconds` INTEGER, `playedAt` INTEGER NOT NULL, " +
                        "`playCount` INTEGER NOT NULL, `completed` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`videoId`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `ai_events` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`videoId` TEXT NOT NULL, `eventType` TEXT NOT NULL, " +
                        "`timestamp` INTEGER NOT NULL, `contextJson` TEXT)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_ai_events_videoId` " +
                        "ON `ai_events` (`videoId`)",
                )
            }
        }

        /**
         * v2 → v3 (Slice 2.3): the `downloads` table (§6.3). The
         * column order and types match [DownloadEntity] exactly —
         * Room verifies the migrated schema on open, so this SQL
         * must stay in sync with the entity.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `downloads` (" +
                        "`videoId` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                        "`artist` TEXT NOT NULL, `album` TEXT, " +
                        "`thumbnailUrl` TEXT, `durationSeconds` INTEGER, " +
                        "`filePath` TEXT NOT NULL, `fileSizeBytes` INTEGER NOT NULL, " +
                        "`totalBytes` INTEGER NOT NULL, `itag` INTEGER NOT NULL, " +
                        "`status` TEXT NOT NULL, `errorMessage` TEXT, " +
                        "`downloadedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`videoId`))",
                )
            }
        }

        /**
         * v3 → v4 (Slice 2.4): the `lyrics` table (§6.3). The column
         * order and types match [LyricsEntity] exactly — Room
         * verifies the migrated schema on open, so this SQL must
         * stay in sync with the entity.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `lyrics` (" +
                        "`videoId` TEXT NOT NULL, `syncedLrc` TEXT, " +
                        "`plainText` TEXT, `translatedHi` TEXT, " +
                        "`translatedEn` TEXT, `romanized` TEXT, " +
                        "`provider` TEXT NOT NULL, `fetchedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`videoId`))",
                )
            }
        }

        /**
         * v4 → v5 (Slice 2.4 follow-up, 30 Nov 2026): drop the
         * `romanized` column from `lyrics` — romanization was
         * cancelled by the user before any user install of v4.
         * Done as a table rebuild, not `ALTER TABLE … DROP COLUMN`:
         * DROP COLUMN needs SQLite 3.35 (API 33+) and this app's
         * minSdk is 26, so the one-statement form would crash the
         * upgrade on API 26–32. The rebuild keeps every row and
         * produces exactly the v5 entity shape.
         */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `lyrics_new` (" +
                        "`videoId` TEXT NOT NULL, `syncedLrc` TEXT, " +
                        "`plainText` TEXT, `translatedHi` TEXT, " +
                        "`translatedEn` TEXT, " +
                        "`provider` TEXT NOT NULL, `fetchedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`videoId`))",
                )
                db.execSQL(
                    "INSERT INTO `lyrics_new` (`videoId`, `syncedLrc`, " +
                        "`plainText`, `translatedHi`, `translatedEn`, " +
                        "`provider`, `fetchedAt`) SELECT `videoId`, " +
                        "`syncedLrc`, `plainText`, `translatedHi`, " +
                        "`translatedEn`, `provider`, `fetchedAt` FROM `lyrics`",
                )
                db.execSQL("DROP TABLE IF EXISTS `lyrics`")
                db.execSQL("ALTER TABLE `lyrics_new` RENAME TO `lyrics`")
            }
        }

        /**
         * v5 → v6 (Slice 2.5): the `track_eq` table (§6.3). One row
         * per track, `presetOrBands` holding the EQ JSON document
         * (preset + band levels + bass boost + per-song speed).
         * The column order and types match [TrackEqEntity] exactly
         * — Room verifies the migrated schema on open, so this SQL
         * must stay in sync with the entity.
         */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `track_eq` (" +
                        "`videoId` TEXT NOT NULL, " +
                        "`presetOrBands` TEXT NOT NULL, " +
                        "PRIMARY KEY(`videoId`))",
                )
            }
        }

        /**
         * v6 → v7 (queue rebuild, 30 Nov 2026): the `not_interested`
         * table (Brain exclusions — "Not Interested" from the queue
         * sheet). Column order and types match
         * [NotInterestedEntity] exactly.
         */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `not_interested` (" +
                        "`videoId` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                        "`artist` TEXT NOT NULL, `markedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`videoId`))",
                )
            }
        }

        /**
         * v7 → v8 (Echo Connect, 1 Dec 2026): the `echo_paired_devices`
         * and `echo_sync_log` tables (§9.3 #15–17). Column order and
         * types match [EchoPairedDeviceEntity] / [EchoSyncLogEntity]
         * exactly — Room verifies the migrated schema on open.
         */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `echo_paired_devices` (" +
                        "`deviceId` TEXT NOT NULL, `deviceName` TEXT NOT NULL, " +
                        "`host` TEXT NOT NULL, `port` INTEGER NOT NULL, " +
                        "`token` TEXT NOT NULL, `pairedAt` INTEGER NOT NULL, " +
                        "`lastSeenAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`deviceId`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `echo_sync_log` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`timestamp` INTEGER NOT NULL, `trigger` TEXT NOT NULL, " +
                        "`peerName` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                        "`summary` TEXT NOT NULL, `success` INTEGER NOT NULL)",
                )
            }
        }

        /**
         * v8 → v9 (lyrics providers + romanization, 1 Dec 2026):
         * re-add the `romanized` column to `lyrics` (v5 dropped it
         * when romanization was cancelled; the user has now ordered
         * it back, with all 14 settings) and add `attribution`
         * (the Unison credit line). Both are plain `ALTER TABLE …
         * ADD COLUMN … TEXT` — SQLite supports ADD COLUMN on every
         * API level, the columns are nullable, and no row is
         * touched: every existing lyric row survives the upgrade
         * with `romanized`/`attribution` NULL until the track is
         * romanized (or re-fetched from a crediting provider) once.
         * No table rebuild, no data loss — verified by
         * [LyricsMigrationTest] (v1 → v7 end-to-end, row intact).
         */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `lyrics` ADD COLUMN `romanized` TEXT")
                db.execSQL("ALTER TABLE `lyrics` ADD COLUMN `attribution` TEXT")
            }
        }

        /**
         * v9 → v10 (fix/features-discovery): the `recognitions`
         * table (Echo Find history) and the `local_plays` table
         * (local-media play counts). New tables only — no existing
         * table changes, so no data moves. Column order and types
         * match [RecognitionEntity] / [LocalPlayEntity] exactly —
         * Room verifies the migrated schema on open.
         */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `recognitions` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`title` TEXT NOT NULL, `artist` TEXT NOT NULL, " +
                        "`album` TEXT, `matchedAt` INTEGER NOT NULL, " +
                        "`videoId` TEXT)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `local_plays` (" +
                        "`mediaId` INTEGER NOT NULL, `playCount` INTEGER NOT NULL, " +
                        "`lastPlayedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`mediaId`))",
                )
            }
        }
    }
}

package com.mozammil.octave.data.local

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
 * Room v2 (Slice 2.2, ARCHITECTURE.md §6.3): recent searches + the
 * library tables (liked_tracks, playlists, playlist_tracks, history)
 * and the write-only ai_events log for Octave Mind (§10).
 *
 * Every version bump ships a real [Migration] — never
 * fallbackToDestructiveMigration in a released build.
 */
@Database(
    entities = [
        RecentSearch::class,
        LikedTrackEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
        HistoryEntity::class,
        AiEventEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun recentSearchDao(): RecentSearchDao
    abstract fun likedTrackDao(): LikedTrackDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun historyDao(): HistoryDao
    abstract fun aiEventDao(): AiEventDao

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
    }
}

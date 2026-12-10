package com.mozammil.verieon.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.mozammil.verieon.model.Playlist
import com.mozammil.verieon.model.Track
import kotlinx.coroutines.flow.Flow

// ---------------------------------------------------------------------------
// Room v2 library tables (ARCHITECTURE.md §6.3, Slice 2.2).
// A liked / history / playlist song is a full Track snapshot — playable
// without network. ai_events is write-only for now (Verieon Mind, §10).
// ---------------------------------------------------------------------------

@Entity(tableName = "liked_tracks")
data class LikedTrackEntity(
    @PrimaryKey val videoId: String,
    val title: String,
    val artist: String,
    val album: String?,
    val thumbnailUrl: String?,
    val durationSeconds: Long?,
    val likedAt: Long,
) {
    fun toTrack(): Track = Track(videoId, title, artist, album, durationSeconds, thumbnailUrl)
}

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "videoId"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("playlistId")],
)
data class PlaylistTrackEntity(
    val playlistId: Long,
    val videoId: String,
    val position: Int,
    val title: String,
    val artist: String,
    val album: String?,
    val thumbnailUrl: String?,
    val durationSeconds: Long?,
    val addedAt: Long,
) {
    fun toTrack(): Track = Track(videoId, title, artist, album, durationSeconds, thumbnailUrl)
}

@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey val videoId: String,
    val title: String,
    val artist: String,
    val album: String?,
    val thumbnailUrl: String?,
    val durationSeconds: Long?,
    val playedAt: Long,
    val playCount: Int,
    val completed: Boolean,
) {
    fun toTrack(): Track = Track(videoId, title, artist, album, durationSeconds, thumbnailUrl)
}

@Entity(tableName = "ai_events", indices = [Index("videoId")])
data class AiEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val videoId: String,
    /** PLAY / COMPLETE / SKIP / LIKE / ADD_TO_QUEUE (§6.3). */
    val eventType: String,
    val timestamp: Long,
    /** Extra context as JSON — e.g. skip position: {"positionMs":1234,"durationMs":5678}. */
    val contextJson: String?,
)

/**
 * Brain exclusions (queue-echo-rea.md §4): "Not Interested" from the
 * queue sheet. One row per rejected song — the scorer and the radio
 * queue both drop these outright, so a rejected song never comes
 * back. Title/artist ride along so a future Settings screen can
 * list (and undo) exclusions without another lookup.
 */
@Entity(tableName = "not_interested")
data class NotInterestedEntity(
    @PrimaryKey val videoId: String,
    val title: String,
    val artist: String,
    val markedAt: Long,
)

@Dao
interface LikedTrackDao {

    @Query("SELECT * FROM liked_tracks ORDER BY likedAt DESC")
    fun getAll(): Flow<List<LikedTrackEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM liked_tracks WHERE videoId = :videoId)")
    fun isLiked(videoId: String): Flow<Boolean>

    @Query("SELECT COUNT(*) FROM liked_tracks")
    fun count(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(track: LikedTrackEntity)

    @Query("DELETE FROM liked_tracks WHERE videoId = :videoId")
    suspend fun delete(videoId: String)

    /**
     * Push notifications (10 Dec 2026): how many liked tracks have
     * NOT been played since [sinceMs]. A count above zero is the
     * discovery trigger — a real local signal ("you haven't heard
     * this one yet"), not a guess. Read-only; the history row holds
     * each track's last played time.
     */
    @Query(
        "SELECT COUNT(*) FROM liked_tracks l WHERE NOT EXISTS (" +
            "SELECT 1 FROM history h WHERE h.videoId = l.videoId " +
            "AND h.playedAt > :sinceMs)",
    )
    suspend fun countUnplayedLikedSince(sinceMs: Long): Int
}

@Dao
interface PlaylistDao {

    @Query(
        "SELECT p.id AS id, p.name AS name, p.createdAt AS createdAt, " +
            "p.updatedAt AS updatedAt, COUNT(pt.videoId) AS trackCount " +
            "FROM playlists p LEFT JOIN playlist_tracks pt ON pt.playlistId = p.id " +
            "GROUP BY p.id ORDER BY p.updatedAt DESC",
    )
    fun getAllWithCounts(): Flow<List<Playlist>>

    @Query(
        "SELECT p.id AS id, p.name AS name, p.createdAt AS createdAt, " +
            "p.updatedAt AS updatedAt, COUNT(pt.videoId) AS trackCount " +
            "FROM playlists p LEFT JOIN playlist_tracks pt ON pt.playlistId = p.id " +
            "WHERE p.id = :playlistId GROUP BY p.id",
    )
    fun getById(playlistId: Long): Flow<Playlist?>

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC")
    fun getTracks(playlistId: Long): Flow<List<PlaylistTrackEntity>>

    @Query("SELECT COUNT(*) FROM playlists")
    fun count(): Flow<Int>

    /**
     * Push notifications (10 Dec 2026): the name of one playlist that
     * has at least one track but NONE of its tracks played since
     * [sinceMs]. Null when every playlist was played recently (or
     * there are no playlists with tracks). Read-only; the history row
     * holds each track's last played time. The scheduler turns the
     * name into a playlist notification ("Your playlist X misses
     * you..."), so it never reads generic.
     */
    @Query(
        "SELECT p.name FROM playlists p WHERE EXISTS (" +
            "SELECT 1 FROM playlist_tracks pt WHERE pt.playlistId = p.id) " +
            "AND NOT EXISTS (" +
            "SELECT 1 FROM playlist_tracks pt JOIN history h " +
            "ON h.videoId = pt.videoId WHERE pt.playlistId = p.id " +
            "AND h.playedAt > :sinceMs) LIMIT 1",
    )
    suspend fun findStalePlaylistName(sinceMs: Long): String?

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun nextPosition(playlistId: Long): Int

    @Insert
    suspend fun insert(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name, updatedAt = :updatedAt WHERE id = :playlistId")
    suspend fun rename(playlistId: Long, name: String, updatedAt: Long)

    @Query("UPDATE playlists SET updatedAt = :updatedAt WHERE id = :playlistId")
    suspend fun touch(playlistId: Long, updatedAt: Long)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deleteById(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTrack(track: PlaylistTrackEntity)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND videoId = :videoId")
    suspend fun deleteTrack(playlistId: Long, videoId: String)
}

@Dao
interface HistoryDao {

    @Query("SELECT * FROM history ORDER BY playedAt DESC")
    fun getAll(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history WHERE videoId = :videoId")
    suspend fun get(videoId: String): HistoryEntity?

    @Query("SELECT COUNT(*) FROM history")
    fun count(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: HistoryEntity)

    @Query("UPDATE history SET completed = 1 WHERE videoId = :videoId")
    suspend fun markCompleted(videoId: String)

    /**
     * Library slice: remove one song from history, and clear all of
     * it. No schema change — plain DELETEs. `ai_events` is deliberately
     * untouched: per ARCHITECTURE.md §6.3 it is never pruned by the
     * history setting, so Verieon Mind keeps its training signal.
     */
    @Query("DELETE FROM history WHERE videoId = :videoId")
    suspend fun delete(videoId: String)

    @Query("DELETE FROM history")
    suspend fun deleteAll()

    /**
     * History retention (fix/player-audio, Echo #175): drop rows
     * played before [cutoffMs]. `ai_events` is deliberately
     * untouched — Verieon Mind keeps its training signal.
     */
    @Query("DELETE FROM history WHERE playedAt < :cutoffMs")
    suspend fun deleteOlderThan(cutoffMs: Long)
}

@Dao
interface AiEventDao {

    @Insert
    suspend fun insert(event: AiEventEntity)

    /**
     * Smart Queue read path: every recorded SKIP with its timing
     * context (`{"positionMs":…,"durationMs":…}`). The scorer counts
     * total and early skips per track from these rows — no schema
     * change, this only reads the write-only log Verieon Mind (§10)
     * already keeps.
     */
    @Query("SELECT videoId, contextJson FROM ai_events WHERE eventType = 'SKIP'")
    suspend fun getSkipEvents(): List<SkipEventRow>

    /**
     * Listening Summary / Wrapped (AI Hub track): one row per play
     * and per completed play, with timestamps. No schema change —
     * plain SELECTs on the existing log.
     */
    @Query("SELECT videoId, timestamp FROM ai_events WHERE eventType = 'PLAY' ORDER BY timestamp ASC")
    suspend fun getPlayEvents(): List<PlayEventRow>

    @Query("SELECT videoId, timestamp FROM ai_events WHERE eventType = 'COMPLETE' ORDER BY timestamp ASC")
    suspend fun getCompleteEvents(): List<PlayEventRow>
}

@Dao
interface NotInterestedDao {

    @Query("SELECT videoId FROM not_interested")
    fun getAllVideoIds(): Flow<List<String>>

    /**
     * Full rows, for local backup (fix/privacy-backup): the title +
     * artist ride along so a restore can rebuild the exclusion
     * without another lookup. Query-only — no schema change.
     */
    @Query("SELECT * FROM not_interested")
    suspend fun getAllOnce(): List<NotInterestedEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM not_interested WHERE videoId = :videoId)")
    suspend fun isExcluded(videoId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: NotInterestedEntity)

    @Query("DELETE FROM not_interested WHERE videoId = :videoId")
    suspend fun delete(videoId: String)
}

/** One row of [AiEventDao.getSkipEvents]: the track + its skip timing JSON. */
data class SkipEventRow(
    val videoId: String,
    val contextJson: String?,
)

/** One row of [AiEventDao.getPlayEvents] / [AiEventDao.getCompleteEvents]. */
data class PlayEventRow(
    val videoId: String,
    val timestamp: Long,
)

/** Track → entity conversions, shared by the repository. */
fun Track.toLikedTrackEntity(likedAt: Long): LikedTrackEntity =
    LikedTrackEntity(videoId, title, artist, album, thumbnailUrl, durationSeconds, likedAt)

fun Track.toPlaylistTrackEntity(playlistId: Long, position: Int, addedAt: Long): PlaylistTrackEntity =
    PlaylistTrackEntity(playlistId, videoId, position, title, artist, album, thumbnailUrl, durationSeconds, addedAt)

fun Track.toHistoryEntity(playedAt: Long, playCount: Int, completed: Boolean): HistoryEntity =
    HistoryEntity(videoId, title, artist, album, thumbnailUrl, durationSeconds, playedAt, playCount, completed)

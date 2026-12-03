package com.mozammil.verieon.data.repository

import com.mozammil.verieon.data.local.AiEventDao
import com.mozammil.verieon.data.local.AiEventEntity
import com.mozammil.verieon.data.local.HistoryDao
import com.mozammil.verieon.data.local.LikedTrackDao
import com.mozammil.verieon.data.local.NotInterestedDao
import com.mozammil.verieon.data.local.NotInterestedEntity
import com.mozammil.verieon.data.local.PlaylistDao
import com.mozammil.verieon.data.local.PlaylistEntity
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.local.toHistoryEntity
import com.mozammil.verieon.data.local.toLikedTrackEntity
import com.mozammil.verieon.data.local.toPlaylistTrackEntity
import com.mozammil.verieon.model.HistoryEntry
import com.mozammil.verieon.model.LikedEntry
import com.mozammil.verieon.model.Playlist
import com.mozammil.verieon.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Library data (ARCHITECTURE.md §6.2, Slice 2.2): liked songs,
 * playlists, listening history, and the write-only ai_events log that
 * Verieon Mind (§10) will read in Stage 3. Nothing here leaves the
 * phone — history, likes and AI events are local-only (Rule 0.5).
 */
interface LibraryRepository {

    fun likedSongs(): Flow<List<Track>>
    fun isLiked(videoId: String): Flow<Boolean>
    suspend fun like(track: Track)
    suspend fun unlike(videoId: String)

    /**
     * Liked songs with their likedAt date (Library slice) — the Songs
     * tab sorts by "date added", which [Track] alone cannot carry.
     */
    fun likedEntries(): Flow<List<LikedEntry>>

    /** Likes every track in the list (multi-select batch op). */
    suspend fun likeTracks(tracks: List<Track>)

    /** Adds every track to one playlist (multi-select batch op). */
    suspend fun addTracksToPlaylist(playlistId: Long, tracks: List<Track>)

    /** Toggles the like; returns the new liked state. */
    suspend fun toggleLike(track: Track): Boolean

    fun playlists(): Flow<List<Playlist>>
    fun playlist(playlistId: Long): Flow<Playlist?>
    fun playlistTracks(playlistId: Long): Flow<List<Track>>
    suspend fun createPlaylist(name: String): Long
    suspend fun renamePlaylist(playlistId: Long, name: String)
    suspend fun deletePlaylist(playlistId: Long)
    suspend fun addToPlaylist(playlistId: Long, track: Track)
    suspend fun removeFromPlaylist(playlistId: Long, videoId: String)

    fun history(): Flow<List<Track>>

    /**
     * Full history with play counts (Slice 2.3e): the History screen
     * lists it chronologically, the Stats screen ranks it by
     * [HistoryEntry.playCount]. No new query — the DAO already returns
     * the rows with counts; this only stops dropping them.
     */
    fun historyEntries(): Flow<List<HistoryEntry>>
    suspend fun recordPlay(track: Track)
    suspend fun recordComplete(videoId: String)
    suspend fun recordSkip(videoId: String, positionMs: Long, durationMs: Long)

    /**
     * Smart Queue taste signal: per-track skip counts from the
     * ai_events log — total skips, and early skips (bailed within
     * the first seconds). Tracks missing from the map were never
     * skipped. Read-only; the log itself is untouched.
     */
    suspend fun skipStats(): Map<String, SkipStats>

    /**
     * Brain exclusions (queue-echo-rea.md §4): "Not Interested"
     * from the queue sheet. A marked track is dropped outright by
     * the scorer and the radio queue, so it never comes back.
     * The exclusion is permanent until undone — there is no expiry.
     */
    suspend fun markNotInterested(track: Track)
    suspend fun unmarkNotInterested(videoId: String)

    /** All excluded video IDs, as a flow (the scorer re-reads it per batch). */
    fun excludedVideoIds(): Flow<Set<String>>
    /**
     * Listening Summary / Wrapped (AI Hub track): one row per play
     * and per completed play, with timestamps, from the ai_events
     * log. Read-only; the log itself is untouched.
     */
    suspend fun playEvents(): List<PlayEvent>
    suspend fun completeEvents(): List<PlayEvent>

    /**
     * Library slice — History screen: deletes every history row.
     * Likes, playlists, downloads and `ai_events` are untouched.
     */
    suspend fun clearHistory()

    /** Removes one song from history (multi-select Remove). */
    suspend fun removeFromHistory(videoId: String)

    /**
     * Multi-select Remove on the Songs tab: unlikes the song AND
     * removes its history row, so it leaves the library entirely.
     */
    suspend fun removeFromLibrary(videoIds: List<String>)

    fun likedCount(): Flow<Int>
    fun playlistCount(): Flow<Int>
    fun historyCount(): Flow<Int>

    /** Times this track has been played (auto-promote reads it). */
    suspend fun playCount(videoId: String): Int
}

/**
 * Smart Queue skip signal for one track: how often the user bailed
 * on it, and how often they bailed almost immediately (first 10 s
 * or first 10% of the track).
 */
data class SkipStats(
    val totalSkips: Int = 0,
    val earlySkips: Int = 0,
)

/** One play (or completed play) from the ai_events log. */
data class PlayEvent(
    val videoId: String,
    val timestamp: Long,
)

/** Early-skip window for [LibraryRepository.skipStats]: bailed within the first 10 s. */
private const val EARLY_SKIP_WINDOW_MS = 10_000L

@Singleton
class RoomLibraryRepository @Inject constructor(
    private val likedTrackDao: LikedTrackDao,
    private val playlistDao: PlaylistDao,
    private val historyDao: HistoryDao,
    private val aiEventDao: AiEventDao,
    private val notInterestedDao: NotInterestedDao,
    private val preferencesStore: PreferencesStore,
) : LibraryRepository {

    /**
     * Hotfix 2.2 — every Room flow degrades instead of crashing.
     * Room opens the SQLite file lazily on first collection, so a
     * failed migration / corrupt DB from the older install only
     * throws when a screen first collects — e.g. Now Playing
     * collecting [isLiked] on the first play after an update, while
     * a fresh install (no old file) plays fine. A throw here used
     * to propagate through `collectAsState` and kill the app; now
     * the screen sees an empty library instead. Writes keep
     * throwing to their (already guarded) callers.
     */
    override fun likedSongs(): Flow<List<Track>> =
        likedTrackDao.getAll().map { rows -> rows.map { it.toTrack() } }
            .catch { emit(emptyList()) }

    override fun likedEntries(): Flow<List<LikedEntry>> =
        likedTrackDao.getAll().map { rows ->
            rows.map { LikedEntry(it.toTrack(), it.likedAt) }
        }

    override suspend fun likeTracks(tracks: List<Track>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        for (track in tracks) {
            likedTrackDao.insert(track.toLikedTrackEntity(now))
        }
    }

    override suspend fun addTracksToPlaylist(playlistId: Long, tracks: List<Track>) =
        withContext(Dispatchers.IO) {
            for (track in tracks) {
                val position = playlistDao.nextPosition(playlistId)
                playlistDao.insertTrack(
                    track.toPlaylistTrackEntity(
                        playlistId,
                        position,
                        System.currentTimeMillis(),
                    ),
                )
            }
            playlistDao.touch(playlistId, System.currentTimeMillis())
        }

    override fun isLiked(videoId: String): Flow<Boolean> =
        likedTrackDao.isLiked(videoId).catch { emit(false) }

    override suspend fun like(track: Track) = withContext(Dispatchers.IO) {
        likedTrackDao.insert(track.toLikedTrackEntity(System.currentTimeMillis()))
        aiEventDao.insert(
            AiEventEntity(
                videoId = track.videoId,
                eventType = "LIKE",
                timestamp = System.currentTimeMillis(),
                contextJson = null,
            ),
        )
    }

    override suspend fun unlike(videoId: String) = withContext(Dispatchers.IO) {
        likedTrackDao.delete(videoId)
    }

    override suspend fun toggleLike(track: Track): Boolean = withContext(Dispatchers.IO) {
        // isLiked is a Flow; read the current value once.
        val currentlyLiked = likedTrackDao.isLiked(track.videoId).first()
        if (currentlyLiked) {
            likedTrackDao.delete(track.videoId)
            false
        } else {
            likedTrackDao.insert(track.toLikedTrackEntity(System.currentTimeMillis()))
            aiEventDao.insert(
                AiEventEntity(
                    videoId = track.videoId,
                    eventType = "LIKE",
                    timestamp = System.currentTimeMillis(),
                    contextJson = null,
                ),
            )
            true
        }
    }

    override fun playlists(): Flow<List<Playlist>> =
        playlistDao.getAllWithCounts().catch { emit(emptyList()) }

    override fun playlist(playlistId: Long): Flow<Playlist?> =
        playlistDao.getById(playlistId).catch { emit(null) }

    override fun playlistTracks(playlistId: Long): Flow<List<Track>> =
        playlistDao.getTracks(playlistId).map { rows -> rows.map { it.toTrack() } }
            .catch { emit(emptyList()) }

    override suspend fun createPlaylist(name: String): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        playlistDao.insert(PlaylistEntity(name = name, createdAt = now, updatedAt = now))
    }

    override suspend fun renamePlaylist(playlistId: Long, name: String) =
        withContext(Dispatchers.IO) {
            playlistDao.rename(playlistId, name, System.currentTimeMillis())
        }

    override suspend fun deletePlaylist(playlistId: Long) = withContext(Dispatchers.IO) {
        // playlist_tracks rows cascade-delete with the playlist (§6.3).
        playlistDao.deleteById(playlistId)
    }

    override suspend fun addToPlaylist(playlistId: Long, track: Track) =
        withContext(Dispatchers.IO) {
            val position = playlistDao.nextPosition(playlistId)
            playlistDao.insertTrack(
                track.toPlaylistTrackEntity(playlistId, position, System.currentTimeMillis()),
            )
            playlistDao.touch(playlistId, System.currentTimeMillis())
            aiEventDao.insert(
                AiEventEntity(
                    videoId = track.videoId,
                    eventType = "ADD_TO_QUEUE",
                    timestamp = System.currentTimeMillis(),
                    contextJson = JSONObject().put("playlistId", playlistId).toString(),
                ),
            )
        }

    override suspend fun removeFromPlaylist(playlistId: Long, videoId: String) =
        withContext(Dispatchers.IO) {
            playlistDao.deleteTrack(playlistId, videoId)
            playlistDao.touch(playlistId, System.currentTimeMillis())
        }

    override fun history(): Flow<List<Track>> =
        historyDao.getAll().map { rows -> rows.map { it.toTrack() } }
            .catch { emit(emptyList()) }

    override fun historyEntries(): Flow<List<HistoryEntry>> =
        historyDao.getAll().map { rows ->
            rows.map { HistoryEntry(it.toTrack(), it.playCount, it.playedAt, it.completed) }
        }.catch { emit(emptyList()) }

    override suspend fun recordPlay(track: Track) = withContext(Dispatchers.IO) {
        if (preferencesStore.pauseListenHistory.first()) return@withContext
        val now = System.currentTimeMillis()
        val existing = historyDao.get(track.videoId)
        historyDao.insert(
            track.toHistoryEntity(
                playedAt = now,
                playCount = (existing?.playCount ?: 0) + 1,
                completed = false,
            ),
        )
        // Fix/player-audio (#175): history retention — drop rows
        // older than the window (default 30 days). FOREVER skips
        // the prune. Runs on the record path so no separate
        // sweeper is needed.
        preferencesStore.historyRetention.first().days?.let { days ->
            historyDao.deleteOlderThan(now - days * 86_400_000L)
        }
        aiEventDao.insert(
            AiEventEntity(
                videoId = track.videoId,
                eventType = "PLAY",
                timestamp = now,
                contextJson = null,
            ),
        )
    }

    override suspend fun recordComplete(videoId: String) = withContext(Dispatchers.IO) {
        if (preferencesStore.pauseListenHistory.first()) return@withContext
        historyDao.markCompleted(videoId)
        aiEventDao.insert(
            AiEventEntity(
                videoId = videoId,
                eventType = "COMPLETE",
                timestamp = System.currentTimeMillis(),
                contextJson = null,
            ),
        )
    }

    override suspend fun recordSkip(videoId: String, positionMs: Long, durationMs: Long) =
        withContext(Dispatchers.IO) {
            if (preferencesStore.pauseListenHistory.first()) return@withContext
            // Skip timing (15–30s) is a scoring signal for Verieon Mind (§10).
            val context = JSONObject()
                .put("positionMs", positionMs)
                .put("durationMs", durationMs)
                .toString()
            aiEventDao.insert(
                AiEventEntity(
                    videoId = videoId,
                    eventType = "SKIP",
                    timestamp = System.currentTimeMillis(),
                    contextJson = context,
                ),
            )
        }

    override suspend fun clearHistory() = withContext(Dispatchers.IO) {
        historyDao.deleteAll()
    }

    override suspend fun removeFromHistory(videoId: String) =
        withContext(Dispatchers.IO) {
            historyDao.delete(videoId)
        }

    override suspend fun removeFromLibrary(videoIds: List<String>) =
        withContext(Dispatchers.IO) {
            for (videoId in videoIds) {
                likedTrackDao.delete(videoId)
                historyDao.delete(videoId)
            }
        }

    override fun likedCount(): Flow<Int> = likedTrackDao.count().catch { emit(0) }

    override fun playlistCount(): Flow<Int> = playlistDao.count().catch { emit(0) }

    override fun historyCount(): Flow<Int> = historyDao.count().catch { emit(0) }

    override suspend fun skipStats(): Map<String, SkipStats> =
        withContext(Dispatchers.IO) {
            val counts = mutableMapOf<String, SkipStats>()
            for (row in aiEventDao.getSkipEvents()) {
                val previous = counts[row.videoId] ?: SkipStats()
                // Early = bailed within the first 10 s, or within the
                // first 10% of the track. A missing/unparseable
                // context still counts as a skip, just not an early one.
                val early = runCatching {
                    val json = JSONObject(row.contextJson ?: return@runCatching false)
                    val position = json.optLong("positionMs", -1L)
                    val duration = json.optLong("durationMs", 0L)
                    position >= 0L &&
                        (position < EARLY_SKIP_WINDOW_MS || (duration > 0L && position * 10L < duration))
                }.getOrDefault(false)
                counts[row.videoId] = SkipStats(
                    totalSkips = previous.totalSkips + 1,
                    earlySkips = previous.earlySkips + if (early) 1 else 0,
                )
            }
            counts
        }

    override suspend fun playCount(videoId: String): Int =
        withContext(Dispatchers.IO) {
            historyDao.get(videoId)?.playCount ?: 0
        }

    /**
     * Brain exclusions: marking a track also removes it from
     * history and likes is NOT done — "Not Interested" only means
     * "never auto-play this again", not "delete it from my
     * library". The scorer and the radio queue read the exclusion
     * set and drop the track outright.
     */
    override suspend fun markNotInterested(track: Track) =
        withContext(Dispatchers.IO) {
            notInterestedDao.insert(
                NotInterestedEntity(
                    videoId = track.videoId,
                    title = track.title,
                    artist = track.artist,
                    markedAt = System.currentTimeMillis(),
                ),
            )
        }

    override suspend fun unmarkNotInterested(videoId: String) =
        withContext(Dispatchers.IO) {
            notInterestedDao.delete(videoId)
        }

    override fun excludedVideoIds(): Flow<Set<String>> =
        notInterestedDao.getAllVideoIds()
            .map { it.toSet() }
            .catch { emit(emptySet()) }
    override suspend fun playEvents(): List<PlayEvent> =
        withContext(Dispatchers.IO) {
            aiEventDao.getPlayEvents().map { PlayEvent(it.videoId, it.timestamp) }
        }

    override suspend fun completeEvents(): List<PlayEvent> =
        withContext(Dispatchers.IO) {
            aiEventDao.getCompleteEvents().map { PlayEvent(it.videoId, it.timestamp) }
        }
}

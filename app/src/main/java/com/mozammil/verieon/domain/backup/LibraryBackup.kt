package com.mozammil.verieon.domain.backup

import com.mozammil.verieon.data.local.HistoryDao
import com.mozammil.verieon.data.local.HistoryEntity
import com.mozammil.verieon.data.local.LikedTrackDao
import com.mozammil.verieon.data.local.LikedTrackEntity
import com.mozammil.verieon.data.local.NotInterestedDao
import com.mozammil.verieon.data.local.NotInterestedEntity
import com.mozammil.verieon.data.local.PlaylistDao
import com.mozammil.verieon.data.local.PlaylistEntity
import com.mozammil.verieon.data.local.PlaylistTrackEntity
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.local.RecentSearch
import com.mozammil.verieon.data.local.RecentSearchDao
import com.mozammil.verieon.model.AudioQuality
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Local backup & restore (Echo #277/#278, fix/privacy-backup).
 *
 * REA — Echo's backup is a local file of library data plus a
 * Google Drive variant. Verieon's version is its own code in the
 * same shape: one JSON document, versioned, holding everything
 * that makes the library the user's — liked songs, playlists with
 * their tracks, listening history, recent searches, Brain
 * exclusions ("Not Interested"), and a snapshot of the main
 * settings. Downloads are NOT in the file: they are audio files
 * on disk (often hundreds of MB), not library rows — the backup
 * says so plainly, and the Downloads screen is where they live.
 *
 * The file is written by the ViewModel (SAF: into the user's
 * export directory when one is set, otherwise a save picker).
 * Nothing here touches the network, and nothing is ever reported
 * as backed up until the bytes are actually on disk.
 *
 * Encode/decode are pure functions on [JSONObject] so the format
 * is unit-tested on the JVM without Room.
 */
object LibraryBackup {

    const val FORMAT = "verieon-backup"
    const val VERSION = 1

    /** File name for a backup made now: verieon-backup-20261201-0130.json */
    fun fileNameFor(nowMs: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }
        return "verieon-backup-${fmt.format(Date(nowMs))}.json"
    }

    // ------------------------------------------------------------------
    // Encode
    // ------------------------------------------------------------------

    /** One library snapshot, ready to be written as JSON. */
    data class Snapshot(
        val liked: List<LikedTrackEntity>,
        val playlists: List<PlaylistWithTracks>,
        val history: List<HistoryEntity>,
        val recentSearches: List<RecentSearch>,
        val notInterested: List<NotInterestedEntity>,
        val settings: JSONObject,
        val exportedAt: Long = System.currentTimeMillis(),
    )

    data class PlaylistWithTracks(
        val playlist: PlaylistEntity,
        val tracks: List<PlaylistTrackEntity>,
    )

    fun encode(snapshot: Snapshot): JSONObject {
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("version", VERSION)
        root.put("exportedAt", snapshot.exportedAt)
        root.put("app", "verieon")
        root.put("liked", JSONArray(snapshot.liked.map { it.toJson() }))
        root.put(
            "playlists",
            JSONArray(snapshot.playlists.map { pw ->
                JSONObject()
                    .put("name", pw.playlist.name)
                    .put("createdAt", pw.playlist.createdAt)
                    .put("updatedAt", pw.playlist.updatedAt)
                    .put("tracks", JSONArray(pw.tracks.map { it.toJson() }))
            }),
        )
        root.put("history", JSONArray(snapshot.history.map { it.toJson() }))
        root.put(
            "recentSearches",
            JSONArray(snapshot.recentSearches.map {
                JSONObject().put("query", it.query).put("timestamp", it.timestamp)
            }),
        )
        root.put(
            "notInterested",
            JSONArray(snapshot.notInterested.map {
                JSONObject()
                    .put("videoId", it.videoId)
                    .put("title", it.title)
                    .put("artist", it.artist)
                    .put("markedAt", it.markedAt)
            }),
        )
        root.put("settings", snapshot.settings)
        return root
    }

    /** Read every library table + the settings snapshot, in one go. */
    suspend fun collectSnapshot(
        likedTrackDao: LikedTrackDao,
        playlistDao: PlaylistDao,
        historyDao: HistoryDao,
        recentSearchDao: RecentSearchDao,
        notInterestedDao: NotInterestedDao,
        preferencesStore: PreferencesStore,
    ): Snapshot {
        val playlists = playlistDao.getAllWithCounts().first()
        val withTracks = playlists.map { playlist ->
            val tracks = playlistDao.getTracks(playlist.id).first()
            PlaylistWithTracks(
                PlaylistEntity(
                    id = playlist.id,
                    name = playlist.name,
                    createdAt = playlist.createdAt,
                    updatedAt = playlist.updatedAt,
                ),
                tracks,
            )
        }
        return Snapshot(
            liked = likedTrackDao.getAll().first(),
            playlists = withTracks,
            history = historyDao.getAll().first(),
            recentSearches = recentSearchDao.getAll().first(),
            notInterested = notInterestedDao.getAllOnce(),
            settings = collectSettings(preferencesStore),
        )
    }

    /**
     * The settings that travel with a backup: the ones a user would
     * miss on a fresh install. Secrets never travel: no proxy
     * password, no Spotify/Drive tokens, no admin cookie.
     */
    suspend fun collectSettings(store: PreferencesStore): JSONObject {
        val json = JSONObject()
        json.put("dataSaver", store.dataSaver.first())
        json.put("audioQuality", store.audioQuality.first().key)
        json.put("accentColor", store.accentColor.first())
        json.put("skin", store.skinKey.first())
        json.put("pauseListenHistory", store.pauseListenHistory.first())
        json.put("pauseSearchHistory", store.pauseSearchHistory.first())
        json.put("downloadOnWifiOnly", store.downloadOnWifiOnly.first())
        json.put("smartDownloads", store.smartDownloads.first())
        json.put("cacheSizeMb", store.cacheSizeMb.first())
        json.put("maxImageCacheMb", store.maxImageCacheMb.first())
        json.put("disableScreenshots", store.disableScreenshots.first())
        json.put("showCodec", store.showCodec.first())
        json.put("eqEnabled", store.eqEnabled.first())
        json.put("smartQueueEnabled", store.smartQueueEnabled.first())
        json.put("persistentQueue", store.persistentQueue.first())
        json.put("lyricsTranslation", store.lyricsTranslation.first())
        json.put("lyricsTextSize", store.lyricsTextSize.first())
        return json
    }

    /** Apply a restored settings snapshot (only keys we know). */
    suspend fun applySettings(store: PreferencesStore, json: JSONObject) {
        if (json.has("dataSaver")) store.setDataSaver(json.optBoolean("dataSaver"))
        if (json.has("audioQuality")) {
            runCatching { store.setAudioQuality(AudioQuality.fromKey(json.optString("audioQuality"))) }
        }
        if (json.has("accentColor")) store.setAccentColor(json.optString("accentColor"))
        if (json.has("skin")) store.setSkin(json.optString("skin"))
        if (json.has("pauseListenHistory")) {
            store.setPauseListenHistory(json.optBoolean("pauseListenHistory"))
        }
        if (json.has("pauseSearchHistory")) {
            store.setPauseSearchHistory(json.optBoolean("pauseSearchHistory"))
        }
        if (json.has("downloadOnWifiOnly")) {
            store.setDownloadOnWifiOnly(json.optBoolean("downloadOnWifiOnly"))
        }
        if (json.has("smartDownloads")) {
            store.setSmartDownloads(json.optBoolean("smartDownloads"))
        }
        if (json.has("cacheSizeMb")) store.setCacheSizeMb(json.optInt("cacheSizeMb"))
        if (json.has("maxImageCacheMb")) {
            store.setMaxImageCacheMb(json.optInt("maxImageCacheMb"))
        }
        if (json.has("disableScreenshots")) {
            store.setDisableScreenshots(json.optBoolean("disableScreenshots"))
        }
        if (json.has("showCodec")) store.setShowCodec(json.optBoolean("showCodec"))
        if (json.has("eqEnabled")) store.setEqEnabled(json.optBoolean("eqEnabled"))
        if (json.has("smartQueueEnabled")) {
            store.setSmartQueueEnabled(json.optBoolean("smartQueueEnabled"))
        }
        if (json.has("persistentQueue")) {
            store.setPersistentQueue(json.optBoolean("persistentQueue"))
        }
        if (json.has("lyricsTranslation")) {
            store.setLyricsTranslation(json.optBoolean("lyricsTranslation"))
        }
        if (json.has("lyricsTextSize")) {
            store.setLyricsTextSize(json.optInt("lyricsTextSize"))
        }
    }

    // ------------------------------------------------------------------
    // Decode + restore
    // ------------------------------------------------------------------

    /** What a restore did, in plain numbers for the result line. */
    data class RestoreReport(
        val liked: Int,
        val playlists: Int,
        val playlistTracks: Int,
        val history: Int,
        val searches: Int,
        val notInterested: Int,
        val settingsRestored: Boolean,
    ) {
        fun summary(): String =
            "Restored $liked liked songs, $playlists playlists " +
                "($playlistTracks songs), $history history entries" +
                (if (settingsRestored) " + settings" else "") + "."
    }

    /**
     * Parse + validate a backup document. Returns null with the
     * reason when the file is not a Verieon backup (wrong format,
     * newer version than this build understands, or broken JSON) —
     * the caller shows the reason, never a fake success.
     */
    fun decode(text: String): Result<Snapshot> = runCatching {
        val root = JSONObject(text)
        val format = root.optString("format")
        require(format == FORMAT) { "Not a Verieon backup file." }
        val version = root.optInt("version", -1)
        require(version in 1..VERSION) {
            if (version > VERSION) {
                "Backup is from a newer Verieon (v$version) — update the app first."
            } else {
                "Backup file has no version."
            }
        }
        val liked = root.optJSONArray("liked")?.toLikedList().orEmpty()
        val playlists = root.optJSONArray("playlists")?.toPlaylistList().orEmpty()
        val history = root.optJSONArray("history")?.toHistoryList().orEmpty()
        val searches = root.optJSONArray("recentSearches")?.toSearchList().orEmpty()
        val excluded = root.optJSONArray("notInterested")?.toExcludedList().orEmpty()
        Snapshot(
            liked = liked,
            playlists = playlists,
            history = history,
            recentSearches = searches,
            notInterested = excluded,
            settings = root.optJSONObject("settings") ?: JSONObject(),
            exportedAt = root.optLong("exportedAt", 0L),
        )
    }

    /**
     * Merge a snapshot into the library. Merge, not wipe: existing
     * rows win on conflict (a liked song stays liked with its
     * original date; a playlist with the same name gets a fresh
     * copy — names are not unique, ids are). Returns the counts.
     */
    suspend fun restore(
        snapshot: Snapshot,
        likedTrackDao: LikedTrackDao,
        playlistDao: PlaylistDao,
        historyDao: HistoryDao,
        recentSearchDao: RecentSearchDao,
        notInterestedDao: NotInterestedDao,
        preferencesStore: PreferencesStore,
    ): RestoreReport {
        var likedCount = 0
        val existingLiked = likedTrackDao.getAll().first()
            .map { it.videoId }.toSet()
        for (row in snapshot.liked) {
            // Keep the existing row when the song is already liked,
            // so a restore never overwrites the original liked date.
            if (row.videoId !in existingLiked) {
                likedTrackDao.insert(row)
                likedCount++
            }
        }
        var playlistCount = 0
        var playlistTrackCount = 0
        for (pw in snapshot.playlists) {
            val id = playlistDao.insert(
                PlaylistEntity(
                    name = pw.playlist.name,
                    createdAt = pw.playlist.createdAt,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
            playlistCount++
            for ((index, track) in pw.tracks.withIndex()) {
                playlistDao.insertTrack(
                    track.copy(playlistId = id, position = index),
                )
                playlistTrackCount++
            }
        }
        var historyCount = 0
        val existingHistory = historyDao.getAll().first()
            .associateBy { it.videoId }
        for (row in snapshot.history) {
            if (row.videoId !in existingHistory) {
                historyDao.insert(row)
                historyCount++
            }
        }
        var searchCount = 0
        for (search in snapshot.recentSearches) {
            runCatching { recentSearchDao.insert(search) }
            searchCount++
        }
        var excludedCount = 0
        for (row in snapshot.notInterested) {
            if (!notInterestedDao.isExcluded(row.videoId)) {
                notInterestedDao.insert(row)
                excludedCount++
            }
        }
        var settingsRestored = false
        if (snapshot.settings.length() > 0) {
            applySettings(preferencesStore, snapshot.settings)
            settingsRestored = true
        }
        return RestoreReport(
            liked = likedCount,
            playlists = playlistCount,
            playlistTracks = playlistTrackCount,
            history = historyCount,
            searches = searchCount,
            notInterested = excludedCount,
            settingsRestored = settingsRestored,
        )
    }

    // ------------------------------------------------------------------
    // JSON helpers (pure — unit-tested)
    // ------------------------------------------------------------------

    private fun LikedTrackEntity.toJson(): JSONObject = JSONObject()
        .put("videoId", videoId)
        .put("title", title)
        .put("artist", artist)
        .put("album", album)
        .put("thumbnailUrl", thumbnailUrl)
        .put("durationSeconds", durationSeconds)
        .put("likedAt", likedAt)

    private fun PlaylistTrackEntity.toJson(): JSONObject = JSONObject()
        .put("videoId", videoId)
        .put("position", position)
        .put("title", title)
        .put("artist", artist)
        .put("album", album)
        .put("thumbnailUrl", thumbnailUrl)
        .put("durationSeconds", durationSeconds)
        .put("addedAt", addedAt)

    private fun HistoryEntity.toJson(): JSONObject = JSONObject()
        .put("videoId", videoId)
        .put("title", title)
        .put("artist", artist)
        .put("album", album)
        .put("thumbnailUrl", thumbnailUrl)
        .put("durationSeconds", durationSeconds)
        .put("playedAt", playedAt)
        .put("playCount", playCount)
        .put("completed", completed)

    private fun JSONArray.toLikedList(): List<LikedTrackEntity> {
        val out = mutableListOf<LikedTrackEntity>()
        for (i in 0 until length()) {
            val o = optJSONObject(i) ?: continue
            val videoId = o.optString("videoId").takeIf { it.isNotBlank() } ?: continue
            out += LikedTrackEntity(
                videoId = videoId,
                title = o.optString("title"),
                artist = o.optString("artist"),
                album = o.optString("album").takeIf { it.isNotBlank() },
                thumbnailUrl = o.optString("thumbnailUrl").takeIf { it.isNotBlank() },
                durationSeconds = o.optLong("durationSeconds").takeIf { o.has("durationSeconds") },
                likedAt = o.optLong("likedAt", System.currentTimeMillis()),
            )
        }
        return out
    }

    private fun JSONArray.toPlaylistList(): List<PlaylistWithTracks> {
        val out = mutableListOf<PlaylistWithTracks>()
        for (i in 0 until length()) {
            val o = optJSONObject(i) ?: continue
            val name = o.optString("name").takeIf { it.isNotBlank() } ?: continue
            val tracks = o.optJSONArray("tracks")?.let { arr ->
                val list = mutableListOf<PlaylistTrackEntity>()
                for (j in 0 until arr.length()) {
                    val t = arr.optJSONObject(j) ?: continue
                    val videoId = t.optString("videoId").takeIf { it.isNotBlank() } ?: continue
                    list += PlaylistTrackEntity(
                        playlistId = 0L,
                        videoId = videoId,
                        position = t.optInt("position", j),
                        title = t.optString("title"),
                        artist = t.optString("artist"),
                        album = t.optString("album").takeIf { it.isNotBlank() },
                        thumbnailUrl = t.optString("thumbnailUrl").takeIf { it.isNotBlank() },
                        durationSeconds =
                            t.optLong("durationSeconds").takeIf { t.has("durationSeconds") },
                        addedAt = t.optLong("addedAt", System.currentTimeMillis()),
                    )
                }
                list
            }.orEmpty()
            out += PlaylistWithTracks(
                PlaylistEntity(
                    name = name,
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                ),
                tracks,
            )
        }
        return out
    }

    private fun JSONArray.toHistoryList(): List<HistoryEntity> {
        val out = mutableListOf<HistoryEntity>()
        for (i in 0 until length()) {
            val o = optJSONObject(i) ?: continue
            val videoId = o.optString("videoId").takeIf { it.isNotBlank() } ?: continue
            out += HistoryEntity(
                videoId = videoId,
                title = o.optString("title"),
                artist = o.optString("artist"),
                album = o.optString("album").takeIf { it.isNotBlank() },
                thumbnailUrl = o.optString("thumbnailUrl").takeIf { it.isNotBlank() },
                durationSeconds = o.optLong("durationSeconds").takeIf { o.has("durationSeconds") },
                playedAt = o.optLong("playedAt", System.currentTimeMillis()),
                playCount = o.optInt("playCount", 1).coerceAtLeast(1),
                completed = o.optBoolean("completed", false),
            )
        }
        return out
    }

    private fun JSONArray.toSearchList(): List<RecentSearch> {
        val out = mutableListOf<RecentSearch>()
        for (i in 0 until length()) {
            val o = optJSONObject(i) ?: continue
            val query = o.optString("query").takeIf { it.isNotBlank() } ?: continue
            out += RecentSearch(query, o.optLong("timestamp", System.currentTimeMillis()))
        }
        return out
    }

    private fun JSONArray.toExcludedList(): List<NotInterestedEntity> {
        val out = mutableListOf<NotInterestedEntity>()
        for (i in 0 until length()) {
            val o = optJSONObject(i) ?: continue
            val videoId = o.optString("videoId").takeIf { it.isNotBlank() } ?: continue
            out += NotInterestedEntity(
                videoId = videoId,
                title = o.optString("title"),
                artist = o.optString("artist"),
                markedAt = o.optLong("markedAt", System.currentTimeMillis()),
            )
        }
        return out
    }
}

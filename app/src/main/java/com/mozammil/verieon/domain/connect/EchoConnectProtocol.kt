package com.mozammil.verieon.domain.connect

import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.UUID

/**
 * Echo Connect wire protocol (Verieon Connect v1) — pure Kotlin, no
 * Android, unit-tested on the JVM.
 *
 * Technique studied from Echo's open code (REA method: read how Echo
 * Connect behaves — 6-digit code, 60 s refresh, 5-minute auto-sync,
 * force sync + timestamped log, LAN-only — then reimplemented here
 * in our own code; no Echo code copied).
 *
 * Transport: plain HTTP on the LAN, JSON bodies, one shared token per
 * pairing presented as `Authorization: Bearer <token>`. No cloud, no
 * account, no hard-coded keys — the token is a fresh UUID per pairing
 * and the code is a fresh random 6-digit number per minute.
 *
 * Endpoints (served by [EchoConnectServer], consumed by
 * [EchoConnectClient]):
 *   GET  /                  desktop web remote (pair form + controls)
 *   GET  /api/status        public: device, now-playing, pair count
 *   POST /api/pair          { code, deviceName, deviceId } -> { token }
 *   GET  /api/library       token: liked + playlists (full snapshots)
 *   POST /api/library/import token: merge, returns counts
 *   POST /api/control       token: play/pause/next/previous/seek/volume/play
 *   GET  /api/sync/log      token: recent sync-log rows
 */
object EchoConnectProtocol {

    /** Fixed LAN port — documented on the Echo Connect screen. */
    const val PORT = 4691

    /** NSD service type, so a desktop or another phone can discover us. */
    const val SERVICE_TYPE = "_verieon-connect._tcp."

    const val PROTOCOL_VERSION = 1

    const val PAIR_CODE_LENGTH = 6

    /** A pairing code lives 60 s, exactly like Echo's (echo-features-ui.md §9.3 #15). */
    const val PAIR_CODE_VALID_MS = 60_000L

    /** Auto-sync cadence, exactly like Echo's (ibid. #16). */
    const val AUTO_SYNC_INTERVAL_MS = 5 * 60 * 1000L

    /** Failed pair attempts from one address before a lockout. */
    const val MAX_FAILED_PAIR_ATTEMPTS = 5
    const val PAIR_LOCKOUT_MS = 60_000L

    /** Sync-log cap (the DAO prunes to this). */
    const val SYNC_LOG_MAX_ROWS = 100

    /** Library bodies bigger than this are rejected (413). */
    const val MAX_BODY_BYTES = 8 * 1024 * 1024

    const val HEADER_AUTHORIZATION = "Authorization"
    const val HEADER_TOKEN = "X-Verieon-Token"

    // --- JSON field names (one place, so server + client cannot drift) ---
    const val F_CODE = "code"
    const val F_DEVICE_NAME = "deviceName"
    const val F_DEVICE_ID = "deviceId"
    const val F_TOKEN = "token"
    const val F_PROTOCOL_VERSION = "protocolVersion"
    const val F_LIKED = "liked"
    const val F_PLAYLISTS = "playlists"
    const val F_NAME = "name"
    const val F_TRACKS = "tracks"
    const val F_VIDEO_ID = "videoId"
    const val F_TITLE = "title"
    const val F_ARTIST = "artist"
    const val F_ALBUM = "album"
    const val F_THUMBNAIL_URL = "thumbnailUrl"
    const val F_DURATION_SECONDS = "durationSeconds"
    const val F_ACTION = "action"
    const val F_POSITION_MS = "positionMs"
    const val F_VOLUME = "volume"
    const val F_TRACK = "track"

    const val ACTION_PLAY = "play"
    const val ACTION_PAUSE = "pause"
    const val ACTION_TOGGLE = "toggle"
    const val ACTION_NEXT = "next"
    const val ACTION_PREVIOUS = "previous"
    const val ACTION_SEEK = "seek"
    const val ACTION_VOLUME = "volume"

    /** One track as it travels over the LAN — a full snapshot, playable without another lookup. */
    data class TrackSnapshot(
        val videoId: String,
        val title: String,
        val artist: String,
        val album: String?,
        val thumbnailUrl: String?,
        val durationSeconds: Long?,
    )

    data class PlaylistSnapshot(
        val name: String,
        val tracks: List<TrackSnapshot>,
    )

    /** Everything LAN sync moves: liked songs + local playlists. History, downloads, podcasts and accounts do not travel — see the "What syncs" card on the screen for why. */
    data class LibrarySnapshot(
        val liked: List<TrackSnapshot>,
        val playlists: List<PlaylistSnapshot>,
    )

    /** What a merge will do, computed purely from ids/names before any DB write. */
    data class MergePlan(
        val likedToAdd: List<TrackSnapshot>,
        /** Playlists whose name matches nothing local — created fresh. */
        val playlistsToCreate: List<PlaylistSnapshot>,
        /** (local playlist name -> tracks missing from it). */
        val tracksToAddByPlaylist: Map<String, List<TrackSnapshot>>,
    ) {
        val likedAdded: Int get() = likedToAdd.size
        val playlistsCreated: Int get() = playlistsToCreate.size
        val tracksAdded: Int get() =
            playlistsToCreate.sumOf { it.tracks.size } + tracksToAddByPlaylist.values.sumOf { it.size }
    }

    /** A fresh pairing code: 6 digits, never starting with 0 (so it is always 6 characters). */
    fun generatePairCode(random: SecureRandom = SecureRandom()): String {
        val n = 100_000 + random.nextInt(900_000)
        return n.toString()
    }

    fun isPairCodeFormat(code: String): Boolean =
        code.length == PAIR_CODE_LENGTH && code.all { it.isDigit() }

    /** A fresh shared pairing token. */
    fun generateToken(): String = UUID.randomUUID().toString()

    /** A fresh stable device id for this phone (stored in DataStore once generated). */
    fun generateDeviceId(): String = UUID.randomUUID().toString()

    // --- JSON codec -------------------------------------------------------

    fun trackToJson(t: TrackSnapshot): JSONObject = JSONObject().apply {
        put(F_VIDEO_ID, t.videoId)
        put(F_TITLE, t.title)
        put(F_ARTIST, t.artist)
        if (t.album != null) put(F_ALBUM, t.album)
        if (t.thumbnailUrl != null) put(F_THUMBNAIL_URL, t.thumbnailUrl)
        if (t.durationSeconds != null) put(F_DURATION_SECONDS, t.durationSeconds)
    }

    fun trackFromJson(o: JSONObject): TrackSnapshot? {
        val videoId = o.optString(F_VIDEO_ID, "").trim()
        if (videoId.isEmpty()) return null
        return TrackSnapshot(
            videoId = videoId,
            title = o.optString(F_TITLE, "Unknown title"),
            artist = o.optString(F_ARTIST, "Unknown artist"),
            album = o.optString(F_ALBUM, null as String?),
            thumbnailUrl = o.optString(F_THUMBNAIL_URL, null as String?),
            durationSeconds = if (o.has(F_DURATION_SECONDS)) o.optLong(F_DURATION_SECONDS) else null,
        )
    }

    fun encodeLibrary(snapshot: LibrarySnapshot): JSONObject = JSONObject().apply {
        put(F_PROTOCOL_VERSION, PROTOCOL_VERSION)
        put(F_LIKED, JSONArray(snapshot.liked.map { trackToJson(it) }))
        put(F_PLAYLISTS, JSONArray(snapshot.playlists.map { pl ->
            JSONObject().apply {
                put(F_NAME, pl.name)
                put(F_TRACKS, JSONArray(pl.tracks.map { trackToJson(it) }))
            }
        }))
    }

    /** Null on any malformed body — the caller answers 400, never crashes. */
    fun decodeLibrary(json: JSONObject): LibrarySnapshot? = runCatching {
        val liked = ArrayList<TrackSnapshot>()
        val likedArr = json.optJSONArray(F_LIKED)
        if (likedArr != null) {
            for (i in 0 until likedArr.length()) {
                val t = trackFromJson(likedArr.getJSONObject(i)) ?: continue
                if (liked.none { it.videoId == t.videoId }) liked += t
            }
        }
        val playlists = ArrayList<PlaylistSnapshot>()
        val plArr = json.optJSONArray(F_PLAYLISTS)
        if (plArr != null) {
            for (i in 0 until plArr.length()) {
                val plObj = plArr.getJSONObject(i)
                val name = plObj.optString(F_NAME, "").trim()
                if (name.isEmpty()) continue
                val tracks = ArrayList<TrackSnapshot>()
                val trArr = plObj.optJSONArray(F_TRACKS)
                if (trArr != null) {
                    for (j in 0 until trArr.length()) {
                        val t = trackFromJson(trArr.getJSONObject(j)) ?: continue
                        if (tracks.none { it.videoId == t.videoId }) tracks += t
                    }
                }
                if (playlists.none { it.name.equals(name, ignoreCase = true) }) {
                    playlists += PlaylistSnapshot(name, tracks)
                }
            }
        }
        LibrarySnapshot(liked, playlists)
    }.getOrNull()

    /**
     * Bidirectional, no-duplicates merge (Echo §9.3 #17: "local
     * playlists (bidirectional, no duplicates)").
     *
     * Matching is by videoId for tracks and by trimmed, case-insensitive
     * playlist name for playlists. A playlist that matches by name gets
     * only its missing tracks; anything else is created fresh. Nothing
     * is ever deleted by a merge — sync only adds.
     */
    fun computeMerge(
        incoming: LibrarySnapshot,
        existingLikedIds: Set<String>,
        existingPlaylists: Map<String, Set<String>>,
    ): MergePlan {
        val likedToAdd = incoming.liked.filter { it.videoId !in existingLikedIds }
        val playlistsToCreate = ArrayList<PlaylistSnapshot>()
        val tracksToAdd = LinkedHashMap<String, List<TrackSnapshot>>()
        for (pl in incoming.playlists) {
            val matchKey = existingPlaylists.keys.firstOrNull { it.equals(pl.name, ignoreCase = true) }
            if (matchKey == null) {
                playlistsToCreate += pl
            } else {
                val existing = existingPlaylists.getValue(matchKey)
                val missing = pl.tracks.filter { it.videoId !in existing }
                if (missing.isNotEmpty()) tracksToAdd[matchKey] = missing
            }
        }
        return MergePlan(likedToAdd, playlistsToCreate, tracksToAdd)
    }

    /** One-line human summary for the sync log. */
    fun mergeSummary(plan: MergePlan, direction: String): String {
        val parts = ArrayList<String>()
        if (plan.likedAdded > 0) parts += "${plan.likedAdded} liked song${if (plan.likedAdded == 1) "" else "s"}"
        if (plan.playlistsCreated > 0) parts += "${plan.playlistsCreated} new playlist${if (plan.playlistsCreated == 1) "" else "s"}"
        val addedToExisting = plan.tracksToAddByPlaylist.values.sumOf { it.size }
        if (addedToExisting > 0) parts += "$addedToExisting track${if (addedToExisting == 1) "" else "s"} added to existing playlists"
        return if (parts.isEmpty()) "$direction: already in sync — nothing new"
        else "$direction: " + parts.joinToString(", ")
    }
}

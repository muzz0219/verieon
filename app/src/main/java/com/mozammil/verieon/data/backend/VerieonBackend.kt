package com.mozammil.verieon.data.backend

import com.mozammil.verieon.data.local.PreferencesStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Verieon backend client (integrations, 30 Nov 2026).
 *
 * Talks to the live Cloudflare Worker — remote config, Listen
 * Together rooms, shared playlists, global charts, anonymous
 * analytics events, and the owner-only admin API. The contract is
 * `verieon-backend/API.md` in the repo; every shape below mirrors
 * it, and every call was verified live before this client shipped.
 *
 * JSON is `org.json` (already used across the app) over the shared
 * OkHttp client, so proxy/DNS settings apply here too. No new
 * dependencies. Nothing here touches playback.
 */
const val VERIEON_BACKEND_BASE_URL =
    "https://verieon-backend.mozammilsiddiqui74.workers.dev"

/** The server's `{ "error": { "code", "message" } }` shape. */
class BackendException(
    val code: String,
    message: String,
    val httpCode: Int = 0,
) : Exception(message)

// ---------------------------------------------------------------------
// Models (all parsed from the backend's JSON, see API.md)
// ---------------------------------------------------------------------

data class RemoteSettings(
    val listenTogetherEnabled: Boolean = true,
    val maintenanceMode: Boolean = false,
    val latestVersionCode: Int = 0,
    val minSupportedVersionCode: Int = 0,
    val updateUrl: String = "",
    // Update popup (1 Dec 2026, user order): the human label shown
    // in the popup ("Hotfix 7") and the changelog lines (one per
    // line, "\n"-separated) — both set in the admin panel alongside
    // latestVersionCode/updateUrl. Absent = old behaviour.
    val updateVersionLabel: String = "",
    val updateChangelog: String = "",
)

data class RemoteBanner(
    val id: Long,
    val title: String,
    val subtitle: String,
    val imageUrl: String,
    val actionType: String,
    val actionValue: String?,
    val sortOrder: Int,
    val isActive: Boolean,
)

data class RemoteFeaturedSong(
    val id: Long,
    val videoId: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String,
    val sortOrder: Int,
    val isActive: Boolean,
)

data class RemoteAnnouncement(
    val id: Long,
    val title: String,
    val body: String,
    val level: String,
    val startsAt: String?,
    val endsAt: String?,
    val isActive: Boolean,
)

data class RemoteConfig(
    val version: Int,
    val updatedAt: String,
    val settings: RemoteSettings,
    val banners: List<RemoteBanner>,
    val featuredSongs: List<RemoteFeaturedSong>,
    val announcements: List<RemoteAnnouncement>,
    val serverTime: Long,
)

/** One track, as the backend knows it (room state, queue, charts). */
data class BackendTrack(
    val videoId: String,
    val title: String,
    val artist: String = "",
    val thumbnailUrl: String? = null,
    val durationMs: Long = 0,
)

data class RoomMember(
    val id: String,
    val name: String,
    val role: String,
    val connected: Boolean,
)

data class RoomState(
    val track: BackendTrack?,
    val status: String,
    val basePositionMs: Long,
    val baseServerTimeMs: Long,
    val currentPositionMs: Long,
    val updatedBy: String?,
    val stateVersion: Long,
)

data class RoomQueueItem(
    val id: String,
    val track: BackendTrack,
    val addedBy: String,
    val addedByName: String,
    val addedAt: Long,
)

data class RoomChatMessage(
    val id: String,
    val memberId: String,
    val name: String,
    val text: String,
    val serverTime: Long,
)

data class RoomSnapshot(
    val code: String,
    val members: List<RoomMember>,
    val state: RoomState,
    val queue: List<RoomQueueItem>,
    val recentChat: List<RoomChatMessage>,
    val serverTime: Long,
    /** Protocol v2: whether new joins need host approval. */
    val autoApprove: Boolean = true,
    /** Protocol v2: join requests waiting for the host. */
    val pendingCount: Int = 0,
)

data class RoomMembership(
    val roomCode: String,
    val memberId: String,
    val token: String,
    val role: String,
    val wsUrl: String,
    val shareLink: String? = null,
)

/** What a join returned: admitted at once, or waiting for the host (protocol v2). */
sealed interface JoinResult {
    data class Admitted(val membership: RoomMembership) : JoinResult
    data class Pending(val membership: RoomMembership) : JoinResult
}

data class ChartEntry(
    val videoId: String,
    val title: String,
    val streams: Long,
    val streamDurationMs: Long,
)

data class Charts(
    val week: List<ChartEntry>,
    val month: List<ChartEntry>,
)

data class SharedPlaylist(
    val code: String,
    val name: String,
    val ownerName: String,
    val tracks: List<BackendTrack>,
    val createdAt: String,
    val updatedAt: String,
)

/** One analytics event to send (API.md §3). */
data class AnalyticsEvent(
    val type: String,
    val videoId: String? = null,
    val title: String? = null,
    val durationMs: Long? = null,
)

data class AdminTotals(
    val installs: Long,
    val streams: Long,
    val streamDurationMs: Long,
    val roomsCreated: Long,
    val activeToday: Long,
    val active7d: Long,
    val active30d: Long,
)

data class AdminDailyRow(
    val date: String,
    val newDevices: Long,
    val activeDevices: Long,
    val streams: Long,
    val streamDurationMs: Long,
)

data class AdminTopSong(
    val videoId: String,
    val title: String,
    val streams: Long,
    val streamDurationMs: Long,
)

data class AdminStats(
    val totals: AdminTotals,
    val daily: List<AdminDailyRow>,
    val topSongs: List<AdminTopSong>,
)

data class AdminContent(
    val version: Int,
    val updatedAt: String,
    val settings: JSONObject,
    val banners: List<RemoteBanner>,
    val featuredSongs: List<RemoteFeaturedSong>,
    val announcements: List<RemoteAnnouncement>,
)

// ---------------------------------------------------------------------
// Client
// ---------------------------------------------------------------------

@Singleton
class VerieonBackend @Inject constructor(
    private val okHttp: OkHttpClient,
    private val preferencesStore: PreferencesStore,
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    /** Last fetched config, for the updater + feature flags. */
    @Volatile
    var lastConfig: RemoteConfig? = null
        private set

    @Volatile
    private var lastConfigEtag: String? = null

    // ---- low-level helpers ----

    /**
     * The Listen Together base: the user's server-URL override
     * when it parses, otherwise the Verieon backend. The override
     * applies ONLY to rooms — remote config, charts, playlists,
     * events and admin always use the default backend.
     */
    private suspend fun listenBaseUrl(): String =
        com.mozammil.verieon.domain.listen.ListenServerUrl.effectiveBaseUrl(
            preferencesStore.listenServerUrl.first(),
            VERIEON_BACKEND_BASE_URL,
        )

    /** A plain GET against the Listen Together base (for Test Connection). */
    suspend fun getListenBaseVersion(): Int {
        val body = get("/v1/config/version", baseUrl = listenBaseUrl())
        return JSONObject(body).optInt("version")
    }

    private fun requestBuilder(path: String, baseUrl: String = VERIEON_BACKEND_BASE_URL): Request.Builder =
        Request.Builder().url("$baseUrl$path")

    private fun parseError(body: String, httpCode: Int): BackendException {
        return try {
            val err = JSONObject(body).optJSONObject("error")
            BackendException(
                code = err?.optString("code", "error") ?: "error",
                message = err?.optString("message", "Request failed")
                    ?: "Request failed",
                httpCode = httpCode,
            )
        } catch (_: Exception) {
            BackendException("error", "Request failed (HTTP $httpCode)", httpCode)
        }
    }

    /** GET returning the body string, or throwing [BackendException]. */
    private suspend fun get(path: String, extraHeaders: Map<String, String> = emptyMap(), baseUrl: String = VERIEON_BACKEND_BASE_URL): String =
        withContext(Dispatchers.IO) {
            val builder = requestBuilder(path, baseUrl)
            extraHeaders.forEach { (k, v) -> builder.header(k, v) }
            okHttp.newCall(builder.build()).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw parseError(body, response.code)
                body
            }
        }

    private suspend fun post(path: String, json: JSONObject, extraHeaders: Map<String, String> = emptyMap(), baseUrl: String = VERIEON_BACKEND_BASE_URL): String =
        withContext(Dispatchers.IO) {
            val builder = requestBuilder(path, baseUrl)
                .post(json.toString().toRequestBody(jsonMediaType))
            extraHeaders.forEach { (k, v) -> builder.header(k, v) }
            okHttp.newCall(builder.build()).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw parseError(body, response.code)
                body
            }
        }

    private suspend fun put(path: String, json: JSONObject, extraHeaders: Map<String, String> = emptyMap(), baseUrl: String = VERIEON_BACKEND_BASE_URL): String =
        withContext(Dispatchers.IO) {
            val builder = requestBuilder(path, baseUrl)
                .put(json.toString().toRequestBody(jsonMediaType))
            extraHeaders.forEach { (k, v) -> builder.header(k, v) }
            okHttp.newCall(builder.build()).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw parseError(body, response.code)
                body
            }
        }

    private suspend fun delete(path: String, extraHeaders: Map<String, String> = emptyMap(), baseUrl: String = VERIEON_BACKEND_BASE_URL): String =
        withContext(Dispatchers.IO) {
            val builder = requestBuilder(path, baseUrl).delete()
            extraHeaders.forEach { (k, v) -> builder.header(k, v) }
            okHttp.newCall(builder.build()).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw parseError(body, response.code)
                body
            }
        }

    /** Raw GET that also returns headers (for ETag + Set-Cookie). */
    private suspend fun getRaw(path: String, extraHeaders: Map<String, String> = emptyMap(), baseUrl: String = VERIEON_BACKEND_BASE_URL): Triple<Int, Map<String, List<String>>, String> =
        withContext(Dispatchers.IO) {
            val builder = requestBuilder(path, baseUrl)
            extraHeaders.forEach { (k, v) -> builder.header(k, v) }
            okHttp.newCall(builder.build()).execute().use { response ->
                Triple(response.code, response.headers.toMultimap(), response.body?.string().orEmpty())
            }
        }

    private suspend fun postRaw(path: String, json: JSONObject, extraHeaders: Map<String, String> = emptyMap(), baseUrl: String = VERIEON_BACKEND_BASE_URL): Triple<Int, Map<String, List<String>>, String> =
        withContext(Dispatchers.IO) {
            val builder = requestBuilder(path, baseUrl)
                .post(json.toString().toRequestBody(jsonMediaType))
            extraHeaders.forEach { (k, v) -> builder.header(k, v) }
            okHttp.newCall(builder.build()).execute().use { response ->
                Triple(response.code, response.headers.toMultimap(), response.body?.string().orEmpty())
            }
        }

    // ---- JSON parsing (pure, unit-tested) ----

    companion object {
        fun parseTrack(json: JSONObject): BackendTrack = BackendTrack(
            videoId = json.optString("videoId"),
            title = json.optString("title"),
            artist = json.optString("artist"),
            thumbnailUrl = json.optString("thumbnailUrl").takeIf { it.isNotBlank() },
            durationMs = json.optLong("durationMs"),
        )

        fun parseMember(json: JSONObject): RoomMember = RoomMember(
            id = json.optString("id"),
            name = json.optString("name"),
            role = json.optString("role"),
            connected = json.optBoolean("connected"),
        )

        fun parseRoomState(json: JSONObject): RoomState = RoomState(
            track = json.optJSONObject("track")?.let { parseTrack(it) },
            status = json.optString("status", "paused"),
            basePositionMs = json.optLong("basePositionMs"),
            baseServerTimeMs = json.optLong("baseServerTimeMs"),
            currentPositionMs = json.optLong("currentPositionMs"),
            updatedBy = json.optString("updatedBy").takeIf { it.isNotBlank() },
            stateVersion = json.optLong("stateVersion"),
        )

        fun parseQueueItem(json: JSONObject): RoomQueueItem = RoomQueueItem(
            id = json.optString("id"),
            track = parseTrack(json.optJSONObject("track") ?: JSONObject()),
            addedBy = json.optString("addedBy"),
            addedByName = json.optString("addedByName"),
            addedAt = json.optLong("addedAt"),
        )

        fun parseChatMessage(json: JSONObject): RoomChatMessage = RoomChatMessage(
            id = json.optString("id"),
            memberId = json.optString("memberId"),
            name = json.optString("name"),
            text = json.optString("text"),
            serverTime = json.optLong("serverTime"),
        )

        fun parseRoomSnapshot(json: JSONObject): RoomSnapshot {
            val stateJson = json.optJSONObject("state") ?: JSONObject()
            return RoomSnapshot(
                code = json.optString("code"),
                members = json.optJSONArray("members")?.toObjectList(::parseMember).orEmpty(),
                state = parseRoomState(stateJson),
                queue = json.optJSONArray("queue")?.toObjectList(::parseQueueItem).orEmpty(),
                recentChat = json.optJSONArray("recentChat")?.toObjectList(::parseChatMessage).orEmpty(),
                serverTime = json.optLong("serverTime"),
                autoApprove = json.optBoolean("autoApprove", true),
                pendingCount = json.optInt("pendingCount", 0),
            )
        }

        /**
         * Parses a join response (201 admitted / 202 pending, protocol
         * v2). Pure, unit-tested. A v1 server always answers 201 with
         * no `status` field, which parses as Admitted.
         */
        fun parseJoin(json: JSONObject, roomCode: String, httpCode: Int): JoinResult {
            val member = json.optJSONObject("member") ?: JSONObject()
            val membership = RoomMembership(
                roomCode = roomCode,
                memberId = member.optString("memberId"),
                token = member.optString("token"),
                role = member.optString("role", "member"),
                wsUrl = json.optString("wsUrl"),
            )
            return if (httpCode == 202 || json.optString("status") == "pending") {
                JoinResult.Pending(membership)
            } else {
                JoinResult.Admitted(membership)
            }
        }

        fun parseConfig(json: JSONObject): RemoteConfig {
            val settings = json.optJSONObject("settings") ?: JSONObject()
            return RemoteConfig(
                version = json.optInt("version"),
                updatedAt = json.optString("updatedAt"),
                settings = RemoteSettings(
                    listenTogetherEnabled = settings.optBoolean("listenTogetherEnabled", true),
                    maintenanceMode = settings.optBoolean("maintenanceMode", false),
                    latestVersionCode = settings.optInt("latestVersionCode"),
                    minSupportedVersionCode = settings.optInt("minSupportedVersionCode"),
                    updateUrl = settings.optString("updateUrl"),
                    updateVersionLabel = settings.optString("updateVersionLabel"),
                    updateChangelog = settings.optString("updateChangelog"),
                ),
                banners = json.optJSONArray("banners")?.toObjectList(::parseBanner).orEmpty(),
                featuredSongs = json.optJSONArray("featuredSongs")?.toObjectList(::parseFeatured).orEmpty(),
                announcements = json.optJSONArray("announcements")?.toObjectList(::parseAnnouncement).orEmpty(),
                serverTime = json.optLong("serverTime"),
            )
        }

        fun parseBanner(json: JSONObject): RemoteBanner = RemoteBanner(
            id = json.optLong("id"),
            title = json.optString("title"),
            subtitle = json.optString("subtitle"),
            imageUrl = json.optString("imageUrl"),
            actionType = json.optString("actionType", "none"),
            actionValue = json.optString("actionValue").takeIf { it.isNotBlank() },
            sortOrder = json.optInt("sortOrder"),
            isActive = json.optBoolean("isActive", true),
        )

        fun parseFeatured(json: JSONObject): RemoteFeaturedSong = RemoteFeaturedSong(
            id = json.optLong("id"),
            videoId = json.optString("videoId"),
            title = json.optString("title"),
            artist = json.optString("artist"),
            thumbnailUrl = json.optString("thumbnailUrl"),
            sortOrder = json.optInt("sortOrder"),
            isActive = json.optBoolean("isActive", true),
        )

        fun parseAnnouncement(json: JSONObject): RemoteAnnouncement = RemoteAnnouncement(
            id = json.optLong("id"),
            title = json.optString("title"),
            body = json.optString("body"),
            level = json.optString("level", "info"),
            startsAt = json.optString("startsAt").takeIf { it.isNotBlank() },
            endsAt = json.optString("endsAt").takeIf { it.isNotBlank() },
            isActive = json.optBoolean("isActive", true),
        )

        fun parseCharts(json: JSONObject): Charts = Charts(
            week = json.optJSONArray("week")?.toObjectList {
                ChartEntry(
                    videoId = it.optString("videoId"),
                    title = it.optString("title"),
                    streams = it.optLong("streams"),
                    streamDurationMs = it.optLong("streamDurationMs"),
                )
            }.orEmpty(),
            month = json.optJSONArray("month")?.toObjectList {
                ChartEntry(
                    videoId = it.optString("videoId"),
                    title = it.optString("title"),
                    streams = it.optLong("streams"),
                    streamDurationMs = it.optLong("streamDurationMs"),
                )
            }.orEmpty(),
        )

        fun parseSharedPlaylist(json: JSONObject): SharedPlaylist {
            val playlist = json.optJSONObject("playlist") ?: json
            return SharedPlaylist(
                code = playlist.optString("code"),
                name = playlist.optString("name"),
                ownerName = playlist.optString("ownerName"),
                tracks = playlist.optJSONArray("tracks")?.toObjectList(::parseTrack).orEmpty(),
                createdAt = playlist.optString("createdAt"),
                updatedAt = playlist.optString("updatedAt"),
            )
        }

        private fun <T> JSONArray.toObjectList(parse: (JSONObject) -> T): List<T> {
            val out = ArrayList<T>(length())
            for (i in 0 until length()) {
                optJSONObject(i)?.let { out.add(parse(it)) }
            }
            return out
        }

        fun trackToJson(track: BackendTrack): JSONObject = JSONObject().apply {
            put("videoId", track.videoId)
            put("title", track.title)
            put("artist", track.artist)
            track.thumbnailUrl?.let { put("thumbnailUrl", it) }
            put("durationMs", track.durationMs)
        }
    }

    // ---- remote config ----

    /**
     * Fetches `/v1/config`. Sends the stored ETag; a 304 returns the
     * cached config instead of re-parsing. The fetched config is
     * kept in [lastConfig] for the updater and feature flags.
     */
    suspend fun getConfig(): RemoteConfig {
        val headers = lastConfigEtag?.let { mapOf("If-None-Match" to it) }.orEmpty()
        val (code, responseHeaders, body) = getRaw("/v1/config", headers)
        if (code == 304) return lastConfig
            ?: throw BackendException("no_config", "No config cached yet", 304)
        if (code !in 200..299) throw parseError(body, code)
        val config = parseConfig(JSONObject(body))
        lastConfig = config
        responseHeaders["etag"]?.firstOrNull()?.let { lastConfigEtag = it }
            ?: responseHeaders["ETag"]?.firstOrNull()?.let { lastConfigEtag = it }
        return config
    }

    suspend fun getConfigVersion(): Int {
        val body = get("/v1/config/version")
        return JSONObject(body).optInt("version")
    }

    // ---- Listen Together rooms ----

    /** POST returning (HTTP code, body) — joins need the code (201 vs 202). */
    private suspend fun postWithCode(
        path: String,
        json: JSONObject,
        baseUrl: String = VERIEON_BACKEND_BASE_URL,
    ): Pair<Int, String> =
        withContext(Dispatchers.IO) {
            val builder = requestBuilder(path, baseUrl)
                .post(json.toString().toRequestBody(jsonMediaType))
            okHttp.newCall(builder.build()).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw parseError(body, response.code)
                response.code to body
            }
        }

    suspend fun createRoom(
        hostName: String,
        track: BackendTrack?,
        autoApprove: Boolean = true,
        blockedNames: List<String> = emptyList(),
    ): RoomMembership {
        val body = JSONObject().apply {
            put("hostName", hostName)
            track?.let { put("track", trackToJson(it)) }
            // Protocol v2: the host's approval + block preferences
            // travel with the room. Omitted on v1 servers = ignored.
            put("autoApprove", autoApprove)
            put("blockedNames", JSONArray(blockedNames))
        }
        val json = JSONObject(post("/v1/rooms", body, baseUrl = listenBaseUrl()))
        val host = json.getJSONObject("host")
        return RoomMembership(
            roomCode = json.getString("roomCode"),
            memberId = host.getString("memberId"),
            token = host.getString("token"),
            role = host.optString("role", "host"),
            wsUrl = json.getString("wsUrl"),
            shareLink = json.optString("shareLink").takeIf { it.isNotBlank() },
        )
    }

    /**
     * Joins a room. Returns [JoinResult.Pending] when the room
     * requires host approval (protocol v2, HTTP 202) — the caller
     * must connect the socket and wait for the verdict instead of
     * entering the room.
     */
    suspend fun joinRoom(code: String, name: String): JoinResult {
        val body = JSONObject().apply { put("name", name) }
        val (httpCode, raw) = postWithCode(
            "/v1/rooms/${code.uppercase()}/join",
            body,
            baseUrl = listenBaseUrl(),
        )
        return parseJoin(JSONObject(raw), code.uppercase(), httpCode)
    }

    suspend fun getRoom(code: String): RoomSnapshot =
        parseRoomSnapshot(JSONObject(get("/v1/rooms/${code.uppercase()}", baseUrl = listenBaseUrl())))

    /** Full `wss://…` URL for a room's socket (wsUrl is a path). Honors the server-URL override. */
    suspend fun wsUrlFor(wsUrl: String): String =
        com.mozammil.verieon.domain.listen.ListenServerUrl.wsBaseFor(listenBaseUrl()) + wsUrl

    // ---- global charts ----

    suspend fun getCharts(): Charts =
        parseCharts(JSONObject(get("/v1/charts")))

    // ---- shared playlists ----

    suspend fun createSharedPlaylist(
        name: String,
        ownerName: String,
        tracks: List<BackendTrack>,
    ): SharedPlaylist {
        val body = JSONObject().apply {
            put("name", name)
            put("ownerName", ownerName)
            put("tracks", JSONArray(tracks.map { trackToJson(it) }))
        }
        return parseSharedPlaylist(JSONObject(post("/v1/playlists", body)))
    }

    suspend fun getSharedPlaylist(code: String): SharedPlaylist =
        parseSharedPlaylist(JSONObject(get("/v1/playlists/${code.uppercase()}")))

    suspend fun updateSharedPlaylist(
        code: String,
        name: String,
        ownerName: String,
        tracks: List<BackendTrack>,
    ): SharedPlaylist {
        val body = JSONObject().apply {
            put("name", name)
            put("ownerName", ownerName)
            put("tracks", JSONArray(tracks.map { trackToJson(it) }))
        }
        return parseSharedPlaylist(JSONObject(put("/v1/playlists/${code.uppercase()}", body)))
    }

    // ---- analytics events ----

    /**
     * Sends one batch (max 50 — the server drops invalid entries,
     * never rejects the batch). Returns the accepted count.
     */
    suspend fun postEvents(
        deviceId: String,
        appVersion: String,
        events: List<AnalyticsEvent>,
    ): Int {
        if (events.isEmpty()) return 0
        val body = JSONObject().apply {
            put("deviceId", deviceId)
            put("appVersion", appVersion)
            put("events", JSONArray(events.take(50).map { event ->
                JSONObject().apply {
                    put("type", event.type)
                    event.videoId?.let { put("videoId", it) }
                    event.title?.let { put("title", it) }
                    event.durationMs?.let { put("durationMs", it) }
                }
            }))
        }
        val json = JSONObject(post("/v1/events", body))
        return json.optInt("accepted", 0)
    }

    // ---- admin API (owner only; session cookie, never credentials) ----

    private suspend fun adminCookie(): String? =
        preferencesStore.adminSessionCookie.first()

    private suspend fun adminHeaders(): Map<String, String> {
        val cookie = adminCookie() ?: return emptyMap()
        return mapOf("Cookie" to "verieon_admin=$cookie")
    }

    private fun extractAdminCookie(headers: Map<String, List<String>>): String? {
        val setCookie = headers["set-cookie"]?.firstOrNull()
            ?: headers["Set-Cookie"]?.firstOrNull()
            ?: return null
        // "verieon_admin=<value>; Path=/; HttpOnly; ..." — take the value.
        return setCookie.split(";")
            .firstOrNull { it.trim().startsWith("verieon_admin=") }
            ?.substringAfter("verieon_admin=")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    /** Signs in and stores the session cookie on this device. */
    suspend fun adminLogin(username: String, password: String): Boolean {
        val body = JSONObject().apply {
            put("username", username)
            put("password", password)
        }
        val (code, headers, responseBody) =
            postRaw("/admin/api/login", body)
        if (code == 401) throw BackendException("unauthorized", "Wrong username or password.", 401)
        if (code !in 200..299) throw parseError(responseBody, code)
        val cookie = extractAdminCookie(headers)
            ?: throw BackendException("no_cookie", "Signed in, but no session came back.", code)
        preferencesStore.setAdminSessionCookie(cookie)
        return true
    }

    suspend fun adminLogout() {
        runCatching { post("/admin/api/logout", JSONObject(), adminHeaders()) }
        preferencesStore.setAdminSessionCookie(null)
    }

    suspend fun adminMe(): String {
        val json = JSONObject(get("/admin/api/me", adminHeaders()))
        return json.optString("username")
    }

    suspend fun adminContent(): AdminContent {
        val json = JSONObject(get("/admin/api/content", adminHeaders()))
        return AdminContent(
            version = json.optInt("version"),
            updatedAt = json.optString("updatedAt"),
            settings = json.optJSONObject("settings") ?: JSONObject(),
            banners = json.optJSONArray("banners")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(::parseBanner) }
            }.orEmpty(),
            featuredSongs = json.optJSONArray("featuredSongs")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(::parseFeatured) }
            }.orEmpty(),
            announcements = json.optJSONArray("announcements")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(::parseAnnouncement) }
            }.orEmpty(),
        )
    }

    suspend fun adminStats(days: Int = 30): AdminStats {
        val json = JSONObject(get("/admin/api/stats?days=$days", adminHeaders()))
        val totals = json.optJSONObject("totals") ?: JSONObject()
        return AdminStats(
            totals = AdminTotals(
                installs = totals.optLong("installs"),
                streams = totals.optLong("streams"),
                streamDurationMs = totals.optLong("streamDurationMs"),
                roomsCreated = totals.optLong("roomsCreated"),
                activeToday = totals.optLong("activeToday"),
                active7d = totals.optLong("active7d"),
                active30d = totals.optLong("active30d"),
            ),
            daily = json.optJSONArray("daily")?.let { arr ->
                (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let {
                        AdminDailyRow(
                            date = it.optString("date"),
                            newDevices = it.optLong("newDevices"),
                            activeDevices = it.optLong("activeDevices"),
                            streams = it.optLong("streams"),
                            streamDurationMs = it.optLong("streamDurationMs"),
                        )
                    }
                }
            }.orEmpty(),
            topSongs = json.optJSONArray("topSongs")?.let { arr ->
                (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let {
                        AdminTopSong(
                            videoId = it.optString("videoId"),
                            title = it.optString("title"),
                            streams = it.optLong("streams"),
                            streamDurationMs = it.optLong("streamDurationMs"),
                        )
                    }
                }
            }.orEmpty(),
        )
    }

    suspend fun adminCreateBanner(fields: JSONObject): RemoteBanner {
        val json = JSONObject(post("/admin/api/banners", fields, adminHeaders()))
        return parseBanner(json.optJSONObject("banner") ?: json)
    }

    suspend fun adminDeleteBanner(id: Long) {
        delete("/admin/api/banners/$id", adminHeaders())
    }

    suspend fun adminCreateFeatured(fields: JSONObject): RemoteFeaturedSong {
        val json = JSONObject(post("/admin/api/featured", fields, adminHeaders()))
        return parseFeatured(json.optJSONObject("song") ?: json)
    }

    suspend fun adminDeleteFeatured(id: Long) {
        delete("/admin/api/featured/$id", adminHeaders())
    }

    suspend fun adminCreateAnnouncement(fields: JSONObject): RemoteAnnouncement {
        val json = JSONObject(post("/admin/api/announcements", fields, adminHeaders()))
        return parseAnnouncement(json.optJSONObject("announcement") ?: json)
    }

    suspend fun adminDeleteAnnouncement(id: Long) {
        delete("/admin/api/announcements/$id", adminHeaders())
    }

    /** Sets one remote setting (value is any JSON — pass a JSONObject, String, Boolean or Number). */
    suspend fun adminPutSetting(key: String, value: Any) {
        val body = JSONObject().apply { put("value", value) }
        put("/admin/api/settings/$key", body, adminHeaders())
    }

    suspend fun adminDeleteSetting(key: String) {
        delete("/admin/api/settings/$key", adminHeaders())
    }
}

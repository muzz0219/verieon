package com.mozammil.verieon.data.integrations

import com.mozammil.verieon.data.innertube.ResolvedStream
import com.mozammil.verieon.data.innertube.StreamFormat
import com.mozammil.verieon.data.local.PreferencesStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One custom extension audio server (Integrations leftover,
 * 1 Dec 2026 — Echo settings #335 "Add custom server" + #337
 * "Extension sources").
 *
 * An extension server is a server the USER runs (or trusts) that
 * answers one question: "give me a playable audio stream for this
 * song". That is what Echo's own 320 kbps / lossless extensions
 * were — self-hosted servers, not code running inside the app.
 * Verieon never downloads or runs extension code: a server only
 * returns a stream URL, and playback falls back to YouTube the
 * moment the server fails, times out, or returns nothing usable.
 */
data class ExtensionServer(
    val id: String,
    val name: String,
    val endpoint: String,
    val enabled: Boolean,
)

/** A stream answer from an extension server. */
data class ExtensionStream(
    val url: String,
    val itag: Int,
    val bitrate: Long,
    val mimeType: String,
    val expiresInSeconds: Long,
)

/** JSON codecs + endpoint validation. Pure — unit-tested. */
object ExtensionServersCodec {

    fun encode(servers: List<ExtensionServer>): String {
        val array = JSONArray()
        for (server in servers) {
            array.put(
                JSONObject().apply {
                    put("id", server.id)
                    put("name", server.name)
                    put("endpoint", server.endpoint)
                    put("enabled", server.enabled)
                },
            )
        }
        return array.toString()
    }

    fun decode(json: String): List<ExtensionServer> {
        if (json.isBlank()) return emptyList()
        val array = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        val out = ArrayList<ExtensionServer>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val id = obj.optString("id")
            val name = obj.optString("name")
            val endpoint = obj.optString("endpoint")
            if (id.isBlank() || name.isBlank() || endpoint.isBlank()) continue
            out += ExtensionServer(
                id = id,
                name = name,
                endpoint = endpoint,
                enabled = obj.optBoolean("enabled", true),
            )
        }
        return out
    }

    /** A server endpoint must be an http(s) URL with a host. */
    fun isValidEndpoint(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return false
        val parsed = runCatching { java.net.URI(trimmed) }.getOrNull() ?: return false
        val scheme = parsed.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return false
        return !parsed.host.isNullOrBlank()
    }

    /** Trim + drop a trailing slash, so "/stream" joins cleanly. */
    fun normalizeEndpoint(raw: String): String =
        raw.trim().removeSuffix("/")

    fun newId(): String = UUID.randomUUID().toString()

    /**
     * Parse one extension server's /stream answer. The contract a
     * server must speak (documented on the Extensions screen):
     * `GET {endpoint}/stream?videoId=<id>` returns JSON with at
     * least `url` (a direct audio URL) and `itag`; `bitrate`
     * (bits/s), `mimeType` and `expiresInSeconds` are optional.
     * Returns null when the answer is unusable.
     */
    fun parseStreamResponse(body: String): ExtensionStream? {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val url = json.optString("url")
        if (url.isBlank()) return null
        val itag = json.optInt("itag", 0)
        if (itag <= 0) return null
        val mimeType = json.optString("mimeType")
            .takeIf { it.isNotBlank() }
            ?: "audio/webm; codecs=\"opus\""
        return ExtensionStream(
            url = url,
            itag = itag,
            bitrate = json.optLong("bitrate", 0L),
            mimeType = mimeType,
            expiresInSeconds = json.optLong("expiresInSeconds", 6 * 3600L)
                .takeIf { it > 0 } ?: (6 * 3600L),
        )
    }
}

/**
 * Extension-audio resolver (Echo settings #333 "Prefer Extension
 * Audio" + #334 "Preferred audio addon id").
 *
 * Tries the preferred enabled server first, then the other enabled
 * servers in the order they were added. Any failure — timeout,
 * HTTP error, unusable answer — moves to the next server, and when
 * every server fails the caller falls back to YouTube as if
 * extensions did not exist. The last attempt is recorded in
 * PreferencesStore so the Extensions screen can say what happened
 * ("No server answered", "Server X answered but sent no stream",
 * or "Playing from Server X").
 *
 * Default state: no servers configured, toggle off — this code
 * runs only when the user turned "Prefer Extension Audio" on AND
 * added at least one enabled server, so default playback is
 * byte-identical to today.
 */
@Singleton
class ExtensionAudioResolver @Inject constructor(
    private val okHttp: OkHttpClient,
    private val preferencesStore: PreferencesStore,
) {
    companion object {
        /** One server gets 8 seconds — a slow server must not stall play. */
        private const val PER_SERVER_TIMEOUT_SECONDS = 8L
        const val EXTENSION_USER_AGENT = "Verieon/1.0 (Android)"
    }

    /** Short timeouts: a slow server must never stall playback. */
    private val client: OkHttpClient by lazy {
        okHttp.newBuilder()
            .connectTimeout(PER_SERVER_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(PER_SERVER_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(PER_SERVER_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }

    /** The configured servers, preferred first, enabled only. */
    suspend fun enabledServersInOrder(): List<ExtensionServer> {
        val servers = ExtensionServersCodec.decode(
            preferencesStore.extensionServersJson.first(),
        )
        val enabled = servers.filter { it.enabled }
        if (enabled.isEmpty()) return emptyList()
        val preferredId = preferencesStore.extensionPreferredServerId.first()
        if (preferredId.isNullOrBlank()) return enabled
        val preferred = enabled.firstOrNull { it.id == preferredId }
            ?: return enabled
        return listOf(preferred) + enabled.filter { it.id != preferredId }
    }

    /**
     * Resolve [videoId] through the extension servers. Returns the
     * stream to play, or null when extensions are off, no enabled
     * server exists, or every server failed (caller: play YouTube).
     */
    suspend fun resolve(videoId: String): ResolvedStream? =
        withContext(Dispatchers.IO) {
            if (!preferencesStore.preferExtensionAudio.first()) return@withContext null
            val servers = enabledServersInOrder()
            if (servers.isEmpty()) return@withContext null
            var lastProblem = "no server answered"
            for (server in servers) {
                val stream = runCatching { fetchStream(server, videoId) }
                    .getOrNull()
                if (stream == null) {
                    lastProblem = "“${server.name}” did not answer"
                    continue
                }
                if (stream.url.isBlank()) {
                    lastProblem = "“${server.name}” sent no stream for this song"
                    continue
                }
                preferencesStore.setExtensionLastAttempt(
                    "Playing from “${server.name}” (itag ${stream.itag}).",
                )
                return@withContext ResolvedStream(
                    url = stream.url,
                    format = StreamFormat(
                        itag = stream.itag,
                        mimeType = stream.mimeType,
                        bitrate = stream.bitrate,
                        url = stream.url,
                    ),
                    clientName = "Extension: ${server.name}",
                    userAgent = EXTENSION_USER_AGENT,
                    expiresAtMs = System.currentTimeMillis() +
                        stream.expiresInSeconds * 1000L,
                )
            }
            preferencesStore.setExtensionLastAttempt(
                "Extension audio tried and failed — $lastProblem. " +
                    "Playing from YouTube instead.",
            )
            null
        }

    /**
     * Check one server answers at all (the Extensions screen's
     * "Test connection"). This only proves reachability — a server
     * answering here can still send no stream for a given song.
     * Any HTTP status counts as "answered" (even a 404: the server
     * is up, it just has no page at that path).
     */
    suspend fun testConnection(server: ExtensionServer): Result<String> =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(server.endpoint)
                .header("User-Agent", EXTENSION_USER_AGENT)
                .get()
                .build()
            val response = runCatching { client.newCall(request).execute() }
                .getOrElse { return@withContext Result.failure(it) }
            response.use {
                Result.success(
                    "“${server.name}” answered (HTTP ${it.code}).",
                )
            }
        }

    private fun fetchStream(server: ExtensionServer, videoId: String): ExtensionStream? {
        val url = "${server.endpoint}/stream?videoId=" +
            java.net.URLEncoder.encode(videoId, Charsets.UTF_8.name())
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", EXTENSION_USER_AGENT)
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string().orEmpty()
            return ExtensionServersCodec.parseStreamResponse(body)
        }
    }
}

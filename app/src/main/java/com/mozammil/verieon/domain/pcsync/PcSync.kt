package com.mozammil.verieon.domain.pcsync

import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.model.Track
import java.io.IOException
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * Sync to PC (20 Dec 2026, boss order): the Verieon PC app shows a QR
 * code holding JSON {v:1, app:'verieon', url:'http://<lan-ip>:<port>
 * /verieon/sync', code:'123456', exp:<epoch-ms>}. This phone scans it
 * (or the user types the PC address + code by hand), shows an approval
 * dialog, and only then POSTs {code, library:{liked, playlists,
 * history}} to that LAN address. The PC code is single-use and expires
 * in 15 minutes; no password or account data ever leaves the phone.
 *
 * Safety: the destination host must be a private LAN address
 * (10/8, 172.16/12, 192.168/16, loopback or *.local) — a QR code
 * pointing at a public internet server is refused, so a stray or
 * malicious QR can never exfiltrate the library. Playback code is
 * untouched; this only reads the library repositories.
 */
data class PcPairing(
    val url: String,
    val code: String,
    val expiresAtMs: Long,
    /** Every PC address from the QR (PC 0.2.2+); tried in order. */
    val urls: List<String> = listOf(url),
) {
    /** "192.168.1.5:54321" — what the approval dialog shows. */
    val hostLabel: String
        get() = runCatching {
            val uri = URI(url)
            if (uri.port > 0) "${uri.host}:${uri.port}" else uri.host.orEmpty()
        }.getOrDefault(url)
}

/** One gathered copy of the library, ready to count and to send. */
data class PcLibrarySnapshot(
    val liked: List<Track>,
    val playlists: List<Pair<String, List<Track>>>,
    val history: List<Track>,
) {
    val playlistSongCount: Int get() = playlists.sumOf { it.second.size }
}

object PcSyncProtocol {

    /** Parse + validate the QR text. Returns pairing or an error message. */
    fun parseQr(text: String, nowMs: Long = System.currentTimeMillis()): Result<PcPairing> {
        val json = runCatching { JSONObject(text.trim()) }.getOrNull()
            ?: return failure("That QR code is not a Verieon PC code.")
        if (json.optString("app") != "verieon" || json.optInt("v", -1) != 1) {
            return failure("That QR code is not a Verieon PC code.")
        }
        val url = json.optString("url").trim()
        val code = json.optString("code").trim()
        val exp = json.optLong("exp", 0L)
        validate(url, code)?.let { return failure(it) }
        val extra = json.optJSONArray("urls")
        val urls = buildList {
            add(url)
            if (extra != null) for (i in 0 until extra.length()) {
                val u = extra.optString(i).trim()
                if (u.isNotBlank() && u != url && validate(u, code) == null) add(u)
            }
        }
        if (exp in 1 until nowMs) {
            return failure("This QR code has expired. Show a fresh one on the PC and scan again.")
        }
        return Result.success(PcPairing(url = url, code = code, expiresAtMs = exp, urls = urls))
    }

    /**
     * Manual fallback: user types the PC address ("192.168.1.5:54321",
     * with or without http:// or the /verieon/sync path) and the
     * 6-digit code shown on the PC.
     */
    fun manualPairing(
        address: String,
        code: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Result<PcPairing> {
        var host = address.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .trimEnd('/')
        if (host.endsWith("/verieon/sync")) host = host.removeSuffix("/verieon/sync")
        if (host.isBlank()) return failure("Enter the PC address shown on the PC screen.")
        if (!host.contains(':')) {
            return failure("Enter the address with its port, like 192.168.1.5:54321.")
        }
        val url = "http://$host/verieon/sync"
        val cleanCode = code.trim()
        validate(url, cleanCode)?.let { return failure(it) }
        // Manual entry has no expiry timestamp; the PC still enforces
        // its own 5-minute single-use code server-side.
        return Result.success(PcPairing(url = url, code = cleanCode, expiresAtMs = 0L))
    }

    private fun validate(url: String, code: String): String? {
        if (!code.matches(Regex("\\d{6}"))) return "The pairing code must be 6 digits."
        val uri = runCatching { URI(url) }.getOrNull()
            ?: return "That PC address does not look right."
        if (uri.scheme != "http" || uri.path != "/verieon/sync") {
            return "That QR code is not a Verieon PC code."
        }
        val host = uri.host ?: return "That PC address does not look right."
        if (!isPrivateHost(host)) {
            return "That address is not on your home Wi-Fi, so nothing was sent. " +
                "Sync only works with a PC on the same Wi-Fi."
        }
        return null
    }

    /** Private / loopback / mDNS hosts only — never a public server. */
    fun isPrivateHost(host: String): Boolean {
        val h = host.lowercase()
        if (h == "localhost" || h.endsWith(".local")) return true
        val parts = h.split('.').map { it.toIntOrNull() ?: return false }
        if (parts.size != 4 || parts.any { it !in 0..255 }) return false
        val (a, b) = parts[0] to parts[1]
        return a == 10 || a == 127 ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168) ||
            // CGNAT (100.64/10, e.g. Tailscale) and benchmarking
            // (198.18/15) ranges some home/VPN setups hand out —
            // still not public internet destinations.
            (a == 100 && b in 64..127) ||
            (a == 198 && b in 18..19)
    }

    private fun trackJson(track: Track): JSONObject = JSONObject()
        .put("videoId", track.videoId)
        .put("title", track.title)
        .put("artist", track.artist)
        .put("thumbnail", track.thumbnailUrl ?: JSONObject.NULL)

    private fun tracksJson(tracks: List<Track>): JSONArray =
        JSONArray().also { arr -> tracks.forEach { arr.put(trackJson(it)) } }

    /** The exact body the PC app's /verieon/sync route expects. */
    fun payloadJson(code: String, snapshot: PcLibrarySnapshot): JSONObject {
        val playlists = JSONArray()
        snapshot.playlists.forEach { (title, songs) ->
            playlists.put(
                JSONObject()
                    .put("title", title)
                    .put("songs", tracksJson(songs)),
            )
        }
        return JSONObject()
            .put("code", code)
            .put(
                "library",
                JSONObject()
                    .put("liked", tracksJson(snapshot.liked))
                    .put("playlists", playlists)
                    .put("history", tracksJson(snapshot.history)),
            )
    }

    private fun failure(message: String): Result<PcPairing> =
        Result.failure(IllegalArgumentException(message))
}

@Singleton
class PcSyncSender @Inject constructor(
    private val library: LibraryRepository,
    private val okHttp: OkHttpClient,
) {
    /** Read liked + playlists (with songs) + history, once. */
    suspend fun snapshot(): PcLibrarySnapshot {
        val liked = library.likedSongs().first()
        val playlists = library.playlists().first().map { playlist ->
            playlist.name to library.playlistTracks(playlist.id).first()
        }
        val history = library.history().first()
        return PcLibrarySnapshot(liked = liked, playlists = playlists, history = history)
    }

    /**
     * POST the snapshot to the PC. OkHttp (like the existing Echo
     * Connect LAN client) is used for the plain-http LAN address.
     * Returns a user-facing success or error message.
     */
    suspend fun send(pairing: PcPairing, snapshot: PcLibrarySnapshot): Result<String> =
        withContext(Dispatchers.IO) {
            val body = PcSyncProtocol.payloadJson(pairing.code, snapshot)
                .toString()
                .toRequestBody("application/json; charset=utf-8".toMediaType())
            val lanClient = okHttp.newBuilder()
                .proxy(java.net.Proxy.NO_PROXY)
                .connectTimeout(6, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
                .writeTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
                .build()
            // Try every address the PC put in the QR (hotspot/router IPs).
            var lastError: Exception? = null
            for (url in pairing.urls) {
                try {
                    val request = Request.Builder().url(url).post(body).build()
                    lanClient.newCall(request).execute().use { response ->
                        when {
                            response.isSuccessful -> return@withContext Result.success(
                                "Synced to your PC — ${snapshot.liked.size} liked songs, " +
                                    "${snapshot.playlists.size} playlists, " +
                                    "${snapshot.history.size} history songs.",
                            )
                            response.code == 403 -> return@withContext Result.failure(
                                IllegalStateException(
                                    "The PC refused the code — it may have expired or " +
                                        "already been used. Show a fresh QR on the PC and try again.",
                                ),
                            )
                            else -> lastError = IllegalStateException(
                                "The PC answered with an error (${response.code}). Try again.",
                            )
                        }
                    }
                } catch (e: IOException) {
                    lastError = e
                }
            }
            // Reverse connect: on a phone hotspot the phone cannot reach
            // the laptop, but the laptop can reach the phone (gateway).
            // Host a tiny one-shot server; the PC polls it with the code
            // and pulls the library. One scan, no extra steps.
            runCatching { reverseServe(pairing, snapshot) }.fold(
                onSuccess = { return@withContext Result.success(it) },
                onFailure = { /* fall through to the error below */ },
            )
            Result.failure(
                IllegalStateException(
                    "Could not reach the PC at ${pairing.hostLabel}. " +
                        "Phone and PC must be on the same Wi-Fi router. If the " +
                        "laptop is on this phone's hotspot, the phone often blocks " +
                        "this connection — use the PC app's Google login sync instead, " +
                        "or join both to the same Wi-Fi and scan a fresh QR.",
                ),
            )
        }

    /** One-shot HTTP server on 47822; PC pulls library with the code. */
    private fun reverseServe(pairing: PcPairing, snapshot: PcLibrarySnapshot): String {
        val payload = PcSyncProtocol.payloadJson(pairing.code, snapshot).toString()
        java.net.ServerSocket(47822).use { server ->
            server.soTimeout = 120_000
            while (true) {
                server.accept().use { socket ->
                    socket.soTimeout = 10_000
                    val reader = socket.getInputStream().bufferedReader()
                    val line = reader.readLine().orEmpty()
                    val out = socket.getOutputStream()
                    if (line.contains("/verieon/pull") &&
                        line.contains("code=${pairing.code}")
                    ) {
                        val bytes = payload.toByteArray(Charsets.UTF_8)
                        out.write(
                            ("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\n" +
                                "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n")
                                .toByteArray(),
                        )
                        out.write(bytes)
                        out.flush()
                        return "Synced to your PC — ${snapshot.liked.size} liked songs, " +
                            "${snapshot.playlists.size} playlists, " +
                            "${snapshot.history.size} history songs."
                    }
                    out.write("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\n\r\n".toByteArray())
                    out.flush()
                }
            }
        }
    }
}

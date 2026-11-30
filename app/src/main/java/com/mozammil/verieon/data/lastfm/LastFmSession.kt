package com.mozammil.verieon.data.lastfm

import com.mozammil.verieon.BuildConfig
import com.mozammil.verieon.model.Track
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Last.fm account session (Integrations hub, 1 Dec 2026).
 *
 * REA — Echo's Last.fm integration (echo-features-ui.md §9.2 item 13
 * + §9.15.2): an account row with login, scrobbling (track.scrobble),
 * now-playing updates and sending liked tracks as loves. Verieon
 * reimplements the same documented Last.fm API calls in its own
 * code. The API key + shared secret are the app's own, baked in at
 * build time from CI secrets (build.gradle.kts) — the user never
 * enters a key; they only log in with their own Last.fm username
 * and password, which is used once for auth.getMobileSession and
 * never stored. The session key is what is kept.
 *
 * Distinct from [LastFmClient]: that client is anonymous — it only
 * reads similar tracks/artists with the baked-in key to feed the
 * Brain's bonuses. This class is the authenticated half: it needs
 * the user's own login and writes (scrobbles, loves) to their
 * account. When the key/secret are blank (a local build without
 * CI secrets) every call returns null/false and the UI says the
 * integration is unavailable — never a crash, never a fake state.
 */

/** MD5 hex digest (Last.fm signs with MD5). Pure — unit-tested. */
fun md5Hex(input: String): String {
    val digest = MessageDigest.getInstance("MD5")
        .digest(input.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

/**
 * Last.fm API signature (documented): MD5 of the parameters sorted
 * by name, concatenated as `name + value` with no separators, plus
 * the shared secret. `format` and `callback` are excluded. Pure —
 * unit-tested against the documented example.
 */
fun computeApiSig(params: Map<String, String>, sharedSecret: String): String {
    val concatenated = params.entries
        .sortedBy { it.key }
        .joinToString("") { it.key + it.value } + sharedSecret
    return md5Hex(concatenated)
}

@Singleton
class LastFmSession @Inject constructor(
    private val okHttp: OkHttpClient,
) {
    companion object {
        private const val API_URL = "https://ws.audioscrobbler.com/2.0/"
        private const val API_KEY = BuildConfig.LASTFM_API_KEY
        private const val SHARED_SECRET = BuildConfig.LASTFM_SHARED_SECRET
    }

    /** False when the build has no baked-in key (local build). */
    val isConfigured: Boolean get() = API_KEY.isNotBlank() && SHARED_SECRET.isNotBlank()

    /**
     * Logs the user in: auth.getMobileSession. The password is MD5'd
     * for the request and never stored. Returns (sessionKey, username)
     * or null on a wrong login / no network / unconfigured build.
     */
    fun getMobileSession(username: String, password: String): Pair<String, String>? {
        if (!isConfigured || username.isBlank() || password.isBlank()) return null
        val params = mapOf(
            "method" to "auth.getMobileSession",
            "username" to username.trim(),
            "password" to md5Hex(password),
            "api_key" to API_KEY,
        )
        val json = post(params) ?: return null
        val session = json.optJSONObject("session") ?: return null
        val key = session.optString("key").takeIf { it.isNotBlank() } ?: return null
        val name = session.optString("name").takeIf { it.isNotBlank() } ?: username.trim()
        return key to name
    }

    /**
     * Scrobbles one played track (Last.fm's rule, enforced by the
     * caller: at least half the track or 4 minutes, whichever comes
     * first). [timestampSeconds] is when playback of the track
     * started. Returns true when Last.fm accepted it.
     */
    fun scrobble(sessionKey: String, track: Track, timestampSeconds: Long): Boolean {
        if (!isConfigured || sessionKey.isBlank()) return false
        val params = mutableMapOf(
            "method" to "track.scrobble",
            "artist" to track.artist,
            "track" to track.title,
            "timestamp" to timestampSeconds.toString(),
            "api_key" to API_KEY,
            "sk" to sessionKey,
        )
        track.album?.takeIf { it.isNotBlank() }?.let { params["album"] = it }
        track.durationSeconds?.takeIf { it > 0 }?.let {
            params["duration"] = it.toString()
        }
        val json = post(params) ?: return false
        // A successful scrobble answers {"scrobbles": {...}}; an
        // error answers {"error": N, ...} and [post] already
        // returned null for it.
        return json.has("scrobbles")
    }

    /** Sends a "now playing" update for the track that just started. */
    fun updateNowPlaying(sessionKey: String, track: Track): Boolean {
        if (!isConfigured || sessionKey.isBlank()) return false
        val params = mutableMapOf(
            "method" to "track.updateNowPlaying",
            "artist" to track.artist,
            "track" to track.title,
            "api_key" to API_KEY,
            "sk" to sessionKey,
        )
        track.album?.takeIf { it.isNotBlank() }?.let { params["album"] = it }
        track.durationSeconds?.takeIf { it > 0 }?.let {
            params["duration"] = it.toString()
        }
        return post(params) != null
    }

    /** Sends a liked track as a Last.fm love. */
    fun love(sessionKey: String, track: Track): Boolean {
        if (!isConfigured || sessionKey.isBlank()) return false
        val params = mutableMapOf(
            "method" to "track.love",
            "artist" to track.artist,
            "track" to track.title,
            "api_key" to API_KEY,
            "sk" to sessionKey,
        )
        return post(params) != null
    }

    /** One signed POST to the Last.fm API. Null on any failure. */
    private fun post(params: Map<String, String>): JSONObject? = runCatching {
        val signed = params + ("api_sig" to computeApiSig(params, SHARED_SECRET))
        val bodyBuilder = FormBody.Builder()
        for ((key, value) in signed) bodyBuilder.add(key, value)
        bodyBuilder.add("format", "json")
        val request = Request.Builder()
            .url(API_URL)
            .post(bodyBuilder.build())
            .build()
        okHttp.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val text = response.body?.string() ?: return null
            val json = JSONObject(text)
            // Last.fm answers errors as {"error": N, "message": "..."}.
            if (json.has("error")) return null
            json
        }
    }.getOrNull()
}

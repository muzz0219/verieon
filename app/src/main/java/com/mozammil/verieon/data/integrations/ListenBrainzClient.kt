package com.mozammil.verieon.data.integrations

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * ListenBrainz client (Integrations leftover, 1 Dec 2026 — Echo
 * settings #331–332: Enable ListenBrainz + ListenBrainz token).
 *
 * Own code, written from ListenBrainz's public API docs
 * (listenbrainz.readthedocs.io — Core API): the token lives at
 * listenbrainz.org → Settings, goes in the `Authorization: Token
 * <token>` header, `GET /1/validate-token` checks it (and returns
 * the username), and `POST /1/submit-listens` with
 * `listen_type: "single"` records one played track. Nothing here
 * is copied from Echo — Echo only told us the two settings exist.
 *
 * Scrobble rule (the same rule Last.fm documents, which the
 * ListenBrainz observer applies): a track counts as played once
 * at least half of it — or 4 minutes, whichever comes first —
 * has played, and only for tracks at least 30 seconds long.
 * The timestamp sent is when playback of that track started.
 */
@Singleton
class ListenBrainzClient @Inject constructor(
    private val okHttp: OkHttpClient,
) {
    companion object {
        const val API_BASE_URL = "https://api.listenbrainz.org/1/"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        /**
         * The submit-listens body for one played track. Pure —
         * unit-tested without a network.
         */
        fun buildSubmitListenJson(
            trackTitle: String,
            artist: String,
            album: String?,
            durationSeconds: Long?,
            listenedAtSeconds: Long,
        ): String {
            val metadata = JSONObject().apply {
                put("artist_name", artist)
                put("track_name", trackTitle)
                if (!album.isNullOrBlank()) put("release_name", album)
                val additionalInfo = JSONObject().apply {
                    if (durationSeconds != null && durationSeconds > 0) {
                        put("duration", durationSeconds)
                    }
                    put("media_player", "Verieon")
                }
                put("additional_info", additionalInfo)
            }
            val listen = JSONObject().apply {
                put("listened_at", listenedAtSeconds)
                put("track_metadata", metadata)
            }
            return JSONObject().apply {
                put("listen_type", "single")
                put("payload", org.json.JSONArray().put(listen))
            }.toString()
        }

        /**
         * Parse a validate-token response body. Returns the username
         * when the token is valid, null otherwise. Pure — unit-tested.
         */
        fun parseValidateTokenResponse(body: String): String? {
            val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
            if (!json.optBoolean("valid", false)) return null
            return json.optString("user_name").takeIf { it.isNotBlank() }
        }
    }

    /** Short timeouts: scrobbling must never stall playback. */
    private val client: OkHttpClient by lazy {
        okHttp.newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Check a token with ListenBrainz. Returns the account username
     * on success, or a failure whose message is safe to show on the
     * ListenBrainz screen ("That token is not valid", etc.).
     */
    suspend fun validateToken(token: String): Result<String> =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url("${API_BASE_URL}validate-token")
                .header("Authorization", "Token $token")
                .get()
                .build()
            val response = runCatching { client.newCall(request).execute() }
                .getOrElse { return@withContext Result.failure(it) }
            response.use {
                val body = it.body?.string().orEmpty()
                if (!it.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException(
                            "ListenBrainz could not be reached (HTTP ${it.code}).",
                        ),
                    )
                }
                val username = parseValidateTokenResponse(body)
                    ?: return@withContext Result.failure(
                        IllegalStateException("That token is not valid."),
                    )
                Result.success(username)
            }
        }

    /**
     * Submit one played track. [listenedAtSeconds] is the epoch
     * second playback of the track started. Success is HTTP 200
     * with `{"status": "ok"}`.
     */
    suspend fun submitListen(
        token: String,
        trackTitle: String,
        artist: String,
        album: String?,
        durationSeconds: Long?,
        listenedAtSeconds: Long,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val body = buildSubmitListenJson(
            trackTitle = trackTitle,
            artist = artist,
            album = album,
            durationSeconds = durationSeconds,
            listenedAtSeconds = listenedAtSeconds,
        ).toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder()
            .url("${API_BASE_URL}submit-listens")
            .header("Authorization", "Token $token")
            .post(body)
            .build()
        val response = runCatching { client.newCall(request).execute() }
            .getOrElse { return@withContext Result.failure(it) }
        response.use {
            val responseBody = it.body?.string().orEmpty()
            if (!it.isSuccessful) {
                val reason = when (it.code) {
                    401 -> "ListenBrainz says the token is invalid — save it again."
                    400 -> "ListenBrainz refused the listen — check the track details."
                    429 -> "ListenBrainz is rate-limiting — the listen is queued and will retry."
                    else -> "ListenBrainz refused the listen (HTTP ${it.code})."
                }
                return@withContext Result.failure(IllegalStateException(reason))
            }
            val status = runCatching { JSONObject(responseBody).optString("status") }
                .getOrDefault("")
            if (status != "ok") {
                return@withContext Result.failure(
                    IllegalStateException("ListenBrainz did not confirm the listen."),
                )
            }
            Result.success(Unit)
        }
    }
}

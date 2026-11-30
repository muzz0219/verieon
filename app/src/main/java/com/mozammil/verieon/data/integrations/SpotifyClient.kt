package com.mozammil.verieon.data.integrations

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Spotify Web API reads (Integrations hub, 1 Dec 2026).
 *
 * Only reads, only what the hub promises: the account (name/avatar),
 * the user's playlists + their tracks, and top tracks (the
 * recommendation seed). Nothing is written to Spotify and nothing
 * is streamed from it — playback stays on YouTube Music, exactly
 * as Echo's integration does (recommendations via the Spotify API,
 * playback elsewhere). Every call takes an explicit access token,
 * returns null/empty on any failure, and never throws.
 */
data class SpotifyProfile(
    val displayName: String?,
    val avatarUrl: String?,
    val id: String?,
)

data class SpotifyPlaylist(
    val id: String,
    val name: String,
    val trackCount: Int,
    val imageUrl: String?,
    val ownerName: String?,
)

data class SpotifyTrack(
    val id: String,
    val name: String,
    val artists: String,
    val album: String?,
    val durationMs: Long,
    val imageUrl: String?,
)

@Singleton
class SpotifyClient @Inject constructor(
    private val okHttp: OkHttpClient,
) {
    companion object {
        private const val API_BASE = "https://api.spotify.com/v1"
        private const val PAGE_LIMIT = 50
    }

    private fun get(path: String, accessToken: String): JSONObject? = runCatching {
        val request = Request.Builder()
            .url("$API_BASE$path")
            .header("Authorization", "Bearer $accessToken")
            .build()
        okHttp.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val text = response.body?.string() ?: return null
            JSONObject(text)
        }
    }.getOrNull()

    /** GET /v1/me — the signed-in account's name + avatar. */
    fun getProfile(accessToken: String): SpotifyProfile? {
        val json = get("/me", accessToken) ?: return null
        val images = json.optJSONArray("images")
        return SpotifyProfile(
            displayName = json.optString("display_name").takeIf { it.isNotBlank() },
            avatarUrl = images?.optJSONObject(0)?.optString("url")
                ?.takeIf { it.isNotBlank() },
            id = json.optString("id").takeIf { it.isNotBlank() },
        )
    }

    /** GET /v1/me/playlists — all of the user's playlists, paged. */
    fun getPlaylists(accessToken: String): List<SpotifyPlaylist> {
        val out = mutableListOf<SpotifyPlaylist>()
        var url: String? = "/me/playlists?limit=$PAGE_LIMIT"
        while (url != null) {
            val json = get(url, accessToken) ?: break
            val items = json.optJSONArray("items") ?: break
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val id = item.optString("id").takeIf { it.isNotBlank() } ?: continue
                val images = item.optJSONArray("images")
                out += SpotifyPlaylist(
                    id = id,
                    name = item.optString("name").takeIf { it.isNotBlank() } ?: "Playlist",
                    trackCount = item.optJSONObject("tracks")?.optInt("total", 0) ?: 0,
                    imageUrl = images?.optJSONObject(0)?.optString("url")
                        ?.takeIf { it.isNotBlank() },
                    ownerName = item.optJSONObject("owner")
                        ?.optString("display_name")?.takeIf { it.isNotBlank() },
                )
            }
            // Follow Spotify's absolute next-page URL, rebased to a
            // relative path so [get] keeps the same host handling.
            url = json.optString("next").takeIf { it.isNotBlank() }
                ?.removePrefix(API_BASE)
        }
        return out
    }

    /**
     * GET /v1/playlists/{id}/tracks — the playlist's tracks, paged.
     * Local files (is_local) and null track entries are skipped:
     * they cannot be resolved on YouTube Music.
     */
    fun getPlaylistTracks(
        accessToken: String,
        playlistId: String,
    ): List<SpotifyTrack> {
        val out = mutableListOf<SpotifyTrack>()
        var url: String? =
            "/playlists/$playlistId/tracks?limit=$PAGE_LIMIT" +
                "&fields=items(track(id,name,artists(name),album(name,images),duration_ms,is_local)),next"
        while (url != null) {
            val json = get(url, accessToken) ?: break
            val items = json.optJSONArray("items") ?: break
            for (i in 0 until items.length()) {
                val track = items.optJSONObject(i)?.optJSONObject("track") ?: continue
                if (items.optJSONObject(i).optBoolean("is_local", false)) continue
                parseSpotifyTrack(track)?.let { out += it }
            }
            url = json.optString("next").takeIf { it.isNotBlank() }
                ?.removePrefix(API_BASE)
        }
        return out
    }

    /** GET /v1/me/top/tracks — the user's top tracks, medium term. */
    fun getTopTracks(accessToken: String): List<SpotifyTrack> {
        val json = get(
            "/me/top/tracks?limit=$PAGE_LIMIT&time_range=medium_term",
            accessToken,
        ) ?: return emptyList()
        val items = json.optJSONArray("items") ?: return emptyList()
        val out = mutableListOf<SpotifyTrack>()
        for (i in 0 until items.length()) {
            parseSpotifyTrack(items.optJSONObject(i) ?: continue)?.let { out += it }
        }
        return out
    }

    private fun parseSpotifyTrack(track: JSONObject): SpotifyTrack? {
        val id = track.optString("id").takeIf { it.isNotBlank() } ?: return null
        val name = track.optString("name").takeIf { it.isNotBlank() } ?: return null
        val artistsArray = track.optJSONArray("artists")
        val artists = buildList {
            if (artistsArray != null) {
                for (i in 0 until artistsArray.length()) {
                    artistsArray.optJSONObject(i)?.optString("name")
                        ?.takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
        }.joinToString(", ")
        if (artists.isBlank()) return null
        val album = track.optJSONObject("album")
        val images = album?.optJSONArray("images")
        return SpotifyTrack(
            id = id,
            name = name,
            artists = artists,
            album = album?.optString("name")?.takeIf { it.isNotBlank() },
            durationMs = track.optLong("duration_ms", 0L),
            imageUrl = images?.optJSONObject(0)?.optString("url")
                ?.takeIf { it.isNotBlank() },
        )
    }
}

package com.mozammil.verieon.domain.backup

import com.mozammil.verieon.BuildConfig
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.data.repository.MusicRepository
import kotlinx.coroutines.flow.first
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * Import from Spotify (Echo #279, fix/privacy-backup).
 *
 * REA — Echo imports Spotify playlists/tracks/albums/artists after
 * a Spotify login. Verieon's version is its own code in the same
 * shape, split across two branches by design:
 *
 * - The CONNECT flow (OAuth sign-in, token storage) belongs to the
 *   Integrations hub (fix/integrations-hub): the user connects
 *   Spotify once in Settings → Account → Spotify, with their own
 *   client ID. This branch only READS the tokens that flow stores
 *   (same DataStore keys, so the two merge cleanly) and refreshes
 *   an expired access token with the stored refresh token.
 * - THIS file is the IMPORT side: a Spotify playlist link →
 *   Spotify Web API reads → resolve each track on YouTube Music →
 *   save as a Verieon playlist.
 *
 * Two honest states, never a fake import:
 * - No Spotify account connected → the UI says so and offers the
 *   Spotify export-file import instead ([PlaylistFileImport]),
 *   which needs no account at all.
 * - Connected → the link imports for real. A private playlist the
 *   account cannot see fails with Spotify's own error, shown as-is.
 *
 * Only reads: nothing is written to the Spotify account and nothing
 * is streamed from Spotify — playback stays on YouTube Music.
 */
object SpotifyImport {

    private const val API_BASE = "https://api.spotify.com/v1"
    private const val TOKEN_URL = "https://accounts.spotify.com/api/token"
    private const val PAGE_LIMIT = 50

    /** A Spotify playlist link → its playlist ID, or null. */
    fun extractPlaylistId(text: String): String? {
        val trimmed = text.trim()
        Regex("open\\.spotify\\.com/playlist/([A-Za-z0-9]+)").find(trimmed)
            ?.groupValues?.get(1)?.let { return it }
        Regex("spotify:playlist:([A-Za-z0-9]+)").find(trimmed)
            ?.groupValues?.get(1)?.let { return it }
        return null
    }

    fun isSpotifyLink(text: String): Boolean {
        val lower = text.lowercase()
        return "spotify.com" in lower || text.trim().startsWith("spotify:")
    }

    /** Outcome of a link import, in plain words for the result line. */
    sealed interface Result {
        data class Imported(val report: PlaylistFileImport.ImportReport) : Result
        data class Failed(val message: String) : Result
    }

    /**
     * Import a Spotify playlist link. Reads the stored Spotify
     * tokens from [PreferencesStore]; refreshes the access token
     * when it has expired (PKCE public client — no secret); fetches
     * the playlist's tracks from the Spotify Web API; resolves each
     * one on YouTube Music; saves the resolved songs as a Verieon
     * playlist. Returns [Result.Failed] with the honest reason when
     * any step cannot run — including "not connected".
     */
    suspend fun importPlaylistLink(
        link: String,
        okHttp: OkHttpClient,
        preferencesStore: PreferencesStore,
        musicRepository: MusicRepository,
        libraryRepository: LibraryRepository,
    ): Result {
        val playlistId = extractPlaylistId(link)
            ?: return Result.Failed(
                "That is not a Spotify playlist link — open the " +
                    "playlist in Spotify, tap Share → Copy link, and " +
                    "paste it here.",
            )
        val accessToken = validAccessToken(okHttp, preferencesStore)
            ?: return Result.Failed(
                "Spotify is not connected yet. Connect it in " +
                    "Settings → Account → Spotify, or import a " +
                    "Spotify export file instead — that needs no account.",
            )
        val name = fetchPlaylistName(okHttp, accessToken, playlistId)
            ?: return Result.Failed(
                "Spotify could not open that playlist — it may be " +
                    "private, deleted, or the sign-in may have expired.",
            )
        val songs = fetchPlaylistSongs(okHttp, accessToken, playlistId)
        if (songs.isEmpty()) {
            return Result.Failed(
                "Spotify returned no tracks for “$name” — the playlist " +
                    "may be empty.",
            )
        }
        val report = PlaylistFileImport.importParsedPlaylist(
            PlaylistFileImport.ParsedPlaylist(name, songs),
            musicRepository,
            libraryRepository,
        )
        return Result.Imported(report)
    }

    /**
     * A usable access token: the stored one when it has not expired,
     * else a fresh one from the stored refresh token. Null when
     * Spotify was never connected, or the refresh fails (the user
     * must reconnect — the UI says so).
     */
    suspend fun validAccessToken(
        okHttp: OkHttpClient,
        preferencesStore: PreferencesStore,
    ): String? {
        val stored = preferencesStore.spotifyAccessToken.first()
        val expiry = preferencesStore.spotifyTokenExpiry.first()
        if (!stored.isNullOrBlank() && System.currentTimeMillis() < expiry - 60_000L) {
            return stored
        }
        val refreshToken = preferencesStore.spotifyRefreshToken.first()
            ?: return null
        // Same source as AccountRepository: Verieon's own app ID
        // baked into the build when present, else the saved one.
        val clientId = BuildConfig.SPOTIFY_CLIENT_ID
            .takeIf { it.isNotBlank() }
            ?: preferencesStore.spotifyClientId.first()
        if (clientId.isBlank()) return null
        val refreshed = refreshAccessToken(okHttp, clientId, refreshToken) ?: return null
        preferencesStore.setSpotifyAccessToken(
            refreshed.first,
            refreshed.second,
        )
        return refreshed.first
    }

    /** POST /api/token with grant_type=refresh_token. */
    fun refreshAccessToken(
        okHttp: OkHttpClient,
        clientId: String,
        refreshToken: String,
    ): Pair<String, Long>? = runCatching {
        val body = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("refresh_token", refreshToken)
            .add("client_id", clientId)
            .build()
        val request = Request.Builder().url(TOKEN_URL).post(body).build()
        okHttp.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val json = JSONObject(response.body?.string().orEmpty())
            val token = json.optString("access_token").takeIf { it.isNotBlank() } ?: return null
            token to json.optLong("expires_in", 3600L)
        }
    }.getOrNull()

    /** GET /v1/playlists/{id} → the playlist name, or null. */
    fun fetchPlaylistName(
        okHttp: OkHttpClient,
        accessToken: String,
        playlistId: String,
    ): String? {
        val json = get(okHttp, accessToken, "/playlists/$playlistId?fields=name") ?: return null
        return json.optString("name").takeIf { it.isNotBlank() }
    }

    /** GET /v1/playlists/{id}/tracks, paged → the track list. */
    fun fetchPlaylistSongs(
        okHttp: OkHttpClient,
        accessToken: String,
        playlistId: String,
    ): List<PlaylistFileImport.ImportedSong> {
        val out = mutableListOf<PlaylistFileImport.ImportedSong>()
        var url: String? =
            "/playlists/$playlistId/tracks?limit=$PAGE_LIMIT" +
                "&fields=items(track(id,name,artists(name),album(name),is_local)),next"
        while (url != null) {
            val json = get(okHttp, accessToken, url) ?: break
            val items = json.optJSONArray("items") ?: break
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val track = item.optJSONObject("track") ?: continue
                if (item.optBoolean("is_local", false)) continue
                val name = track.optString("name").takeIf { it.isNotBlank() } ?: continue
                val artists = track.optJSONArray("artists")?.let { arr ->
                    (0 until arr.length()).mapNotNull { idx ->
                        arr.optJSONObject(idx)?.optString("name")?.takeIf { it.isNotBlank() }
                    }.joinToString(", ")
                }.orEmpty()
                out += PlaylistFileImport.ImportedSong(
                    title = name,
                    artist = artists,
                    album = track.optJSONObject("album")?.optString("name")
                        ?.takeIf { it.isNotBlank() },
                )
            }
            url = json.optString("next").takeIf { it.isNotBlank() }
                ?.removePrefix(API_BASE)
        }
        return out
    }

    private fun get(
        okHttp: OkHttpClient,
        accessToken: String,
        path: String,
    ): JSONObject? = runCatching {
        val request = Request.Builder()
            .url("$API_BASE$path")
            .header("Authorization", "Bearer $accessToken")
            .build()
        okHttp.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            JSONObject(response.body?.string().orEmpty())
        }
    }.getOrNull()
}

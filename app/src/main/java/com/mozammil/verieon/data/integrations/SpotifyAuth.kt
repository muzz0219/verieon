package com.mozammil.verieon.data.integrations

import android.util.Base64
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Spotify connect (Integrations hub, 1 Dec 2026).
 *
 * REA — Echo's Spotify integration (echo-features-ui.md §9.2 item 11
 * + §9.15): "Connect Spotify for recommendations". Echo authorises
 * the user against Spotify's OAuth and reads their top tracks /
 * playlists to seed recommendations; the client ID comes from
 * Echo's own developer app. Verieon does the same flow in its own
 * code, and the same way: the client ID comes from Verieon's own
 * developer app, baked into the build (BuildConfig
 * SPOTIFY_CLIENT_ID, from the CI secret). When a build has none,
 * the hub falls back to a user-supplied ID (the old one-time
 * setup in Settings → Connected services → Spotify). There is
 * deliberately NO hardcoded client ID and NO client secret
 * anywhere in the app — Spotify's PKCE flow for public/native
 * clients needs no secret.
 *
 * Flow: [buildAuthUrl] → the user signs in on Spotify's own page
 * (in-app WebView) → Spotify redirects to `verieon://spotify-callback`
 * with a code → [SpotifyAuthService.exchangeCode] swaps it for
 * tokens → [SpotifyClient] reads profile / playlists / top tracks.
 * Access tokens live ~1 hour; the refresh token renews them
 * silently ([SpotifyAuthService.refreshAccessToken]).
 */

/** Spotify's OAuth endpoints (public, documented). */
object SpotifyAuth {
    const val AUTHORIZE_URL = "https://accounts.spotify.com/authorize"
    const val TOKEN_URL = "https://accounts.spotify.com/api/token"

    /** The redirect URI this app claims (see the manifest intent-filter). */
    const val REDIRECT_URI = "verieon://spotify-callback"

    /**
     * Scopes — the minimum for what the hub does: read the account
     * (name/avatar), read top tracks (recommendations) and read
     * playlists + their tracks (import). Nothing is written to the
     * Spotify account and nothing is streamed from Spotify.
     */
    const val SCOPES =
        "user-read-private user-read-email user-top-read " +
            "playlist-read-private playlist-read-collaborative"

    private val VERIFIER_CHARS =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"

    /**
     * PKCE code verifier (RFC 7636 §4.1): 64 random chars from the
     * unreserved set. Generated fresh for every connect attempt.
     */
    fun generateCodeVerifier(random: SecureRandom = SecureRandom()): String {
        val chars = CharArray(64) {
            VERIFIER_CHARS[random.nextInt(VERIFIER_CHARS.length)]
        }
        return String(chars)
    }

    /** 16 random hex chars — the OAuth `state` (CSRF protection). */
    fun generateState(random: SecureRandom = SecureRandom()): String {
        val bytes = ByteArray(8)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /**
     * PKCE S256 challenge (RFC 7636 §4.2): base64url(SHA-256(verifier)),
     * no padding. The RFC 7636 Appendix B test vector is covered by
     * unit tests: verifier
     * `dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk` →
     * `E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM`.
     */
    fun codeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(
            digest,
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP,
        )
    }

    /** The Spotify authorisation URL to open for the user. */
    fun buildAuthUrl(clientId: String, state: String, codeChallenge: String): String =
        "$AUTHORIZE_URL?response_type=code" +
            "&client_id=${clientId.urlEncode()}" +
            "&scope=${SCOPES.urlEncode()}" +
            "&redirect_uri=${REDIRECT_URI.urlEncode()}" +
            "&state=${state.urlEncode()}" +
            "&code_challenge=${codeChallenge.urlEncode()}" +
            "&code_challenge_method=S256"

    private fun String.urlEncode(): String =
        java.net.URLEncoder.encode(this, "UTF-8")
}

/** Tokens from Spotify's /api/token endpoint. */
data class SpotifyTokens(
    val accessToken: String,
    val refreshToken: String?,
    /** Seconds until the access token expires (usually 3600). */
    val expiresInSeconds: Long,
)

/** Parses a /api/token JSON body. Null on any malformed response. */
fun parseSpotifyTokens(json: JSONObject): SpotifyTokens? {
    val access = json.optString("access_token").takeIf { it.isNotBlank() }
        ?: return null
    return SpotifyTokens(
        accessToken = access,
        refreshToken = json.optString("refresh_token").takeIf { it.isNotBlank() },
        expiresInSeconds = json.optLong("expires_in", 3600L).coerceAtLeast(60L),
    )
}

/**
 * Token exchange + refresh (the network half of the PKCE flow).
 * All failures return null — the caller shows the honest error.
 * Nothing here logs tokens.
 */
@Singleton
class SpotifyAuthService @Inject constructor(
    private val okHttp: OkHttpClient,
) {
    /**
     * Swaps an authorisation code for tokens. The code verifier
     * proves the app started this flow — no client secret needed.
     */
    fun exchangeCode(
        clientId: String,
        code: String,
        codeVerifier: String,
    ): SpotifyTokens? = runCatching {
        val body = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("redirect_uri", SpotifyAuth.REDIRECT_URI)
            .add("client_id", clientId)
            .add("code_verifier", codeVerifier)
            .build()
        val request = Request.Builder()
            .url(SpotifyAuth.TOKEN_URL)
            .post(body)
            .header("Content-Type", "application/x-www-form-urlencoded")
            .build()
        okHttp.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val text = response.body?.string() ?: return null
            parseSpotifyTokens(JSONObject(text))
        }
    }.getOrNull()

    /** Renews an expired access token with the stored refresh token. */
    fun refreshAccessToken(
        clientId: String,
        refreshToken: String,
    ): SpotifyTokens? = runCatching {
        val body = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("refresh_token", refreshToken)
            .add("client_id", clientId)
            .build()
        val request = Request.Builder()
            .url(SpotifyAuth.TOKEN_URL)
            .post(body)
            .header("Content-Type", "application/x-www-form-urlencoded")
            .build()
        okHttp.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val text = response.body?.string() ?: return null
            parseSpotifyTokens(JSONObject(text))
        }
    }.getOrNull()
}

package com.mozammil.verieon.data.account

import android.net.Uri
import com.mozammil.verieon.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Google sign-in via OAuth 2.0 + PKCE (fix/account-system).
 *
 * Own implementation of the standard installed-app flow, no Google
 * SDK: the app opens the Google consent page in the browser, Google
 * redirects to `com.mozammil.verieon:/oauth2redirect?code=…`, the
 * activity hands the redirect to [AccountRepository], and the code
 * is exchanged for tokens with a direct HTTPS call.
 *
 * The OAuth client ID is NOT in the repo and must never be invented:
 * it comes from BuildConfig (gradle property
 * `verieonGoogleOAuthClientId` or env `VERIEON_GOOGLE_OAUTH_CLIENT_ID`,
 * empty by default). With no client ID the Account screen shows the
 * exact setup steps instead of a sign-in button that cannot work.
 *
 * Setup the user must do himself (also shown in the app):
 * 1. Google Cloud Console → create a project → OAuth consent screen
 *    (External, app name Verieon).
 * 2. Credentials → Create OAuth client ID → Application type:
 *    Android → package name `com.mozammil.verieon` → SHA-1 of the
 *    signing certificate (the SHA-256 of the release key is
 *    0765ec7f…; the SHA-1 is printed by `apksigner verify
 *    --print-certs` on any Verieon APK).
 * 3. Copy the client ID into `gradle.properties` as
 *    `verieonGoogleOAuthClientId=<the id>` and rebuild.
 *
 * Scope: `openid email profile` (who the user is) plus
 * `https://www.googleapis.com/auth/youtube` (the scope ytmusicapi's
 * OAuth login uses so the token authenticates InnerTube requests as
 * that Google account).
 */
object GoogleOAuth {

    /** The redirect Google sends the code to; registered in the manifest. */
    const val REDIRECT_URI = "com.mozammil.verieon:/oauth2redirect"

    private const val AUTH_URL = "https://accounts.google.com/o/oauth2/v2/auth"
    private const val TOKEN_URL = "https://oauth2.googleapis.com/token"
    private const val USERINFO_URL = "https://openidconnect.googleapis.com/v1/userinfo"
    private const val SCOPE =
        "openid email profile https://www.googleapis.com/auth/youtube"

    /** True when a real client ID was baked into this build. */
    val isConfigured: Boolean get() = BuildConfig.GOOGLE_OAUTH_CLIENT_ID.isNotBlank()

    /** One PKCE challenge pair. The verifier never leaves the device except in the token exchange. */
    data class Pkce(val verifier: String, val challenge: String, val state: String)

    fun newPkce(): Pkce {
        val random = SecureRandom()
        fun randomString(bytes: Int): String {
            val buf = ByteArray(bytes)
            random.nextBytes(buf)
            return Base64.getUrlEncoder().withoutPadding().encodeToString(buf)
        }
        val verifier = randomString(48)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(verifier.toByteArray(Charsets.US_ASCII))
        val challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
        return Pkce(verifier, challenge, randomString(16))
    }

    /** The browser URL that starts Google sign-in for [pkce]. */
    fun authUrl(pkce: Pkce): String =
        Uri.parse(AUTH_URL).buildUpon()
            .appendQueryParameter("client_id", BuildConfig.GOOGLE_OAUTH_CLIENT_ID)
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", SCOPE)
            .appendQueryParameter("code_challenge", pkce.challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("state", pkce.state)
            .appendQueryParameter("access_type", "offline")
            .appendQueryParameter("prompt", "consent")
            .build().toString()

    /** Tokens returned by the token endpoint. Never logged. */
    data class Tokens(
        val accessToken: String,
        val refreshToken: String,
        val expiresInSeconds: Long,
    )

    /** Exchange an authorization [code] for tokens (PKCE verifier required). */
    suspend fun exchangeCode(
        okHttp: OkHttpClient,
        code: String,
        verifier: String,
    ): Tokens = withContext(Dispatchers.IO) {
        val body = FormBody.Builder()
            .add("client_id", BuildConfig.GOOGLE_OAUTH_CLIENT_ID)
            .add("code", code)
            .add("code_verifier", verifier)
            .add("redirect_uri", REDIRECT_URI)
            .add("grant_type", "authorization_code")
            .build()
        postToken(okHttp, body)
    }

    /** Refresh an expired access token with a stored refresh token. */
    suspend fun refreshAccessToken(
        okHttp: OkHttpClient,
        refreshToken: String,
    ): Tokens = withContext(Dispatchers.IO) {
        val body = FormBody.Builder()
            .add("client_id", BuildConfig.GOOGLE_OAUTH_CLIENT_ID)
            .add("refresh_token", refreshToken)
            .add("grant_type", "refresh_token")
            .build()
        postToken(okHttp, body)
    }

    private fun postToken(okHttp: OkHttpClient, body: FormBody): Tokens {
        val request = Request.Builder()
            .url(TOKEN_URL)
            .post(body)
            .build()
        okHttp.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("Google token exchange failed: HTTP ${response.code}")
            }
            val json = JSONObject(text)
            val access = json.optString("access_token")
            if (access.isBlank()) throw IOException("Google returned no access token")
            return Tokens(
                accessToken = access,
                // Refresh grants do not always return a new refresh
                // token; the caller keeps the old one when empty.
                refreshToken = json.optString("refresh_token"),
                expiresInSeconds = json.optLong("expires_in", 3600L),
            )
        }
    }

    /** Who the access token belongs to (name / email / avatar). */
    data class UserInfo(val name: String, val email: String, val avatarUrl: String)

    suspend fun fetchUserInfo(okHttp: OkHttpClient, accessToken: String): UserInfo =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(USERINFO_URL)
                .header("Authorization", "Bearer $accessToken")
                .build()
            okHttp.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IOException("Google userinfo failed: HTTP ${response.code}")
                }
                val json = JSONObject(text)
                UserInfo(
                    name = json.optString("name"),
                    email = json.optString("email"),
                    avatarUrl = json.optString("picture"),
                )
            }
        }

    /**
     * A minimal InnerTube /browse body (WEB_REMIX context) used only
     * to check whether a Google access token authenticates — kept
     * here so [AccountRepository] owns the whole Google flow.
     * Returns true when YouTube answers 200 to the Bearer token.
     */
    suspend fun tokenAuthenticates(okHttp: OkHttpClient, accessToken: String): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = JSONObject().apply {
                    put(
                        "context",
                        JSONObject().put(
                            "client",
                            JSONObject().apply {
                                put("clientName", "WEB_REMIX")
                                put("clientVersion", "1.20250101.00.00")
                                put("hl", "en")
                                put("gl", "US")
                            },
                        ),
                    )
                    put("browseId", "FEmusic_home")
                }
                val request = Request.Builder()
                    .url(
                        "https://music.youtube.com/youtubei/v1/browse" +
                            "?key=AIzaSyC9XL3ZjWddXya6zsFyCO1u3U3B-cw1i&prettyPrint=false",
                    )
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer $accessToken")
                    .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                okHttp.newCall(request).execute().use { it.isSuccessful }
            }.getOrDefault(false)
        }
}

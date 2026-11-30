package com.mozammil.verieon.domain.backup

import com.mozammil.verieon.data.local.PreferencesStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Google Drive backup & restore (Echo #283, fix/privacy-backup).
 *
 * REA — Echo's Drive backup is a settings screen + ViewModel that
 * signs into Google and stores the backup in Drive. Verieon's
 * version is its own code in the same shape, with one honest
 * difference: Verieon ships NO Google OAuth client of its own, so
 * the client ID is supplied by the user (a one-time setup in Google
 * Cloud Console — the exact steps are shown on the Drive screen).
 * The flow is the standard OAuth 2.0 authorization-code flow with
 * PKCE (RFC 7636) for installed apps: no client secret anywhere in
 * the app, and the sign-in happens on Google's own page in the
 * user's browser (Google blocks sign-in inside an app WebView).
 *
 * Scope is `drive.appdata` only: the backup lives in the app's
 * private Drive folder (appDataFolder), invisible in the user's
 * Drive and unreadable by any other app. No broad Drive access is
 * ever requested.
 *
 * Two honest states, never a fake backup:
 * - No client ID entered → the screen shows the setup steps and
 *   the sign-in button stays off, with the reason.
 * - Signed in → "Back up now" uploads the real backup JSON and
 *   reports the file name + size; "Restore latest" downloads the
 *   newest backup and restores it through [LibraryBackup]. A failed
 *   upload/download is reported with the reason — "backup complete"
 *   only ever follows a successful HTTP 200.
 */
object DriveAuth {
    const val AUTHORIZE_URL = "https://accounts.google.com/o/oauth2/v2/auth"
    const val TOKEN_URL = "https://oauth2.googleapis.com/token"
    const val REDIRECT_URI = "verieon://drive-callback"
    const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"

    /** The redirect this app claims (see the manifest intent-filter). */
    private val VERIFIER_CHARS =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"

    /** PKCE code verifier (RFC 7636 §4.1): 64 random chars. */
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
     * unit tests: verifier `dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk`
     * → `E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM`.
     */
    fun codeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    /** The Google sign-in URL to open in the user's browser. */
    fun buildAuthUrl(clientId: String, state: String, codeVerifier: String): String {
        val params = listOf(
            "client_id" to clientId,
            "redirect_uri" to REDIRECT_URI,
            "response_type" to "code",
            "scope" to SCOPE,
            "code_challenge" to codeChallenge(codeVerifier),
            "code_challenge_method" to "S256",
            "access_type" to "offline",
            "prompt" to "consent",
            "state" to state,
        ).joinToString("&") { (k, v) ->
            "$k=${URLEncoder.encode(v, "UTF-8")}"
        }
        return "$AUTHORIZE_URL?$params"
    }

    /** Swap an authorization code for tokens (POST /token). */
    fun exchangeCode(
        okHttp: OkHttpClient,
        clientId: String,
        code: String,
        codeVerifier: String,
    ): DriveTokens? = runCatching {
        val body = okhttp3.FormBody.Builder()
            .add("client_id", clientId)
            .add("code", code)
            .add("code_verifier", codeVerifier)
            .add("grant_type", "authorization_code")
            .add("redirect_uri", REDIRECT_URI)
            .build()
        val request = Request.Builder().url(TOKEN_URL).post(body).build()
        okHttp.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val json = JSONObject(response.body?.string().orEmpty())
            val access = json.optString("access_token").takeIf { it.isNotBlank() } ?: return null
            DriveTokens(
                accessToken = access,
                refreshToken = json.optString("refresh_token").takeIf { it.isNotBlank() },
                expiresInSeconds = json.optLong("expires_in", 3600L),
            )
        }
    }.getOrNull()

    /** Swap a refresh token for a fresh access token. */
    fun refreshAccessToken(
        okHttp: OkHttpClient,
        clientId: String,
        refreshToken: String,
    ): DriveTokens? = runCatching {
        val body = okhttp3.FormBody.Builder()
            .add("client_id", clientId)
            .add("refresh_token", refreshToken)
            .add("grant_type", "refresh_token")
            .build()
        val request = Request.Builder().url(TOKEN_URL).post(body).build()
        okHttp.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val json = JSONObject(response.body?.string().orEmpty())
            val access = json.optString("access_token").takeIf { it.isNotBlank() } ?: return null
            DriveTokens(
                accessToken = access,
                refreshToken = null,
                expiresInSeconds = json.optLong("expires_in", 3600L),
            )
        }
    }.getOrNull()
}

/** Tokens from Google's /token endpoint (no account data yet). */
data class DriveTokens(
    val accessToken: String,
    val refreshToken: String?,
    val expiresInSeconds: Long,
)

/**
 * The `verieon://drive-callback?code=…&state=…` landing. The
 * activity stashes it here; the Backup ViewModel (already composed
 * in Settings when the browser returns) picks it up and finishes
 * the exchange. A callback that arrives while Settings is closed
 * waits here until the user opens Backup & Restore.
 */
@Singleton
class DriveAuthCallbackStore @Inject constructor() {
    data class Callback(val code: String, val state: String)

    private val _pending = MutableStateFlow<Callback?>(null)
    val pending: StateFlow<Callback?> = _pending.asStateFlow()

    fun offer(code: String, state: String?) {
        if (code.isNotBlank()) _pending.value = Callback(code, state.orEmpty())
    }

    fun consume(): Callback? = _pending.value.also { _pending.value = null }
}

/** One backup file in the app's Drive folder. */
data class DriveBackupFile(
    val id: String,
    val name: String,
    val sizeBytes: Long,
    val createdTime: String,
)

/** Drive REST calls (appDataFolder only). All take an access token. */
object DriveClient {
    private const val API_BASE = "https://www.googleapis.com/drive/v3"
    private const val UPLOAD_BASE = "https://www.googleapis.com/upload/drive/v3"

    /** GET /userinfo — the signed-in account's email (for display). */
    fun fetchAccountEmail(okHttp: OkHttpClient, accessToken: String): String? = runCatching {
        val request = Request.Builder()
            .url("https://www.googleapis.com/oauth2/v2/userinfo")
            .header("Authorization", "Bearer $accessToken")
            .build()
        okHttp.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            JSONObject(response.body?.string().orEmpty())
                .optString("email").takeIf { it.isNotBlank() }
        }
    }.getOrNull()

    /** List verieon backups in appDataFolder, newest first. */
    fun listBackups(okHttp: OkHttpClient, accessToken: String): List<DriveBackupFile> {
        val url = "$API_BASE/files?q=" + URLEncoder.encode(
            "'appDataFolder' in parents and name contains 'verieon-backup' and trashed = false",
            "UTF-8",
        ) + "&orderBy=createdTime desc&fields=files(id,name,size,createdTime)&pageSize=10"
        val json = get(okHttp, accessToken, url) ?: return emptyList()
        val files = json.optJSONArray("files") ?: return emptyList()
        val out = mutableListOf<DriveBackupFile>()
        for (i in 0 until files.length()) {
            val f = files.optJSONObject(i) ?: continue
            val id = f.optString("id").takeIf { it.isNotBlank() } ?: continue
            out += DriveBackupFile(
                id = id,
                name = f.optString("name").takeIf { it.isNotBlank() } ?: "verieon-backup.json",
                sizeBytes = f.optLong("size", 0L),
                createdTime = f.optString("createdTime"),
            )
        }
        return out
    }

    /**
     * Upload a backup (multipart upload: metadata + file content).
     * Returns the created file's name on success, null on failure.
     * An older backup with the same name is left alone — Drive
     * keeps both, and restore always takes the newest.
     */
    fun uploadBackup(
        okHttp: OkHttpClient,
        accessToken: String,
        fileName: String,
        jsonText: String,
    ): String? = runCatching {
        val metadata = JSONObject()
            .put("name", fileName)
            .put("parents", org.json.JSONArray().put("appDataFolder"))
            .put("mimeType", "application/json")
            .toString()
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "metadata",
                null,
                metadata.toRequestBody("application/json".toMediaType()),
            )
            .addFormDataPart(
                "file",
                fileName,
                jsonText.toRequestBody("application/json".toMediaType()),
            )
            .build()
        val request = Request.Builder()
            .url("$UPLOAD_BASE/files?uploadType=multipart")
            .header("Authorization", "Bearer $accessToken")
            .post(body)
            .build()
        okHttp.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            JSONObject(response.body?.string().orEmpty())
                .optString("name").takeIf { it.isNotBlank() }
        }
    }.getOrNull()

    /** Download a backup file's content, or null on failure. */
    fun downloadBackup(
        okHttp: OkHttpClient,
        accessToken: String,
        fileId: String,
    ): String? = runCatching {
        val request = Request.Builder()
            .url("$API_BASE/files/$fileId?alt=media")
            .header("Authorization", "Bearer $accessToken")
            .build()
        okHttp.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            response.body?.string()
        }
    }.getOrNull()

    private fun get(okHttp: OkHttpClient, accessToken: String, url: String): JSONObject? =
        runCatching {
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .build()
            okHttp.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                JSONObject(response.body?.string().orEmpty())
            }
        }.getOrNull()
}

/** A usable Drive access token, refreshing when expired. */
suspend fun validDriveAccessToken(
    okHttp: OkHttpClient,
    preferencesStore: PreferencesStore,
): String? {
    val stored = preferencesStore.driveAccessToken.first()
    val expiry = preferencesStore.driveTokenExpiry.first()
    if (!stored.isNullOrBlank() && System.currentTimeMillis() < expiry - 60_000L) {
        return stored
    }
    val refreshToken = preferencesStore.driveRefreshToken.first() ?: return null
    val clientId = preferencesStore.driveClientId.first()
    if (clientId.isBlank()) return null
    val refreshed = DriveAuth.refreshAccessToken(okHttp, clientId, refreshToken) ?: return null
    preferencesStore.setDriveAccessToken(refreshed.accessToken, refreshed.expiresInSeconds)
    return refreshed.accessToken
}

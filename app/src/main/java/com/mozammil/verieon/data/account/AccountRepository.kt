package com.mozammil.verieon.data.account

import android.net.Uri
import android.util.Log
import com.mozammil.verieon.data.innertube.InnerTubeParsers
import com.mozammil.verieon.data.local.AppDatabase
import com.mozammil.verieon.data.local.PreferencesStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What [InnerTubeClient] asks for before an authenticated request:
 * the headers that prove the active account, or empty when signed
 * out / when use-login-for-browse is off. Implemented by
 * [AccountRepository]; the client never touches tokens itself.
 */
interface AccountAuthHeaders {
    /** Headers for one authenticated InnerTube call (Cookie / Authorization). Never contains a logged value. */
    suspend fun authHeaders(): Map<String, String>
}

/** One-shot result of a Google sign-in attempt, for the Account screen. */
sealed class GoogleAuthResult {
    data class Success(val displayName: String) : GoogleAuthResult()
    data class Failed(val message: String) : GoogleAuthResult()
    object Cancelled : GoogleAuthResult()
}

/** Outcome of an advanced (token) sign-in attempt. */
sealed class TokenSignInResult {
    data class SignedIn(val account: Account) : TokenSignInResult()
    data class Invalid(val message: String) : TokenSignInResult()
}

/**
 * Single source of truth for accounts (fix/account-system).
 *
 * Own code throughout. Token validation and the library-playlist
 * fetch use this class's own small OkHttp calls (not
 * [com.mozammil.verieon.data.innertube.InnerTubeClient]) so there
 * is no dependency cycle: the client consumes [AccountAuthHeaders],
 * this class never consumes the client.
 *
 * Authenticated requests (only when the active account exists AND
 * "Use login for browse" is on):
 * - TOKEN account → `Cookie: <pasted cookie>` +
 *   `Authorization: SAPISIDHASH <ts>_<sha1>` ([SapisidHash]).
 * - GOOGLE account → `Authorization: Bearer <access token>`,
 *   refreshed first when expired.
 * /player is NEVER authenticated here — the playback chain is
 * untouched; login only changes browse/search.
 */
@Singleton
class AccountRepository @Inject constructor(
    private val okHttp: OkHttpClient,
    private val store: AccountStore,
    private val preferencesStore: PreferencesStore,
    private val database: AppDatabase,
) : AccountAuthHeaders {

    companion object {
        private const val TAG = "VerieonAccount"
        // Public InnerTube WEB_REMIX client key (same value as
        // InnerTubeClient, shipped in YouTube's own web pages) —
        // not a private/quota secret; user tokens never go here.
        private const val API_KEY = "AIzaSyC9XL3ZjWddXya6zsFyCO1u3U3B-cw1i"
        private const val BROWSE_URL =
            "https://music.youtube.com/youtubei/v1/browse?key=$API_KEY&prettyPrint=false"
        private val JSON = "application/json; charset=utf-8".toMediaType()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _state = MutableStateFlow(
        AccountState(storageEncrypted = store.storageEncrypted),
    )
    val state: StateFlow<AccountState> = _state.asStateFlow()

    private val _googleAuthResult = MutableSharedFlow<GoogleAuthResult>(
        replay = 0, extraBufferCapacity = 1,
    )
    val googleAuthResult: SharedFlow<GoogleAuthResult> = _googleAuthResult.asSharedFlow()

    /** The PKCE pair + state of the Google flow currently in the browser, if any. */
    @Volatile
    private var pendingPkce: GoogleOAuth.Pkce? = null

    /** Last library-playlist fetch (account playlists, for the selection UI). */
    private val _libraryPlaylists = MutableStateFlow<List<YtmPlaylist>>(emptyList())
    val libraryPlaylists: StateFlow<List<YtmPlaylist>> = _libraryPlaylists.asStateFlow()

    private val _libraryPlaylistsError = MutableStateFlow<String?>(null)
    val libraryPlaylistsError: StateFlow<String?> = _libraryPlaylistsError.asStateFlow()

    init {
        scope.launch {
            combine(
                store.accountsFlow,
                store.activeIdFlow,
                preferencesStore.useLoginForBrowse,
                preferencesStore.selectedYtmPlaylists,
            ) { accounts, activeId, useLogin, selected ->
                AccountState(
                    accounts = accounts,
                    activeAccountId = activeId,
                    useLoginForBrowse = useLogin,
                    selectedPlaylistIds = selected,
                    storageEncrypted = store.storageEncrypted,
                )
            }.collect { _state.value = it }
        }
    }

    // ------------------------------------------------------------------
    // Headers for InnerTube (consumed by InnerTubeClient)
    // ------------------------------------------------------------------

    override suspend fun authHeaders(): Map<String, String> {
        val current = _state.value
        if (!current.useLoginForBrowse) return emptyMap()
        val account = current.activeAccount ?: return emptyMap()
        return when (account.authMethod) {
            AuthMethod.TOKEN -> {
                val sapisid = account.cookieSapisid
                if (account.cookie.isBlank() || sapisid.isBlank()) return emptyMap()
                mapOf(
                    "Cookie" to account.cookie,
                    "Authorization" to SapisidHash.headerValue(sapisid),
                )
            }
            AuthMethod.GOOGLE -> {
                val fresh = ensureFreshGoogleToken(account) ?: return emptyMap()
                mapOf("Authorization" to "Bearer ${fresh.accessToken}")
            }
        }
    }

    /**
     * Refresh the Google access token when expired and persist the
     * new one. Returns the account with a usable token, or null when
     * there is no usable token (refresh failed — the user must sign
     * in again; the stored account is left alone so the UI can say
     * "session expired, sign in again" instead of silently dropping
     * the account).
     */
    private suspend fun ensureFreshGoogleToken(account: Account): Account? {
        if (account.accessToken.isBlank()) return null
        if (!account.googleTokenExpired) return account
        if (account.refreshToken.isBlank() || !GoogleOAuth.isConfigured) return null
        return runCatching {
            val tokens = GoogleOAuth.refreshAccessToken(okHttp, account.refreshToken)
            val updated = account.copy(
                accessToken = tokens.accessToken,
                refreshToken = tokens.refreshToken.ifBlank { account.refreshToken },
                accessTokenExpiresAtMs = System.currentTimeMillis() +
                    tokens.expiresInSeconds * 1000L,
            )
            updateAccount(updated)
            updated
        }.onFailure {
            Log.w(TAG, "Google token refresh failed", it)
        }.getOrNull()
    }

    // ------------------------------------------------------------------
    // Advanced (token) login — Echo §9.2 item #2
    // ------------------------------------------------------------------

    /**
     * Sign in with a pasted InnerTube cookie (from the browser's
     * devtools on music.youtube.com). The cookie is validated
     * against YouTube before it is stored: HTTP 200 + an account
     * marker in the response → VERIFIED; HTTP 200 without the
     * marker → stored as UNVERIFIED with that label; 401/403 or a
     * login-required response → rejected, nothing stored.
     */
    suspend fun signInWithToken(rawCookie: String): TokenSignInResult =
        withContext(Dispatchers.IO) {
            val cookie = rawCookie.trim()
            if (cookie.isBlank()) {
                return@withContext TokenSignInResult.Invalid(
                    "Paste the cookie from music.youtube.com first.",
                )
            }
            val cookies = SapisidHash.parseCookieHeader(cookie)
            val sapisid = SapisidHash.sapisidFromCookies(cookies)
            if (sapisid == null) {
                return@withContext TokenSignInResult.Invalid(
                    "That cookie has no SAPISID — copy the full Cookie " +
                        "header from music.youtube.com (while signed in " +
                        "there), not just one value.",
                )
            }
            if (!SapisidHash.looksLikeYtmCookie(cookies)) {
                return@withContext TokenSignInResult.Invalid(
                    "That cookie does not look like a signed-in " +
                        "YouTube Music session. Sign in on " +
                        "music.youtube.com in your browser first, then " +
                        "copy the full Cookie header.",
                )
            }
            val verifiedName: String?
            try {
                val body = browseBody("FEmusic_home", null)
                val responseText = postBrowse(body, mapOf(
                    "Cookie" to cookie,
                    "Authorization" to SapisidHash.headerValue(sapisid),
                ))
                when {
                    responseText.contains("\"accountName\"") ||
                        responseText.contains("LOGGED_IN") -> {
                        verifiedName = extractAccountName(responseText)
                    }
                    responseText.contains("LOGIN_REQUIRED") -> {
                        return@withContext TokenSignInResult.Invalid(
                            "YouTube says this session needs a login — " +
                                "the cookie is expired or signed out. " +
                                "Sign in on music.youtube.com again and " +
                                "copy a fresh cookie.",
                        )
                    }
                    else -> verifiedName = null
                }
            } catch (e: IOException) {
                val code = Regex("HTTP (\\d{3})").find(e.message.orEmpty())
                    ?.groupValues?.getOrNull(1)
                return@withContext TokenSignInResult.Invalid(
                    if (code == "401" || code == "403") {
                        "YouTube rejected this cookie (HTTP $code) — it " +
                            "is expired or signed out. Copy a fresh one."
                    } else {
                        "Could not reach YouTube to check the cookie " +
                            "(${e.message}). Check your connection and try again."
                    },
                )
            }
            val account = Account(
                id = UUID.randomUUID().toString(),
                displayName = verifiedName ?: "YouTube Music account",
                email = "",
                avatarUrl = "",
                authMethod = AuthMethod.TOKEN,
                status = if (verifiedName != null) {
                    AccountStatus.VERIFIED
                } else {
                    AccountStatus.UNVERIFIED
                },
                createdAtMs = System.currentTimeMillis(),
                cookie = cookie,
                cookieSapisid = sapisid,
                cookieVisitorData = cookies["VISITOR_INFO1_LIVE"].orEmpty(),
            )
            addAccount(account)
            TokenSignInResult.SignedIn(account)
        }

    /** Best-effort account name from a browse response, if YouTube echoed one. */
    private fun extractAccountName(responseText: String): String? {
        // "accountName":"Some Name" appears in the response when the
        // session is recognised; anything else is not a name.
        val match = Regex("\"accountName\"\\s*:\\s*\"([^\"]+)\"").find(responseText)
        return match?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
    }

    // ------------------------------------------------------------------
    // Google login — Echo §9.2 item #1
    // ------------------------------------------------------------------

    /** The browser URL that starts Google sign-in, or null when no OAuth client is configured. */
    fun startGoogleSignIn(): String? {
        if (!GoogleOAuth.isConfigured) return null
        val pkce = GoogleOAuth.newPkce()
        pendingPkce = pkce
        return GoogleOAuth.authUrl(pkce)
    }

    /**
     * Fire-and-forget wrapper for the activity: the redirect arrives
     * on the main thread and the exchange runs on the repository's
     * own scope. Non-redirect intents are ignored.
     */
    fun handleOAuthRedirectAsync(uri: Uri) {
        scope.launch { handleOAuthRedirect(uri) }
    }

    /**
     * Handle the OAuth redirect the activity received
     * (`com.mozammil.verieon:/oauth2redirect?code=…&state=…`).
     * Returns false when the URI is not our redirect (the activity
     * ignores it then). The code exchange + userinfo run here; the
     * result is published on [googleAuthResult].
     */
    suspend fun handleOAuthRedirect(uri: Uri): Boolean {
        if (uri.scheme != "com.mozammil.verieon") return false
        val pkce = pendingPkce
        pendingPkce = null
        val error = uri.getQueryParameter("error")
        if (error != null) {
            _googleAuthResult.emit(
                if (error == "access_denied") GoogleAuthResult.Cancelled
                else GoogleAuthResult.Failed("Google sign-in failed: $error"),
            )
            return true
        }
        val code = uri.getQueryParameter("code")
        val state = uri.getQueryParameter("state")
        if (code.isNullOrBlank() || pkce == null || state != pkce.state) {
            _googleAuthResult.emit(
                GoogleAuthResult.Failed(
                    "Google did not return a sign-in code. Try again.",
                ),
            )
            return true
        }
        withContext(Dispatchers.IO) {
            runCatching {
                val tokens = GoogleOAuth.exchangeCode(okHttp, code, pkce.verifier)
                val info = GoogleOAuth.fetchUserInfo(okHttp, tokens.accessToken)
                val account = Account(
                    id = UUID.randomUUID().toString(),
                    displayName = info.name.ifBlank { info.email.ifBlank { "Google account" } },
                    email = info.email,
                    avatarUrl = info.avatarUrl,
                    authMethod = AuthMethod.GOOGLE,
                    status = AccountStatus.VERIFIED,
                    createdAtMs = System.currentTimeMillis(),
                    accessToken = tokens.accessToken,
                    refreshToken = tokens.refreshToken,
                    accessTokenExpiresAtMs = System.currentTimeMillis() +
                        tokens.expiresInSeconds * 1000L,
                )
                addAccount(account)
                _googleAuthResult.emit(
                    GoogleAuthResult.Success(account.displayName),
                )
            }.onFailure { e ->
                Log.w(TAG, "Google sign-in failed", e)
                _googleAuthResult.emit(
                    GoogleAuthResult.Failed(
                        "Google sign-in failed (${e.message}). Try again.",
                    ),
                )
            }
        }
        return true
    }

    /** True when the user cancelled / the browser was closed mid-flow. */
    fun cancelPendingGoogleSignIn() {
        pendingPkce = null
    }

    // ------------------------------------------------------------------
    // Multi-account + logout — Echo §9.2 items #3–4
    // ------------------------------------------------------------------

    private fun addAccount(account: Account) {
        val accounts = store.readAccounts() + account
        store.saveAccounts(accounts)
        store.saveActiveId(account.id)
    }

    private fun updateAccount(updated: Account) {
        val accounts = store.readAccounts().map {
            if (it.id == updated.id) updated else it
        }
        store.saveAccounts(accounts)
    }

    /** Make [accountId] the active account (its login is the one browse uses). */
    fun switchAccount(accountId: String) {
        if (store.readAccounts().any { it.id == accountId }) {
            store.saveActiveId(accountId)
        }
    }

    /**
     * Log out of one account. [clearLocalData] mirrors Echo's second
     * logout variant: besides the tokens, the local library data
     * (liked songs, playlists, history, downloads records, lyrics
     * cache) is wiped from the database. Downloaded audio files
     * themselves stay on disk — only their records are removed.
     * The other accounts, if any, are untouched; the next account
     * becomes active, or none when it was the last.
     */
    suspend fun logout(accountId: String, clearLocalData: Boolean) {
        val remaining = store.readAccounts().filter { it.id != accountId }
        store.saveAccounts(remaining)
        val active = store.readActiveId()
        if (active == accountId) {
            store.saveActiveId(remaining.firstOrNull()?.id)
        }
        _libraryPlaylists.value = emptyList()
        if (clearLocalData) {
            withContext(Dispatchers.IO) {
                runCatching { database.clearAllTables() }
                    .onFailure { Log.w(TAG, "clearAllTables failed on logout", it) }
            }
        }
    }

    /** Log out of every account (tokens only — local data is kept). */
    fun logoutAll() {
        store.clearAll()
        _libraryPlaylists.value = emptyList()
    }

    // ------------------------------------------------------------------
    // Use-login-for-browse + selected playlists — Echo §9.2 #6–7
    // ------------------------------------------------------------------

    suspend fun setUseLoginForBrowse(enabled: Boolean) {
        preferencesStore.setUseLoginForBrowse(enabled)
    }

    suspend fun setSelectedPlaylists(ids: Set<String>) {
        preferencesStore.setSelectedYtmPlaylists(ids)
    }

    suspend fun setPlaylistSelected(browseId: String, selected: Boolean) {
        val current = preferencesStore.selectedYtmPlaylists.first().toMutableSet()
        if (selected) current.add(browseId) else current.remove(browseId)
        preferencesStore.setSelectedYtmPlaylists(current)
    }

    /**
     * The signed-in account's YouTube Music playlists, from
     * `FEmusic_library_corpus`. Empty + an error message when not
     * signed in, when the fetch fails, or when YouTube returns no
     * playlists. The caller shows the error honestly; nothing is
     * faked from local data.
     */
    suspend fun refreshLibraryPlaylists() {
        val account = _state.value.activeAccount
        if (account == null) {
            _libraryPlaylists.value = emptyList()
            _libraryPlaylistsError.value =
                "Sign in first — your YouTube Music playlists need an account."
            return
        }
        withContext(Dispatchers.IO) {
            runCatching {
                val headers = authHeaders()
                val body = browseBody("FEmusic_library_corpus", null)
                val text = postBrowse(body, headers)
                val playlists = InnerTubeParsers.parseLibraryPlaylists(JSONObject(text))
                _libraryPlaylists.value = playlists
                _libraryPlaylistsError.value =
                    if (playlists.isEmpty()) {
                        "YouTube returned no playlists for this account."
                    } else {
                        null
                    }
            }.onFailure { e ->
                Log.w(TAG, "Library playlists fetch failed", e)
                _libraryPlaylists.value = emptyList()
                _libraryPlaylistsError.value =
                    "Could not load your playlists (${e.message})."
            }
        }
    }

    // ------------------------------------------------------------------
    // Small InnerTube plumbing (own calls — no client dependency)
    // ------------------------------------------------------------------

    private fun browseBody(browseId: String, params: String?): JSONObject =
        JSONObject().apply {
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
            put("browseId", browseId)
            params?.let { put("params", it) }
        }

    /**
     * Raw InnerTube browse with explicit Cookie + SAPISIDHASH for
     * ONE call — the same minimal transport [signInWithToken] uses
     * ([postBrowse]: WEB_REMIX 1.20250101.00.00, Firefox UA, no
     * visitor id, no X-Origin/Referer extras). Used by the sign-in
     * verify path so the liked-songs check rides the transport
     * that proved the token on the phone, instead of the generic
     * post() path (whose guest-harvested visitor id and strict
     * playlist parse both failed the check on 1 Dec 2026 —
     * phone log stage=browse_failed with a valid session).
     * Returns the raw response text; throws [IOException] on HTTP
     * failure (message carries the HTTP code). The caller checks
     * the text leniently — it must NOT parse a playlist page.
     */
    suspend fun browseRawWithAuth(browseId: String, cookie: String, sapisid: String): String =
        withContext(Dispatchers.IO) {
            postBrowse(
                // Defensive: a bare playlist id (e.g. "LM") is HTTP 400
                // on music.youtube.com — browse ids need the "VL" prefix.
                browseBody(
                    if (browseId == "LM" || browseId.startsWith("PL")) "VL$browseId" else browseId,
                    null,
                ),
                mapOf(
                    "Cookie" to cookie,
                    "Authorization" to SapisidHash.headerValue(sapisid),
                ),
            )
        }

    private fun postBrowse(body: JSONObject, headers: Map<String, String>): String {
        val request = Request.Builder()
            .url(BROWSE_URL)
            .header("Content-Type", "application/json")
            .header("X-Goog-Api-Format-Version", "1")
            .header("X-YouTube-Client-Name", "67")
            .header("X-YouTube-Client-Version", "1.20250101.00.00")
            .header("Origin", "https://music.youtube.com")
            .header("Accept-Language", "en-US")
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) " +
                    "Gecko/20100101 Firefox/140.0",
            )
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .post(body.toString().toRequestBody(JSON))
            .build()
        okHttp.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("InnerTube browse failed: HTTP ${response.code}")
            }
            return text
        }
    }
}

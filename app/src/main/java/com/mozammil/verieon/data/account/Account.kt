package com.mozammil.verieon.data.account

import org.json.JSONArray
import org.json.JSONObject

/**
 * Verieon account system (fix/account-system, 1 Dec 2026).
 *
 * REA basis: Echo's Account section (echo-features-ui.md §9.2,
 * items #1–14) — Google login, advanced token login, logout
 * (keep / clear local data), multi-account, use-login-for-browse,
 * selected YTM playlists, "More content". Technique only, own
 * code throughout; no Echo code was copied.
 *
 * Scope of THIS track (other tracks own the rest): Google login,
 * advanced token login, logout, multi-account, use-login-for-browse,
 * selected YTM playlists, "More content". EXCLUDED here: YTM Sync,
 * Spotify connect, Last.fm, Subsonic/Jellyfin (integrations track),
 * Discord (user excluded it entirely), ListenBrainz (its own track).
 *
 * Security rules: tokens live ONLY in [AccountStore] (AndroidX
 * EncryptedSharedPreferences, AES-256-GCM). They are never written
 * to plain DataStore, never logged, never put in a URL, and never
 * leave the device except as an Authorization/Cookie header to
 * Google / YouTube Music. There is no fake "logged in" state: an
 * account is [AccountStatus.VERIFIED] only when the provider
 * confirmed the identity (Google userinfo, or YouTube echoing the
 * account name back); a token YouTube accepted but did not confirm
 * is [AccountStatus.UNVERIFIED] and the UI says so.
 */

/** How this account signed in. */
enum class AuthMethod {
    GOOGLE, TOKEN;

    companion object {
        fun fromKey(key: String): AuthMethod =
            if (key.equals("google", ignoreCase = true)) GOOGLE else TOKEN
    }
}

/**
 * Whether the provider has confirmed this identity.
 * VERIFIED — Google userinfo returned a name/email, or a token
 *   login got the account name back from YouTube.
 * UNVERIFIED — the token was accepted (HTTP 200) but YouTube did
 *   not echo an account name, so the login is saved and used for
 *   browse but the identity is unconfirmed. Never shown as verified.
 */
enum class AccountStatus {
    VERIFIED, UNVERIFIED;

    companion object {
        fun fromKey(key: String): AccountStatus =
            if (key.equals("verified", ignoreCase = true)) VERIFIED else UNVERIFIED
    }
}

/**
 * One signed-in YouTube Music account.
 *
 * [accessToken] is the Google OAuth access token (GOOGLE accounts)
 * or empty for token accounts. [refreshToken] is the Google OAuth
 * refresh token (GOOGLE only). [cookie] is the raw InnerTube cookie
 * header pasted by the user (TOKEN accounts only). [cookieSapisid]
 * is the SAPISID value extracted from that cookie, used to mint the
 * SAPISIDHASH Authorization header (ytmusicapi technique,
 * reimplemented in [SapisidHash]). [accessTokenExpiresAtMs] is the
 * epoch-ms expiry of the Google access token (0 = unknown/expired).
 */
data class Account(
    val id: String,
    val displayName: String,
    val email: String,
    val avatarUrl: String,
    val authMethod: AuthMethod,
    val status: AccountStatus,
    val createdAtMs: Long,
    val accessToken: String = "",
    val refreshToken: String = "",
    val accessTokenExpiresAtMs: Long = 0L,
    val cookie: String = "",
    val cookieSapisid: String = "",
    val cookieVisitorData: String = "",
) {
    /** True when this Google account's access token is past expiry. */
    val googleTokenExpired: Boolean
        get() = authMethod == AuthMethod.GOOGLE &&
            accessToken.isNotBlank() &&
            accessTokenExpiresAtMs > 0L &&
            System.currentTimeMillis() >= accessTokenExpiresAtMs

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("displayName", displayName)
        put("email", email)
        put("avatarUrl", avatarUrl)
        put("authMethod", authMethod.name.lowercase())
        put("status", status.name.lowercase())
        put("createdAtMs", createdAtMs)
        put("accessToken", accessToken)
        put("refreshToken", refreshToken)
        put("accessTokenExpiresAtMs", accessTokenExpiresAtMs)
        put("cookie", cookie)
        put("cookieSapisid", cookieSapisid)
        put("cookieVisitorData", cookieVisitorData)
    }

    companion object {
        fun fromJson(json: JSONObject): Account? = runCatching {
            Account(
                id = json.optString("id").takeIf { it.isNotBlank() } ?: return null,
                displayName = json.optString("displayName"),
                email = json.optString("email"),
                avatarUrl = json.optString("avatarUrl"),
                authMethod = AuthMethod.fromKey(json.optString("authMethod")),
                status = AccountStatus.fromKey(json.optString("status")),
                createdAtMs = json.optLong("createdAtMs", 0L),
                accessToken = json.optString("accessToken"),
                refreshToken = json.optString("refreshToken"),
                accessTokenExpiresAtMs = json.optLong("accessTokenExpiresAtMs", 0L),
                cookie = json.optString("cookie"),
                cookieSapisid = json.optString("cookieSapisid"),
                cookieVisitorData = json.optString("cookieVisitorData"),
            )
        }.getOrNull()

        /** Encode a list of accounts as one JSON array string. */
        fun encodeList(accounts: List<Account>): String =
            JSONArray().apply {
                accounts.forEach { put(it.toJson()) }
            }.toString()

        /** Decode [encodeList] output; a corrupt entry is skipped, never fatal. */
        fun decodeList(raw: String?): List<Account> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val array = JSONArray(raw)
                (0 until array.length()).mapNotNull { i ->
                    array.optJSONObject(i)?.let { fromJson(it) }
                }
            }.getOrDefault(emptyList())
        }
    }
}

/** A YouTube Music playlist belonging to the signed-in account. */
data class YtmPlaylist(
    val browseId: String,
    val title: String,
    val subtitle: String,
)

/** Whole account state observed by the UI. */
data class AccountState(
    val accounts: List<Account> = emptyList(),
    val activeAccountId: String? = null,
    val useLoginForBrowse: Boolean = false,
    val selectedPlaylistIds: Set<String> = emptySet(),
    /** True when the encrypted store could not be created and the plain fallback is in use. */
    val storageEncrypted: Boolean = true,
) {
    val activeAccount: Account? get() = accounts.firstOrNull { it.id == activeAccountId }
    val isSignedIn: Boolean get() = activeAccount != null
}

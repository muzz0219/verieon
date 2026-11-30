package com.mozammil.verieon.data.account

import java.security.MessageDigest

/**
 * Cookie + SAPISIDHASH helpers for token login (fix/account-system).
 *
 * Technique (ytmusicapi, reimplemented from public knowledge of the
 * protocol — no code copied): an InnerTube request is authenticated
 * by sending the browser cookie plus an `Authorization: SAPISIDHASH`
 * header, where the hash is SHA-1 of
 * `<unix-seconds> <SAPISID> https://music.youtube.com`, sent as
 * `SAPISIDHASH <seconds>_<hex>`. The origin is always
 * https://music.youtube.com because Verieon's browse client is
 * WEB_REMIX on that host.
 *
 * Pure functions, unit-tested (SapisidHashTest). No logging of
 * cookie values anywhere — a cookie is a credential.
 */
object SapisidHash {

    const val ORIGIN = "https://music.youtube.com"

    /**
     * Parse a pasted cookie header (`name=value; name2=value2; …`)
     * into a name → value map. Values are URL-decoded once (the
     * browser copies them encoded). Malformed segments are skipped.
     */
    fun parseCookieHeader(raw: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        raw.split(";").forEach { segment ->
            val trimmed = segment.trim()
            if (trimmed.isEmpty()) return@forEach
            val eq = trimmed.indexOf('=')
            if (eq <= 0) return@forEach
            val name = trimmed.substring(0, eq).trim()
            val value = trimmed.substring(eq + 1).trim()
            if (name.isNotEmpty() && value.isNotEmpty()) {
                out[name] = runCatching {
                    java.net.URLDecoder.decode(value, "UTF-8")
                }.getOrDefault(value)
            }
        }
        return out
    }

    /**
     * The SAPISID value to sign with: `__Secure-3PAPISID` when the
     * browser sent one (Chrome's secure cookie), else plain `SAPISID`.
     */
    fun sapisidFromCookies(cookies: Map<String, String>): String? =
        cookies["__Secure-3PAPISID"]?.takeIf { it.isNotBlank() }
            ?: cookies["SAPISID"]?.takeIf { it.isNotBlank() }

    /** SHA-1 hex of [input] (lowercase, no separators). */
    fun sha1Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1")
            .digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * The `SAPISIDHASH <ts>_<hex>` header value for [sapisid] at
     * [unixSeconds] (defaults to now). [unixSeconds] is exposed for
     * tests so the hash is reproducible.
     */
    fun headerValue(sapisid: String, unixSeconds: Long = System.currentTimeMillis() / 1000): String {
        val hash = sha1Hex("$unixSeconds $sapisid $ORIGIN")
        return "SAPISIDHASH ${unixSeconds}_$hash"
    }

    /** True when a pasted cookie looks usable at all (has a SAPISID and a session cookie). */
    fun looksLikeYtmCookie(cookies: Map<String, String>): Boolean {
        val hasSapisid = sapisidFromCookies(cookies) != null
        val hasSession = cookies.containsKey("SID") || cookies.containsKey("__Secure-1PSID") ||
            cookies.containsKey("LOGIN_INFO") || cookies.containsKey("VISITOR_INFO1_LIVE")
        return hasSapisid && hasSession
    }
}

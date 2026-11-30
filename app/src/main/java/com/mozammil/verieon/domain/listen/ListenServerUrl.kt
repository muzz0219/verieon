package com.mozammil.verieon.domain.listen

/**
 * Listen Together server URL + volume helpers (1 Dec 2026).
 *
 * Pure functions — unit-tested on the JVM, no Android, no network.
 * The rule: a blank or invalid custom URL is the Verieon backend,
 * never a crash and never a half-formed URL. `http(s)` only —
 * the relay speaks WebSocket over the same origin, so `https`
 * becomes `wss` and `http` becomes `ws`.
 */
object ListenServerUrl {

    /**
     * The effective REST base: the user's override when it parses
     * as an http(s) URL with a host, otherwise the default.
     * Trailing slashes are stripped so callers can append paths.
     */
    fun effectiveBaseUrl(customUrl: String?, defaultBaseUrl: String): String {
        val cleaned = customUrl?.trim().orEmpty().trimEnd('/')
        if (cleaned.isEmpty()) return defaultBaseUrl
        val lower = cleaned.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return defaultBaseUrl
        val afterScheme = cleaned.substringAfter("://")
        val host = afterScheme.substringBefore('/').substringBefore(':')
        if (host.isBlank() || host.contains(' ')) return defaultBaseUrl
        return cleaned
    }

    /** True when the user typed something that parses as a usable override. */
    fun isValidOverride(customUrl: String?): Boolean {
        val cleaned = customUrl?.trim().orEmpty()
        if (cleaned.isEmpty()) return false
        return effectiveBaseUrl(cleaned, "__invalid__") != "__invalid__"
    }

    /** The WebSocket base for a REST base (`https` → `wss`, `http` → `ws`). */
    fun wsBaseFor(baseUrl: String): String = when {
        baseUrl.startsWith("https://") -> "wss://" + baseUrl.removePrefix("https://")
        baseUrl.startsWith("http://") -> "ws://" + baseUrl.removePrefix("http://")
        else -> baseUrl
    }

    /** Host volume in 0..1; non-finite input becomes silence, never full blast. */
    fun clampVolume01(value: Float): Float =
        if (!value.isFinite()) 0f else value.coerceIn(0f, 1f)
}

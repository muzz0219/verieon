package com.mozammil.verieon.model

/**
 * Proxy settings (Slice F, R-PROXY — ARCHITECTURE.md §9.5, replaces
 * dropped settings #223–227). One group: enable, type (HTTP/SOCKS),
 * host, port, username, password, plus a "Test connection" button
 * (Settings → Proxy) that reports success/failure in plain words.
 *
 * Honest note: the password is stored in the app-private DataStore
 * (not encrypted at rest — Verieon has no keystore-backed encryption
 * yet). It never leaves the phone except to the proxy itself. Only
 * fill it in if you trust the proxy.
 */
enum class ProxyType(val key: String) {
    HTTP("http"),
    SOCKS("socks");

    companion object {
        fun fromKey(key: String?): ProxyType =
            entries.firstOrNull { it.key == key } ?: HTTP
    }
}

data class ProxySettings(
    val enabled: Boolean = false,
    val type: ProxyType = ProxyType.HTTP,
    val host: String = "",
    val port: Int = 8080,
    val username: String = "",
    val password: String = "",
) {
    /** A proxy is usable only when enabled AND a host is set. */
    val isUsable: Boolean get() = enabled && host.isNotBlank() && port in 1..65535
}

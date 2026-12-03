package com.mozammil.verieon.model

/**
 * Network IP version (Slice F, R-NET — ARCHITECTURE.md §9.5, replaces
 * dropped setting #222). Advanced setting, shown in Diagnostics:
 * force IPv4 when a broken IPv6 network blocks playback, or leave
 * on Auto. Default is [AUTO] — the system default DNS behaviour.
 */
enum class IpVersion(val key: String) {
    AUTO("auto"),
    IPV4("ipv4"),
    IPV6("ipv6");

    companion object {
        fun fromKey(key: String?): IpVersion =
            entries.firstOrNull { it.key == key } ?: AUTO
    }
}

package com.mozammil.verieon.data.innertube

/**
 * Hotfix 2.3 — per-track client exclusions (Echo's
 * `InnerTubeXResolver.exclude(videoId, profileId)` +
 * `EXCLUDE_MS = 10 * 60 * 1000L`, behaviour only, own code).
 *
 * When a 403 names the URL a client minted, that client is refused
 * for that track for 10 minutes and the next resolve tries the
 * remaining clients — a refused client is never retried immediately.
 * Pure Kotlin, unit-tested in CI.
 */
class ClientExclusions {

    /** videoId -> (client name -> exclusion end, epoch ms). */
    private val excluded = mutableMapOf<String, MutableMap<String, Long>>()

    /** Refuse [clientName] for [videoId] until [untilMs]. */
    @Synchronized
    fun exclude(videoId: String, clientName: String, untilMs: Long) {
        excluded.getOrPut(videoId) { mutableMapOf() }[clientName] = untilMs
    }

    /** True when [clientName] is still excluded for [videoId] at [nowMs]. */
    @Synchronized
    fun isExcluded(videoId: String, clientName: String, nowMs: Long): Boolean {
        val until = excluded[videoId]?.get(clientName) ?: return false
        if (nowMs >= until) {
            excluded[videoId]?.remove(clientName)
            return false
        }
        return true
    }

    /** Drop every expired exclusion (housekeeping; never required). */
    @Synchronized
    fun prune(nowMs: Long) {
        val emptyVideos = mutableListOf<String>()
        for ((videoId, clients) in excluded) {
            clients.entries.removeIf { it.value <= nowMs }
            if (clients.isEmpty()) emptyVideos.add(videoId)
        }
        for (videoId in emptyVideos) excluded.remove(videoId)
    }

    companion object {
        /** Echo's exclusion window: 10 minutes. */
        const val EXCLUDE_MS = 10L * 60L * 1000L
    }
}

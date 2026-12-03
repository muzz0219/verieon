package com.mozammil.verieon.domain.discovery

/**
 * Suggestion ranking for the search box (Slice 2.6).
 *
 * Merges two honest sources, nothing invented:
 * 1. The user's own recent searches matching the typed prefix
 *    (most recent first, max 3) — labelled "Recent" in the UI.
 * 2. YouTube Music's own completions for the same prefix, in the
 *    server's order.
 *
 * Deduplicated case-insensitively (a recent search that the server
 * also suggests appears once, as Recent), the typed query itself is
 * never suggested back, and the list is capped — the dropdown stays
 * short. Pure function, unit-tested ([SuggestionRankingTest]).
 */
object SuggestionRanking {

    enum class Source { RECENT, REMOTE }

    data class RankedSuggestion(val text: String, val source: Source)

    const val MAX_TOTAL = 8
    const val MAX_RECENT = 3

    fun rank(
        query: String,
        recentSearches: List<String>,
        remoteSuggestions: List<String>,
        maxTotal: Int = MAX_TOTAL,
    ): List<RankedSuggestion> {
        val typed = query.trim()
        if (typed.isEmpty()) return emptyList()
        val typedLower = typed.lowercase()

        val out = mutableListOf<RankedSuggestion>()
        val seen = mutableSetOf<String>()

        // 1. Recent searches that start with the typed prefix.
        for (recent in recentSearches) {
            if (out.size >= MAX_RECENT) break
            val clean = recent.trim()
            val lower = clean.lowercase()
            if (clean.isEmpty() || lower == typedLower) continue
            if (!lower.startsWith(typedLower)) continue
            if (!seen.add(lower)) continue
            out.add(RankedSuggestion(clean, Source.RECENT))
        }

        // 2. Server completions, skipping anything already listed.
        for (remote in remoteSuggestions) {
            if (out.size >= maxTotal) break
            val clean = remote.trim()
            val lower = clean.lowercase()
            if (clean.isEmpty() || lower == typedLower) continue
            if (!seen.add(lower)) continue
            out.add(RankedSuggestion(clean, Source.REMOTE))
        }

        return out
    }
}

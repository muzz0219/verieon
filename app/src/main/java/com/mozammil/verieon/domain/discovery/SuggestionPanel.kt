package com.mozammil.verieon.domain.discovery

/**
 * Search suggestions panel (redesign Stage 1, fix #3: suggestions
 * NEVER empty).
 *
 * Pure builder — the ViewModel supplies the inputs, the screen
 * renders the sections. The panel always has content:
 *
 * - Empty query: "Trending now" (from Charts) + "Recent searches"
 *   (on-device history). When both are empty the panel still shows
 *   one honest line instead of a blank box.
 * - Typing: completions + top results (rendered by the screen);
 *   when the completions call failed, on-device recent searches
 *   stand in, labelled "Suggestions unavailable — showing recent".
 * - Typing with nothing at all (no completions, no recents): recent
 *   + trending stand in, so the panel is never an empty box.
 *
 * No invented content: trending comes from the real Charts shelves,
 * recents from the on-device search history, completions from
 * YouTube Music. When a source is missing its section is simply
 * absent — never faked.
 */
data class SuggestionPanelSection(
    val title: String,
    val items: List<String>,
)

data class SuggestionPanel(
    val sections: List<SuggestionPanelSection>,
    /**
     * True when the live completions call failed and the panel is
     * showing on-device content instead. The screen shows the
     * honest label "Suggestions unavailable — showing recent".
     */
    val showUnavailableNote: Boolean,
    /**
     * True when there is genuinely nothing to show (no trending, no
     * recents, no completions — a fresh install with no history).
     * The screen then shows one honest line, never a blank box.
     */
    val isEmpty: Boolean,
)

object SuggestionPanelBuilder {

    const val MAX_TRENDING = 5
    const val MAX_RECENT = 5

    fun build(
        query: String,
        ranked: List<SuggestionRanking.RankedSuggestion>,
        recents: List<String>,
        trending: List<String>,
        fetchFailed: Boolean,
    ): SuggestionPanel {
        val cleanRecents = recents.map { it.trim() }.filter { it.isNotEmpty() }
            .distinct().take(MAX_RECENT)
        val cleanTrending = trending.map { it.trim() }.filter { it.isNotEmpty() }
            .distinct().take(MAX_TRENDING)

        if (query.isBlank()) {
            val sections = mutableListOf<SuggestionPanelSection>()
            if (cleanTrending.isNotEmpty()) {
                sections += SuggestionPanelSection("Trending now", cleanTrending)
            }
            if (cleanRecents.isNotEmpty()) {
                sections += SuggestionPanelSection("Recent searches", cleanRecents)
            }
            return SuggestionPanel(
                sections = sections,
                showUnavailableNote = false,
                isEmpty = sections.isEmpty(),
            )
        }

        // Typing: the ranked list already merges matching recents
        // (first) with live completions.
        if (ranked.isNotEmpty()) {
            return SuggestionPanel(
                sections = listOf(
                    SuggestionPanelSection(
                        "Suggestions",
                        ranked.map { it.text }.distinct().take(SuggestionRanking.MAX_TOTAL),
                    ),
                ),
                showUnavailableNote = false,
                isEmpty = false,
            )
        }

        // Nothing ranked. A failed completions call falls back to
        // on-device recents with the honest label; a successful-but-
        // empty call falls back to recents + trending.
        val sections = mutableListOf<SuggestionPanelSection>()
        if (cleanRecents.isNotEmpty()) {
            sections += SuggestionPanelSection("Recent searches", cleanRecents)
        }
        if (cleanTrending.isNotEmpty()) {
            sections += SuggestionPanelSection("Trending now", cleanTrending)
        }
        return SuggestionPanel(
            sections = sections,
            showUnavailableNote = fetchFailed && cleanRecents.isNotEmpty(),
            isEmpty = sections.isEmpty(),
        )
    }
}

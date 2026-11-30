package com.mozammil.verieon.domain.discovery

import com.mozammil.verieon.domain.discovery.SuggestionRanking.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Suggestion-ranking tests (Slice 2.6). */
class SuggestionRankingTest {

    @Test
    fun emptyQueryYieldsNothing() {
        assertTrue(SuggestionRanking.rank("", listOf("arijit singh"), listOf("arijit")).isEmpty())
        assertTrue(SuggestionRanking.rank("  ", emptyList(), listOf("arijit")).isEmpty())
    }

    @Test
    fun recentMatchesComeFirstThenRemote() {
        val ranked = SuggestionRanking.rank(
            query = "ari",
            recentSearches = listOf("arijit singh", "lofi", "arijit singh songs"),
            remoteSuggestions = listOf("arijit singh", "arijit singh songs", "ariana grande"),
        )
        assertEquals(
            listOf(
                SuggestionRanking.RankedSuggestion("arijit singh", Source.RECENT),
                SuggestionRanking.RankedSuggestion("arijit singh songs", Source.RECENT),
                SuggestionRanking.RankedSuggestion("ariana grande", Source.REMOTE),
            ),
            ranked,
        )
    }

    @Test
    fun recentMustMatchPrefixCaseInsensitively() {
        val ranked = SuggestionRanking.rank(
            query = "ARI",
            recentSearches = listOf("Arijit Singh", "Bollywood hits"),
            remoteSuggestions = emptyList(),
        )
        assertEquals(
            listOf(SuggestionRanking.RankedSuggestion("Arijit Singh", Source.RECENT)),
            ranked,
        )
    }

    @Test
    fun typedQueryIsNeverSuggestedBack() {
        val ranked = SuggestionRanking.rank(
            query = "arijit singh",
            recentSearches = listOf("arijit singh"),
            remoteSuggestions = listOf("arijit singh", "Arijit Singh"),
        )
        assertTrue(ranked.isEmpty())
    }

    @Test
    fun recentCappedAtThreeAndTotalAtEight() {
        val recents = (1..5).map { "ari song $it" }
        val remote = (1..10).map { "ari remote $it" }
        val ranked = SuggestionRanking.rank("ari", recents, remote)
        assertEquals(SuggestionRanking.MAX_TOTAL, ranked.size)
        assertEquals(3, ranked.count { it.source == Source.RECENT })
        assertEquals(5, ranked.count { it.source == Source.REMOTE })
    }

    @Test
    fun remoteOnlyStillWorks() {
        val ranked = SuggestionRanking.rank(
            query = "lo",
            recentSearches = emptyList(),
            remoteSuggestions = listOf("lofi", "lofi beats", "love songs"),
        )
        assertEquals(3, ranked.size)
        assertTrue(ranked.all { it.source == Source.REMOTE })
    }
}

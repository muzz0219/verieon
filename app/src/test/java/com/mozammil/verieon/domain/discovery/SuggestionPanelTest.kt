package com.mozammil.verieon.domain.discovery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Redesign Stage 1, fix #3 — the search suggestions panel is NEVER
 * empty. Pure JVM tests over [SuggestionPanelBuilder].
 */
class SuggestionPanelTest {

    private val recents = listOf("Binte Dil", "Blinding Lights", "Tum Hi Ho")
    private val trending = listOf("APT.", "Die With A Smile", "Espresso")

    @Test
    fun `empty query shows trending and recent`() {
        val panel = SuggestionPanelBuilder.build(
            query = "",
            ranked = emptyList(),
            recents = recents,
            trending = trending,
            fetchFailed = false,
        )
        assertEquals(2, panel.sections.size)
        assertEquals("Trending now", panel.sections[0].title)
        assertEquals(trending, panel.sections[0].items)
        assertEquals("Recent searches", panel.sections[1].title)
        assertEquals(recents, panel.sections[1].items)
        assertFalse(panel.showUnavailableNote)
        assertFalse(panel.isEmpty)
    }

    @Test
    fun `empty query with no trending shows recent only`() {
        val panel = SuggestionPanelBuilder.build(
            query = "   ",
            ranked = emptyList(),
            recents = recents,
            trending = emptyList(),
            fetchFailed = false,
        )
        assertEquals(1, panel.sections.size)
        assertEquals("Recent searches", panel.sections[0].title)
        assertFalse(panel.isEmpty)
    }

    @Test
    fun `empty query with nothing at all is empty but honest`() {
        val panel = SuggestionPanelBuilder.build(
            query = "",
            ranked = emptyList(),
            recents = emptyList(),
            trending = emptyList(),
            fetchFailed = false,
        )
        assertTrue(panel.sections.isEmpty())
        assertTrue(panel.isEmpty)
        assertFalse(panel.showUnavailableNote)
    }

    @Test
    fun `typing with completions shows the Suggestions section`() {
        val ranked = listOf(
            SuggestionRanking.RankedSuggestion("Binte Dil", SuggestionRanking.Source.RECENT),
            SuggestionRanking.RankedSuggestion("Binte Dil Padmaavat", SuggestionRanking.Source.REMOTE),
        )
        val panel = SuggestionPanelBuilder.build(
            query = "binte",
            ranked = ranked,
            recents = recents,
            trending = trending,
            fetchFailed = false,
        )
        assertEquals(1, panel.sections.size)
        assertEquals("Suggestions", panel.sections[0].title)
        assertEquals(listOf("Binte Dil", "Binte Dil Padmaavat"), panel.sections[0].items)
        assertFalse(panel.showUnavailableNote)
        assertFalse(panel.isEmpty)
    }

    @Test
    fun `failed completions fall back to recent with the honest label`() {
        val panel = SuggestionPanelBuilder.build(
            query = "binte",
            ranked = emptyList(),
            recents = recents,
            trending = trending,
            fetchFailed = true,
        )
        assertTrue(panel.showUnavailableNote)
        assertFalse(panel.isEmpty)
        assertEquals("Recent searches", panel.sections[0].title)
        assertEquals(recents, panel.sections[0].items)
    }

    @Test
    fun `failed completions with no recents still show trending`() {
        val panel = SuggestionPanelBuilder.build(
            query = "xyz",
            ranked = emptyList(),
            recents = emptyList(),
            trending = trending,
            fetchFailed = true,
        )
        assertFalse(panel.isEmpty)
        assertEquals("Trending now", panel.sections[0].title)
        // No recents to show, so the "showing recent" label does
        // not apply — the panel is trending, not a recent fallback.
        assertFalse(panel.showUnavailableNote)
    }

    @Test
    fun `empty completions without failure fall back to recent and trending`() {
        val panel = SuggestionPanelBuilder.build(
            query = "xyz",
            ranked = emptyList(),
            recents = recents,
            trending = trending,
            fetchFailed = false,
        )
        assertFalse(panel.showUnavailableNote)
        assertFalse(panel.isEmpty)
        assertEquals(2, panel.sections.size)
    }

    @Test
    fun `typing with nothing anywhere is empty`() {
        val panel = SuggestionPanelBuilder.build(
            query = "xyz",
            ranked = emptyList(),
            recents = emptyList(),
            trending = emptyList(),
            fetchFailed = false,
        )
        assertTrue(panel.isEmpty)
    }

    @Test
    fun `lists are capped at five`() {
        val many = (1..9).map { "Song $it" }
        val panel = SuggestionPanelBuilder.build(
            query = "",
            ranked = emptyList(),
            recents = many,
            trending = many,
            fetchFailed = false,
        )
        assertEquals(5, panel.sections[0].items.size)
        assertEquals(5, panel.sections[1].items.size)
    }
}

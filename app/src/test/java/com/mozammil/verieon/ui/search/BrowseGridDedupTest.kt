package com.mozammil.verieon.ui.search

import com.mozammil.verieon.model.MoodCategory
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Browse-grid regression (1 Dec 2026): `.distinctBy { it.browseId }`
 * collapsed the whole moods & genres grid to one card ("Chill"),
 * because every mood/genre shares the single browseId
 * FEmusic_moods_and_genres_category and differs only by its
 * server-issued params. Identity is (browseId, params) — live probe
 * the same day: 40 items, 40 distinct params.
 */
class BrowseGridDedupTest {

    private fun category(
        name: String,
        params: String,
        browseId: String = "FEmusic_moods_and_genres_category",
    ) = MoodCategory(name, browseId, params)

    @Test
    fun sharedBrowseIdWithDistinctParamsKeepsEveryCard() {
        val all = (1..13).map { category("Mood $it", "params-mood-$it") } +
            (1..27).map { category("Genre $it", "params-genre-$it") }
        val deduped = dedupeBrowseCategories(all)
        assertEquals(40, deduped.size)
        assertEquals("Mood 1", deduped.first().name)
        assertEquals("Genre 27", deduped.last().name)
    }

    @Test
    fun exactServerDuplicateCollapsesToOne() {
        val all = listOf(
            category("Chill", "params-chill"),
            category("Chill", "params-chill"),
            category("Party", "params-party"),
        )
        assertEquals(2, dedupeBrowseCategories(all).size)
    }

    @Test
    fun sameNameDifferentParamsAreDifferentCards() {
        val all = listOf(
            category("Chill", "params-a"),
            category("Chill", "params-b"),
        )
        assertEquals(2, dedupeBrowseCategories(all).size)
    }

    @Test
    fun orderIsPreserved() {
        val all = listOf(
            category("Chill", "p1"),
            category("Party", "p2"),
            category("Focus", "p3"),
        )
        assertEquals(
            listOf("Chill", "Party", "Focus"),
            dedupeBrowseCategories(all).map { it.name },
        )
    }
}

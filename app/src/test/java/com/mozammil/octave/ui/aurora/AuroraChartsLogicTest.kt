package com.mozammil.octave.ui.aurora

import com.mozammil.octave.model.Shelf
import com.mozammil.octave.model.ShelfItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Redesign Stage 2b — Aurora Charts + For You logic.
 *
 * Pure JVM tests: the ranked-list rules (real counts only, never
 * invented), the card-row dispatch, and the hero / For-you
 * candidate selection. The composables render what these functions
 * decide; the decisions themselves are tested here.
 */
class AuroraChartsLogicTest {

    private fun song(
        title: String,
        subtitle: String = "Kyra Vale",
        playCount: String? = null,
        durationSeconds: Long? = null,
    ) = ShelfItem(
        title = title,
        subtitle = subtitle,
        thumbnailUrl = null,
        videoId = "vid-$title",
        playCount = playCount,
        durationSeconds = durationSeconds,
    )

    private fun playlist(title: String) = ShelfItem(
        title = title,
        subtitle = "YouTube Music • 50 songs",
        thumbnailUrl = null,
        browseId = "browse-$title",
        pageType = "MUSIC_PAGE_TYPE_PLAYLIST",
    )

    // ---- formatPlayCount: real counts only, mockup compact form ----

    @Test
    fun `formatPlayCount compacts server counts to the mockup form`() {
        assertEquals("219M", formatPlayCount("219M plays"))
        assertEquals("12.4k", formatPlayCount("12.4K plays"))
        assertEquals("9.1k", formatPlayCount("9.1k views"))
        assertEquals("1,234", formatPlayCount("1,234 plays"))
        assertEquals("3M", formatPlayCount("3 million plays"))
    }

    @Test
    fun `formatPlayCount passes null through — no count, no column`() {
        assertNull(formatPlayCount(null))
        assertNull(formatPlayCount(""))
        assertNull(formatPlayCount("   "))
    }

    // ---- stripPlayCountSegment: the count must not print twice ----

    @Test
    fun `stripPlayCountSegment drops the count segment only`() {
        assertEquals("Kyra Vale", stripPlayCountSegment("Kyra Vale • 219M plays"))
        assertEquals("Nova & Roe", stripPlayCountSegment("Nova & Roe • 7.8k plays"))
        assertEquals("Kyra Vale", stripPlayCountSegment("Kyra Vale"))
        assertEquals("", stripPlayCountSegment("219M plays"))
    }

    // ---- formatDurationSeconds ----

    @Test
    fun `formatDurationSeconds renders m-ss and h-mm-ss`() {
        assertEquals("3:24", formatDurationSeconds(204))
        assertEquals("0:58", formatDurationSeconds(58))
        assertEquals("1:02:03", formatDurationSeconds(3723))
        assertNull(formatDurationSeconds(null))
        assertNull(formatDurationSeconds(-1))
    }

    // ---- auroraRankedMeta: "artist • duration", count stripped ----

    @Test
    fun `ranked meta is artist plus duration with the count stripped`() {
        val item = song(
            "Neon Pulse",
            subtitle = "Kyra Vale • 219M plays",
            playCount = "219M plays",
            durationSeconds = 204,
        )
        assertEquals("Kyra Vale • 3:24", auroraRankedMeta(item))
    }

    @Test
    fun `ranked meta falls back cleanly when duration or artist is missing`() {
        assertEquals(
            "Kyra Vale",
            auroraRankedMeta(song("A", subtitle = "Kyra Vale")),
        )
        assertEquals(
            "3:24",
            auroraRankedMeta(song("B", subtitle = "", durationSeconds = 204)),
        )
        assertEquals("", auroraRankedMeta(song("C", subtitle = "")))
    }

    // ---- auroraChartsForm: dispatch on real contents ----

    @Test
    fun `all-song shelf renders as the ranked list`() {
        val shelf = Shelf("Top songs", listOf(song("A"), song("B"), song("C")))
        assertEquals(AuroraChartsForm.RANKED, auroraChartsForm(shelf))
    }

    @Test
    fun `playlist shelf renders as the tall-card row`() {
        val shelf = Shelf(
            "Charts",
            listOf(playlist("Top 50 • Global"), playlist("Indie Rising")),
        )
        assertEquals(AuroraChartsForm.CARD_ROW, auroraChartsForm(shelf))
    }

    @Test
    fun `mixed and empty shelves render as the card row`() {
        val mixed = Shelf("Mixed", listOf(song("A"), playlist("Top 50")))
        assertEquals(AuroraChartsForm.CARD_ROW, auroraChartsForm(mixed))
        assertEquals(AuroraChartsForm.CARD_ROW, auroraChartsForm(Shelf("Empty", emptyList())))
    }

    // ---- auroraForYouCandidates: first three real items, deduped ----

    @Test
    fun `for-you candidates are the first three distinct items in order`() {
        val shelves = listOf(
            Shelf("Your most played", listOf(song("A"), song("B"))),
            Shelf("Recently played", listOf(song("B"), song("C"), song("D"))),
        )
        val candidates = auroraForYouCandidates(shelves)
        assertEquals(listOf("A", "B", "C"), candidates.map { it.title })
    }

    @Test
    fun `for-you candidates never invent items on a cold start`() {
        assertTrue(auroraForYouCandidates(emptyList()).isEmpty())
        val one = auroraForYouCandidates(
            listOf(Shelf("Only", listOf(song("A")))),
        )
        assertEquals(listOf("A"), one.map { it.title })
    }

    // ---- auroraHeroCandidates: real recommendations, deduped, capped ----

    @Test
    fun `hero candidates dedupe across shelves and cap at five`() {
        val shared = song("Shared")
        val forYou = listOf(
            Shelf("For you", listOf(shared, song("B"))),
        )
        val charts = listOf(
            Shelf("Charts", listOf(shared, song("D"))),
        )
        val picks = listOf(song("E"), song("F"), song("G"), song("H"))
        val heroes = auroraHeroCandidates(forYou, charts, picks)
        assertEquals(5, heroes.size)
        assertEquals(
            listOf("Shared", "B", "D", "E", "F"),
            heroes.map { it.title },
        )
    }

    @Test
    fun `hero candidates are empty when every input is empty`() {
        assertTrue(auroraHeroCandidates(emptyList(), emptyList(), emptyList()).isEmpty())
    }

    @Test
    fun `hero falls back to home shelves when for-you charts and picks are empty`() {
        val home = listOf(Shelf("Trending", listOf(song("Home A"), song("Home B"))))
        val heroes = auroraHeroCandidates(emptyList(), emptyList(), emptyList(), home)
        assertEquals(listOf("Home A", "Home B"), heroes.map { it.title })
    }

    @Test
    fun `home shelves never outrank for-you picks`() {
        val forYou = listOf(Shelf("For you", listOf(song("ForYou A"))))
        val home = listOf(Shelf("Trending", listOf(song("Home A"))))
        val heroes = auroraHeroCandidates(forYou, emptyList(), emptyList(), home)
        assertEquals(listOf("ForYou A", "Home A"), heroes.map { it.title })
    }
}

package com.mozammil.verieon.domain.discovery

import com.mozammil.verieon.model.HomeShortcut
import com.mozammil.verieon.model.ShortcutKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Home-shortcut codec + cap/dedupe tests (Slice 2.6, R-SHORTCUTS). */
class HomeShortcutsTest {

    private val charts = HomeShortcut(ShortcutKind.BROWSE, "FEmusic_charts", "Charts")
    private val moods = HomeShortcut(ShortcutKind.MOODS, "", "Moods & genres")

    @Test
    fun encodeDecodeRoundTrips() {
        val list = listOf(
            charts,
            HomeShortcut(ShortcutKind.LOCAL_PLAYLIST, "12", "Gym"),
            moods,
        )
        assertEquals(list, HomeShortcuts.decode(HomeShortcuts.encode(list)))
    }

    @Test
    fun decodeOfEmptyOrGarbageIsEmpty() {
        assertTrue(HomeShortcuts.decode(null).isEmpty())
        assertTrue(HomeShortcuts.decode("").isEmpty())
        assertTrue(HomeShortcuts.decode("not json at all").isEmpty())
        // One good entry + one malformed: the good one survives.
        val mixed = "[{\"kind\":\"BROWSE\",\"id\":\"FEmusic_charts\",\"title\":\"Charts\"}," +
            "{\"kind\":\"NOPE\",\"id\":\"x\",\"title\":\"Bad\"}]"
        assertEquals(listOf(charts), HomeShortcuts.decode(mixed))
    }

    @Test
    fun addEnforcesCapOfSix() {
        var list = emptyList<HomeShortcut>()
        for (i in 1..7) {
            list = HomeShortcuts.add(
                list,
                HomeShortcut(ShortcutKind.BROWSE, "browse-$i", "Page $i"),
            )
        }
        assertEquals(HomeShortcuts.MAX_SHORTCUTS, list.size)
        assertTrue(list.none { it.id == "browse-7" })
    }

    @Test
    fun addIgnoresDuplicates() {
        val once = HomeShortcuts.add(emptyList(), charts)
        val twice = HomeShortcuts.add(once, charts)
        assertEquals(once, twice)
        // Same browseId but a different kind is a different destination.
        val otherKind = HomeShortcuts.add(
            once,
            HomeShortcut(ShortcutKind.CATEGORY, "FEmusic_charts", "Charts"),
        )
        assertEquals(2, otherKind.size)
    }

    @Test
    fun removeDropsOnlyThatDestination() {
        val list = listOf(charts, moods)
        val removed = HomeShortcuts.remove(list, charts)
        assertEquals(listOf(moods), removed)
        assertEquals(list, HomeShortcuts.remove(list, HomeShortcut(ShortcutKind.BROWSE, "other", "Other")))
    }

    @Test
    fun builtInDestinationsAreFourRealPages() {
        assertEquals(4, HomeShortcuts.BUILT_IN_DESTINATIONS.size)
        assertTrue(
            HomeShortcuts.BUILT_IN_DESTINATIONS.any {
                it.kind == ShortcutKind.BROWSE && it.id == "FEmusic_charts"
            },
        )
        assertTrue(
            HomeShortcuts.BUILT_IN_DESTINATIONS.any {
                it.kind == ShortcutKind.CATEGORY && it.id == "Bollywood & Indian"
            },
        )
    }
}

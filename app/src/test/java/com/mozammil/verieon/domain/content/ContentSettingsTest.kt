package com.mozammil.verieon.domain.content

import com.mozammil.verieon.data.innertube.InnerTubeParsers
import com.mozammil.verieon.data.sponsorblock.SponsorBlockClient
import com.mozammil.verieon.domain.discovery.PinnedQuickPicks
import com.mozammil.verieon.model.CanvasStyle
import com.mozammil.verieon.model.ContentLanguage
import com.mozammil.verieon.model.ContentRegion
import com.mozammil.verieon.model.LocalFolderFilterMode
import com.mozammil.verieon.model.QuickPicksSource
import com.mozammil.verieon.model.RecommendationSource
import com.mozammil.verieon.model.ShelfItem
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Content settings unit tests (fix/content-settings, 1 Dec 2026 —
 * Echo Content #197-261). Pure logic only: enum round-trips,
 * SponsorBlock JSON, pinned-picks codec, shelf-title helpers, and
 * the explicit-badge parser fixture.
 */
class ContentSettingsTest {

    // --- Enum round-trips ----------------------------------------------

    @Test
    fun contentLanguageRoundTrips() {
        for (code in listOf("system", "en", "hi", "es", "ja", "pt")) {
            val entry = ContentLanguage.fromCode(code)
            assertEquals(code, entry.code)
            assertEquals(entry, ContentLanguage.fromCode(entry.code))
        }
        // Unknown codes fall back to System, never crash.
        assertEquals(ContentLanguage.SYSTEM, ContentLanguage.fromCode("xx"))
        assertEquals(ContentLanguage.SYSTEM, ContentLanguage.fromCode(""))
        assertEquals("System default", ContentLanguage.labelFor("system"))
        assertEquals("Hindi", ContentLanguage.labelFor("hi"))
    }

    @Test
    fun contentRegionRoundTrips() {
        for (code in listOf("system", "US", "IN", "GB", "JP", "BR")) {
            val entry = ContentRegion.fromCode(code)
            assertEquals(code, entry.code)
            assertEquals(entry, ContentRegion.fromCode(entry.code))
        }
        assertEquals(ContentRegion.SYSTEM, ContentRegion.fromCode("ZZ"))
        assertEquals("India", ContentRegion.labelFor("IN"))
        assertEquals("United States", ContentRegion.labelFor("US"))
        // The region list covers the big music markets.
        assertTrue(ContentRegion.options.size >= 30)
    }

    @Test
    fun recommendationSourceRoundTrips() {
        for (source in RecommendationSource.entries) {
            val code = source.name.lowercase()
            assertEquals(source, RecommendationSource.valueOf(code.uppercase()))
        }
        assertEquals(2, RecommendationSource.entries.size)
    }

    @Test
    fun quickPicksSourceRoundTrips() {
        for (source in QuickPicksSource.entries) {
            val code = source.name.lowercase()
            assertEquals(source, QuickPicksSource.valueOf(code.uppercase()))
        }
    }

    @Test
    fun canvasStyleRoundTrips() {
        for (style in CanvasStyle.entries) {
            val code = style.name.lowercase()
            assertEquals(style, CanvasStyle.valueOf(code.uppercase()))
        }
        assertEquals(3, CanvasStyle.entries.size)
    }

    @Test
    fun localFolderFilterModeRoundTrips() {
        for (mode in LocalFolderFilterMode.entries) {
            assertEquals(mode, LocalFolderFilterMode.valueOf(mode.name))
        }
    }

    // --- SponsorBlock JSON ----------------------------------------------

    @Test
    fun sponsorBlockParsesRealShape() {
        // Real shape from sponsor.ajay.app: segment bounds in seconds.
        val json = """[
            {"segment":[12.5,45.0],"category":"sponsor"},
            {"segment":[0.0,8.2],"category":"intro"},
            {"segment":[180.0,195.5],"category":"outro"}
        ]"""
        val segments = SponsorBlockClient(
            okHttp = okhttp3.OkHttpClient(),
        ).parseSegments(json)

        assertEquals(3, segments.size)
        // Sorted by start time, seconds converted to milliseconds.
        assertEquals(0L, segments[0].startMs)
        assertEquals(8_200L, segments[0].endMs)
        assertEquals("intro", segments[0].category)
        assertEquals(12_500L, segments[1].startMs)
        assertEquals(45_000L, segments[1].endMs)
        assertEquals("sponsor", segments[1].category)
    }

    @Test
    fun sponsorBlockParseIsLenient() {
        val client = SponsorBlockClient(okHttp = okhttp3.OkHttpClient())
        assertTrue(client.parseSegments("").isEmpty())
        assertTrue(client.parseSegments("not json").isEmpty())
        assertTrue(client.parseSegments("[]").isEmpty())
        // Bad entries are skipped, good ones survive.
        val json = """[
            {"segment":[10.0,20.0],"category":"sponsor"},
            {"category":"sponsor"},
            {"segment":[30.0,20.0],"category":"sponsor"},
            {"segment":["a","b"],"category":"sponsor"}
        ]"""
        val segments = client.parseSegments(json)
        assertEquals(1, segments.size)
        assertEquals(10_000L, segments[0].startMs)
    }

    // --- Pinned quick picks codec ----------------------------------------

    @Test
    fun pinnedQuickPicksRoundTrips() {
        val picks = listOf(
            ShelfItem(
                title = "Midnight City",
                subtitle = "M83",
                thumbnailUrl = "https://example.com/a.jpg",
                videoId = "abc123def45",
            ),
            ShelfItem(
                title = "Lo-Fi Beats",
                subtitle = "Chillhop Music",
                thumbnailUrl = null,
                videoId = "xyz987uvw65",
            ),
        )
        val decoded = PinnedQuickPicks.decode(PinnedQuickPicks.encode(picks))
        assertEquals(2, decoded.size)
        assertEquals("Midnight City", decoded[0].title)
        assertEquals("M83", decoded[0].subtitle)
        assertEquals("abc123def45", decoded[0].videoId)
        assertEquals("xyz987uvw65", decoded[1].videoId)
    }

    @Test
    fun pinnedQuickPicksDecodeIsLenient() {
        assertTrue(PinnedQuickPicks.decode(null).isEmpty())
        assertTrue(PinnedQuickPicks.decode("").isEmpty())
        assertTrue(PinnedQuickPicks.decode("garbage").isEmpty())
        // An entry without a videoId or title is skipped.
        val json = """[
            {"videoId":"abc123def45","title":"Good Song","artist":"A"},
            {"title":"No videoId"},
            {"videoId":"xyz987uvw65"}
        ]"""
        val decoded = PinnedQuickPicks.decode(json)
        assertEquals(1, decoded.size)
        assertEquals("Good Song", decoded[0].title)
    }

    @Test
    fun pinnedQuickPicksCapsAtSix() {
        val picks = (1..8).map { i ->
            ShelfItem(
                title = "Song $i",
                subtitle = "Artist",
                thumbnailUrl = null,
                videoId = "videoId$i",
            )
        }
        assertEquals(6, PinnedQuickPicks.decode(PinnedQuickPicks.encode(picks)).size)
        assertEquals(6, PinnedQuickPicks.MAX_PINNED)
    }

    // --- Shelf-title helpers ----------------------------------------------

    @Test
    fun shortsShelfTitles() {
        assertTrue(ContentFilter.isShortsShelf("Shorts"))
        assertTrue(ContentFilter.isShortsShelf("Shorts for you"))
        assertTrue(ContentFilter.isShortsShelf("Trending Shorts"))
        assertFalse(ContentFilter.isShortsShelf("New releases"))
        assertFalse(ContentFilter.isShortsShelf("Top songs"))
    }

    @Test
    fun videosShelfTitles() {
        assertTrue(ContentFilter.isVideosShelf("Videos"))
        assertTrue(ContentFilter.isVideosShelf("  videos  "))
        assertFalse(ContentFilter.isVideosShelf("Music videos"))
        assertFalse(ContentFilter.isVideosShelf("Videos for you"))
    }

    @Test
    fun similarArtistsShelfTitles() {
        assertTrue(ContentFilter.isSimilarArtistsShelf("Similar artists"))
        assertTrue(ContentFilter.isSimilarArtistsShelf("Fans might also like"))
        assertTrue(ContentFilter.isSimilarArtistsShelf("Related artists"))
        assertFalse(ContentFilter.isSimilarArtistsShelf("Top songs"))
        assertFalse(ContentFilter.isSimilarArtistsShelf("Albums"))
    }

    // --- Explicit badge ----------------------------------------------------

    @Test
    fun explicitBadgeDetectedByIconType() {
        val item = JSONObject(
            """{"badges":[{"musicInlineBadgeRenderer":{
                "icon":{"iconType":"MUSIC_EXPLICIT_BADGE"},
                "accessibilityData":{"label":"Explicit"}
            }}]}""",
        )
        assertTrue(InnerTubeParsers.isExplicitBadge(item))
    }

    @Test
    fun explicitBadgeDetectedByLabelOnly() {
        val item = JSONObject(
            """{"badges":[{"musicInlineBadgeRenderer":{
                "accessibilityData":{"label":"Explicit"}
            }}]}""",
        )
        assertTrue(InnerTubeParsers.isExplicitBadge(item))
    }

    @Test
    fun noBadgeDataMeansNotExplicit() {
        assertFalse(InnerTubeParsers.isExplicitBadge(JSONObject("{}")))
        val item = JSONObject(
            """{"badges":[{"musicInlineBadgeRenderer":{
                "icon":{"iconType":"MUSIC_BADGE"},
                "accessibilityData":{"label":"Official"}
            }}]}""",
        )
        assertFalse(InnerTubeParsers.isExplicitBadge(item))
    }
}

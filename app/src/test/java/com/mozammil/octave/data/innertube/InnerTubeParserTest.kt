package com.mozammil.octave.data.innertube

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Parser fixture tests (Slice F, ARCHITECTURE.md §12.2).
 * Real-shaped InnerTube responses (fixtures under
 * `src/test/resources/fixtures/`, shaped like the responses
 * observed live from this VM on 29 Nov 2026) go through the
 * production parsers. When YouTube changes a response shape, the
 * workflow is: capture the new fixture first, watch this test
 * fail, then fix the parser.
 */
class InnerTubeParserTest {

    private fun fixture(name: String): JSONObject =
        JSONObject(
            javaClass.classLoader
                ?.getResourceAsStream("fixtures/$name")
                ?.bufferedReader()?.readText()
                ?: error("missing fixture $name"),
        )

    @Test
    fun searchFixtureParsesSongsArtistsAndAlbums() {
        val result = InnerTubeParsers.parseSearchResponse(fixture("search-lofi.json"))

        assertEquals(2, result.songs.size)
        assertEquals(1, result.artists.size)
        assertEquals(1, result.albums.size)

        val first = result.songs[0]
        assertEquals("abc123def45", first.videoId)
        assertEquals("Midnight City", first.title)
        assertEquals("M83", first.artist)
        assertEquals(204L, first.durationSeconds)
        assertEquals(
            "https://i.ytimg.com/vi/abc123def45/hqdefault.jpg",
            first.thumbnailUrl,
        )

        val second = result.songs[1]
        assertEquals("xyz987uvw65", second.videoId)
        assertEquals("Lo-Fi Beats", second.title)
        assertEquals("Chillhop Music", second.artist)
        assertNull(second.durationSeconds)

        assertEquals("M83", result.artists[0].name)
        assertEquals("UCtR3C9X6pY3p3p3p3p3p3p3", result.artists[0].browseId)
        assertEquals("Hurry Up, We're Dreaming", result.albums[0].title)
        assertEquals("M83", result.albums[0].artist)
        assertEquals("MPREb_abcdef123456", result.albums[0].browseId)
    }

    @Test
    fun searchFixtureSkipsPlaylistCardAndMalformedItems() {
        // The fixture has 6 items: 2 songs, 1 artist, 1 album,
        // 1 playlist, 1 malformed — plus a musicCardShelfRenderer
        // section. Only the 4 modelled items survive.
        val result = InnerTubeParsers.parseSearchResponse(fixture("search-lofi.json"))
        assertEquals(4, result.songs.size + result.artists.size + result.albums.size)
    }

    @Test
    fun searchWithNoContentsReturnsEmptyInsteadOfCrashing() {
        val empty = InnerTubeParsers.parseSearchResponse(JSONObject("{}"))
        assertTrue(empty.songs.isEmpty())
        assertTrue(empty.artists.isEmpty())
        assertTrue(empty.albums.isEmpty())

        val wrongShape = InnerTubeParsers.parseSearchResponse(
            JSONObject("{\"contents\":{\"tabbedSearchResultsRenderer\":{\"tabs\":[]}}}"),
        )
        assertTrue(wrongShape.songs.isEmpty())
    }

    @Test
    fun playerFixtureParsesAllDirectFormatsAndSkipsCipherOnly() {
        val json = fixture("player-visionos.json")
        val formats = InnerTubeParsers.parseStreamingFormats(
            json.getJSONObject("streamingData"),
        )
        // 251 + 140 + 141 (adaptive) + 18 (combined). The
        // signatureCipher-only 251 entry has no direct URL and is skipped.
        assertEquals(listOf(251, 140, 141, 18), formats.map { it.itag })
        val opus = formats.first { it.itag == 251 }
        assertEquals("audio/webm; codecs=\"opus\"", opus.mimeType)
        assertEquals(160_000L, opus.bitrate)
        assertTrue(opus.url.startsWith("https://"))
    }

    @Test
    fun combinedOnlyPlayerFixtureYieldsOnlyItag18() {
        val json = fixture("player-combined-only.json")
        val formats = InnerTubeParsers.parseStreamingFormats(
            json.getJSONObject("streamingData"),
        )
        assertEquals(listOf(18), formats.map { it.itag })
        assertEquals("video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"", formats[0].mimeType)
    }

    @Test
    fun playerFixtureWithNoStreamingDataYieldsNoFormats() {
        val formats = InnerTubeParsers.parseStreamingFormats(JSONObject("{}"))
        assertTrue(formats.isEmpty())
    }

    @Test
    fun browseFixtureParsesShelvesAndSkipsTastebuilder() {
        val result = InnerTubeParsers.parseBrowseShelves(fixture("browse-home.json"))
        assertEquals(2, result.shelves.size)

        val quickPicks = result.shelves[0]
        assertEquals("Quick picks", quickPicks.title)
        assertEquals(2, quickPicks.items.size)
        assertEquals("Chill Mix", quickPicks.items[0].title)
        assertEquals("VLPLchillmix123", quickPicks.items[0].browseId)
        assertEquals("Midnight City", quickPicks.items[1].title)
        assertEquals("abc123def45", quickPicks.items[1].videoId)

        val topSongs = result.shelves[1]
        assertEquals("Top songs", topSongs.title)
        assertEquals(1, topSongs.items.size)
        assertEquals("Midnight City", topSongs.items[0].title)
        assertEquals("abc123def45", topSongs.items[0].videoId)
    }

    @Test
    fun browseWithNoContentsReturnsEmptyInsteadOfCrashing() {
        val result = InnerTubeParsers.parseBrowseShelves(JSONObject("{}"))
        assertTrue(result.shelves.isEmpty())
    }
}

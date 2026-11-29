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
        assertEquals(243L, first.durationSeconds)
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
    fun searchFixtureParsesPlaylistAndSkipsMalformedItems() {
        // The fixture has 6 items: 2 songs, 1 artist, 1 album,
        // 1 playlist, 1 malformed — plus a musicCardShelfRenderer
        // section. Only the malformed item is dropped (Slice 2.6
        // parses playlists into their own search tab).
        val result = InnerTubeParsers.parseSearchResponse(fixture("search-lofi.json"))
        assertEquals(4, result.songs.size + result.artists.size + result.albums.size)
        assertEquals(1, result.playlists.size)
        assertEquals("Chill Playlist", result.playlists[0].title)
        assertEquals("VLPLplaylist123", result.playlists[0].browseId)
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

    // --- Slice 2.6: discovery parsers -----------------------------

    @Test
    fun chartsFixtureParsesShelvesAndCountry() {
        val json = fixture("browse-charts.json")
        val result = InnerTubeParsers.parseBrowseShelves(json)

        // The country-selector shelf has no items and is skipped.
        assertEquals(2, result.shelves.size)
        assertEquals("Genres", result.shelves[0].title)
        assertEquals(2, result.shelves[0].items.size)
        assertEquals("Top albums", result.shelves[1].title)
        assertEquals(2, result.shelves[1].items.size)

        // Genre cards link to real chart playlists.
        val genre = result.shelves[0].items[0]
        assertTrue(genre.isPlaylist)
        assertTrue(genre.browseId?.startsWith("VLPL") == true)

        assertEquals("United States", InnerTubeParsers.parseChartsCountry(json))
    }

    @Test
    fun chartsCountryIsNullWithoutSelector() {
        assertNull(InnerTubeParsers.parseChartsCountry(JSONObject("{}")))
    }

    @Test
    fun moodsFixtureParsesBothGrids() {
        val moods = InnerTubeParsers.parseMoodsAndGenres(fixture("browse-moods.json"))
        assertEquals(13, moods.moods.size)
        assertEquals(27, moods.genres.size)
        assertEquals("Chill", moods.moods[0].name)
        assertEquals("FEmusic_moods_and_genres_category", moods.moods[0].browseId)
        assertTrue(moods.moods[0].params.isNotBlank())

        // The India entry point: the Bollywood & Indian genre.
        val bollywood = moods.bollywoodCategory()
        assertEquals("Bollywood & Indian", bollywood?.name)
        assertTrue(bollywood?.params?.isNotBlank() == true)
    }

    @Test
    fun moodsWithNoContentsReturnsEmptyGrids() {
        val moods = InnerTubeParsers.parseMoodsAndGenres(JSONObject("{}"))
        assertTrue(moods.moods.isEmpty())
        assertTrue(moods.genres.isEmpty())
        assertNull(moods.bollywoodCategory())
    }

    @Test
    fun playlistFixtureParsesHeaderAndTracks() {
        val detail = InnerTubeParsers.parsePlaylistPage(
            "VLRDCLAK5uy_mFR70l_VLFRLP9RaVCz3gqeZv6IbhgMc0",
            fixture("browse-playlist.json"),
        )
        assertEquals("Ishq Hai Sukoon", detail?.title)
        assertEquals("Playlist • 2026 • 50 songs • 3 hours, 4 minutes", detail?.info)
        assertEquals(2, detail?.tracks?.size)
        val first = detail?.tracks?.get(0)
        assertEquals("Ranjha", first?.title)
        assertEquals("B Praak", first?.artist)
        assertEquals("V7LwfY5U5WI", first?.videoId)
        assertEquals(194L, first?.durationSeconds)
    }

    @Test
    fun playlistPageWithNoContentsReturnsNull() {
        assertNull(
            InnerTubeParsers.parsePlaylistPage("VLPLx", JSONObject("{}")),
        )
    }

    @Test
    fun suggestionsFixtureParsesTextAndTopResults() {
        val result = InnerTubeParsers.parseSearchSuggestions(
            fixture("search-suggestions.json"),
        )
        assertEquals(listOf("arijit singh", "arijit singh songs"), result.suggestions)
        // The top result is an artist row with no type label — the
        // pageType carries it (see parseListItem).
        assertEquals(1, result.topResults.artists.size)
        assertEquals("Arijit Singh", result.topResults.artists[0].name)
        assertEquals("UCDxKh1gFWeYsqePvgVzmPoQ", result.topResults.artists[0].browseId)
    }

    @Test
    fun suggestionsWithNoContentsReturnsEmpty() {
        val result = InnerTubeParsers.parseSearchSuggestions(JSONObject("{}"))
        assertTrue(result.suggestions.isEmpty())
        assertTrue(result.topResults.songs.isEmpty())
    }
}

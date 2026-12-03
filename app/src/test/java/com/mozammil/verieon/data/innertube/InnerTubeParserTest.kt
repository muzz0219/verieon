package com.mozammil.verieon.data.innertube

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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

        // YouTube's own per-category colour (1 Dec 2026, live probe):
        // every button carries solid.leftStripeColor — Chill's is
        // 4288988671 (0xFF9E... in ARGB bits, stored signed).
        assertEquals(4288988671.toInt(), moods.moods[0].stripeColor)
        assertTrue(moods.moods.all { it.stripeColor != null })
        assertTrue(moods.genres.all { it.stripeColor != null })
    }

    @Test
    fun searchTopResultCardParsesAsFirstResult() {
        // Live shape (1 Dec 2026 probe, "Teri meri kahani"): the
        // musicCardShelfRenderer IS the Top result — Arijit Singh's
        // version — which the old parser dropped entirely.
        val json = JSONObject(
            """
            {
              "contents": {
                "tabbedSearchResultsRenderer": {
                  "tabs": [{
                    "tabRenderer": {
                      "content": {
                        "sectionListRenderer": {
                          "contents": [{
                            "musicCardShelfRenderer": {
                              "title": {"runs": [{"text": "Teri Meri Kahaani"}]},
                              "subtitle": {"runs": [{"text": "Song"}, {"text": " • "}, {"text": "Arijit Singh"}]},
                              "thumbnail": {"musicThumbnailRenderer": {"thumbnail": {"thumbnails": [
                                {"url": "https://example.com/small.jpg", "width": 60, "height": 60},
                                {"url": "https://example.com/large.jpg", "width": 226, "height": 226}
                              ]}}},
                              "onTap": {"watchEndpoint": {"videoId": "TiP72S9tf7o"}}
                            }
                          }]
                        }
                      }
                    }
                  }]
                }
              }
            }
            """.trimIndent(),
        )
        val top = InnerTubeParsers.parseSearchResponse(json).topResult
        assertNotNull(top)
        assertEquals("TiP72S9tf7o", top?.videoId)
        assertEquals("Teri Meri Kahaani", top?.title)
        assertEquals("Arijit Singh", top?.artist)
        assertEquals("https://example.com/large.jpg", top?.thumbnailUrl)
    }

    @Test
    fun searchTopResultSkipsHeaderOnlyCard() {
        // The lofi fixture's card shelf has a header only — no
        // watchable videoId — so it is not a Top result (same rule
        // that skips a Radio card).
        assertNull(InnerTubeParsers.parseSearchResponse(fixture("search-lofi.json")).topResult)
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

    // Hotfix 2.2, Job 5 — the user's "binte dil" screenshot showed 5
    // empty suggestion rows. The live response for that exact query
    // (fixture captured 30 Nov 2026, tracking params stripped) must
    // yield the real completion texts, and the top-result rows must
    // parse too. If the server ever changes this shape, this test
    // fails first — before the dropdown goes blank again.
    @Test
    fun binteDilSuggestionsParseRealText() {
        val result = InnerTubeParsers.parseSearchSuggestions(
            fixture("search-suggestions-binte-dil.json"),
        )
        assertEquals(
            listOf(
                "binte dil",
                "binte dil slowed",
                "binte dil arabic",
                "binte dil karaoke",
                "binte dil arabic version",
                "binte dil english translation",
            ),
            result.suggestions,
        )
        // The typed query itself is in the list — SuggestionRanking
        // drops it, leaving the 5 rows the screenshot showed (empty).
        assertEquals(2, result.topResults.songs.size)
        val first = result.topResults.songs[0]
        assertEquals("Binte Dil", first.title)
        assertEquals("Arijit Singh, Sanjay Leela Bhansali & A.M. Turaz", first.artist)
        assertEquals("219M plays", first.viewCount)
        // A video row whose second column is only a count has no
        // artist — the count must not masquerade as one.
        val second = result.topResults.songs[1]
        assertEquals("Binte Dil (slowed to perfection) Arijit Singh", second.title)
        assertEquals("", second.artist)
        assertEquals("101K views", second.viewCount)
    }

    // Hotfix 2.2, Job 8 — live /search rows for "binte dil": a Song
    // carries its count in a third flex column, a Video carries it as
    // the last segment of column 1. Either way the artist must come
    // back clean and the count must land in viewCount — never glued
    // onto the artist ("… & A.M. Turaz219M plays").
    //
    // Dec 2026, Videos search tab: "Video" rows are their own list
    // now, not songs. The fixture's 5 items split into 2 songs,
    // 2 videos and 1 artist.
    @Test
    fun binteDilSearchKeepsArtistAndCountSeparate() {
        val result = InnerTubeParsers.parseSearchResponse(
            fixture("search-binte-dil.json"),
        )
        assertEquals(2, result.songs.size)
        assertEquals(2, result.videos.size)
        assertEquals(1, result.artists.size)

        val song = result.songs[0]
        assertEquals("Binte Dil", song.title)
        assertEquals("Arijit Singh, Sanjay Leela Bhansali & A.M. Turaz", song.artist)
        assertEquals("219M plays", song.viewCount)

        val video = result.videos[0]
        assertEquals("Binte Dil", video.title)
        assertEquals("Sanjay Leela Bhansali, Turaz & Arijit Singh", video.artist)
        assertEquals("29M views", video.viewCount)

        val ugc = result.videos[1]
        assertEquals("Thirsty Farhan", ugc.artist)
        assertEquals("448 views", ugc.viewCount)

        val bulleya = result.songs[1]
        assertEquals("Pritam, Amit Mishra & Shilpa Rao", bulleya.artist)
        assertEquals("721M plays", bulleya.viewCount)

        assertEquals("Arijit Singh", result.artists[0].name)
    }

    @Test
    fun runsToTextKeepsBulletSeparatorBetweenArtistAndCount() {
        val runs = listOf(
            InnerTubeParsers.TextRun("Arijit Singh", "MUSIC_PAGE_TYPE_ARTIST"),
            InnerTubeParsers.TextRun(", ", null),
            InnerTubeParsers.TextRun("Sanjay Leela Bhansali", "MUSIC_PAGE_TYPE_ARTIST"),
            InnerTubeParsers.TextRun(" & ", null),
            InnerTubeParsers.TextRun("A.M. Turaz", null),
            InnerTubeParsers.TextRun(" • ", null),
            InnerTubeParsers.TextRun("219M plays", null),
        )
        assertEquals(
            "Arijit Singh, Sanjay Leela Bhansali & A.M. Turaz • 219M plays",
            InnerTubeParsers.runsToText(runs),
        )
        assertEquals(
            "Arijit Singh, Sanjay Leela Bhansali & A.M. Turaz",
            InnerTubeParsers.artistFromRuns(runs),
        )
        assertEquals("219M plays", InnerTubeParsers.countFromRuns(runs))
    }

    @Test
    fun countOnlyColumnHasNoArtist() {
        // nameRuns, as parseListItem passes them: the "Video" type
        // label is already dropped, so the only segment is the count.
        val runs = listOf(
            InnerTubeParsers.TextRun(" • ", null),
            InnerTubeParsers.TextRun("101K views", null),
        )
        assertEquals("", InnerTubeParsers.artistFromRuns(runs))
        assertEquals("101K views", InnerTubeParsers.countFromRuns(runs))
    }
}

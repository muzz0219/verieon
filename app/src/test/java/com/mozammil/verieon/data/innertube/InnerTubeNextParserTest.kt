package com.mozammil.verieon.data.innertube

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `/next` radio parsing (queue-echo-rea.md §3A). Fixtures are trimmed
 * real responses captured live from this VM on 30 Nov 2026 (curl,
 * WEB_REMIX): the RDAMVM radio page for "Faded" (Alan Walker) and
 * one continuation page for the same radio.
 */
class InnerTubeNextParserTest {

    private fun fixture(name: String): JSONObject {
        val text = javaClass.classLoader
            ?.getResourceAsStream("fixtures/$name")
            ?.bufferedReader()?.readText()
            ?: error("missing fixture $name")
        return JSONObject(text)
    }

    @Test
    fun `radio page parses tracks current index and continuation`() {
        val page = InnerTubeParsers.parseNextPage(
            fixture("next_radio_fixture.json"),
            seedVideoId = "60ItHLz5WEA",
        )
        assertEquals(3, page.tracks.size)
        // The seed is first and selected.
        assertEquals("60ItHLz5WEA", page.tracks[0].videoId)
        assertEquals("Faded", page.tracks[0].title)
        assertEquals("Alan Walker", page.tracks[0].artist)
        assertEquals(0, page.currentIndex)
        // A real continuation token for the next page.
        assertTrue(page.continuation?.isNotBlank() == true)
        // Byline counts never glue onto the artist; duration parses.
        assertEquals("Alone", page.tracks[1].title)
        assertEquals("Alan Walker", page.tracks[1].artist)
        assertEquals("1.5B views", page.tracks[1].viewCount)
        assertEquals(164L, page.tracks[1].durationSeconds)
        assertEquals(213L, page.tracks[0].durationSeconds)
    }

    @Test
    fun `continuation page parses without a selected row`() {
        val page = InnerTubeParsers.parseNextPage(
            fixture("next_continuation_fixture.json"),
        )
        assertEquals(2, page.tracks.size)
        assertEquals("2i2khp_npdE", page.tracks[0].videoId)
        assertEquals(0, page.currentIndex)
        assertTrue(page.continuation?.isNotBlank() == true)
    }

    @Test
    fun `missing panel yields an empty page never a crash`() {
        val page = InnerTubeParsers.parseNextPage(JSONObject("{}"))
        assertTrue(page.tracks.isEmpty())
        assertEquals(0, page.currentIndex)
        assertNull(page.continuation)
    }

    @Test
    fun `automix preview rows are skipped`() {
        // A plain /next with only a videoId returns the seed plus an
        // automixPreviewVideoRenderer row — the parser must not
        // mistake it for a song.
        val json = JSONObject(
            """
            {
              "contents": {
                "singleColumnMusicWatchNextResultsRenderer": {
                  "tabbedRenderer": {
                    "watchNextTabbedResultsRenderer": {
                      "tabs": [{
                        "tabRenderer": {
                          "content": {
                            "musicQueueRenderer": {
                              "content": {
                                "playlistPanelRenderer": {
                                  "contents": [
                                    {
                                      "playlistPanelVideoRenderer": {
                                        "title": {"runs": [{"text": "Seed Song"}]},
                                        "longBylineText": {"runs": [{"text": "Seed Artist"}]},
                                        "videoId": "seed1",
                                        "selected": true
                                      }
                                    },
                                    {
                                      "automixPreviewVideoRenderer": {
                                        "content": {
                                          "automixPlaylistVideoRenderer": {
                                            "automixMode": "AUTOMIX_MODE_DEFAULT_ON"
                                          }
                                        }
                                      }
                                    }
                                  ]
                                }
                              }
                            }
                          }
                        }
                      }]
                    }
                  }
                }
              }
            }
            """.trimIndent(),
        )
        val page = InnerTubeParsers.parseNextPage(json, seedVideoId = "seed1")
        assertEquals(1, page.tracks.size)
        assertEquals("seed1", page.tracks[0].videoId)
        assertEquals(0, page.currentIndex)
    }
}

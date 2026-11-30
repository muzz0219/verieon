package com.mozammil.verieon.data.innertube

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * fix/account-system: library-playlist parsing from the
 * FEmusic_library_corpus page shape (two-row items with VL
 * browseIds, nested anywhere in the tree).
 */
class LibraryPlaylistsParserTest {

    private fun libraryPageJson(): String = """
        {
          "contents": {
            "singleColumnBrowseResultsRenderer": {
              "tabs": [{
                "tabRenderer": {
                  "content": {
                    "sectionListRenderer": {
                      "contents": [
                        {"musicTwoRowItemRenderer": {
                          "title": {"runs": [{"text": "Liked Mix"}]},
                          "subtitle": {"runs": [{"text": "Playlist • 42 songs"}]},
                          "navigationEndpoint": {"browseEndpoint": {"browseId": "VLPL1"}}
                        }},
                        {"musicTwoRowItemRenderer": {
                          "title": {"runs": [{"text": "Liked Mix"}]},
                          "subtitle": {"runs": [{"text": "Playlist • 42 songs"}]},
                          "navigationEndpoint": {"browseEndpoint": {"browseId": "VLPL1"}}
                        }},
                        {"musicTwoRowItemRenderer": {
                          "title": {"runs": [{"text": "Road Trip"}]},
                          "subtitle": {"runs": [{"text": "Playlist • 10 songs"}]},
                          "navigationEndpoint": {"browseEndpoint": {"browseId": "VLPL2"}}
                        }},
                        {"musicTwoRowItemRenderer": {
                          "title": {"runs": [{"text": "Some Artist"}]},
                          "subtitle": {"runs": [{"text": "Artist"}]},
                          "navigationEndpoint": {"browseEndpoint": {"browseId": "UC123"}}
                        }}
                      ]
                    }
                  }
                }
              }]
            }
          }
        }
    """.trimIndent()

    @Test
    fun `collects VL playlists nested in shelves and dedupes`() {
        val playlists = InnerTubeParsers.parseLibraryPlaylists(
            JSONObject(libraryPageJson()),
        )
        assertEquals(2, playlists.size)
        assertEquals("VLPL1", playlists[0].browseId)
        assertEquals("Liked Mix", playlists[0].title)
        assertEquals("Playlist • 42 songs", playlists[0].subtitle)
        assertEquals("VLPL2", playlists[1].browseId)
        assertEquals("Road Trip", playlists[1].title)
    }

    @Test
    fun `empty page returns empty list`() {
        assertTrue(InnerTubeParsers.parseLibraryPlaylists(JSONObject()).isEmpty())
        assertTrue(
            InnerTubeParsers.parseLibraryPlaylists(
                JSONObject("{\"contents\": {}}"),
            ).isEmpty(),
        )
    }
}

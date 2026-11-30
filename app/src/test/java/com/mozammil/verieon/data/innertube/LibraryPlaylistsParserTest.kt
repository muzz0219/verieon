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

    private fun twoRowItem(browseId: String, title: String, subtitle: String): JSONObject =
        JSONObject(
            """
            {"musicTwoRowItemRenderer": {
              "title": {"runs": [{"text": "$title"}]},
              "subtitle": {"runs": [{"text": "$subtitle"}]},
              "navigationEndpoint": {"browseEndpoint": {"browseId": "$browseId"}}
            }}
            """.trimIndent(),
        )

    @Test
    fun `collects VL playlists nested in shelves and dedupes`() {
        val root = JSONObject().apply {
            put(
                "contents",
                JSONObject().apply {
                    put(
                        "singleColumnBrowseResultsRenderer",
                        JSONObject().apply {
                            put(
                                "tabs",
                                org.json.JSONArray().put(
                                    JSONObject().apply {
                                        put(
                                            "tabRenderer",
                                            JSONObject().apply {
                                                put(
                                                    "content",
                                                    JSONObject().apply {
                                                        put(
                                                            "sectionListRenderer",
                                                            JSONObject().apply {
                                                                put(
                                                                    "contents",
                                                                    org.json.JSONArray()
                                                                        .put(twoRowItem("VLPL1", "Liked Mix", "Playlist • 42 songs"))
                                                                        .put(twoRowItem("VLPL1", "Liked Mix", "Playlist • 42 songs"))
                                                                        .put(twoRowItem("VLPL2", "Road Trip", "Playlist • 10 songs"))
                                                                        // Not a playlist: an artist row must be ignored.
                                                                        .put(twoRowItem("UC123", "Some Artist", "Artist")),
                                                                ),
                                                            },
                                                        )
                                                    },
                                                )
                                            },
                                        )
                                    },
                                ),
                            )
                        },
                    )
                },
            )
        }
        val playlists = InnerTubeParsers.parseLibraryPlaylists(root)
        assertEquals(2, playlists.size)
        assertEquals("VLPL1", playlists[0].browseId)
        assertEquals("Liked Mix", playlists[0].title)
        assertEquals("Playlist • 42 songs", playlists[0].subtitle)
        assertEquals("VLPL2", playlists[1].browseId)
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

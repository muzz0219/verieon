package com.mozammil.verieon.data.innertube

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Redesign Stage 2b — the Charts ranked list needs real play counts
 * and durations on [com.mozammil.verieon.model.ShelfItem]. These tests
 * prove the list-row parser extracts both from a real-shaped
 * `musicResponsiveListItemRenderer` — and that a row without them
 * yields nulls, so the UI hides the count column instead of
 * inventing a number.
 */
class ShelfItemPlayCountTest {

    private fun listItemJson(
        title: String,
        column1Runs: String,
        fixedDuration: String?,
    ): JSONObject {
        val fixedColumns = if (fixedDuration == null) {
            "[]"
        } else {
            """[{
                "musicResponsiveListItemFixedColumnRenderer": {
                    "text": { "runs": [{ "text": "$fixedDuration" }] }
                }
            }]"""
        }
        return JSONObject(
            """
            {
                "thumbnail": {
                    "musicThumbnailRenderer": {
                        "thumbnail": {
                            "thumbnails": [
                                { "url": "https://i.ytimg.com/vi/vid1/hqdefault.jpg", "width": 60 },
                                { "url": "https://i.ytimg.com/vi/vid1/maxresdefault.jpg", "width": 1280 }
                            ]
                        }
                    }
                },
                "overlay": {
                    "musicItemThumbnailOverlayRenderer": {
                        "content": {
                            "musicPlayButtonRenderer": {
                                "playNavigationEndpoint": {
                                    "watchEndpoint": { "videoId": "vid1" }
                                }
                            }
                        }
                    }
                },
                "flexColumns": [
                    {
                        "musicResponsiveListItemFlexColumnRenderer": {
                            "text": { "runs": [{ "text": "$title" }] }
                        }
                    },
                    {
                        "musicResponsiveListItemFlexColumnRenderer": {
                            "text": { "runs": $column1Runs }
                        }
                    }
                ],
                "fixedColumns": $fixedColumns
            }
            """.trimIndent(),
        )
    }

    @Test
    fun `list row extracts the real play count and fixed-column duration`() {
        val item = InnerTubeParsers.parseListItemAsShelfItem(
            listItemJson(
                title = "Neon Pulse",
                column1Runs = """[
                    { "text": "Kyra Vale" },
                    { "text": " • " },
                    { "text": "219M plays" }
                ]""",
                fixedDuration = "3:24",
            ),
        )!!
        assertEquals("Neon Pulse", item.title)
        assertEquals("vid1", item.videoId)
        // The count is its own field now — the subtitle keeps the
        // artist, and the ranked list strips the count from it.
        assertEquals("219M plays", item.playCount)
        assertEquals(204L, item.durationSeconds)
    }

    @Test
    fun `list row without a count or duration yields nulls, never invented numbers`() {
        val item = InnerTubeParsers.parseListItemAsShelfItem(
            listItemJson(
                title = "Quiet Song",
                column1Runs = """[{ "text": "Some Artist" }]""",
                fixedDuration = null,
            ),
        )!!
        assertNull(item.playCount)
        assertNull(item.durationSeconds)
        assertEquals("Some Artist", item.subtitle)
    }

    @Test
    fun `count in the third flex column is picked up too`() {
        val json = listItemJson(
            title = "Deep Teal Night",
            column1Runs = """[{ "text": "Nova & Roe" }]""",
            fixedDuration = null,
        )
        // Third flex column carrying the count, as search results do.
        json.getJSONArray("flexColumns").put(
            JSONObject(
                """
                {
                    "musicResponsiveListItemFlexColumnRenderer": {
                        "text": { "runs": [{ "text": "7.8k plays" }] }
                    }
                }
                """.trimIndent(),
            ),
        )
        val item = InnerTubeParsers.parseListItemAsShelfItem(json)!!
        assertEquals("7.8k plays", item.playCount)
    }
}

package com.mozammil.verieon.domain.discovery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Echo Find (fix/features-discovery): AudD reply parsing — a null result is a no-match, never an error. */
class SongRecognitionTest {

    @Test
    fun `a success reply parses to a match`() {
        val body = """
            {"status":"success","result":{
              "artist":"Adele","title":"Hello","album":"25","score":96,
              "spotify":{"external_urls":{"spotify":"https://open.spotify.com/track/x"}},
              "apple_music":{"url":"https://music.apple.com/x"}
            }}
        """.trimIndent()
        val match = parseAudDResponse(body).getOrThrow()
        assertEquals("Hello", match?.title)
        assertEquals("Adele", match?.artist)
        assertEquals("25", match?.album)
        assertEquals(96, match?.score)
        assertEquals("https://open.spotify.com/track/x", match?.links?.get("spotify"))
    }

    @Test
    fun `a null result is a real no-match`() {
        val body = """{"status":"success","result":null}"""
        assertNull(parseAudDResponse(body).getOrThrow())
    }

    @Test
    fun `a result without title or artist is a no-match`() {
        val body = """{"status":"success","result":{"artist":"","title":""}}"""
        assertNull(parseAudDResponse(body).getOrThrow())
    }

    @Test
    fun `an error status is a service error, never a match`() {
        val body = """{"status":"error","error":{"error_code":900,"error_message":"No api token passed"}}"""
        val result = parseAudDResponse(body)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("No api token passed"))
    }

    @Test
    fun `malformed JSON is a service error`() {
        assertTrue(parseAudDResponse("not json at all").isFailure)
    }

    @Test
    fun `missing score stays null instead of inventing one`() {
        val body = """{"status":"success","result":{"artist":"A","title":"B"}}"""
        val match = parseAudDResponse(body).getOrThrow()
        assertNull(match?.score)
        assertTrue(match?.links.isNullOrEmpty())
    }
}

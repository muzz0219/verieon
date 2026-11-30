package com.mozammil.verieon.data.lastfm

import com.mozammil.verieon.data.lastfm.LastFmClient.SimilarResult
import com.mozammil.verieon.model.Track
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Last.fm default-key client (30 Nov 2026) — the Brain's external
 * signal. Parse + matching only; no real network in tests. A
 * blank key means EMPTY with no call at all.
 */
class LastFmClientTest {

    private fun track(title: String, artist: String): Track =
        Track("id-$title", title, artist, null, null, null)

    @Test
    fun parseTrackSimilarExtractsNameAndArtist() {
        val body = """
            {"similartracks":{"track":[
              {"name":"Tum Hi Ho","artist":{"name":"Arijit Singh"}},
              {"name":"Channa Mereya","artist":{"name":"Arijit Singh"}}
            ]}}
        """.trimIndent()
        val pairs = LastFmClient.parseTrackSimilarResponse(body)
        assertEquals(2, pairs.size)
        assertEquals("Tum Hi Ho" to "Arijit Singh", pairs[0])
        assertEquals("Channa Mereya" to "Arijit Singh", pairs[1])
    }

    @Test
    fun parseTrackSimilarErrorObjectIsEmpty() {
        // Last.fm answers {"error":6,"message":"Track not found"} for unknown songs.
        val pairs = LastFmClient.parseTrackSimilarResponse(
            """{"error":6,"message":"Track not found"}""",
        )
        assertTrue(pairs.isEmpty())
    }

    @Test
    fun parseTrackSimilarMalformedIsEmpty() {
        assertTrue(LastFmClient.parseTrackSimilarResponse("not json").isEmpty())
        assertTrue(LastFmClient.parseTrackSimilarResponse("{}").isEmpty())
    }

    @Test
    fun parseArtistSimilarExtractsNames() {
        val body = """
            {"similarartists":{"artist":[
              {"name":"Shreya Ghoshal","match":"0.9"},
              {"name":"Sonu Nigam","match":"0.7"}
            ]}}
        """.trimIndent()
        assertEquals(
            listOf("Shreya Ghoshal", "Sonu Nigam"),
            LastFmClient.parseArtistSimilarResponse(body),
        )
    }

    @Test
    fun parseArtistSimilarMalformedIsEmpty() {
        assertTrue(LastFmClient.parseArtistSimilarResponse("nope").isEmpty())
    }

    @Test
    fun similarTrackMatchesDespiteYouTubeTitleSuffix() {
        // Last.fm stores "Chuttamalle"; YouTube Music carries "(From 'Devara')".
        val result = SimilarResult.fromPairs(
            listOf("Chuttamalle" to "Anirudh Ravichander"),
        )
        assertTrue(
            result.isSimilarTrack(
                track("Chuttamalle (From 'Devara')", "Anirudh Ravichander"),
            ),
        )
        assertFalse(
            result.isSimilarTrack(track("Some Other Song", "Anirudh Ravichander")),
        )
    }

    @Test
    fun similarArtistMatchesPrimaryArtistOnly() {
        val result = SimilarResult.fromArtists(listOf("Arijit Singh"))
        assertTrue(
            result.isSimilarArtist(
                track("Tum Hi Ho", "Arijit Singh, Sanjay Leela Bhansali"),
            ),
        )
        assertFalse(result.isSimilarArtist(track("Song", "Sonu Nigam")))
    }

    @Test
    fun normalizeArtistNameDropsFeatAndSecondArtist() {
        assertEquals("arijitsingh", LastFmClient.normalizeArtistName("Arijit Singh"))
        assertEquals("arijitsingh", LastFmClient.normalizeArtistName("Arijit Singh, Pritam"))
        assertEquals("arijitsingh", LastFmClient.normalizeArtistName("Arijit Singh feat. Neha Kakkar"))
    }

    @Test
    fun blankKeyReturnsEmptyWithoutNetwork() = runBlocking {
        // A plain client with no interceptor: any real call would
        // throw — EMPTY must come back with no call at all.
        val client = LastFmClient(OkHttpClient(), apiKey = "")
        assertEquals(SimilarResult.EMPTY, client.similarFor("Arijit Singh", "Tum Hi Ho"))
    }
}

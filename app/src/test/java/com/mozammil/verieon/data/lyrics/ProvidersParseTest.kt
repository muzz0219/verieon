package com.mozammil.verieon.data.lyrics

import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Provider response parsing (pure — fixtures are small samples of
 * the real public API responses, verified live 1 Dec 2026 where
 * noted in each provider's class doc).
 */
class ProvidersParseTest {

    private val request = LyricsRequest(
        artist = "Rick Astley",
        title = "Never Gonna Give You Up",
        album = null,
        durationSeconds = 213,
        videoId = "dQw4w9WgXcQ",
    )

    // ------------------------------------------------------------------
    // KuGou
    // ------------------------------------------------------------------

    @Test
    fun kugouSearchPicksTitleAndDurationMatch() {
        val body = """
            {"status":1,"data":{"info":[
              {"hash":"wronghash","songname":"Other Song","duration":300},
              {"hash":"goodhash","songname":"Never Gonna Give You Up","duration":213},
              {"hash":"thirdhash","songname":"Never Gonna Give You Up","duration":180}
            ]}}
        """.trimIndent()
        assertEquals("goodhash", KuGouLyricsProvider.parseSearchResponse(body, request))
    }

    @Test
    fun kugouSearchFallsBackToFirstResult() {
        val body = """{"status":1,"data":{"info":[{"hash":"onlyhash","songname":"Something Else"}]}}"""
        assertEquals("onlyhash", KuGouLyricsProvider.parseSearchResponse(body, request))
        assertNull(KuGouLyricsProvider.parseSearchResponse("""{"data":{"info":[]}}""", request))
    }

    @Test
    fun kugouCandidateAcceptsAllAccessKeySpellings() {
        val array = """{"candidates":[{"id":"111","accesskey":"AAA"},{"id":"222","accessKey":"BBB"}]}"""
        assertEquals("111" to "AAA", KuGouLyricsProvider.parseCandidateResponse(array))
        val flat = """{"id":"333","access_key":"CCC"}"""
        assertEquals("333" to "CCC", KuGouLyricsProvider.parseCandidateResponse(flat))
        assertNull(KuGouLyricsProvider.parseCandidateResponse("""{"candidates":[]}"""))
    }

    @Test
    fun kugouDownloadDecodesBase64Lrc() {
        val lrc = "[00:19.31]We're no strangers to love\n[00:23.03]You know the rules"
        val encoded = Base64.getEncoder().encodeToString(lrc.toByteArray(Charsets.UTF_8))
        val parsed = KuGouLyricsProvider.parseDownloadResponse("""{"content":"$encoded"}""")
        assertEquals(lrc, parsed)
    }

    // ------------------------------------------------------------------
    // BetterLyrics
    // ------------------------------------------------------------------

    @Test
    fun betterLyricsTtmlParsesToWordTimedLines() {
        val body = """{"ttml":"<tt xmlns=\"http://www.w3.org/ns/ttml\"><body><div><p begin=\"00:00:01.000\"><span begin=\"00:00:01.000\">Hi</span></p></div></body></tt>"}"""
        val data = BetterLyricsProvider.parseTtmlResponse(body)
        assertEquals(1, data?.syncedLines?.size)
        assertEquals("Hi", data?.syncedLines?.get(0)?.text)
        assertEquals("betterlyrics", data?.provider)
    }

    @Test
    fun betterLyricsLrcParsesToLines() {
        val body = """{"lyrics":"[00:19.31]We're no strangers to love\n[00:23.03]You know the rules"}"""
        val data = BetterLyricsProvider.parseLrcResponse(body)
        assertEquals(2, data?.syncedLines?.size)
        assertEquals(19310L, data?.syncedLines?.get(0)?.startMs)
    }

    // ------------------------------------------------------------------
    // SimpMusic (lenient parser — success shape unobservable past the 403)
    // ------------------------------------------------------------------

    @Test
    fun simpMusicParsesLrcFromLenientFields() {
        val data = SimpMusicProvider.parseResponse(
            """{"data":{"lyrics":"[00:01.00] First line\n[00:05.00] Second line"}}""",
        )
        assertEquals(2, data?.syncedLines?.size)
        assertEquals("simpmusic", data?.provider)
        assertNull(SimpMusicProvider.parseResponse("""{"data":{}}"""))
    }

    // ------------------------------------------------------------------
    // YouLyPlus
    // ------------------------------------------------------------------

    @Test
    fun youLyPlusGroupsSegmentsIntoLines() {
        val body = """
            {"type":"syllable","lyrics":[
              {"time":1000,"duration":500,"text":"Hel","isLineEnding":0},
              {"time":1500,"duration":500,"text":"lo ","isLineEnding":0},
              {"time":2000,"duration":500,"text":"world","isLineEnding":1},
              {"time":3000,"duration":500,"text":"Next","isLineEnding":1}
            ]}
        """.trimIndent()
        val data = YouLyPlusProvider.parseResponse(body)
        assertEquals(2, data?.syncedLines?.size)
        assertEquals("Hello world", data?.syncedLines?.get(0)?.text)
        assertEquals(1000L, data?.syncedLines?.get(0)?.startMs)
        assertEquals(3, data?.syncedLines?.get(0)?.words?.size)
        assertEquals("Next", data?.syncedLines?.get(1)?.text)
        assertEquals("youlyplus", data?.provider)
        assertNull(YouLyPlusProvider.parseResponse("""{"type":"None","lyrics":[]}"""))
    }

    // ------------------------------------------------------------------
    // Paxsenix
    // ------------------------------------------------------------------

    @Test
    fun paxsenixSearchPicksMatchingTrackId() {
        val body = """
            {"resultCount":2,"results":[
              {"trackId":111,"trackName":"Other Song","artistName":"Someone","trackTimeMillis":200000},
              {"trackId":1773293184,"trackName":"Never Gonna Give You Up","artistName":"Rick Astley","trackTimeMillis":213000}
            ]}
        """.trimIndent()
        assertEquals(1773293184L, PaxsenixProvider.parseSearchResponse(body, request))
    }

    @Test
    fun paxsenixLyricsUnwrapsJsonEnvelopeAndRawTtml() {
        val ttml = "<tt xmlns=\"http://www.w3.org/ns/ttml\"><body><div><p begin=\"00:00:01.000\">Line one</p></div></body></tt>"
        val escaped = ttml.replace("\"", "\\\"")
        val data = PaxsenixProvider.parseLyricsResponse("""{"type":"TTML","content":"$escaped"}""")
        assertEquals(1, data?.syncedLines?.size)
        assertEquals("Line one", data?.syncedLines?.get(0)?.text)
        assertEquals("paxsenix", data?.provider)
        val raw = PaxsenixProvider.parseLyricsResponse("\uFEFF$ttml")
        assertEquals("Line one", raw?.syncedLines?.get(0)?.text)
    }

    @Test
    fun paxsenixLyricsFallsBackToLrc() {
        val data = PaxsenixProvider.parseLyricsResponse(
            """{"lyrics":"[00:01.00] Plain LRC line"}""",
        )
        assertEquals(1, data?.syncedLines?.size)
    }

    // ------------------------------------------------------------------
    // Unison
    // ------------------------------------------------------------------

    @Test
    fun unisonParsesTtmlWithAttribution() {
        val ttml = "<tt xmlns=\"http://www.w3.org/ns/ttml\"><body><div><p begin=\"00:00:01.000\">Explorer line</p></div></body></tt>"
        val escaped = ttml.replace("\"", "\\\"")
        val body = """{"success":true,"data":{"lyrics":"$escaped","format":"ttml","submitter":{"displayName":"boidu","keyId":"k1"}}}"""
        val data = UnisonProvider.parseResponse(body, "Ugr4KKK_SqY")
        assertEquals(1, data?.syncedLines?.size)
        assertEquals("unison", data?.provider)
        assertTrue(data?.attribution?.contains("Lyrics from Unison") == true)
        assertTrue(data?.attribution?.contains("boidu") == true)
        assertNull(UnisonProvider.parseResponse("""{"success":false,"data":{}}""", "x"))
    }

    // ------------------------------------------------------------------
    // YouTube timedtext
    // ------------------------------------------------------------------

    @Test
    fun youTubeTrackListParsesManualAndAsr() {
        val xml = """<transcript_list><track lang_code="en" name="English" kind="asr"/><track lang_code="en" name="English"/><track lang_code="hi" name="Hindi"/></transcript_list>"""
        val tracks = YouTubeTimedTextProvider.parseTrackList(xml)
        assertEquals(3, tracks.size)
        assertEquals("asr", tracks[0].kind)
        assertEquals("", tracks[1].kind)
    }

    @Test
    fun youTubeJson3MergesSegmentsAndDropsStageDirections() {
        val body = """
            {"events":[
              {"tStartMs":1000,"dDurationMs":2000,"segs":[{"utf8":"Hello "},{"utf8":"world"}]},
              {"tStartMs":3000,"dDurationMs":1000,"segs":[{"utf8":"[Music]"}]},
              {"tStartMs":4000,"dDurationMs":1000,"segs":[{"utf8":"Second line"}]}
            ]}
        """.trimIndent()
        val data = YouTubeTimedTextProvider.parseJson3Response(body, "youtube-subtitles")
        assertEquals(2, data?.syncedLines?.size)
        assertEquals("Hello world", data?.syncedLines?.get(0)?.text)
        assertEquals(1000L, data?.syncedLines?.get(0)?.startMs)
        assertEquals("Second line", data?.syncedLines?.get(1)?.text)
        assertEquals("youtube-subtitles", data?.provider)
    }
}

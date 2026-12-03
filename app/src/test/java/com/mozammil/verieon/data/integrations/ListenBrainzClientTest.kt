package com.mozammil.verieon.data.integrations

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ListenBrainz client + observer rules (Integrations leftover,
 * 1 Dec 2026 — Echo settings #331–332). The submit-listens JSON
 * shape and the validate-token parsing are checked against the
 * public ListenBrainz API docs; the scrobble rule is the same
 * half-or-4-minutes rule Last.fm documents.
 */
class ListenBrainzClientTest {

    @Test
    fun submitListenJsonShape() {
        val json = JSONObject(
            ListenBrainzClient.buildSubmitListenJson(
                trackTitle = "Song Title",
                artist = "Some Artist",
                album = "Some Album",
                durationSeconds = 200L,
                listenedAtSeconds = 1_700_000_000L,
            ),
        )
        assertEquals("single", json.getString("listen_type"))
        val listen = json.getJSONArray("payload").getJSONObject(0)
        assertEquals(1_700_000_000L, listen.getLong("listened_at"))
        val metadata = listen.getJSONObject("track_metadata")
        assertEquals("Some Artist", metadata.getString("artist_name"))
        assertEquals("Song Title", metadata.getString("track_name"))
        assertEquals("Some Album", metadata.getString("release_name"))
        val additional = metadata.getJSONObject("additional_info")
        assertEquals(200L, additional.getLong("duration"))
        assertEquals("Verieon", additional.getString("media_player"))
    }

    @Test
    fun submitListenJsonWithoutAlbumOrDuration() {
        val json = JSONObject(
            ListenBrainzClient.buildSubmitListenJson(
                trackTitle = "Song",
                artist = "Artist",
                album = null,
                durationSeconds = null,
                listenedAtSeconds = 100L,
            ),
        )
        val metadata = json.getJSONArray("payload")
            .getJSONObject(0).getJSONObject("track_metadata")
        assertTrue(!metadata.has("release_name"))
        assertTrue(!metadata.getJSONObject("additional_info").has("duration"))
    }

    @Test
    fun validateTokenResponseParsing() {
        assertEquals(
            "mozammil",
            ListenBrainzClient.parseValidateTokenResponse(
                """{"valid": true, "user_name": "mozammil"}""",
            ),
        )
        assertNull(
            ListenBrainzClient.parseValidateTokenResponse(
                """{"valid": false, "user_name": ""}""",
            ),
        )
        assertNull(ListenBrainzClient.parseValidateTokenResponse("not json"))
        assertNull(ListenBrainzClient.parseValidateTokenResponse(""))
    }

    @Test
    fun pendingCodecRoundTrip() {
        val listens = listOf(
            PendingListen(
                videoId = "abc",
                title = "Song",
                artist = "Artist",
                album = "Album",
                durationSeconds = 200L,
                listenedAtSeconds = 1_700_000_000L,
            ),
            PendingListen(
                videoId = "def",
                title = "Other",
                artist = "Other Artist",
                album = null,
                durationSeconds = null,
                listenedAtSeconds = 1_700_000_100L,
            ),
        )
        val decoded = ListenBrainzPendingCodec.decode(
            ListenBrainzPendingCodec.encode(listens),
        )
        assertEquals(listens, decoded)
    }

    @Test
    fun pendingCodecSkipsBadEntries() {
        assertEquals(
            emptyList<PendingListen>(),
            ListenBrainzPendingCodec.decode("not json"),
        )
        assertEquals(
            emptyList<PendingListen>(),
            ListenBrainzPendingCodec.decode(""),
        )
        val decoded = ListenBrainzPendingCodec.decode(
            """[{"videoId":"","title":"x","artist":"y","listenedAtSeconds":1}]""",
        )
        assertEquals(emptyList<PendingListen>(), decoded)
    }

    @Test
    fun scrobbleEligibilityRule() {
        // Half of a 200 s track: 100 s in counts.
        assertTrue(
            ListenBrainzScrobbleObserver.isScrobbleEligible(100_000L, 200_000L),
        )
        assertTrue(
            !ListenBrainzScrobbleObserver.isScrobbleEligible(99_000L, 200_000L),
        )
        // 4-minute cap: a 20-minute track counts at 4 minutes.
        assertTrue(
            ListenBrainzScrobbleObserver.isScrobbleEligible(240_000L, 1_200_000L),
        )
        assertTrue(
            !ListenBrainzScrobbleObserver.isScrobbleEligible(239_000L, 1_200_000L),
        )
        // Tracks shorter than 30 seconds never scrobble.
        assertTrue(
            !ListenBrainzScrobbleObserver.isScrobbleEligible(29_000L, 29_000L),
        )
        // Unknown duration: 4 minutes of play counts.
        assertTrue(
            ListenBrainzScrobbleObserver.isScrobbleEligible(240_000L, 0L),
        )
        // Nothing played yet never counts.
        assertTrue(
            !ListenBrainzScrobbleObserver.isScrobbleEligible(0L, 200_000L),
        )
    }
}

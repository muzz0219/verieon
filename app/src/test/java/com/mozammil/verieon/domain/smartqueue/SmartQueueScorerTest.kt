package com.mozammil.verieon.domain.smartqueue

import com.mozammil.verieon.domain.smartqueue.SmartQueueScorer.ListeningHistory
import com.mozammil.verieon.domain.smartqueue.SmartQueueScorer.ScoreReason
import com.mozammil.verieon.domain.smartqueue.SmartQueueScorer.TrackFeatures
import com.mozammil.verieon.domain.smartqueue.SmartQueueScorer.TrackHistory
import com.mozammil.verieon.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Smart AI Queue — the scorer is pure and deterministic, so it is tested as such. */
class SmartQueueScorerTest {

    private fun track(id: String, artist: String = "Artist A", album: String? = null) = Track(
        videoId = id,
        title = "Song $id",
        artist = artist,
        album = album,
        durationSeconds = 200L,
        thumbnailUrl = "https://example.com/$id.jpg",
    )

    private fun features(
        id: String,
        artist: String = "Artist A",
        album: String? = null,
        genre: String? = null,
        energy: Float? = null,
        tempoBpm: Float? = null,
    ) = TrackFeatures(id, "Song $id", artist, album, genre, energy, tempoBpm)

    private val current = features("now", artist = "Artist A", album = "Album X")

    private fun history(vararg pairs: Pair<String, TrackHistory>) =
        ListeningHistory(mapOf(*pairs))

    // --- Mood / energy closeness ----------------------------------------

    @Test
    fun `close energy beats far energy when both are known`() {
        val calm = features("calm", artist = "Artist B", energy = 0.2f)
        val party = features("party", artist = "Artist B", energy = 0.95f)
        val lowCurrent = features("now", energy = 0.25f)
        val calmScore = SmartQueueScorer.score(calm, lowCurrent, TrackHistory()).score
        val partyScore = SmartQueueScorer.score(party, lowCurrent, TrackHistory()).score
        // A sad/calm song must not be followed by a party song.
        assertTrue(calmScore > partyScore)
        assertTrue(partyScore < 0f)
    }

    @Test
    fun `close energy earns its reason, far energy earns none`() {
        val close = SmartQueueScorer.score(
            features("c", energy = 0.3f), features("now", energy = 0.25f), TrackHistory(),
        )
        assertTrue(close.reasons.contains(ScoreReason.ENERGY_CLOSE))
        val far = SmartQueueScorer.score(
            features("f", energy = 0.9f), features("now", energy = 0.25f), TrackHistory(),
        )
        assertFalse(far.reasons.contains(ScoreReason.ENERGY_CLOSE))
    }

    @Test
    fun `close tempo beats far tempo when both are known`() {
        val current120 = features("now", tempoBpm = 120f)
        val near = SmartQueueScorer.score(
            features("near", tempoBpm = 126f), current120, TrackHistory(),
        )
        val far = SmartQueueScorer.score(
            features("far", tempoBpm = 60f), current120, TrackHistory(),
        )
        assertTrue(near.score > far.score)
        assertTrue(near.reasons.contains(ScoreReason.TEMPO_CLOSE))
        assertFalse(far.reasons.contains(ScoreReason.TEMPO_CLOSE))
    }

    @Test
    fun `unknown energy and tempo contribute nothing and claim nothing`() {
        // The honest fallback: no mood/energy signal exists for these
        // tracks, so the score comes only from artist + history.
        val scored = SmartQueueScorer.score(
            features("x"), current, TrackHistory(playCount = 2),
        )
        assertFalse(scored.reasons.contains(ScoreReason.ENERGY_CLOSE))
        assertFalse(scored.reasons.contains(ScoreReason.TEMPO_CLOSE))
        assertFalse(scored.reasons.contains(ScoreReason.SAME_GENRE))
        // Same artist (+0.25) + 2 plays (+0.10) and nothing else.
        assertEquals(0.35f, scored.score, 0.001f)
    }

    @Test
    fun `same genre only counts when both sides actually carry one`() {
        val withGenre = SmartQueueScorer.score(
            features("g", genre = "Indie"), features("now", genre = "Indie"), TrackHistory(),
        )
        assertTrue(withGenre.reasons.contains(ScoreReason.SAME_GENRE))
        val oneSideBlank = SmartQueueScorer.score(
            features("g", artist = "Artist B", genre = "Indie"),
            features("now", artist = "Artist A"), TrackHistory(),
        )
        assertFalse(oneSideBlank.reasons.contains(ScoreReason.SAME_GENRE))
        assertEquals(0f, oneSideBlank.score, 0.001f)
    }

    // --- Taste: likes, plays, completion ---------------------------------

    @Test
    fun `liked track outranks an otherwise identical unliked track`() {
        val liked = SmartQueueScorer.score(
            features("a"), current, TrackHistory(liked = true),
        )
        val plain = SmartQueueScorer.score(
            features("b"), current, TrackHistory(),
        )
        assertTrue(liked.score > plain.score)
        assertTrue(liked.reasons.contains(ScoreReason.LIKED))
        assertEquals(
            SmartQueueScorer.WEIGHT_LIKED + SmartQueueScorer.WEIGHT_SAME_ARTIST,
            liked.score, 0.001f,
        )
    }

    @Test
    fun `repeats and completion lift the score, capped per play`() {
        val once = SmartQueueScorer.score(
            features("a"), current, TrackHistory(playCount = 1),
        )
        val often = SmartQueueScorer.score(
            features("b"), current,
            TrackHistory(playCount = 10, completedLastPlay = true),
        )
        assertTrue(often.score > once.score)
        assertTrue(often.reasons.contains(ScoreReason.OFTEN_PLAYED))
        assertTrue(often.reasons.contains(ScoreReason.COMPLETED_LAST_PLAY))
        // Play bonus caps at 0.20 even for 10 plays.
        assertEquals(
            SmartQueueScorer.WEIGHT_SAME_ARTIST + 0.20f +
                SmartQueueScorer.WEIGHT_COMPLETED_LAST_PLAY,
            often.score, 0.001f,
        )
    }

    @Test
    fun `same artist outranks a different artist with no other signal`() {
        val same = SmartQueueScorer.score(features("a", artist = "Artist A"), current, TrackHistory())
        val other = SmartQueueScorer.score(features("b", artist = "Artist B"), current, TrackHistory())
        assertTrue(same.score > other.score)
        assertEquals(0f, other.score, 0.001f)
    }

    // --- Skips ------------------------------------------------------------

    @Test
    fun `early skips drag the score down harder than late skips`() {
        val lateSkip = SmartQueueScorer.score(
            features("a", artist = "Artist B"), current, TrackHistory(totalSkips = 1),
        )
        val earlySkip = SmartQueueScorer.score(
            features("b", artist = "Artist B"), current, TrackHistory(totalSkips = 1, earlySkips = 1),
        )
        assertTrue(earlySkip.score < lateSkip.score)
        assertTrue(earlySkip.score < 0f)
    }

    @Test
    fun `repeatedly skipped tracks are excluded from ranking`() {
        val candidates = listOf(track("skipped-3x"), track("skipped-early"), track("fine"))
        val ranked = SmartQueueScorer.rank(
            candidateTracks = candidates,
            current = current,
            history = history(
                "skipped-3x" to TrackHistory(totalSkips = 3),
                "skipped-early" to TrackHistory(totalSkips = 2, earlySkips = 2),
                "fine" to TrackHistory(playCount = 1),
            ),
        )
        assertEquals(listOf("fine"), ranked.map { it.track.videoId })
    }

    @Test
    fun `a single skip does not exclude, only down-ranks`() {
        val ranked = SmartQueueScorer.rank(
            candidateTracks = listOf(track("once"), track("never")),
            current = current,
            history = history("once" to TrackHistory(totalSkips = 1)),
        )
        assertEquals(listOf("never", "once"), ranked.map { it.track.videoId })
    }

    // --- Ranking + manual-queue protection --------------------------------

    @Test
    fun `rank orders by score and never suggests the current or manual-queue tracks`() {
        val candidates = listOf(
            track("liked-same", artist = "Artist A"),
            track("other"),
            track("manual-one"),
            track("now"),
        )
        val ranked = SmartQueueScorer.rank(
            candidateTracks = candidates,
            current = current,
            history = history("liked-same" to TrackHistory(liked = true, playCount = 5)),
            excludeVideoIds = setOf("manual-one"),
        )
        val ids = ranked.map { it.track.videoId }
        assertEquals(listOf("liked-same", "other"), ids)
        assertFalse(ids.contains("now"))
        assertFalse(ids.contains("manual-one"))
    }

    @Test
    fun `rank keeps the original track objects, artwork included`() {
        val ranked = SmartQueueScorer.rank(
            candidateTracks = listOf(track("a")),
            current = current,
            history = history(),
        )
        assertEquals("https://example.com/a.jpg", ranked.single().track.thumbnailUrl)
        assertEquals(200L, ranked.single().track.durationSeconds)
    }

    @Test
    fun `rank is deterministic and stable on ties`() {
        val candidates = listOf(track("a"), track("b"), track("c"))
        val first = SmartQueueScorer.rank(candidates, current = current, history = history())
        val second = SmartQueueScorer.rank(candidates, current = current, history = history())
        assertEquals(first.map { it.track.videoId }, second.map { it.track.videoId })
        // All equal scores: original order wins.
        assertEquals(listOf("a", "b", "c"), first.map { it.track.videoId })
        // Tie-break two: more plays win at equal score.
        val withPlays = SmartQueueScorer.rank(
            candidateTracks = listOf(track("a"), track("b")),
            current = features("now", artist = "Nobody"),
            history = history("b" to TrackHistory(playCount = 2)),
        )
        assertEquals(listOf("b", "a"), withPlays.map { it.track.videoId })
    }

    @Test
    fun `rank respects the max-results cap`() {
        val candidates = (1..15).map { track("t$it") }
        val ranked = SmartQueueScorer.rank(
            candidateTracks = candidates,
            current = current,
            history = history(),
            maxResults = 10,
        )
        assertEquals(10, ranked.size)
    }

    @Test
    fun `appendSuggestions only appends after the manual queue, never reorders it`() {
        val manual = listOf(track("m1"), track("m2"), track("m3"))
        val suggestions = SmartQueueScorer.rank(
            candidateTracks = listOf(track("s1"), track("m2"), track("s2")),
            current = current,
            history = history(),
        )
        val combined = SmartQueueScorer.appendSuggestions(manual, suggestions)
        // Manual order byte-for-byte, suggestions after it, the
        // already-queued m2 not duplicated.
        assertEquals(listOf("m1", "m2", "m3", "s1", "s2"), combined.map { it.videoId })
        assertEquals(listOf("m1", "m2", "m3"), manual.map { it.videoId })
    }

    @Test
    fun `appendSuggestions with no fresh suggestions returns the manual queue untouched`() {
        val manual = listOf(track("m1"))
        val combined = SmartQueueScorer.appendSuggestions(manual, emptyList())
        assertEquals(listOf("m1"), combined.map { it.videoId })
    }

    @Test
    fun `reason labels never claim a mood`() {
        for (reason in ScoreReason.entries) {
            val label = SmartQueueScorer.reasonLabel(reason)
            assertFalse(label.contains("sad", ignoreCase = true))
            assertFalse(label.contains("party", ignoreCase = true))
            assertFalse(label.contains("happy", ignoreCase = true))
        }
    }
}

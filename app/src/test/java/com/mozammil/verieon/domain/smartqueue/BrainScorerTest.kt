package com.mozammil.verieon.domain.smartqueue

import com.mozammil.verieon.domain.smartqueue.SmartQueueScorer.BrainExternalSignals
import com.mozammil.verieon.domain.smartqueue.SmartQueueScorer.ScoreReason
import com.mozammil.verieon.domain.smartqueue.SmartQueueScorer.SeedCandidate
import com.mozammil.verieon.domain.smartqueue.SmartQueueScorer.TimeOfDay
import com.mozammil.verieon.domain.smartqueue.SmartQueueScorer.TrackFeatures
import com.mozammil.verieon.domain.smartqueue.SmartQueueScorer.TrackHistory
import com.mozammil.verieon.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Brain composite scoring + seed ranking (queue-echo-rea.md §4). Pure, deterministic. */
class BrainScorerTest {

    private fun track(id: String, artist: String = "Artist A", album: String? = null) = Track(
        videoId = id,
        title = "Song $id",
        artist = artist,
        album = album,
        durationSeconds = 200L,
        thumbnailUrl = null,
    )

    private fun features(id: String, artist: String = "Artist A", album: String? = null) =
        TrackFeatures(id, "Song $id", artist, album)

    private val current = features("now", artist = "Artist A", album = "Album X")

    @Test
    fun `unplayed candidate gets the discovery base and can win on vibe`() {
        val stranger = SmartQueueScorer.scoreBrainCandidate(
            features("s1", artist = "Artist B"), current, TrackHistory(),
        )
        val sameArtist = SmartQueueScorer.scoreBrainCandidate(
            features("s2", artist = "Artist A"), current, TrackHistory(),
        )
        // Discovery base alone…
        assertEquals(
            SmartQueueScorer.BRAIN_DISCOVERY_BASE,
            stranger.score,
            0.001f,
        )
        assertTrue(stranger.reasons.contains(ScoreReason.DISCOVERY))
        // …plus same-artist vibe on top.
        assertTrue(sameArtist.score > stranger.score)
        assertTrue(sameArtist.reasons.contains(ScoreReason.SAME_ARTIST))
    }

    @Test
    fun `played favourite keeps its edge over a discovery track`() {
        val favourite = SmartQueueScorer.scoreBrainCandidate(
            features("f1", artist = "Artist B"),
            current,
            TrackHistory(playCount = 5, liked = true, completedLastPlay = true),
        )
        val discovery = SmartQueueScorer.scoreBrainCandidate(
            features("d1", artist = "Artist C"), current, TrackHistory(),
        )
        assertTrue(favourite.score > discovery.score)
    }

    @Test
    fun `external similar bonuses add on top and are zero by default`() {
        // Artist B (not the current track's artist) so the vibe half
        // is 0 and the arithmetic below is exactly the bonuses.
        val base = SmartQueueScorer.scoreBrainCandidate(
            features("e1", artist = "Artist B"), current, TrackHistory(),
        )
        val similar = SmartQueueScorer.scoreBrainCandidate(
            features("e1", artist = "Artist B"),
            current,
            TrackHistory(),
            external = BrainExternalSignals(similarTrack = true, similarArtist = true),
        )
        // No Last.fm key: the default call carries no bonuses…
        assertEquals(SmartQueueScorer.BRAIN_DISCOVERY_BASE, base.score, 0.001f)
        // …and when the signals exist they add the mapped amounts.
        assertEquals(
            SmartQueueScorer.BRAIN_DISCOVERY_BASE +
                SmartQueueScorer.BRAIN_BONUS_SIMILAR_TRACK +
                SmartQueueScorer.BRAIN_BONUS_SIMILAR_ARTIST,
            similar.score,
            0.001f,
        )
        assertTrue(similar.reasons.contains(ScoreReason.SIMILAR_TRACK))
    }

    @Test
    fun `repeatedly skipped candidate still sinks in the Brain score`() {
        val skipped = SmartQueueScorer.scoreBrainCandidate(
            features("k1"),
            current,
            TrackHistory(totalSkips = 3, earlySkips = 2),
        )
        assertTrue(skipped.score < SmartQueueScorer.BRAIN_DISCOVERY_BASE)
    }

    @Test
    fun `time of day buckets cover the whole day`() {
        assertEquals(TimeOfDay.MORNING, SmartQueueScorer.timeOfDayBucket(5))
        assertEquals(TimeOfDay.MORNING, SmartQueueScorer.timeOfDayBucket(11))
        assertEquals(TimeOfDay.AFTERNOON, SmartQueueScorer.timeOfDayBucket(12))
        assertEquals(TimeOfDay.AFTERNOON, SmartQueueScorer.timeOfDayBucket(16))
        assertEquals(TimeOfDay.EVENING, SmartQueueScorer.timeOfDayBucket(17))
        assertEquals(TimeOfDay.EVENING, SmartQueueScorer.timeOfDayBucket(20))
        assertEquals(TimeOfDay.NIGHT, SmartQueueScorer.timeOfDayBucket(21))
        assertEquals(TimeOfDay.NIGHT, SmartQueueScorer.timeOfDayBucket(2))
    }

    @Test
    fun `taste mix names match Echo's shape`() {
        assertEquals("Taste Mix (Morning)", TimeOfDay.MORNING.tasteMixName())
        assertEquals("Taste Mix (Night)", TimeOfDay.NIGHT.tasteMixName())
    }

    @Test
    fun `seed ranking puts liked often-played first`() {
        val nowBucket = TimeOfDay.EVENING
        // lastPlayedAtMs = 0 disables the time-of-day boost, so the
        // order below is pure taste.
        val seeds = listOf(
            SeedCandidate(track("rare"), playCount = 1, liked = false, lastPlayedAtMs = 0L),
            SeedCandidate(track("fav"), playCount = 8, liked = true, lastPlayedAtMs = 0L),
            SeedCandidate(track("mid"), playCount = 4, liked = false, lastPlayedAtMs = 0L),
        )
        val ranked = SmartQueueScorer.rankSeeds(seeds, nowBucket)
        assertEquals(listOf("fav", "mid", "rare"), ranked.map { it.track.videoId })
    }

    @Test
    fun `same-bucket last play boosts a seed above an equal rival`() {
        // Both seeds have identical taste; the one last played in
        // the evening (the current bucket) ranks first.
        val eveningMs = java.time.ZonedDateTime
            .of(2026, 11, 30, 19, 0, 0, 0, java.time.ZoneId.systemDefault())
            .toInstant().toEpochMilli()
        val morningMs = java.time.ZonedDateTime
            .of(2026, 11, 30, 9, 0, 0, 0, java.time.ZoneId.systemDefault())
            .toInstant().toEpochMilli()
        val seeds = listOf(
            SeedCandidate(track("morning"), playCount = 3, liked = false, lastPlayedAtMs = morningMs),
            SeedCandidate(track("evening"), playCount = 3, liked = false, lastPlayedAtMs = eveningMs),
        )
        val ranked = SmartQueueScorer.rankSeeds(seeds, TimeOfDay.EVENING)
        assertEquals("evening", ranked.first().track.videoId)
    }
}

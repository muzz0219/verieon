package com.mozammil.verieon.domain.player

import com.mozammil.verieon.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Queue dedupe (queue-echo-rea.md §3B): the "Chuttamalle × 4" bug —
 * four uploads of one song (different video IDs) must never share
 * a queue. Pure functions, tested on the JVM.
 */
class QueueDedupeTest {

    private fun track(id: String, title: String, artist: String) = Track(
        videoId = id,
        title = title,
        artist = artist,
        album = null,
        durationSeconds = 200L,
        thumbnailUrl = null,
    )

    @Test
    fun `same song different uploads collapse to one key`() {
        val key = QueueDedupe.normalizeSongKey("Chuttamalle", "Shilpa Rao")
        assertEquals(key, QueueDedupe.normalizeSongKey("Chuttamalle (Lyrical)", "Shilpa Rao"))
        assertEquals(key, QueueDedupe.normalizeSongKey("Chuttamalle - Official Video", "Shilpa Rao"))
        assertEquals(key, QueueDedupe.normalizeSongKey("CHUTTAMALLE", "shilpa rao"))
        assertEquals(key, QueueDedupe.normalizeSongKey("Chuttamalle (Official Audio)", "Shilpa Rao"))
    }

    @Test
    fun `feat and ft normalize to the same key`() {
        val key = QueueDedupe.normalizeSongKey("Song", "A feat. B")
        assertEquals(key, QueueDedupe.normalizeSongKey("Song", "A ft. B"))
        assertEquals(key, QueueDedupe.normalizeSongKey("Song", "A featuring B"))
    }

    @Test
    fun `different songs keep different keys`() {
        val a = QueueDedupe.normalizeSongKey("Chuttamalle", "Shilpa Rao")
        val b = QueueDedupe.normalizeSongKey("Paththavaikkum", "Deepthi Suresh")
        assertTrue(a != b)
    }

    @Test
    fun `dedupe keeps first occurrence and drops later versions`() {
        val tracks = listOf(
            track("v1", "Chuttamalle", "Shilpa Rao"),
            track("v2", "Chuttamalle (Lyrical)", "Shilpa Rao"),
            track("v3", "Paththavaikkum", "Deepthi Suresh"),
            track("v1", "Chuttamalle", "Shilpa Rao"), // same video ID twice
            track("v4", "Chuttamalle - Official Video", "Shilpa Rao"),
        )
        val deduped = QueueDedupe.dedupeTracks(tracks)
        assertEquals(listOf("v1", "v3"), deduped.map { it.videoId })
    }

    @Test
    fun `preseed seed is never duplicated by its own versions`() {
        val seed = track("seed", "Chuttamalle", "Shilpa Rao")
        val page = listOf(
            track("other1", "Chuttamalle (Lyrical)", "Shilpa Rao"),
            track("other2", "Uyi Amma", "Amit Trivedi"),
            track("seed", "Chuttamalle", "Shilpa Rao"),
        )
        val deduped = QueueDedupe.dedupeTracks(page, preseed = listOf(seed))
        assertEquals(listOf("other2"), deduped.map { it.videoId })
    }

    @Test
    fun `radio deduper persists across pages`() {
        val seed = track("seed", "Chuttamalle", "Shilpa Rao")
        val deduper = RadioQueueDeduper(seed)
        val page1 = deduper.filter(
            listOf(
                track("a", "Uyi Amma", "Amit Trivedi"),
                track("b", "Chuttamalle (Lyrical)", "Shilpa Rao"),
            ),
        )
        assertEquals(listOf("a"), page1.map { it.videoId })
        // Page 2 repeats page 1's song and a new version of the seed: both drop.
        val page2 = deduper.filter(
            listOf(
                track("a", "Uyi Amma", "Amit Trivedi"),
                track("c", "Chuttamalle - Official Audio", "Shilpa Rao"),
                track("d", "Dheere", "Shilpa Rao"),
            ),
        )
        assertEquals(listOf("d"), page2.map { it.videoId })
    }
}

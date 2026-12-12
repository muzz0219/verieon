package com.mozammil.verieon.domain.downloads

import com.mozammil.verieon.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 12 Dec 2026 boss orders: ek song 2 baar download nahi hona
 * chahiye, and "Retry wla error ni hona chahiye" — dedupe by
 * song identity + automatic retry that never parks transient
 * failures in a manual-retry pile.
 */
class DownloadDedupeRetryTest {

    private fun track(id: String, title: String, artist: String) =
        Track(id, title, artist, null, null, null)

    @Test
    fun `same song under different videoIds is one song`() {
        val official = track("aaa", "Khairiyat (Bonus Track)", "Pritam, Arijit Singh")
        assertTrue(
            DownloadIdentity.isSameSong(
                official, "bbb", "Khairiyat", "Pritam",
            ),
        )
        assertTrue(
            DownloadIdentity.isSameSong(
                track("x", "Replay [Official Video]", "Iyaz"),
                "y", "Replay", "Iyaz - Topic",
            ),
        )
    }

    @Test
    fun `different songs never collide`() {
        assertFalse(
            DownloadIdentity.isSameSong(
                track("a", "Mood (Lofi)", "Yagih Mael"),
                "b", "Mood", "24kGoldn",
            ),
        )
        assertFalse(
            DownloadIdentity.isSameSong(
                track("a", "Good For You", "dreamsoda"),
                "b", "Good For You x One Of", "dreamsoda",
            ),
        )
    }

    @Test
    fun `batch dedupe keeps first of each song, order preserved`() {
        val batch = listOf(
            track("1", "Khairiyat (Bonus Track)", "Pritam, Arijit Singh"),
            track("2", "Replay", "Iyaz"),
            track("3", "Khairiyat", "Pritam"), // same song, other upload
            track("2", "Replay", "Iyaz"), // exact duplicate
            track("4", "Mood (Lofi)", "Yagih Mael"),
        )
        assertEquals(
            listOf("1", "2", "4"),
            DownloadIdentity.dedupeBatch(batch).map { it.videoId },
        )
    }

    @Test
    fun `265 liked with duplicates downloads each unique song once`() {
        val liked = (1..265).map { i ->
            // Every 3rd entry is a second upload of an earlier song.
            if (i % 3 == 0) {
                track("dup$i", "Song ${i - 1} (Official Video)", "Artist ${i - 1}")
            } else {
                track("id$i", "Song $i", "Artist $i")
            }
        }
        val unique = DownloadIdentity.dedupeBatch(liked)
        assertEquals(unique.size, unique.map { it.videoId }.distinct().size)
        assertTrue(unique.size < 265)
    }

    @Test
    fun `transient failures never exhaust into FAILED`() {
        for (msg in listOf(
            "Connection stalled",
            "Download failed (HTTP 403)",
            "Download failed (HTTP 500)",
            "Download incomplete",
            "timeout",
            null,
        )) {
            assertFalse(
                "transient must self-heal: $msg",
                DownloadRetryPolicy.exhaustedIsFailure(msg),
            )
        }
    }

    @Test
    fun `truly unavailable songs are permanent with a clear reason`() {
        assertTrue(DownloadRetryPolicy.isPermanent("Download failed (HTTP 404)"))
        assertTrue(DownloadRetryPolicy.isPermanent("Video unavailable"))
        assertTrue(DownloadRetryPolicy.isPermanent("Private video"))
    }

    @Test
    fun `backoff grows and attempts are bounded`() {
        assertTrue(DownloadRetryPolicy.MAX_ATTEMPTS >= 4)
        val delays = (1..4).map { DownloadRetryPolicy.delayMs(it) }
        assertEquals(delays.sorted(), delays)
        assertTrue(delays.all { it > 0 })
    }
}

package com.mozammil.verieon.domain.player

import com.mozammil.verieon.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** Hotfix 2.2 — queue-list index maths for the Echo-parity queue sheet. */
class QueueOpsTest {

    private fun track(id: String) = Track(
        videoId = id,
        title = "Song $id",
        artist = "Artist",
        album = null,
        durationSeconds = 200L,
        thumbnailUrl = null,
    )

    private val queue = listOf(track("a"), track("b"), track("c"), track("d"))

    @Test
    fun `move swaps the item to its new slot`() {
        val moved = QueueOps.move(queue, 0, 2)
        assertEquals(listOf("b", "c", "a", "d"), moved.map { it.videoId })
        // The original list is untouched.
        assertEquals(listOf("a", "b", "c", "d"), queue.map { it.videoId })
    }

    @Test
    fun `move down then up round-trips`() {
        val moved = QueueOps.move(QueueOps.move(queue, 1, 3), 3, 1)
        assertEquals(queue.map { it.videoId }, moved.map { it.videoId })
    }

    @Test
    fun `no-op and out-of-range moves return the same list`() {
        assertSame(queue, QueueOps.move(queue, 1, 1))
        assertSame(queue, QueueOps.move(queue, -1, 2))
        assertSame(queue, QueueOps.move(queue, 0, 9))
    }

    @Test
    fun `current index follows the playing track on move`() {
        // Playing "b" (index 1), moved to index 3.
        assertEquals(3, QueueOps.currentIndexAfterMove(1, 1, 3))
        // Playing "d" (index 3), "a" moves past it: it shifts up one.
        assertEquals(2, QueueOps.currentIndexAfterMove(3, 0, 3))
        // Playing "a" (index 0), "d" moves before it: it shifts down one.
        assertEquals(1, QueueOps.currentIndexAfterMove(0, 3, 0))
        // A move elsewhere leaves the playing index alone.
        assertEquals(0, QueueOps.currentIndexAfterMove(0, 2, 3))
    }

    @Test
    fun `remove drops the item and fixes the current index`() {
        val removed = QueueOps.remove(queue, 1)
        assertEquals(listOf("a", "c", "d"), removed.map { it.videoId })
        // Removed before the playing track: index shifts up.
        assertEquals(1, QueueOps.currentIndexAfterRemove(2, 1, removed.size))
        // Removed the playing track: the next track takes its slot.
        assertEquals(1, QueueOps.currentIndexAfterRemove(1, 1, removed.size))
        // Removed the playing last track: clamp to the new last.
        assertEquals(2, QueueOps.currentIndexAfterRemove(3, 3, 3))
        // Removed after the playing track: index unchanged.
        assertEquals(0, QueueOps.currentIndexAfterRemove(0, 2, removed.size))
    }

    @Test
    fun `remove out of range returns the same list`() {
        assertSame(queue, QueueOps.remove(queue, 9))
    }
}

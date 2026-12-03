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

    // --- Queue feature: enqueue -----------------------------------------

    @Test
    fun `enqueue appends to the end`() {
        val enqueued = QueueOps.enqueue(queue, track("e"))
        assertEquals(listOf("a", "b", "c", "d", "e"), enqueued.map { it.videoId })
        // The original list is untouched.
        assertEquals(listOf("a", "b", "c", "d"), queue.map { it.videoId })
    }

    @Test
    fun `enqueue allows the same song twice`() {
        val enqueued = QueueOps.enqueue(queue, track("b"))
        assertEquals(listOf("a", "b", "c", "d", "b"), enqueued.map { it.videoId })
    }

    @Test
    fun `enqueue ignores a blank videoId`() {
        val blank = Track(
            videoId = "",
            title = "No id",
            artist = "Artist",
            album = null,
            durationSeconds = null,
            thumbnailUrl = null,
        )
        assertSame(queue, QueueOps.enqueue(queue, blank))
    }

    @Test
    fun `enqueueNext inserts right after the playing track`() {
        // Playing "b" (index 1): the new track lands at index 2.
        val next = QueueOps.enqueueNext(queue, 1, track("x"))
        assertEquals(listOf("a", "b", "x", "c", "d"), next.map { it.videoId })
        // Playing the last track: it appends at the end.
        val atEnd = QueueOps.enqueueNext(queue, 3, track("x"))
        assertEquals(listOf("a", "b", "c", "d", "x"), atEnd.map { it.videoId })
    }

    @Test
    fun `enqueueNext on an empty queue is just that track`() {
        assertEquals(
            listOf("x"),
            QueueOps.enqueueNext(emptyList(), 0, track("x")).map { it.videoId },
        )
    }

    @Test
    fun `enqueueNext clamps an out-of-range current index`() {
        // Current index past the end: append. Before the start: insert first.
        assertEquals(
            listOf("a", "b", "c", "d", "x"),
            QueueOps.enqueueNext(queue, 99, track("x")).map { it.videoId },
        )
        assertEquals(
            listOf("x", "a", "b", "c", "d"),
            QueueOps.enqueueNext(queue, -1, track("x")).map { it.videoId },
        )
    }

    @Test
    fun `enqueueAll appends in order and skips blank ids`() {
        val blank = Track(
            videoId = "",
            title = "No id",
            artist = "Artist",
            album = null,
            durationSeconds = null,
            thumbnailUrl = null,
        )
        val all = QueueOps.enqueueAll(queue, listOf(track("e"), blank, track("f")))
        assertEquals(listOf("a", "b", "c", "d", "e", "f"), all.map { it.videoId })
        assertSame(queue, QueueOps.enqueueAll(queue, emptyList()))
        assertSame(queue, QueueOps.enqueueAll(queue, listOf(blank)))
    }

    // --- Sort (v1.2 queue work): the move sequence that turns one
    // order into another, applied through the existing move() -----

    private fun applyMoves(
        start: List<Track>,
        moves: List<Pair<Int, Int>>,
    ): List<Track> = moves.fold(start) { acc, (from, to) ->
        QueueOps.move(acc, from, to)
    }

    @Test
    fun `reorderMoves reaches the desired order through moves`() {
        val moves = QueueOps.reorderMoves(queue, listOf("b", "a", "c", "d"))
        assertEquals(listOf("b", "a", "c", "d"), applyMoves(queue, moves).map { it.videoId })
    }

    @Test
    fun `reorderMoves is empty when already in the desired order`() {
        assertEquals(
            emptyList<Pair<Int, Int>>(),
            QueueOps.reorderMoves(queue, listOf("a", "b", "c", "d")),
        )
    }

    @Test
    fun `reorderMoves restores an earlier order`() {
        val sorted = listOf(track("c"), track("a"), track("d"), track("b"))
        val moves = QueueOps.reorderMoves(sorted, listOf("a", "b", "c", "d"))
        assertEquals(listOf("a", "b", "c", "d"), applyMoves(sorted, moves).map { it.videoId })
    }

    @Test
    fun `reorderMoves skips unknown ids`() {
        val moves = QueueOps.reorderMoves(queue, listOf("b", "z", "d"))
        assertEquals(listOf("b", "a", "d", "c"), applyMoves(queue, moves).map { it.videoId })
    }

    // --- Smart auto-queue batch (v1.2) --------------------------------

    @Test
    fun `autoExtendBatch puts library first and tops up from radio`() {
        val batch = QueueOps.autoExtendBatch(
            local = listOf(track("a"), track("b")),
            radio = listOf(track("c"), track("d")),
            excludeVideoIds = emptySet(),
            batchSize = 3,
            shuffle = false,
        )
        assertEquals(listOf("a", "b", "c"), batch.map { it.videoId })
    }

    @Test
    fun `autoExtendBatch drops queued and played ids`() {
        val batch = QueueOps.autoExtendBatch(
            local = listOf(track("a"), track("b")),
            radio = listOf(track("b"), track("c")),
            excludeVideoIds = setOf("a", "c"),
            batchSize = 5,
            shuffle = false,
        )
        assertEquals(listOf("b"), batch.map { it.videoId })
    }

    @Test
    fun `autoExtendBatch caps at the batch size`() {
        val batch = QueueOps.autoExtendBatch(
            local = listOf(track("a"), track("b"), track("c")),
            radio = listOf(track("d")),
            excludeVideoIds = emptySet(),
            batchSize = 2,
            shuffle = false,
        )
        assertEquals(listOf("a", "b"), batch.map { it.videoId })
    }

    @Test
    fun `autoExtendBatch shuffle keeps the same songs`() {
        val batch = QueueOps.autoExtendBatch(
            local = listOf(track("a"), track("b"), track("c")),
            radio = emptyList(),
            excludeVideoIds = emptySet(),
            batchSize = 3,
            shuffle = true,
        )
        assertEquals(listOf("a", "b", "c"), batch.map { it.videoId }.sorted())
    }

    @Test
    fun `autoExtendBatch with no candidates is empty`() {
        val batch = QueueOps.autoExtendBatch(
            local = emptyList(),
            radio = emptyList(),
            excludeVideoIds = emptySet(),
            batchSize = 5,
            shuffle = false,
        )
        assertEquals(emptyList<Track>(), batch)
    }
}

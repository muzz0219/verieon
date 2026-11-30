package com.mozammil.verieon.domain.player

import com.mozammil.verieon.model.Track

/**
 * Hotfix 2.2 — pure queue-list operations for the Echo-parity queue
 * sheet (drag to reorder, remove, clear). Pure Kotlin over immutable
 * lists so the index maths is unit-tested in CI; [PlayerManager]
 * owns the StateFlow and applies the result (including fixing up
 * [_currentIndex] when the move/remove crosses it).
 */
object QueueOps {

    /**
     * [queue] with the item at [from] moved to [to]. Out-of-range
     * indices or a no-op move return the list unchanged.
     */
    fun move(queue: List<Track>, from: Int, to: Int): List<Track> {
        if (from !in queue.indices || to !in queue.indices || from == to) return queue
        val mutable = queue.toMutableList()
        val item = mutable.removeAt(from)
        mutable.add(to, item)
        return mutable
    }

    /**
     * The current index after moving the item at [from] to [to]:
     * the playing item follows itself; anything the move crosses
     * shifts by one the other way.
     */
    fun currentIndexAfterMove(currentIndex: Int, from: Int, to: Int): Int = when {
        from == currentIndex -> to
        from < currentIndex && to >= currentIndex -> currentIndex - 1
        from > currentIndex && to <= currentIndex -> currentIndex + 1
        else -> currentIndex
    }

    /** [queue] without the item at [index]; unchanged when out of range. */
    fun remove(queue: List<Track>, index: Int): List<Track> {
        if (index !in queue.indices) return queue
        return queue.toMutableList().also { it.removeAt(index) }
    }

    /** The current index after removing [index] ([size] = new size). */
    fun currentIndexAfterRemove(currentIndex: Int, removedIndex: Int, newSize: Int): Int {
        if (newSize <= 0) return 0
        return when {
            removedIndex < currentIndex -> currentIndex - 1
            removedIndex == currentIndex -> currentIndex.coerceAtMost(newSize - 1)
            else -> currentIndex
        }.coerceIn(0, newSize - 1)
    }
}

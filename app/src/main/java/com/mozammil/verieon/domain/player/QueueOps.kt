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

    // --- Queue feature: enqueue (redesign/queue-lyrics-queue) --------
    //
    // Pure list ops for the PlayerManager enqueue API, same shape as
    // move/remove above so they are unit-tested in CI and the
    // PlayerManager only applies the result (+ the player timeline).
    //
    // Duplicates are allowed on purpose: queueing the same song
    // twice is a deliberate choice in every music app (e.g. play a
    // favourite again later in the same queue), so enqueue never
    // dedupes. A blank videoId is never a playable track, so it is
    // ignored instead of appended.

    /** [queue] with [track] appended at the end. */
    fun enqueue(queue: List<Track>, track: Track): List<Track> {
        if (track.videoId.isBlank()) return queue
        return queue + track
    }

    /** [queue] with every playable track in [tracks] appended, in order. */
    fun enqueueAll(queue: List<Track>, tracks: List<Track>): List<Track> {
        val valid = tracks.filter { it.videoId.isNotBlank() }
        if (valid.isEmpty()) return queue
        return queue + valid
    }

    /**
     * [queue] with [track] inserted to play next — right after the
     * track at [currentIndex]. An empty queue just becomes
     * `[track]`; an out-of-range index clamps (before the first
     * track / after the last), never throws.
     */
    fun enqueueNext(queue: List<Track>, currentIndex: Int, track: Track): List<Track> {
        if (track.videoId.isBlank()) return queue
        if (queue.isEmpty()) return listOf(track)
        val insertAt = (currentIndex + 1).coerceIn(0, queue.size)
        return queue.toMutableList().also { it.add(insertAt, track) }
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

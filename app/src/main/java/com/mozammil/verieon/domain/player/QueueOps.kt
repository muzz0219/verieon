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

    // --- Queue feature: sort (v1.2 queue work, Dec 2026) -------------
    //
    // The sort menu on the queue sheet (original order / title /
    // artist) reorders the queue through the existing
    // [PlayerManager.moveQueueItem] — one move per swap — so the
    // player timeline stays in step and no new player API is
    // needed. This pure function computes that move sequence:
    // each (from, to) is applied to the working copy before the
    // next is computed, so the caller just invokes onMove for each
    // pair in order. Unknown ids in [desiredOrderIds] are skipped;
    // items missing from [desiredOrderIds] are never moved, so
    // their relative order is unchanged. No-op when already in
    // the desired order.

    /** The (from, to) move sequence turning [queue] into [desiredOrderIds] order. */
    fun reorderMoves(queue: List<Track>, desiredOrderIds: List<String>): List<Pair<Int, Int>> {
        val working = queue.toMutableList()
        val moves = mutableListOf<Pair<Int, Int>>()
        for ((targetPos, id) in desiredOrderIds.withIndex()) {
            if (targetPos !in working.indices) break
            val from = working.indexOfFirst { it.videoId == id }
            if (from < 0 || from == targetPos) continue
            moves.add(from to targetPos)
            working.add(targetPos, working.removeAt(from))
        }
        return moves
    }

    // --- Smart auto-queue batch (v1.2, Dec 2026) ----------------------
    //
    // The merge order behind the auto-queue extension: library
    // picks first, YTM radio top-up second, anything already
    // queued or played this session dropped, capped at
    // [batchSize], shuffled when the player's shuffle is on.
    // Pure, so the order is unit-tested in CI; PlayerManager
    // only fetches the two source lists and appends the result.

    /** Library-first merged batch for the auto-queue extension. */
    fun autoExtendBatch(
        local: List<Track>,
        radio: List<Track>,
        excludeVideoIds: Set<String>,
        batchSize: Int,
        shuffle: Boolean,
    ): List<Track> {
        val merged = (local + radio)
            .filter { it.videoId.isNotBlank() && it.videoId !in excludeVideoIds }
            .distinctBy { it.videoId }
            .take(batchSize.coerceAtLeast(0))
        return if (shuffle) merged.shuffled() else merged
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

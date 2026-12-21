package com.mozammil.verieon.domain.player

import com.mozammil.verieon.model.Track

/**
 * Queue dedupe (queue-echo-rea.md §3B): no two versions of the same
 * song may ever sit in one queue.
 *
 * Two layers, applied to every page of every queue:
 * 1. Seen video IDs — a video ID can never appear twice.
 * 2. Normalized `title + artist` key — different uploads of the
 *    same song have different video IDs (the "Chuttamalle × 4"
 *    bug: Shilpa Rao 745M, Shilpa Rao 199M, Vxin Editz 12M, Noir
 *    Waves 29K), so the key drops case, punctuation, whitespace
 *    and parentheticals like "(lyrical)" / "(official video)" /
 *    "official audio", and normalizes "feat." / "ft." — two rows
 *    with the same key are the same song.
 *
 * Pure functions + one small stateful helper ([RadioQueueDeduper])
 * so the logic is unit-testable on the JVM without Android.
 */
object QueueDedupe {

    /** Words that mark a version tag, never part of the song's identity. */
    private val VERSION_WORDS = setOf(
        "lyrical",
        "lyric",
        "lyrics",
        "official video",
        "official audio",
        "official music video",
        "music video",
        "audio",
        "video",
        "hd",
        "hq",
        "4k",
        "remastered",
        "remaster",
    )

    /**
     * The normalized identity of a song: lowercase title + artist
     * with parentheticals removed, version words dropped,
     * "feat." / "ft." normalized to "feat", and every remaining
     * non-letter/digit stripped. Two uploads of one song collapse
     * to the same key; two different songs (almost) never do.
     */
    fun normalizeSongKey(title: String, artist: String): String {
        val cleanTitle = stripVersionTags(title)
        val cleanArtist = stripVersionTags(artist)
            .replace(Regex("\\bft\\.?\\b"), "feat")
            .replace(Regex("\\bfeaturing\\b"), "feat")
        val joined = "$cleanTitle|$cleanArtist"
        // Unicode letters/marks/numbers: Devanagari/Urdu/Punjabi titles
        // must not collapse to "" (P-09 deleted Hindi songs).
        return joined.lowercase()
            .replace(Regex("[^\\p{L}\\p{M}\\p{N}]+"), "")
    }

    /** Remove "(…)" / "[…]" groups that only carry a version tag, then drop bare version words. */
    private fun stripVersionTags(text: String): String {
        var result = text
        // Drop parenthetical/bracket groups whose contents are only
        // version words ("(Lyrical)", "(Official Video)", "[HD]").
        // A group naming something real ("(From \"Devara\")") stays.
        result = result.replace(Regex("\\(([^)]*)\\)")) { match ->
            val inner = match.groupValues[1].trim().lowercase()
            val words = inner.split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }
            if (words.isNotEmpty() && words.all { it in VERSION_WORDS }) "" else match.value
        }
        result = result.replace(Regex("\\[([^]]*)\\]")) { match ->
            val inner = match.groupValues[1].trim().lowercase()
            val words = inner.split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }
            if (words.isNotEmpty() && words.all { it in VERSION_WORDS }) "" else match.value
        }
        // Bare version words outside brackets ("Song - Official Audio").
        var cleaned = result
        for (word in VERSION_WORDS) {
            cleaned = cleaned.replace(Regex("(?i)\\b${Regex.escape(word)}\\b"), " ")
        }
        return cleaned
    }

    /**
     * Keep the first occurrence of each video ID and each normalized
     * song key, in order. [preseed] tracks are already in the queue
     * (e.g. the tapped seed): their IDs and keys are seen, so a
     * duplicate of them is dropped — the seed itself is exempt only
     * in the sense that it is already there, never duplicated.
     */
    fun dedupeTracks(tracks: List<Track>, preseed: List<Track> = emptyList()): List<Track> {
        val seenIds = HashSet<String>(preseed.size + tracks.size)
        val seenKeys = HashSet<String>(preseed.size + tracks.size)
        for (seed in preseed) {
            if (seed.videoId.isNotBlank()) seenIds.add(seed.videoId)
            normalizeSongKey(seed.title, seed.artist).takeIf { it.isNotBlank() }?.let { seenKeys.add(it) }
        }
        val out = ArrayList<Track>(tracks.size)
        for (track in tracks) {
            if (track.videoId.isBlank()) continue
            if (!seenIds.add(track.videoId)) continue
            val k = normalizeSongKey(track.title, track.artist)
            if (k.isNotBlank() && !seenKeys.add(k)) continue
            out.add(track)
        }
        return out
    }
}

/**
 * The dedupe state of one radio queue: the seen IDs + keys persist
 * across pages, so a song from page 1 can never come back on page
 * 3. One instance per radio queue; a new queue gets a new instance.
 */
class RadioQueueDeduper(seed: Track) {
    private val seenIds = HashSet<String>()
    private val seenKeys = HashSet<String>()

    init {
        if (seed.videoId.isNotBlank()) seenIds.add(seed.videoId)
        QueueDedupe.normalizeSongKey(seed.title, seed.artist).takeIf { it.isNotBlank() }?.let { seenKeys.add(it) }
    }

    /** Keep the first occurrence of each ID/key in [tracks], in order. */
    fun filter(tracks: List<Track>): List<Track> {
        val out = ArrayList<Track>(tracks.size)
        for (track in tracks) {
            if (track.videoId.isBlank()) continue
            if (!seenIds.add(track.videoId)) continue
            val k = QueueDedupe.normalizeSongKey(track.title, track.artist)
            if (k.isNotBlank() && !seenKeys.add(k)) continue
            out.add(track)
        }
        return out
    }

    /** Mark [tracks] as already seen (e.g. a fresh radio built on a queue that already holds them). */
    fun preseed(tracks: List<Track>) {
        for (track in tracks) {
            if (track.videoId.isNotBlank()) seenIds.add(track.videoId)
            QueueDedupe.normalizeSongKey(track.title, track.artist).takeIf { it.isNotBlank() }?.let { seenKeys.add(it) }
        }
    }
}

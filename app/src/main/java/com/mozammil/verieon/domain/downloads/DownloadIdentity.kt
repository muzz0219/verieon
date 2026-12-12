package com.mozammil.verieon.domain.downloads

import com.mozammil.verieon.model.Track

/**
 * Song identity for download dedupe (boss order 12 Dec 2026:
 * "ek song 2 baar download nahi hona chahiye").
 *
 * The downloads table is keyed by videoId, so the same song under
 * a different upload (official audio vs lyric video vs topic
 * channel) used to download twice. Identity is therefore the
 * videoId OR the normalized title+artist pair: either match
 * means "already have / already queued this song".
 *
 * Normalization is deliberately conservative: case, punctuation,
 * bracketed suffixes ("(Official Video)", "[Lyrics]"), "feat."
 * tails and extra whitespace are ignored; the words themselves
 * must match, so different songs by one artist never collide.
 */
object DownloadIdentity {

    fun key(videoId: String, title: String, artist: String): String =
        "id:$videoId|song:${normalize(title)}|${normalizeArtist(artist)}"

    fun songKey(title: String, artist: String): String =
        "${normalize(title)}|${normalizeArtist(artist)}"

    fun songKey(track: Track): String = songKey(track.title, track.artist)

    /** True when [track] is the same song as an existing row. */
    fun isSameSong(
        track: Track,
        existingVideoId: String,
        existingTitle: String,
        existingArtist: String,
    ): Boolean =
        track.videoId == existingVideoId ||
            songKey(track) == songKey(existingTitle, existingArtist)

    /**
     * Drop duplicates inside one batch (same videoId, or same
     * normalized title+artist under different videoIds), keeping
     * the first occurrence and the original order.
     */
    fun dedupeBatch(tracks: List<Track>): List<Track> {
        val seenIds = mutableSetOf<String>()
        val seenSongs = mutableSetOf<String>()
        return tracks.filter { track ->
            val idNew = seenIds.add(track.videoId)
            val songNew = seenSongs.add(songKey(track))
            idNew && songNew
        }
    }

    private fun normalize(raw: String): String {
        var text = raw.lowercase()
        // Bracketed suffixes: (official video), [lyrics], {hd}…
        text = text.replace(Regex("[\\(\\[\\{][^\\)\\]\\}]*[\\)\\]\\}]"), " ")
        // Featuring tails in the title: "song feat. x", "song ft x".
        text = text.replace(Regex("\\b(feat|ft|featuring)\\b.*$"), " ")
        // Common upload suffixes after a dash/pipe.
        text = text.replace(
            Regex("[-|]\\s*(official.*|lyrics?.*|audio.*|video.*|hd|4k)$"),
            " ",
        )
        return text.replace(Regex("[^a-z0-9]+"), " ").trim()
            .replace(Regex("\\s+"), " ")
    }

    private fun normalizeArtist(raw: String): String {
        var text = raw.lowercase()
        text = text.replace(Regex("\\b(feat|ft|featuring)\\b.*$"), " ")
        // "Arijit Singh, Pritam" vs "Arijit Singh" — first artist only.
        text = text.substringBefore(",").substringBefore(" & ")
            .substringBefore(" and ")
        // Topic channels: "Arijit Singh - Topic".
        text = text.replace(Regex("-\\s*topic$"), " ")
        return text.replace(Regex("[^a-z0-9]+"), " ").trim()
            .replace(Regex("\\s+"), " ")
    }
}

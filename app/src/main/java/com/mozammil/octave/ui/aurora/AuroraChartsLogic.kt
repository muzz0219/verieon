package com.mozammil.octave.ui.aurora

import com.mozammil.octave.model.Shelf
import com.mozammil.octave.model.ShelfItem

/**
 * Aurora Charts + For You logic (redesign Stage 2b — mockup fidelity).
 *
 * Pure Kotlin, no Compose runtime, so every rule here is unit-tested
 * on the JVM. The mockup shows two Charts forms:
 *
 * - a RANKED list (Aurora mockup): rank number, title, artist •
 *   duration, play count — used when the shelf is songs;
 * - a CARD ROW of tall portrait cards with gold circular play
 *   buttons (Deck mockup's Top 50 Global / Indie Rising / Night
 *   Drive) — used when the shelf is playlists / albums / artists.
 *
 * Play counts are REAL server data only ([ShelfItem.playCount]).
 * When the server sent no count, the count column is hidden — a
 * number is never invented. There is no trend data in the server
 * response at all, so no trend arrow is ever shown.
 */

/** Which Charts form a shelf renders as. */
enum class AuroraChartsForm {
    /** Song shelf: the mockup's ranked glass list. */
    RANKED,

    /** Playlist / album / artist shelf: tall portrait cards. */
    CARD_ROW,
}

/**
 * Ranked list only when the shelf is songs through and through.
 * An empty shelf renders as a card row (it renders nothing either
 * way — the section is hidden when empty).
 */
fun auroraChartsForm(shelf: Shelf): AuroraChartsForm =
    if (shelf.items.isNotEmpty() && shelf.items.all { it.isSong }) {
        AuroraChartsForm.RANKED
    } else {
        AuroraChartsForm.CARD_ROW
    }

/** A play/view count exactly as the server phrases it. */
private val COUNT_TEXT = Regex(
    """^\s*[\d.,]+\s*([KMB]|million|billion|thousand)?\s*(views|plays|listens|streams|monthly audience|monthly listeners|subscribers)\s*$""",
    RegexOption.IGNORE_CASE,
)

/**
 * Compact display form of a real server count: "219M plays" ->
 * "219M", "12.4K plays" -> "12.4k" (the mockup's form), "1,234
 * plays" -> "1,234". Null in, null out — no count, no column.
 */
fun formatPlayCount(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val match = Regex(
        """^\s*([\d.,]+)\s*([KMB]|million|billion|thousand)?\s*(views|plays|listens|streams)?\s*$""",
        RegexOption.IGNORE_CASE,
    ).matchEntire(raw.trim()) ?: return raw.trim()
    val number = match.groupValues[1]
    val unit = when (match.groupValues[2].lowercase()) {
        "k" -> "k"
        "m" -> "M"
        "b" -> "B"
        "thousand" -> "k"
        "million" -> "M"
        "billion" -> "B"
        else -> ""
    }
    return number + unit
}

/**
 * Drop a play/view-count segment from a " • "-separated subtitle
 * ("Kyra Vale • 219M plays" -> "Kyra Vale") so the ranked list
 * never prints the count twice — once in the meta line and once in
 * its own column. A subtitle with no count segment is unchanged.
 */
fun stripPlayCountSegment(subtitle: String): String =
    subtitle.split(" • ")
        .filterNot { COUNT_TEXT.matches(it) }
        .joinToString(" • ")
        .trim()

/** "3:24" from 204 seconds; "1:02:03" from 3723. Null in, null out. */
fun formatDurationSeconds(seconds: Long?): String? {
    if (seconds == null || seconds < 0) return null
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val secs = seconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, secs)
    } else {
        "%d:%02d".format(minutes, secs)
    }
}

/**
 * The ranked-list meta line for one chart song: artist, then the
 * duration when the server sent one ("Kyra Vale • 3:24"). The count
 * segment is stripped here — it has its own column. A song with no
 * subtitle and no duration yields an empty string, and the row
 * simply shows no meta line.
 */
fun auroraRankedMeta(item: ShelfItem): String {
    val artist = stripPlayCountSegment(item.subtitle)
    val duration = formatDurationSeconds(item.durationSeconds)
    return when {
        artist.isNotBlank() && duration != null -> "$artist • $duration"
        artist.isNotBlank() -> artist
        duration != null -> duration
        else -> ""
    }
}

/**
 * For You row candidates: the first three distinct items across the
 * For-you shelves, in shelf order. The mockup's FOR YOU row is
 * exactly three fixed frosted cards — never a scrolling lane, never
 * invented picks. Fewer than three real items yields fewer cards.
 */
fun auroraForYouCandidates(
    forYouShelves: List<Shelf>,
    maxCards: Int = 3,
): List<ShelfItem> {
    val seen = mutableSetOf<String>()
    val cards = mutableListOf<ShelfItem>()
    for (shelf in forYouShelves) {
        for (item in shelf.items) {
            val key = item.videoId ?: item.browseId ?: item.title
            if (seen.add(key)) cards += item
            if (cards.size >= maxCards) return cards
        }
    }
    return cards
}

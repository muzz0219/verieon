package com.mozammil.verieon.model

/**
 * Lyrics models + the LRC parser (Slice 2.4, ARCHITECTURE.md §7.4).
 *
 * Pure Kotlin — no Android, no network — so the parser and the
 * sync maths are unit-tested in CI (§12.2). A malformed line is
 * skipped, never a crash: LRCLib data is third-party text and
 * cannot be trusted to be well-formed.
 *
 * Word-by-word sync (redesign/queue-lyrics-lyrics): a line carries
 * real per-word timings only when the LRC file has enhanced
 * `<mm:ss.xx>` word tags — LRCLib's synced lyrics almost never do.
 * For the common line-level-only case the UI highlights word by
 * word from [LrcParser.wordsForLine], which spreads the line's
 * words across its time window (line start → next line start, 4 s
 * for the last line) weighted by word length — a longer word takes
 * longer to sing, so it gets a longer slot. That timing is an
 * estimate, and the UI says so — it is never presented as measured
 * word timing.
 */

/** One word inside a synced line, with its own start time (enhanced LRC). */
data class LyricWord(
    /** Start time of this word, milliseconds from the track start. */
    val startMs: Long,
    /** End time (the next word's start, or the next line's start). */
    val endMs: Long,
    val text: String,
)

/** One synced lyric line. */
data class LyricLine(
    /** Start time of the line, milliseconds from the track start. */
    val startMs: Long,
    val text: String,
    /** Word timings, only when the LRC file carries them. Empty = line-level only. */
    val words: List<LyricWord> = emptyList(),
) {
    val hasWordTimings: Boolean get() = words.isNotEmpty()
}

/**
 * What a lyrics fetch produced. Either the synced LRC lines, the
 * plain (unsynced) text, or both — LRCLib usually returns one or
 * the other; `/api/search` results are plain-only.
 */
data class LyricsData(
    val syncedLines: List<LyricLine>?,
    val plainText: String?,
    /** Where the lyrics came from (always "lrclib" for now). */
    val provider: String,
    /**
     * Credit line for the source, when the source requires one
     * (Unison: "Lyrics from Unison · submitted by <name>").
     * Shown under the lyrics, never mixed into the lyric lines.
     */
    val attribution: String? = null,
) {
    val hasSynced: Boolean get() = !syncedLines.isNullOrEmpty()
    val hasWordTimings: Boolean get() = syncedLines?.any { it.hasWordTimings } == true
    val isEmpty: Boolean get() = !hasSynced && plainText.isNullOrBlank()
}

/**
 * Parses LRC text (plain `[mm:ss.xx] line` and enhanced
 * `<mm:ss.xx>word` word timings) into [LyricLine]s.
 *
 * Rules:
 * - A line may carry several time tags; each tag produces its own
 *   line with the same text.
 * - `[ti:]`, `[ar:]`, `[al:]`, `[by:]`, `[offset:]` and any other
 *   metadata tag is ignored.
 * - A line with no valid time tag is skipped (it is not a lyric
 *   line, and guessing its time would be fake sync).
 * - A word tag `<mm:ss.xx>` inside a line's text starts a word;
 *   text before the first word tag is dropped (it is usually a
 *   stray space), text after the last tag belongs to the last word.
 * - A malformed time (e.g. `[99:99.99]` is still a valid *shape* —
 *   minutes/seconds are parsed leniently, but a non-numeric tag is
 *   skipped) never throws.
 */
object LrcParser {

    private val TIME_TAG = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val WORD_TAG = Regex("""<(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?>""")
    private val METADATA_TAG = Regex("""^\[(ti|ar|al|au|by|offset|length|re|ve):""")

    /** Assumed window for the last line, when no next line bounds it. */
    const val LAST_LINE_WINDOW_MS: Long = 4_000L

    /**
     * Minimum time one estimated word gets (see [wordsForLine]): a
     * very wordy line must never collapse a short word to a 0 ms
     * slot the eye cannot even register.
     */
    const val MIN_ESTIMATED_WORD_SLOT_MS: Long = 60L

    /** Parse LRC text into time-ordered lines. Returns empty on blank/garbage input. */
    fun parse(lrc: String): List<LyricLine> {
        if (lrc.isBlank()) return emptyList()
        val lines = mutableListOf<LyricLine>()
        for (rawLine in lrc.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (METADATA_TAG.containsMatchIn(line)) continue
            val tags = TIME_TAG.findAll(line).toList()
            if (tags.isEmpty()) continue
            // The lyric text is whatever follows the last time tag,
            // with any enhanced-LRC word tags stripped: the tags
            // live in `words`, and leaving them in the text would
            // show raw `<00:01.50>` markup on screen.
            val textStart = tags.last().range.last + 1
            val rawText = line.substring(textStart).trim()
            val words = parseWords(rawText)
            val text = WORD_TAG.replace(rawText, " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (text.isEmpty()) continue
            for (tag in tags) {
                val startMs = tagToMs(tag) ?: continue
                lines.add(LyricLine(startMs = startMs, text = text, words = words))
            }
        }
        val sorted = lines.sortedBy { it.startMs }
        return fillWordEnds(sorted)
    }

    /**
     * Split a line's text on enhanced-LRC word tags. Returns empty
     * when the line carries no word tags (line-level sync only).
     * Word end times are filled in by [fillWordEnds] once the next
     * line's start is known.
     */
    private fun parseWords(text: String): List<LyricWord> {
        val tags = WORD_TAG.findAll(text).toList()
        if (tags.isEmpty()) return emptyList()
        val words = mutableListOf<LyricWord>()
        for ((index, tag) in tags.withIndex()) {
            val startMs = tagToMs(tag) ?: continue
            val wordStart = tag.range.last + 1
            val wordEnd = tags.getOrNull(index + 1)?.range?.first ?: text.length
            val wordText = text.substring(wordStart, wordEnd).trim()
            if (wordText.isEmpty()) continue
            // End is a placeholder until fillWordEnds knows the next
            // word/line start; never 0 (0 would mean "already over").
            words.add(LyricWord(startMs = startMs, endMs = startMs, text = wordText))
        }
        // Words must be time-ordered; a file with scrambled tags is
        // still usable once sorted.
        return words.sortedBy { it.startMs }
    }

    /** Fill each word's endMs: next word's start, else the next line's start. */
    private fun fillWordEnds(lines: List<LyricLine>): List<LyricLine> {
        return lines.mapIndexed { index, line ->
            if (line.words.isEmpty()) {
                line
            } else {
                val nextLineStart = lines.getOrNull(index + 1)?.startMs
                val filled = line.words.mapIndexed { wordIndex, word ->
                    val end = line.words.getOrNull(wordIndex + 1)?.startMs
                        ?: nextLineStart
                        ?: (word.startMs + 3_000L)
                    word.copy(endMs = maxOf(end, word.startMs))
                }
                line.copy(words = filled)
            }
        }
    }

    /** `[mm:ss.cc]` → milliseconds. `cc` may be 1–3 digits (cs or ms). Null when non-numeric. */
    private fun tagToMs(tag: MatchResult): Long? {
        val minutes = tag.groupValues[1].toLongOrNull() ?: return null
        val seconds = tag.groupValues[2].toLongOrNull() ?: return null
        val fraction = tag.groupValues.getOrNull(3).orEmpty()
        val fractionMs = when (fraction.length) {
            0 -> 0L
            1 -> fraction.toLongOrNull()?.times(100) ?: return null
            2 -> fraction.toLongOrNull()?.times(10) ?: return null
            else -> fraction.take(3).toLongOrNull() ?: return null
        }
        return (minutes * 60 + seconds) * 1_000 + fractionMs
    }

    /**
     * Index of the line playing at [positionMs]: the last line whose
     * start is at or before the position. -1 when nothing has
     * started yet (position before the first line).
     */
    fun activeLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        var active = -1
        for ((index, line) in lines.withIndex()) {
            if (line.startMs <= positionMs) active = index else break
        }
        return active
    }

    /** Index of the word playing at [positionMs] within one line, -1 when none yet. */
    fun activeWordIndex(line: LyricLine, positionMs: Long): Int {
        var active = -1
        for ((index, word) in line.words.withIndex()) {
            if (word.startMs <= positionMs) active = index else break
        }
        return active
    }

    /**
     * Words to highlight for one line, with timings.
     *
     * Real per-word timings win when the LRC file carries them.
     * Otherwise the line's words are spread across its time window
     * — [line.startMs] to [nextLineStartMs], or
     * [LAST_LINE_WINDOW_MS] for the last line — weighted by word
     * length: a longer word takes longer to sing, so it gets a
     * longer slot (equal-length words stay even). Each word keeps
     * at least [MIN_ESTIMATED_WORD_SLOT_MS], so a very wordy line
     * cannot collapse a short word to 0 ms; when the window is too
     * small even for the minimums it falls back to an even split.
     * The result is an *estimate*: callers must not present it as
     * measured word timing (see [LyricLine.hasWordTimings]).
     *
     * Never throws: a degenerate window (next line at or before
     * this line's start) falls back to the last-line window, and a
     * one-word line gets one word spanning the whole window.
     */
    fun wordsForLine(line: LyricLine, nextLineStartMs: Long?): List<LyricWord> {
        if (line.words.isNotEmpty()) return line.words
        val parts = line.text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (parts.isEmpty()) return emptyList()
        val windowEnd = nextLineStartMs
            ?.takeIf { it > line.startMs }
            ?: (line.startMs + LAST_LINE_WINDOW_MS)
        val windowMs = maxOf(windowEnd - line.startMs, parts.size.toLong())
        // Slot per word: the minimum, plus the rest of the window
        // shared out in proportion to word length. Integer division
        // can shave a millisecond or two off the total; the last
        // word's end is pinned to windowEnd below, which absorbs it.
        val lengths = parts.map { it.length.coerceAtLeast(1) }
        val totalLength = lengths.sum()
        val minTotal = MIN_ESTIMATED_WORD_SLOT_MS * parts.size
        val slots: List<Long> = if (windowMs <= minTotal) {
            val slotMs = windowMs / parts.size
            parts.map { slotMs }
        } else {
            val remaining = windowMs - minTotal
            lengths.map { len ->
                MIN_ESTIMATED_WORD_SLOT_MS + remaining * len / totalLength
            }
        }
        var cursor = line.startMs
        return parts.mapIndexed { index, word ->
            val start = cursor
            val end = if (index == parts.lastIndex) windowEnd else start + slots[index]
            cursor = start + slots[index]
            LyricWord(startMs = start, endMs = maxOf(end, start), text = word)
        }
    }

    /**
     * Render lines back to LRC text (used to cache synced lyrics
     * with the same timestamps, without re-parsing the original).
     * Word timings are re-emitted as enhanced-LRC *angle-bracket*
     * tags (`<mm:ss.cc>` — square brackets would be read back as
     * extra line time tags), so a cached row keeps them instead of
     * silently dropping to line-level sync on the next view.
     */
    fun render(lines: List<LyricLine>): String {
        return lines.joinToString("\n") { line ->
            val tag = formatTag(line.startMs)
            if (line.words.isEmpty()) {
                "$tag ${line.text}"
            } else {
                val words = line.words.joinToString(" ") { word ->
                    "${formatWordTag(word.startMs)}${word.text}"
                }
                "$tag $words"
            }
        }
    }

    /** Milliseconds → `[mm:ss.cc]` line tag. */
    private fun formatTag(ms: Long): String {
        val totalSeconds = ms / 1_000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        val centis = (ms % 1_000) / 10
        return "[%02d:%02d.%02d]".format(minutes, seconds, centis)
    }

    /** Milliseconds → `<mm:ss.cc>` enhanced-LRC word tag. */
    private fun formatWordTag(ms: Long): String {
        val totalSeconds = ms / 1_000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        val centis = (ms % 1_000) / 10
        return "<%02d:%02d.%02d>".format(minutes, seconds, centis)
    }
}

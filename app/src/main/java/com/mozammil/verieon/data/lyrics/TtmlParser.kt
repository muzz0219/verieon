package com.mozammil.verieon.data.lyrics

import com.mozammil.verieon.model.LyricLine
import com.mozammil.verieon.model.LyricWord

/**
 * TTML → [LyricLine]s (pure Kotlin, regex-based, no XML parser —
 * the TTML from BetterLyrics / Paxsenix / Unison is a flat
 * `<p begin end><span begin end>word</span>…</p>` document, and a
 * regex pass over it is testable on the plain JVM where Android's
 * XML pull parser is a stub).
 *
 * Time forms handled: clock time `HH:MM:SS.mmm` / `MM:SS.mmm`,
 * offset `12.345s`, and `1234ms`. A `<p>` with no usable begin is
 * skipped (guessing its time would be fake sync). Word spans
 * without a begin contribute their text to the line but no word
 * timing. XML entities (`&amp;` etc.) are decoded; any other
 * markup inside a line is stripped.
 */
object TtmlParser {

    private val P_TAG = Regex(
        """<p\b([^>]*)>(.*?)</p>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )
    private val SPAN_TAG = Regex(
        """<span\b([^>]*)>(.*?)</span>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )
    private val BEGIN_ATTR = Regex("""begin\s*=\s*"([^"]+)"""", RegexOption.IGNORE_CASE)
    private val END_ATTR = Regex("""end\s*=\s*"([^"]+)"""", RegexOption.IGNORE_CASE)
    private val ANY_TAG = Regex("""<[^>]+>""")
    private val CLOCK = Regex("""^(?:(\d+):)?(\d{1,2}):(\d{1,2})(?:[.:](\d{1,3}))?$""")
    private val OFFSET_S = Regex("""^(\d+(?:\.\d+)?)s$""")
    private val OFFSET_MS = Regex("""^(\d+(?:\.\d+)?)ms$""")
    private val ENTITY_NUM = Regex("""&#(\d+);""")
    private val ENTITY_HEX = Regex("""&#x([0-9a-fA-F]+);""")

    /** Parse TTML text into time-ordered lines. Empty on blank/garbage input. */
    fun parse(ttml: String): List<LyricLine> {
        if (ttml.isBlank()) return emptyList()
        val lines = mutableListOf<LyricLine>()
        for (match in P_TAG.findAll(ttml)) {
            val attrs = match.groupValues[1]
            val startMs = parseTime(BEGIN_ATTR.find(attrs)?.groupValues?.get(1))
                ?: continue
            val inner = match.groupValues[2]
            val words = parseWords(inner, startMs)
            val text = decodeEntities(ANY_TAG.replace(inner, " "))
                .replace(Regex("\\s+"), " ")
                .trim()
            if (text.isEmpty()) continue
            lines.add(LyricLine(startMs = startMs, text = text, words = words))
        }
        return fillWordEnds(lines.sortedBy { it.startMs })
    }

    private fun parseWords(inner: String, lineStartMs: Long): List<LyricWord> {
        val spans = SPAN_TAG.findAll(inner).toList()
        if (spans.isEmpty()) return emptyList()
        val words = mutableListOf<LyricWord>()
        for (span in spans) {
            val attrs = span.groupValues[1]
            val startMs = parseTime(BEGIN_ATTR.find(attrs)?.groupValues?.get(1))
                ?: continue
            val text = decodeEntities(ANY_TAG.replace(span.groupValues[2], " "))
                .replace(Regex("\\s+"), " ")
                .trim()
            if (text.isEmpty()) continue
            words.add(LyricWord(startMs = startMs, endMs = startMs, text = text))
        }
        return words.sortedBy { it.startMs }
    }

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

    /**
     * One TTML time expression → ms. Null when unparseable.
     * Public so tests can pin the formats down.
     */
    fun parseTime(raw: String?): Long? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        CLOCK.find(value)?.let { match ->
            val hours = match.groupValues[1].toLongOrNull() ?: 0L
            val minutes = match.groupValues[2].toLongOrNull() ?: return null
            val seconds = match.groupValues[3].toLongOrNull() ?: return null
            val fraction = match.groupValues[4]
            val fractionMs = when (fraction.length) {
                0 -> 0L
                1 -> fraction.toLongOrNull()?.times(100) ?: return null
                2 -> fraction.toLongOrNull()?.times(10) ?: return null
                else -> fraction.take(3).toLongOrNull() ?: return null
            }
            return ((hours * 60 + minutes) * 60 + seconds) * 1_000 + fractionMs
        }
        OFFSET_S.find(value)?.let { match ->
            return ((match.groupValues[1].toDoubleOrNull() ?: return null) * 1_000).toLong()
        }
        OFFSET_MS.find(value)?.let { match ->
            return (match.groupValues[1].toDoubleOrNull() ?: return null).toLong()
        }
        return null
    }

    /** Decode the XML entities that appear in lyric text. */
    fun decodeEntities(text: String): String {
        var out = text
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
        out = ENTITY_HEX.replace(out) { match ->
            val code = match.groupValues[1].toIntOrNull(16) ?: return@replace match.value
            code.toChar().toString()
        }
        out = ENTITY_NUM.replace(out) { match ->
            val code = match.groupValues[1].toIntOrNull() ?: return@replace match.value
            code.toChar().toString()
        }
        return out
    }
}

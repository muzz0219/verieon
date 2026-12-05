package com.mozammil.verieon.ui.aurora

import com.mozammil.verieon.model.LrcParser
import com.mozammil.verieon.model.LyricLine
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Constellation-lyrics math (v1.3 — Verci-style star map).
 *
 * Synced lyrics are not a list here: every sung word is a node on
 * a star map, nodes joined in singing order by faint lines. The
 * word being sung lights up gold and larger, with a red dot above
 * it; sung words stay gold-dim; upcoming words stay dim white.
 *
 * The data is the SAME synced lyrics the ribbon view uses
 * ([LrcParser.wordsForLine] — real per-word timings when the LRC
 * file carries them, otherwise the words spread by word length
 * across the line's window, which is an estimate and is never presented as
 * measured timing). This file only decides which words are visible
 * and where they sit. Pure Kotlin, no Android/Compose dependency,
 * so the map is unit-tested on the JVM.
 *
 * Layout (reworked after the first phone test, 5 Dec): the old
 * jittered 4-column grid crammed Hindi words into each other —
 * "संग" sat on top of "लिए", words clipped at the edges — because
 * it never measured a word. The new layout measures first: the
 * caller measures every window word at its largest drawn size and
 * hands the sizes in; words are then placed one by one, in singing
 * order, at deterministic random spots, and a spot is rejected
 * when its rect (word rect + padding) would intersect a word
 * already placed. A word that cannot fit anywhere is skipped,
 * never squeezed or clipped. The result is scattered, like the
 * reel — no grid, no overlap, no clipped words.
 */

/** One word on the constellation map. */
data class ConstellationWord(
    /** Start time of this word, milliseconds from the track start. */
    val startMs: Long,
    /** End time (the next word's start, or the next line's start). */
    val endMs: Long,
    val text: String,
    /** Order in the song (0 = first word sung). */
    val globalIndex: Int,
    /** Which lyric line this word belongs to. */
    val lineIndex: Int,
)

/** Measured size of one word on the canvas, in px. */
data class WordSize(
    val width: Float,
    val height: Float,
)

/**
 * Per-word style variation on the map, deterministic from the seed
 * — the same song always draws the same stars. Rotation in
 * [-12, +12] degrees and a size factor in [0.85, 1.1], like the
 * reel's tilted, mixed-size words.
 */
data class ConstellationWordStyle(
    val rotationDegrees: Float,
    val sizeFactor: Float,
)

fun constellationWordStyle(seed: Long, globalIndex: Int): ConstellationWordStyle {
    val random = Random(seed + globalIndex * 31L)
    return ConstellationWordStyle(
        rotationDegrees = (random.nextFloat() * 2f - 1f) * 12f,
        sizeFactor = 0.85f + random.nextFloat() * 0.25f,
    )
}

/** A word with its position on the canvas (px, centre of the word). */
data class PlacedWord(
    val word: ConstellationWord,
    val x: Float,
    val y: Float,
    /** Tilt of the word, degrees, around its centre. */
    val rotationDegrees: Float = 0f,
    /** Size factor applied when the word was measured/drawn. */
    val sizeFactor: Float = 1f,
)

/** Maximum words on one map — a longer window would crowd the canvas. */
const val CONSTELLATION_MAX_WORDS: Int = 14

/** Margin inside the canvas; no word is ever drawn closer to the edge than this. */
const val CONSTELLATION_MARGIN_PX: Float = 16f

/** Breathing room around each placed word; two words never come closer than this. */
const val CONSTELLATION_WORD_PADDING_PX: Float = 8f

/** Candidate spots tried per word before the word is skipped. */
private const val CONSTELLATION_MAX_TRIES: Int = 60

/** Lattice used for the first candidate spots: 8 x 5 cells. */
private const val CONSTELLATION_LATTICE_COLS: Int = 8
private const val CONSTELLATION_LATTICE_ROWS: Int = 5

private data class FloatRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    fun intersects(other: FloatRect): Boolean =
        left < other.right && right > other.left &&
            top < other.bottom && bottom > other.top
}

/**
 * Flatten synced lines into time-ordered constellation words.
 * Lines with no words (blank after parsing) are skipped; the
 * global index counts only the words that make the map.
 */
fun buildConstellationWords(lines: List<LyricLine>): List<ConstellationWord> {
    val words = mutableListOf<ConstellationWord>()
    for ((lineIndex, line) in lines.withIndex()) {
        val nextStart = lines.getOrNull(lineIndex + 1)?.startMs
        for (word in LrcParser.wordsForLine(line, nextStart)) {
            words.add(
                ConstellationWord(
                    startMs = word.startMs,
                    endMs = word.endMs,
                    text = word.text,
                    globalIndex = words.size,
                    lineIndex = lineIndex,
                ),
            )
        }
    }
    return words
}

/**
 * Index of the word being sung at [positionMs]: the last word
 * whose start is at or before the position. -1 when nothing has
 * started yet (position before the first word).
 */
fun activeWordIndex(words: List<ConstellationWord>, positionMs: Long): Int =
    words.indexOfLast { it.startMs <= positionMs }

/**
 * The visible window: the words of the line being sung plus the
 * next line, so the eye reads forward along the map. Before the
 * first word is sung the window is EMPTY — the map stays quiet
 * (ambient only) during a music intro instead of showing words
 * nobody has sung yet. On the last line it is that line alone.
 * Capped at [CONSTELLATION_MAX_WORDS] — a very wordy line pair
 * is cut after the cap, in singing order.
 */
fun constellationWindow(
    words: List<ConstellationWord>,
    activeWord: Int,
): List<ConstellationWord> {
    if (words.isEmpty() || activeWord < 0) return emptyList()
    val line = words[activeWord].lineIndex
    val window = words.filter { it.lineIndex == line || it.lineIndex == line + 1 }
    return window.take(CONSTELLATION_MAX_WORDS)
}

/**
 * Lay a window out as a scattered star map.
 *
 * [sizes] must hold the measured size of every window word, in the
 * same order as [window] — the caller measures each word at its
 * largest drawn size (active size, bold), so the rect placed here
 * always contains the drawn word whatever its state. Words are
 * placed one by one in singing order; candidates come from a
 * jittered lattice first (it covers the canvas evenly, so a big
 * word finds a gap if one exists) and then uniform random spots,
 * and a spot is rejected when its rect (the axis-aligned box of
 * the rotated word, plus [CONSTELLATION_WORD_PADDING_PX] on every
 * side) would intersect a word already placed. A word that fits
 * nowhere is skipped — never squeezed, never clipped. The same
 * [seed] always draws the same map.
 */
fun layoutConstellation(
    window: List<ConstellationWord>,
    sizes: List<WordSize>,
    widthPx: Float,
    heightPx: Float,
    seed: Long,
): List<PlacedWord> {
    if (window.isEmpty() || widthPx <= 0f || heightPx <= 0f) return emptyList()
    val usableWidth = widthPx - CONSTELLATION_MARGIN_PX * 2
    val usableHeight = heightPx - CONSTELLATION_MARGIN_PX * 2
    if (usableWidth <= 0f || usableHeight <= 0f) return emptyList()
    val placed = mutableListOf<PlacedWord>()
    val placedRects = mutableListOf<FloatRect>()
    for ((index, word) in window.withIndex()) {
        val size = sizes.getOrNull(index) ?: continue
        val style = constellationWordStyle(seed, word.globalIndex)
        // Axis-aligned box of the rotated word, plus padding — the
        // box is what must not overlap, so a tilted or enlarged
        // word can never collide with a neighbour however drawn.
        val radians = Math.toRadians(style.rotationDegrees.toDouble())
        val cos = abs(cos(radians)).toFloat()
        val sin = abs(sin(radians)).toFloat()
        val boxW = size.width * cos + size.height * sin +
            CONSTELLATION_WORD_PADDING_PX * 2
        val boxH = size.width * sin + size.height * cos +
            CONSTELLATION_WORD_PADDING_PX * 2
        // A word bigger than the canvas can never fit — skip it
        // rather than drawing it clipped.
        if (boxW > usableWidth || boxH > usableHeight) continue
        val random = Random(seed + word.globalIndex * 101L)
        // Candidate spots: a jittered lattice first — it covers
        // the canvas evenly, so a big word finds a gap if one
        // exists — then uniform random spots up to the try budget.
        // Both draws come from the word's Random, so the map
        // stays deterministic.
        val candidates = ArrayDeque<Pair<Float, Float>>()
        val cells = (0 until CONSTELLATION_LATTICE_COLS *
            CONSTELLATION_LATTICE_ROWS).shuffled(random)
        val cellW = usableWidth / CONSTELLATION_LATTICE_COLS
        val cellH = usableHeight / CONSTELLATION_LATTICE_ROWS
        for (cell in cells) {
            val col = cell % CONSTELLATION_LATTICE_COLS
            val row = cell / CONSTELLATION_LATTICE_COLS
            val jitterX = (random.nextFloat() * 2f - 1f) *
                (cellW / 2 - boxW / 2).coerceAtLeast(0f)
            val jitterY = (random.nextFloat() * 2f - 1f) *
                (cellH / 2 - boxH / 2).coerceAtLeast(0f)
            val cx = (CONSTELLATION_MARGIN_PX + (col + 0.5f) * cellW + jitterX)
                .coerceIn(
                    CONSTELLATION_MARGIN_PX + boxW / 2,
                    widthPx - CONSTELLATION_MARGIN_PX - boxW / 2,
                )
            val cy = (CONSTELLATION_MARGIN_PX + (row + 0.5f) * cellH + jitterY)
                .coerceIn(
                    CONSTELLATION_MARGIN_PX + boxH / 2,
                    heightPx - CONSTELLATION_MARGIN_PX - boxH / 2,
                )
            candidates.add(cx to cy)
        }
        while (candidates.size < CONSTELLATION_MAX_TRIES) {
            candidates.add(
                (CONSTELLATION_MARGIN_PX + boxW / 2 +
                    random.nextFloat() * (usableWidth - boxW)) to
                    (CONSTELLATION_MARGIN_PX + boxH / 2 +
                        random.nextFloat() * (usableHeight - boxH)),
            )
        }
        var chosen: Pair<Float, Float>? = null
        for ((cx, cy) in candidates) {
            val rect = FloatRect(
                left = cx - boxW / 2,
                top = cy - boxH / 2,
                right = cx + boxW / 2,
                bottom = cy + boxH / 2,
            )
            if (placedRects.none { it.intersects(rect) }) {
                chosen = cx to cy
                placedRects.add(rect)
                break
            }
        }
        val (cx, cy) = chosen ?: continue
        placed.add(
            PlacedWord(
                word = word,
                x = cx,
                y = cy,
                rotationDegrees = style.rotationDegrees,
                sizeFactor = style.sizeFactor,
            ),
        )
    }
    return placed
}

/** True when [word] is the word being sung right now. */
fun isConstellationActive(word: ConstellationWord, activeWord: Int): Boolean =
    activeWord >= 0 && word.globalIndex == activeWord

/** True when [word] has already been sung (and is not the active one). */
fun isConstellationSung(word: ConstellationWord, activeWord: Int): Boolean =
    activeWord >= 0 && word.globalIndex < activeWord

package com.mozammil.verieon.ui.aurora

import com.mozammil.verieon.model.LrcParser
import com.mozammil.verieon.model.LyricLine
import kotlin.math.ceil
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
 * file carries them, otherwise the words spread evenly across the
 * line's window, which is an estimate and is never presented as
 * measured timing). This file only decides which words are visible
 * and where they sit. Pure Kotlin, no Android/Compose dependency,
 * so the map is unit-tested on the JVM.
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

/** A word with its position on the canvas (px, centre of the word). */
data class PlacedWord(
    val word: ConstellationWord,
    val x: Float,
    val y: Float,
)

/** Maximum words on one map — a longer window would crowd the canvas. */
const val CONSTELLATION_MAX_WORDS: Int = 24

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
 * first word the window is the first two lines; on the last line
 * it is that line alone. Capped at [CONSTELLATION_MAX_WORDS] —
 * a very wordy line pair is cut after the cap, in singing order.
 */
fun constellationWindow(
    words: List<ConstellationWord>,
    activeWord: Int,
): List<ConstellationWord> {
    if (words.isEmpty()) return emptyList()
    val line = if (activeWord < 0) 0 else words[activeWord].lineIndex
    val window = words.filter { it.lineIndex == line || it.lineIndex == line + 1 }
    return window.take(CONSTELLATION_MAX_WORDS)
}

/**
 * Lay a window out on a jittered grid: words fill cells left to
 * right, top to bottom, each jittered inside its cell by a
 * deterministic random (seeded by [seed] + the word's global
 * index), so the same song always draws the same map. Cells keep
 * words apart — two words never share a cell — and every position
 * is clamped inside the canvas with a margin, so no word is ever
 * drawn half off-screen.
 */
fun layoutConstellation(
    window: List<ConstellationWord>,
    widthPx: Float,
    heightPx: Float,
    seed: Long,
): List<PlacedWord> {
    if (window.isEmpty() || widthPx <= 0f || heightPx <= 0f) return emptyList()
    val margin = 24f
    val cols = 4
    val rows = ceil(window.size / cols.toDouble()).toInt().coerceAtLeast(1)
    val cellW = (widthPx - margin * 2) / cols
    val cellH = (heightPx - margin * 2) / rows
    return window.mapIndexed { index, word ->
        val col = index % cols
        val row = index / cols
        val random = Random(seed + word.globalIndex * 31L)
        val jitterX = (random.nextFloat() * 2f - 1f) * cellW * 0.30f
        val jitterY = (random.nextFloat() * 2f - 1f) * cellH * 0.30f
        val cx = margin + (col + 0.5f) * cellW + jitterX
        val cy = margin + (row + 0.5f) * cellH + jitterY
        PlacedWord(
            word = word,
            x = cx.coerceIn(margin, widthPx - margin),
            y = cy.coerceIn(margin, heightPx - margin),
        )
    }
}

/** True when [word] is the word being sung right now. */
fun isConstellationActive(word: ConstellationWord, activeWord: Int): Boolean =
    activeWord >= 0 && word.globalIndex == activeWord

/** True when [word] has already been sung (and is not the active one). */
fun isConstellationSung(word: ConstellationWord, activeWord: Int): Boolean =
    activeWord >= 0 && word.globalIndex < activeWord

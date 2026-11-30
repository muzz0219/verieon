package com.mozammil.verieon.ui.common

/**
 * Shared play-count formatting (redesign Stage 4 — hoisted from
 * `ui.aurora.AuroraChartsLogic`, where Orbit and Deck were already
 * importing it).
 *
 * Compact display form of a real server count: "219M plays" ->
 * "219M", "12.4K plays" -> "12.4k" (the mockup's form), "1,234
 * plays" -> "1,234". Null in, null out — no count, no column.
 * Counts are REAL server data only; a number is never invented.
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

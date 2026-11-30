package com.mozammil.verieon.ui.about

/**
 * Contributors, counted from the real repo history (`git log`,
 * 2026-11-29 – 2026-12-01, 151 commits). Grouped by person: the
 * owner's two author names share one email; the agent's two
 * addresses are one contributor. No avatars: the repo is private,
 * so GitHub avatars need auth — initials are shown instead.
 * Regenerate from `git log` when the history moves.
 */
data class Contributor(
    val name: String,
    val role: String,
    val commits: Int,
    val firstCommit: String,
    val lastCommit: String,
)

val CONTRIBUTORS_AS_OF = "2026-12-01"
val CONTRIBUTORS_TOTAL_COMMITS = 151

val CONTRIBUTORS = listOf(
    Contributor("Md. Mozammil Siddiqui", "Project owner — Verieon is his app", 135, "2026-11-29", "2026-11-30"),
    Contributor("rosh", "Build agent — app code, fixes and releases", 13, "2026-11-29", "2026-11-30"),
    Contributor("Muse", "Build agent — app code and fixes", 3, "2026-11-30", "2026-11-30"),
)

package com.mozammil.verieon.ui.about

/**
 * Changelog — the app's own release history, written from the real
 * repo log (commit hashes below are the actual commits). Verieon is
 * still on its first public version (1.0, versionCode 1), so there
 * is no multi-version release list to show; instead every entry is
 * a dated build milestone, newest first, each verifiable in
 * `git log` or at https://github.com/muzz0219/verieon/commits
 * (private repo). Nothing here is invented: titles quote the real
 * commit subjects.
 */
data class ChangelogEntry(
    val date: String,
    val title: String,
    val commit: String,
    val details: List<String>,
)

val CHANGELOG_AS_OF = "2026-12-01"

val CHANGELOG = listOf(
    ChangelogEntry(
        date = "2026-11-30",
        title = "Listen Together, admin panel, playlist import, in-app updater",
        commit = "6f5690e",
        details = listOf(
            "Listen Together rooms — listen in sync with friends",
            "In-app admin panel (stats, content, settings)",
            "Playlist import, including from Spotify",
            "In-app updater: check, download, verify, install",
        ),
    ),
    ChangelogEntry(
        date = "2026-11-30",
        title = "Echo-style radio queue + Brain scorer",
        commit = "8167435",
        details = listOf(
            "Radio queue rebuilt to match Echo's behaviour",
            "On-device Brain scorer picks what plays next",
            "Queue de-duplication",
        ),
    ),
    ChangelogEntry(
        date = "2026-11-30",
        title = "Library Echo-exact rebuild + floating chrome",
        commit = "bbc2f95",
        details = listOf(
            "Library rebuilt Echo-style with floating chrome",
            "Per-song player colours",
        ),
    ),
    ChangelogEntry(
        date = "2026-11-30",
        title = "Stage 4: ten real skins (Vinyl Flow + Retro Cassette merged)",
        commit = "9d3b104",
        details = listOf(
            "Vinyl Flow and Retro Cassette skins land",
            "Ten skins in total, all switchable in Settings",
        ),
    ),
    ChangelogEntry(
        date = "2026-11-30",
        title = "Word-by-word synced lyrics",
        commit = "68850f8",
        details = listOf(
            "Lyrics highlight word by word as the song plays",
        ),
    ),
    ChangelogEntry(
        date = "2026-11-30",
        title = "Smart AI Queue",
        commit = "41cadb1",
        details = listOf(
            "On-device Smart AI Queue — mood/energy + taste scoring",
            "Mood-consistent auto-play after the manual queue ends",
            "The manual queue is never reordered by the AI",
        ),
    ),
    ChangelogEntry(
        date = "2026-11-30",
        title = "Rebrand Octave → Verieon",
        commit = "d32a3ab",
        details = listOf(
            "Visible name, package and User-Agent renamed to Verieon",
            "Splash credit: Developed by Mozammil Siddiqui",
        ),
    ),
    ChangelogEntry(
        date = "2026-11-29",
        title = "Playback fixed (REA): per-client /player chain",
        commit = "d9af18f",
        details = listOf(
            "VISIONOS, ANDROID_VR, IOS_PRODUCER and TVHTML5 clients",
            "Per-client headers — search and play both verified on phone",
        ),
    ),
    ChangelogEntry(
        date = "2026-11-29",
        title = "Stage 1: own-code YouTube Music client",
        commit = "8bdf1a7",
        details = listOf(
            "First build: search, browse and playback",
            "Written from scratch — no copied player code",
        ),
    ),
)

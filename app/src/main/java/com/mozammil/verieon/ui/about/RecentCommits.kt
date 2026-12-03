package com.mozammil.verieon.ui.about

/**
 * Recent git history (generated from the real repo log on 2026-12-01,
 * branch fix/update-about @ e7bd647 — 50 newest commits, newest first).
 * Regenerate with the same `git log` command when the history moves;
 * the screen states the as-of date. Link out to the live history at
 * https://github.com/muzz0219/verieon/commits (private repo).
 */
data class CommitEntry(
    val hash: String,
    val date: String,
    val author: String,
    val subject: String,
)

val RECENT_COMMITS_AS_OF = "2026-12-01"

val RECENT_COMMITS = listOf(
    CommitEntry("e7bd647", "2026-11-30", "Md. Mozammil Siddiqui", "Size: convert 10 Style B avatars PNG -> WebP q90 (3,399,678 -> 346,908 bytes)"),
    CommitEntry("6f5690e", "2026-11-30", "Md. Mozammil Siddiqui", "Merge fix/integrations: Listen Together + admin client + playlist import + updater + analytics"),
    CommitEntry("8167435", "2026-11-30", "Md. Mozammil Siddiqui", "Merge fix/queue-echo-exact: Echo-style radio queue + Brain + dedupe"),
    CommitEntry("2b146da", "2026-11-30", "Md. Mozammil Siddiqui", "Merge fix/bottom-sheet-motion: sheet motion + FAB + slim mini-player + About copy"),
    CommitEntry("32598d1", "2026-11-30", "Md. Mozammil Siddiqui", "Room v7 schema JSON (from green CI run 46476464775)"),
    CommitEntry("b6743e0", "2026-11-30", "rosh", "fix: nullable socket smart-cast in ping loop, drop deprecated distinctUntilChanged on StateFlow, nullable e.message fallbacks in friendlyError"),
    CommitEntry("13d5186", "2026-11-30", "rosh", "fix: rewrite backend parsing tests against the real contract — ListenServerMessage names, String parseMessage, Charts week/month, RoomSnapshot fields, Int version codes"),
    CommitEntry("5ca50f3", "2026-11-30", "rosh", "fix: remove /* inside KDoc in AdminViewModel — Kotlin block comments nest, so /admin/api/* swallowed the closing */"),
    CommitEntry("a50326d", "2026-11-30", "Md. Mozammil Siddiqui", "Fix BrainScorerTest: external-bonus candidate must not share the current artist"),
    CommitEntry("283cb5b", "2026-11-30", "rosh", "feat: Verieon integrations — Listen Together, admin panel, playlist import, in-app updater"),
    CommitEntry("a5b909d", "2026-11-30", "Md. Mozammil Siddiqui", "LibraryScreen: fix stale FAB comment (chrome is 128/88 dp, not ~140 dp)"),
    CommitEntry("734a08a", "2026-11-30", "Md. Mozammil Siddiqui", "Queue rebuild: Echo-exact radio queue + Brain scorer"),
    CommitEntry("b33d3d7", "2026-11-30", "Md. Mozammil Siddiqui", "Polish: animated bottom sheets, slim Echo-style mini-player, FAB + Downloaded fixes, About copy"),
    CommitEntry("e6127d4", "2026-11-30", "Md. Mozammil Siddiqui", "Merge fix: manual avatar-picker call site uses the new dialog signature (currentName + onConfirm -> setAvatarAndName)"),
    CommitEntry("29da263", "2026-11-30", "Md. Mozammil Siddiqui", "Merge remote-tracking branch 'origin/avatar/style-b' into HEAD"),
    CommitEntry("bbc2f95", "2026-11-30", "Md. Mozammil Siddiqui", "Merge fix/library-echo-exact: Library Echo-exact rebuild + floating chrome + per-song player colours"),
    CommitEntry("255b018", "2026-11-30", "Md. Mozammil Siddiqui", "AutoPlaylistsTest: allThreeTogetherInOrder needs 60 tracks at limit 50"),
    CommitEntry("5f94a52", "2026-11-30", "Md. Mozammil Siddiqui", "Add missing draw.clip import in LibraryScreen (EchoSourceToggle / collage tile)"),
    CommitEntry("07ffd89", "2026-11-30", "Md. Mozammil Siddiqui", "Fix extra closing brace in FloatingPillNav (leftover Column close)"),
    CommitEntry("f52d207", "2026-11-30", "Md. Mozammil Siddiqui", "Fix extra closing brace in FloatingPillNav after Column removal"),
    CommitEntry("bb02da4", "2026-11-30", "Md. Mozammil Siddiqui", "Library Echo-exact rebuild + floating chrome + per-song player colours"),
    CommitEntry("4dcdaf4", "2026-11-30", "Md. Mozammil Siddiqui", "Avatar Style B (3D): replace cartoon avatars, nameless + free-text name"),
    CommitEntry("ad9ee19", "2026-11-30", "Md. Mozammil Siddiqui", "Merge organise/detail-screens: Queue fixes, Trending header/ranks/Play All, detail-screen skin wash (shared SkinWashBackground)"),
    CommitEntry("41cadb1", "2026-11-30", "Md. Mozammil Siddiqui", "Merge organise/smart-queue: on-device Smart AI Queue (mood/energy + taste scoring, manual queue protected)"),
    CommitEntry("4998a63", "2026-11-30", "Md. Mozammil Siddiqui", "organise/detail-screens: queue count + hints, playlist chart header/ranks, artist/album alignment, skin wash on detail/browse screens"),
    CommitEntry("32e6b9c", "2026-11-30", "Md. Mozammil Siddiqui", "Merge organise/miniplayer-settings-avatar: slim mini-player, full-height Settings skin wash, 10-avatar system"),
    CommitEntry("8609a5b", "2026-11-30", "Md. Mozammil Siddiqui", "Merge organise/library-rebuild: Echo-style Library (Mix overview, Songs filters + sort direction, FAB, long-press, pull-to-refresh)"),
    CommitEntry("d93507a", "2026-11-30", "Md. Mozammil Siddiqui", "Merge organise/shared-home-search: empty-shelf guards, clean subtitles, Search fixes + pre-search page"),
    CommitEntry("9b2de6d", "2026-11-30", "Muse", "Smart AI Queue: mood-consistent auto-play after the manual queue ends"),
    CommitEntry("2df3170", "2026-11-30", "Muse", "Search: fill the pre-search void with Echo-style Trending + Recent rows"),
    CommitEntry("bd883dd", "2026-11-30", "Md. Mozammil Siddiqui", "Fix CI: ExperimentalFoundationApi opt-in for combinedClickable; songFilter backing MutableStateFlow"),
    CommitEntry("5f02993", "2026-11-30", "Md. Mozammil Siddiqui", "Fix Avatar.kt: missing foundation layout size import"),
    CommitEntry("814bd16", "2026-11-30", "Md. Mozammil Siddiqui", "Library rebuild (organise pass, audit §13.3)"),
    CommitEntry("b572ea2", "2026-11-30", "Md. Mozammil Siddiqui", "Orbit linear seek bar + plain-words EQ paused-effects note"),
    CommitEntry("3af065d", "2026-11-30", "Md. Mozammil Siddiqui", "Organise pass: slim mini-player, full-height Settings skin wash, choosable avatars"),
    CommitEntry("ae8ba15", "2026-11-30", "Muse", "Organise pass §1-2 (Home + Search): empty-shelf guards, shelf-card subtitle clean-up, unified section-label counts, search rows/padding"),
    CommitEntry("10a2448", "2026-11-30", "Md. Mozammil Siddiqui", "Organise pass: Deck scroll safety net + adaptive fan, Orbit disc height cap"),
    CommitEntry("f877234", "2026-11-30", "Md. Mozammil Siddiqui", "Fix phone-verdict #4: awaitPointerEvent is a scope member, not an import"),
    CommitEntry("d36976c", "2026-11-30", "Md. Mozammil Siddiqui", "Fix phone-verdict #4: tap-dead seek bars in Deck / Clean Light / Frost"),
    CommitEntry("aac4fb6", "2026-11-30", "Md. Mozammil Siddiqui", "Fix rebase: QueueSheet skin rows use rowActions (up/down + remove)"),
    CommitEntry("23c43a3", "2026-11-30", "Md. Mozammil Siddiqui", "Rebrand User-Agent Octave/1.0 -> Verieon/1.0 (LRCLIB)"),
    CommitEntry("60b084a", "2026-11-30", "Md. Mozammil Siddiqui", "Fix render(): word tags must be angle brackets"),
    CommitEntry("68850f8", "2026-11-30", "Md. Mozammil Siddiqui", "Word-by-word synced lyrics (Feature 2)"),
    CommitEntry("0d8ffe0", "2026-11-30", "Md. Mozammil Siddiqui", "Queue feature: PlayerManager enqueue API + Add to queue / Play next menus + queue sheet up/down reorder"),
    CommitEntry("0c486c2", "2026-11-30", "Md. Mozammil Siddiqui", "Fix phone-verdict #2/#3: player bottom bars clip, Library TabRow renders as solid gold block"),
    CommitEntry("d32a3ab", "2026-11-30", "Md. Mozammil Siddiqui", "Rebrand Octave → Verieon (visible + package rename)"),
    CommitEntry("d5853bc", "2026-11-30", "Md. Mozammil Siddiqui", "Stage 4: merge phone-verdict fixes (CI green run 46419001856)"),
    CommitEntry("d7089b8", "2026-11-30", "Md. Mozammil Siddiqui", "Stage 4: fix stale TEMPORARY FALLBACK docs in Skin.kt (no code change)"),
    CommitEntry("e7ae1e1", "2026-11-30", "Md. Mozammil Siddiqui", "Stage 4: update SkinRegistryTest for all-ten-real (CI fix)"),
    CommitEntry("9d3b104", "2026-11-30", "Md. Mozammil Siddiqui", "Stage 4: merge Vinyl Flow + Retro Cassette skins (CI green run 46415482193)"),
)

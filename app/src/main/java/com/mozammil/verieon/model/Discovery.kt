package com.mozammil.verieon.model

/**
 * Discovery models (Slice 2.6, ARCHITECTURE.md §7.5): charts, moods &
 * genres, India shelves, search suggestions, and home shortcuts.
 *
 * Every shelf here comes from a real InnerTube `/browse` response —
 * nothing is invented: charts are the server's own charts (labelled
 * with the country the server actually returned), moods/genres are
 * the server's own category buttons, and the India shelves are the
 * server's "Bollywood & Indian" category page. "For you" is
 * deterministic rules over the user's own history/likes (see
 * [com.mozammil.verieon.domain.discovery.ForYouRules]) — it is rules,
 * not AI, and the code says so wherever it is shown.
 */

/** One playlist in search results (type label "Playlist"). */
data class PlaylistResult(
    val browseId: String,
    val title: String,
    /** e.g. "YouTube Music • 50 songs", as returned by the server. */
    val subtitle: String,
    val thumbnailUrl: String?,
)

/** A YouTube Music playlist page (`/browse` with a `VL…` browseId). */
data class PlaylistDetail(
    val browseId: String,
    val title: String,
    /** e.g. "Playlist • 2026 • 50 songs • 3 hours, 4 minutes". */
    val info: String?,
    val thumbnailUrl: String?,
    val tracks: List<Track>,
    /**
     * The next-page token YouTube issued with this page (the shelf's
     * `continuations`), or null when the list is complete. The client
     * follows it; the UI never shows it.
     */
    val continuation: String? = null,
    /**
     * How many browse pages the client fetched for this list
     * (1 = first page only). Shown in the sync message so a
     * stuck-at-100 sync names its own cause (2 Dec 2026).
     */
    val pagesFetched: Int = 1,
    /**
     * The continuation reply's structure (key names only, e.g.
     * `top=[...] cc=[...] act0=[appendContinuationItemsAction]
     * items=100`) from the last continuation page fetched, or ""
     * when no continuation was fetched. Shown in Diagnostics so a
     * stuck sync names its own cause (v12, 2 Dec 2026).
     */
    val debug: String = "",
)

/** One follow-up page of a playlist browse: its tracks plus the next-page token (null when the list is complete). */
data class PlaylistContinuationPage(
    val tracks: List<Track>,
    val continuation: String?,
    /** The reply's structure (key names only) — see [PlaylistDetail.debug]. */
    val shape: String = "",
)

/** One mood or genre button from the moods & genres page. */
data class MoodCategory(
    val name: String,
    val browseId: String,
    /** Server-issued params for the category page — followed live,
     *  never hardcoded (they are opaque and may rotate). */
    val params: String,
    /** YouTube's own per-category colour (`solid.leftStripeColor`,
     *  ARGB int) from the moods page — the authentic card colour.
     *  Null when the server sends none (old fixtures). */
    val stripeColor: Int? = null,
)

/** The moods & genres page: two grids of category buttons. */
data class MoodsAndGenres(
    val moods: List<MoodCategory>,
    val genres: List<MoodCategory>,
) {
    /** The "Bollywood & Indian" genre, when the server lists it —
     *  the entry point for the India shelves. */
    fun bollywoodCategory(): MoodCategory? =
        genres.firstOrNull { it.name.equals("Bollywood & Indian", ignoreCase = true) }
}

/**
 * The charts page: its shelves plus the country the server actually
 * served them for (parsed from the page's own country selector —
 * "United States" in the response observed live 30 Nov 2026).
 * The country is shown in the UI so charts are never mislabelled.
 */
data class ChartsResult(
    val shelves: List<Shelf>,
    val country: String?,
)

/** Search suggestions from `/music/get_search_suggestions`. */
data class SearchSuggestions(
    /** Plain text completions, in the server's order. */
    val suggestions: List<String>,
    /** Top-result rows (songs/artists/albums/playlists), if any. */
    val topResults: SearchResult,
)

/** Where a home shortcut leads. */
enum class ShortcutKind {
    /** One of the user's own playlists (Room id). */
    LOCAL_PLAYLIST,

    /** A browse page with a stable browseId (charts, new releases). */
    BROWSE,

    /** The moods & genres screen. */
    MOODS,

    /** A mood/genre category page, resolved live by name
     *  (its params come from the server, never stored). */
    CATEGORY,
}

/**
 * One home shortcut (R-SHORTCUTS): up to 6, customisable, stored in
 * DataStore as JSON (see `HomeShortcuts`). [id] is the playlist Room
 * id for [ShortcutKind.LOCAL_PLAYLIST], the browseId for
 * [ShortcutKind.BROWSE], the category name for
 * [ShortcutKind.CATEGORY], and unused for [ShortcutKind.MOODS].
 */
data class HomeShortcut(
    val kind: ShortcutKind,
    val id: String,
    val title: String,
)

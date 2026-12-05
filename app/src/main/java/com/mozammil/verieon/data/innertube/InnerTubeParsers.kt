package com.mozammil.verieon.data.innertube

import com.mozammil.verieon.model.AlbumDetail
import com.mozammil.verieon.model.AlbumResult
import com.mozammil.verieon.model.ArtistDetail
import com.mozammil.verieon.model.ArtistResult
import com.mozammil.verieon.model.BrowseResult
import com.mozammil.verieon.model.ChartsResult
import com.mozammil.verieon.model.MoodCategory
import com.mozammil.verieon.model.MoodsAndGenres
import com.mozammil.verieon.model.PlaylistContinuationPage
import com.mozammil.verieon.model.PlaylistDetail
import com.mozammil.verieon.model.PlaylistResult
import com.mozammil.verieon.model.RadioQueuePage
import com.mozammil.verieon.model.SearchResult
import com.mozammil.verieon.model.SearchSuggestions
import com.mozammil.verieon.model.Shelf
import com.mozammil.verieon.model.ShelfItem
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.model.VideoResult
import com.mozammil.verieon.model.toTrack
import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure InnerTube response parsers (Slice F, ARCHITECTURE.md §12.2).
 *
 * Moved byte-for-byte out of [InnerTubeClient] so the parsing can be
 * unit-tested on the JVM against real-shaped fixtures
 * (`src/test/resources/fixtures/`) — no network, no Android
 * framework, no client instance needed. Every function stays
 * defensive (`opt*` everywhere; a malformed item is skipped, never
 * a crash). The parser shapes were verified live from this VM on
 * 29 Nov 2026 (see the class doc on [InnerTubeClient]); the tests
 * pin those shapes so a silent server-side change fails loudly.
 *
 * Own code only — written from the observed responses, never copied
 * from another client.
 */
object InnerTubeParsers {

    // ------------------------------------------------------------------
    // Search response parsing (all defensive: opt* everywhere, skip
    // malformed items instead of crashing).
    // ------------------------------------------------------------------

    fun parseSearchResponse(root: JSONObject): SearchResult {
        val songs = mutableListOf<Track>()
        val artists = mutableListOf<ArtistResult>()
        val albums = mutableListOf<AlbumResult>()
        val playlists = mutableListOf<PlaylistResult>()
        val videos = mutableListOf<VideoResult>()
        var topResult: Track? = null

        val sections = root
            .optJSONObject("contents")
            ?.optJSONObject("tabbedSearchResultsRenderer")
            ?.optJSONArray("tabs")
            ?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")
            ?: return SearchResult(emptyList(), emptyList(), emptyList())

        for (i in 0 until sections.length()) {
            val section = sections.optJSONObject(i) ?: continue
            // The Top result card (1 Dec 2026, probe-proven): the
            // single best match — e.g. Arijit Singh's "Teri Meri
            // Kahaani" — which the old code skipped entirely, so
            // obscure uploads filled the list. Only a song card
            // (watchable videoId) becomes the Top result; a Radio
            // card or a header-only card is skipped.
            section.optJSONObject("musicCardShelfRenderer")?.let { card ->
                if (topResult == null) {
                    topResult = parseTopResultCard(card)
                }
            }
            // Two shapes observed / documented: a shelf with its own
            // contents, or a flat itemSectionRenderer whose contents
            // are the list items directly. Anything else (e.g. the
            // musicCardShelfRenderer "Radio" card) is skipped.
            val items: JSONArray = section.optJSONObject("musicShelfRenderer")
                ?.optJSONArray("contents")
                ?: section.optJSONObject("itemSectionRenderer")
                    ?.optJSONArray("contents")
                ?: continue
            for (j in 0 until items.length()) {
                val item = items.optJSONObject(j)
                    ?.optJSONObject("musicResponsiveListItemRenderer")
                    ?: continue
                try {
                    parseListItem(item)?.let { parsed ->
                        when (parsed) {
                            is Track -> songs.add(parsed)
                            is ArtistResult -> artists.add(parsed)
                            is AlbumResult -> albums.add(parsed)
                            is PlaylistResult -> playlists.add(parsed)
                            is VideoResult -> videos.add(parsed)
                        }
                    }
                } catch (_: Exception) {
                    // Skip this one malformed item; keep the rest.
                }
            }
        }
        return SearchResult(songs, artists, albums, playlists, videos, topResult)
    }

    /**
     * One `musicCardShelfRenderer` → the Top result [Track], or null
     * when the card is not a song (Radio card, artist card, header
     * only) or is malformed. Title + artist come from the card's own
     * runs; the artist is the run after "Song • " in the subtitle.
     * The cover is the card's own thumbnail — the first real artwork
     * the search response ever carries for its best match.
     */
    private fun parseTopResultCard(card: JSONObject): Track? {
        val videoId = card.optJSONObject("onTap")
            ?.optJSONObject("watchEndpoint")
            ?.optString("videoId")
            ?.takeIf { it.isNotBlank() } ?: return null
        val title = runsText(card.optJSONObject("title"))
            .takeIf { it.isNotBlank() } ?: return null
        val subtitleRuns = card.optJSONObject("subtitle")
            ?.optJSONArray("runs")
            ?.let { runs ->
                (0 until runs.length())
                    .mapNotNull { runs.optJSONObject(it)?.optString("text") }
            }.orEmpty()
        // Subtitle runs are ["Song", " • ", "<artist>", ...] — the
        // artist is the first non-separator run after the type.
        val artist = subtitleRuns.drop(2)
            .firstOrNull { it.isNotBlank() && it.trim() != "•" }
            ?.trim()
            .orEmpty()
        return Track(
            videoId = videoId,
            title = title,
            artist = artist,
            album = null,
            durationSeconds = null,
            thumbnailUrl = largestThumbnail(card.optJSONObject("thumbnail")),
            viewCount = null,
        )
    }

    /**
     * Parse one musicResponsiveListItemRenderer into a [Track],
     * [ArtistResult], [AlbumResult], [PlaylistResult] or
     * [VideoResult]; null when the item is a type we do not model
     * (profile, podcast, episode, …) or is unusable.
     *
     * The type label is the primary classifier, but the item's own
     * browse pageType is trusted too: suggestion top-results carry
     * no type label at all (an artist row's second column is "652M
     * monthly audience"), so a row whose endpoint says ARTIST is an
     * artist even when its label is not the word "Artist".
     *
     * Videos are their own type, not songs: the "Video" label
     * returns a [VideoResult] so the Videos search tab can filter
     * on it. A video still plays through the shared path
     * ([VideoResult.toTrack]).
     */
    internal fun parseListItem(item: JSONObject): Any? {
        val flexColumns = item.optJSONArray("flexColumns") ?: return null
        if (flexColumns.length() < 1) return null

        val title = flexColumnRuns(flexColumns, 0).firstOrNull()?.text
            ?.takeIf { it.isNotBlank() } ?: return null
        val thumbnailUrl = largestThumbnail(item.optJSONObject("thumbnail"))

        // flexColumns[1] runs: [type label, " • ", name run(s), ...].
        // The type label is the reliable classifier (observed live).
        val secondColumnRuns = flexColumnRuns(flexColumns, 1)
        val typeLabel = secondColumnRuns.firstOrNull()?.text?.trim().orEmpty()
        val nameRuns = if (secondColumnRuns.size > 1) secondColumnRuns.drop(1) else emptyList()

        val navigationEndpoint = item.optJSONObject("navigationEndpoint")
        val browseEndpoint = navigationEndpoint?.optJSONObject("browseEndpoint")
        val browseId = browseEndpoint?.optString("browseId")?.takeIf { it.isNotBlank() }
        val pageType = browseEndpoint
            ?.optJSONObject("browseEndpointContextSupportedConfigs")
            ?.optJSONObject("browseEndpointContextMusicConfig")
            ?.optString("pageType").orEmpty()

        val videoId = extractVideoId(item)

        return when {
            typeLabel.equals("Artist", ignoreCase = true) ||
                pageType == "MUSIC_PAGE_TYPE_ARTIST" -> {
                if (browseId == null) null
                else ArtistResult(browseId = browseId, name = title, thumbnailUrl = thumbnailUrl)
            }
            typeLabel.equals("Album", ignoreCase = true) ||
                pageType == "MUSIC_PAGE_TYPE_ALBUM" -> {
                if (browseId == null) null
                else AlbumResult(
                    browseId = browseId,
                    title = title,
                    artist = artistFromRuns(nameRuns),
                    thumbnailUrl = thumbnailUrl,
                )
            }
            // Slice 2.6: playlists are a search tab now. The type
            // label is the classifier; the pageType covers items
            // whose label is missing. The subtitle runs are e.g.
            // [" • ", "YouTube Music", " • ", "50 songs"] — joined
            // with the separators kept, leading bullet trimmed.
            typeLabel.equals("Playlist", ignoreCase = true) ||
                pageType == "MUSIC_PAGE_TYPE_PLAYLIST" -> {
                if (browseId == null) null
                else PlaylistResult(
                    browseId = browseId,
                    title = title,
                    subtitle = nameRuns.joinToString("") { it.text }
                        .trim().trimStart('•').trim(),
                    thumbnailUrl = thumbnailUrl,
                )
            }
            typeLabel.equals("Song", ignoreCase = true) ||
                (typeLabel.isEmpty() && videoId != null) -> {
                if (videoId == null) null
                else Track(
                    videoId = videoId,
                    title = title,
                    // Job 8: artist names only — the count lives in
                    // [Track.viewCount], never glued onto the last
                    // artist. Songs carry it in a third flex column
                    // (["219M plays"]); videos carry it as the last
                    // segment of column 1.
                    artist = artistFromRuns(nameRuns),
                    album = albumFromRuns(nameRuns),
                    durationSeconds = durationFromRuns(nameRuns)
                        ?: durationFromFixedColumns(item),
                    thumbnailUrl = thumbnailUrl,
                    viewCount = countFromRuns(nameRuns)
                        ?: countFromRuns(flexColumnRuns(flexColumns, 2)),
                )
            }
            // Videos are their own result type (Dec 2026, Videos
            // search tab): same row shape as a song, but the tab
            // opens them in the Video tab instead of the Song tab.
            typeLabel.equals("Video", ignoreCase = true) -> {
                if (videoId == null) null
                else VideoResult(
                    videoId = videoId,
                    title = title,
                    artist = artistFromRuns(nameRuns),
                    durationSeconds = durationFromRuns(nameRuns)
                        ?: durationFromFixedColumns(item),
                    thumbnailUrl = thumbnailUrl,
                    viewCount = countFromRuns(nameRuns)
                        ?: countFromRuns(flexColumnRuns(flexColumns, 2)),
                )
            }
            else -> null // Profile, Podcast, Episode, and anything else: not modelled.
        }
    }

    /** videoId from the play overlay, falling back to title/menu endpoints. */
    internal fun extractVideoId(item: JSONObject): String? {
        val overlayVideoId = item
            .optJSONObject("overlay")
            ?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("musicPlayButtonRenderer")
            ?.optJSONObject("playNavigationEndpoint")
            ?.optJSONObject("watchEndpoint")
            ?.optString("videoId")
            ?.takeIf { it.isNotBlank() }
        if (overlayVideoId != null) return overlayVideoId

        val titleEndpointVideoId = item
            .optJSONArray("flexColumns")
            ?.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.optJSONArray("runs")
            ?.optJSONObject(0)
            ?.optJSONObject("navigationEndpoint")
            ?.optJSONObject("watchEndpoint")
            ?.optString("videoId")
            ?.takeIf { it.isNotBlank() }
        if (titleEndpointVideoId != null) return titleEndpointVideoId

        return item
            .optJSONObject("navigationEndpoint")
            ?.optJSONObject("watchEndpoint")
            ?.optString("videoId")
            ?.takeIf { it.isNotBlank() }
    }

    /** Largest thumbnail URL, or null. */
    internal fun largestThumbnail(thumbnailObj: JSONObject?): String? {
        val thumbnails = thumbnailObj
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
            ?: return null
        var bestUrl: String? = null
        var bestWidth = -1
        for (i in 0 until thumbnails.length()) {
            val thumb = thumbnails.optJSONObject(i) ?: continue
            val width = thumb.optInt("width", 0)
            val url = thumb.optString("url")
            if (url.isNotBlank() && width >= bestWidth) {
                bestWidth = width
                bestUrl = url
            }
        }
        return bestUrl
    }

    // ------------------------------------------------------------------
    // Browse response parsing (all defensive: opt* everywhere, skip
    // malformed shelves/items instead of crashing; empty result on
    // failure so the UI can fall back gracefully).
    //
    // Shapes verified live from this VM (29 Nov 2026, curl, WEB_REMIX):
    // home shelves, artist page, album page — see model/Browse.kt.
    // ------------------------------------------------------------------

    /** Shelves of a single-column browse page (home, artist sections). */
    fun parseBrowseShelves(root: JSONObject): BrowseResult {
        val sections = sectionListContents(root) ?: return BrowseResult(emptyList())
        val shelves = mutableListOf<Shelf>()
        for (i in 0 until sections.length()) {
            val section = sections.optJSONObject(i) ?: continue
            try {
                parseShelfSection(section)?.let { shelves.add(it) }
            } catch (_: Exception) {
                // Skip this one malformed shelf; keep the rest.
            }
        }
        return BrowseResult(shelves)
    }

    fun parseArtistPage(browseId: String, root: JSONObject): ArtistDetail? {
        val header = root.optJSONObject("header")
            ?.optJSONObject("musicImmersiveHeaderRenderer")
        val name = header?.let { runsText(it.optJSONObject("title")) }
            ?.takeIf { it.isNotBlank() } ?: return null
        val thumbnailUrl = largestThumbnail(header.optJSONObject("thumbnail"))
        val monthlyListeners = header.optJSONObject("monthlyListenerCount")
            ?.let { runsText(it) }?.takeIf { it.isNotBlank() }
        val description = header.optJSONObject("description")
            ?.let { runsText(it) }?.takeIf { it.isNotBlank() }

        val sections = sectionListContents(root) ?: JSONArray()
        val topSongs = mutableListOf<Track>()
        val shelves = mutableListOf<Shelf>()
        for (i in 0 until sections.length()) {
            val section = sections.optJSONObject(i) ?: continue
            try {
                val shelfRenderer = section.optJSONObject("musicShelfRenderer")
                if (shelfRenderer != null && topSongs.isEmpty()) {
                    // First list shelf on an artist page is the top songs.
                    val items = shelfRenderer.optJSONArray("contents") ?: continue
                    for (j in 0 until items.length()) {
                        val item = items.optJSONObject(j)
                            ?.optJSONObject("musicResponsiveListItemRenderer")
                            ?: continue
                        parseBrowseTrack(item, defaultArtist = name)?.let { topSongs.add(it) }
                    }
                    continue
                }
                parseShelfSection(section)?.let { shelves.add(it) }
            } catch (_: Exception) {
            }
        }
        return ArtistDetail(
            browseId = browseId,
            name = name,
            thumbnailUrl = thumbnailUrl,
            monthlyListeners = monthlyListeners,
            description = description,
            topSongs = topSongs,
            shelves = shelves,
        )
    }

    fun parseAlbumPage(browseId: String, root: JSONObject): AlbumDetail? {
        val twoColumn = root.optJSONObject("contents")
            ?.optJSONObject("twoColumnBrowseResultsRenderer")
            ?: return null
        // Header: tabs[0] content sectionListRenderer musicResponsiveHeaderRenderer.
        val tabSections = twoColumn
            .optJSONArray("tabs")
            ?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")
        var title: String? = null
        var artist = ""
        var artistBrowseId: String? = null
        var info: String? = null
        var thumbnailUrl: String? = null
        if (tabSections != null) {
            for (i in 0 until tabSections.length()) {
                val header = tabSections.optJSONObject(i)
                    ?.optJSONObject("musicResponsiveHeaderRenderer")
                    ?: continue
                title = runsText(header.optJSONObject("title")).takeIf { it.isNotBlank() }
                info = runsText(header.optJSONObject("subtitle")).takeIf { it.isNotBlank() }
                    ?: runsText(header.optJSONObject("secondSubtitle")).takeIf { it.isNotBlank() }
                val secondSubtitle =
                    runsText(header.optJSONObject("secondSubtitle")).takeIf { it.isNotBlank() }
                if (info != null && secondSubtitle != null && secondSubtitle != info) {
                    info = "$info • $secondSubtitle"
                }
                val strapline = header.optJSONObject("straplineTextOne")
                artist = runsText(strapline).takeIf { it.isNotBlank() }.orEmpty()
                artistBrowseId = strapline
                    ?.optJSONArray("runs")
                    ?.optJSONObject(0)
                    ?.optJSONObject("navigationEndpoint")
                    ?.optJSONObject("browseEndpoint")
                    ?.optString("browseId")
                    ?.takeIf { it.isNotBlank() }
                thumbnailUrl = largestThumbnail(header.optJSONObject("thumbnail"))
                break
            }
        }
        val albumTitle = title ?: return null
        // Track list: secondaryContents sectionListRenderer musicShelfRenderer.
        // (Observed: no thumbnails, no durations, no navigationEndpoint —
        // the videoId lives in playlistItemData.)
        val secondarySections = twoColumn
            .optJSONObject("secondaryContents")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")
        val tracks = mutableListOf<Track>()
        val shelves = mutableListOf<Shelf>()
        if (secondarySections != null) {
            for (i in 0 until secondarySections.length()) {
                val section = secondarySections.optJSONObject(i) ?: continue
                try {
                    val shelfRenderer = section.optJSONObject("musicShelfRenderer")
                    if (shelfRenderer != null && tracks.isEmpty()) {
                        val items = shelfRenderer.optJSONArray("contents") ?: continue
                        for (j in 0 until items.length()) {
                            val item = items.optJSONObject(j)
                                ?.optJSONObject("musicResponsiveListItemRenderer")
                                ?: continue
                            parseBrowseTrack(
                                item,
                                defaultArtist = artist,
                                defaultAlbum = albumTitle,
                                defaultThumbnail = thumbnailUrl,
                            )?.let { tracks.add(it) }
                        }
                        continue
                    }
                    parseShelfSection(section)?.let { shelves.add(it) }
                } catch (_: Exception) {
                }
            }
        }
        return AlbumDetail(
            browseId = browseId,
            title = albumTitle,
            artist = artist,
            artistBrowseId = artistBrowseId,
            info = info,
            thumbnailUrl = thumbnailUrl,
            tracks = tracks,
            shelves = shelves,
        )
    }

    // ------------------------------------------------------------------
    // Slice 2.6 — discovery parsers (charts / moods & genres /
    // playlist pages / search suggestions). Shapes verified live
    // from this VM on 30 Nov 2026 (curl, WEB_REMIX); fixtures under
    // `src/test/resources/fixtures/` pin them.
    // ------------------------------------------------------------------

    /**
     * The charts page's country, parsed from its own country
     * selector ("United States" in the live response) — so the UI
     * labels the charts with the country the server actually served,
     * never a guessed one. Null when the selector is absent.
     */
    fun parseChartsCountry(root: JSONObject): String? {
        val sections = sectionListContents(root) ?: return null
        for (i in 0 until sections.length()) {
            val shelf = sections.optJSONObject(i)
                ?.optJSONObject("musicShelfRenderer") ?: continue
            val subheaders = shelf.optJSONArray("subheaders") ?: continue
            for (j in 0 until subheaders.length()) {
                val button = subheaders.optJSONObject(j)
                    ?.optJSONObject("musicSideAlignedItemRenderer")
                    ?.optJSONArray("startItems")
                    ?.optJSONObject(0)
                    ?.optJSONObject("musicSortFilterButtonRenderer")
                    ?: continue
                return runsText(button.optJSONObject("title"))
                    .takeIf { it.isNotBlank() }
            }
        }
        return null
    }

    /**
     * The moods & genres page: two `gridRenderer`s of
     * `musicNavigationButtonRenderer` items ("Moods & moments" and
     * "Genres"), each carrying the category's browseId + params.
     * Grids are matched by header text, falling back to order
     * (first = moods, second = genres) when a header is missing.
     */
    fun parseMoodsAndGenres(root: JSONObject): MoodsAndGenres {
        val sections = sectionListContents(root)
            ?: return MoodsAndGenres(emptyList(), emptyList())
        val grids = mutableListOf<Pair<String, List<MoodCategory>>>()
        for (i in 0 until sections.length()) {
            val section = sections.optJSONObject(i) ?: continue
            val grid = section.optJSONObject("gridRenderer") ?: continue
            val headerTitle = grid.optJSONObject("header")
                ?.optJSONObject("gridHeaderRenderer")
                ?.optJSONObject("title")
                ?.let { runsText(it) }
                .orEmpty()
            val items = mutableListOf<MoodCategory>()
            val arr = grid.optJSONArray("items") ?: continue
            for (j in 0 until arr.length()) {
                val button = arr.optJSONObject(j)
                    ?.optJSONObject("musicNavigationButtonRenderer") ?: continue
                val name = runsText(button.optJSONObject("buttonText"))
                    .takeIf { it.isNotBlank() } ?: continue
                val endpoint = button.optJSONObject("clickCommand")
                    ?.optJSONObject("browseEndpoint") ?: continue
                val browseId = endpoint.optString("browseId")
                    .takeIf { it.isNotBlank() } ?: continue
                val params = endpoint.optString("params")
                    .takeIf { it.isNotBlank() } ?: continue
                // YouTube's own per-category colour (1 Dec 2026,
                // live probe): `solid.leftStripeColor` — the
                // authentic card colour. optInt keeps the ARGB bit
                // pattern (values above Int.MAX_VALUE wrap signed).
                val stripeColor = button.optJSONObject("solid")
                    ?.takeIf { it.has("leftStripeColor") }
                    ?.optInt("leftStripeColor")
                items.add(MoodCategory(name, browseId, params, stripeColor))
            }
            grids.add(headerTitle to items)
        }
        val moods = grids.firstOrNull { it.first.contains("Mood", ignoreCase = true) }?.second
            ?: grids.getOrNull(0)?.second
            ?: emptyList()
        val genres = grids.firstOrNull { it.first.contains("Genre", ignoreCase = true) }?.second
            ?: grids.getOrNull(1)?.second
            ?: emptyList()
        return MoodsAndGenres(moods, genres)
    }

    /**
     * A YouTube Music playlist page (`VL…` browseId). Header in
     * `tabs[0].content.sectionListRenderer` as a
     * `musicResponsiveHeaderRenderer` (title, "Playlist • year",
     * "N songs • duration"); tracks in `secondaryContents` as a
     * `musicPlaylistShelfRenderer` of list rows (videoId in
     * `playlistItemData`, duration in fixedColumns — same row shape
     * as [parseBrowseTrack] already handles).
     */
    fun parsePlaylistPage(browseId: String, root: JSONObject): PlaylistDetail? {
        val twoColumn = root.optJSONObject("contents")
            ?.optJSONObject("twoColumnBrowseResultsRenderer")
            ?: return null
        val tabSections = twoColumn
            .optJSONArray("tabs")
            ?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")
        var title: String? = null
        var info: String? = null
        var thumbnailUrl: String? = null
        if (tabSections != null) {
            for (i in 0 until tabSections.length()) {
                val header = tabSections.optJSONObject(i)
                    ?.optJSONObject("musicResponsiveHeaderRenderer")
                    ?: continue
                title = runsText(header.optJSONObject("title"))
                    .takeIf { it.isNotBlank() }
                val subtitle = runsText(header.optJSONObject("subtitle"))
                    .takeIf { it.isNotBlank() }
                val secondSubtitle = runsText(header.optJSONObject("secondSubtitle"))
                    .takeIf { it.isNotBlank() }
                info = listOfNotNull(subtitle, secondSubtitle)
                    .joinToString(" • ")
                    .takeIf { it.isNotBlank() }
                thumbnailUrl = largestThumbnail(header.optJSONObject("thumbnail"))
                break
            }
        }
        val playlistTitle = title ?: return null
        val tracks = mutableListOf<Track>()
        var continuation: String? = null
        val secondarySections = twoColumn
            .optJSONObject("secondaryContents")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")
        if (secondarySections != null) {
            for (i in 0 until secondarySections.length()) {
                val section = secondarySections.optJSONObject(i) ?: continue
                val shelfRenderer = section
                    .optJSONObject("musicPlaylistShelfRenderer") ?: continue
                if (continuation == null) {
                    continuation = shelfContinuationToken(shelfRenderer)
                }
                val items = shelfRenderer.optJSONArray("contents") ?: continue
                for (j in 0 until items.length()) {
                    val item = items.optJSONObject(j)
                        ?.optJSONObject("musicResponsiveListItemRenderer")
                        ?: continue
                    parseBrowseTrack(item, defaultArtist = "")?.let { tracks.add(it) }
                }
            }
        }
        // (2 Dec 2026 — the liked sync reported "(1 pages)": the
        // first page carries 100 tracks but the token sits in none
        // of the shelf spots, so widen the hunt. Order matters:
        // SHELF tokens first, section-list tokens after — a
        // section token answers with a sectionListContinuation
        // that has no onward token (v12: 141 of 260, dead end at
        // 2 pages — Diagnostics shape line, 2 Dec 14:44). Targeted
        // spots first, whole-tree scan last.)
        if (continuation == null) {
            // The shelf in the PRIMARY tab content.
            val primarySections = twoColumn
                .optJSONArray("tabs")
                ?.optJSONObject(0)
                ?.optJSONObject("tabRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("sectionListRenderer")
                ?.optJSONArray("contents")
            if (primarySections != null) {
                for (i in 0 until primarySections.length()) {
                    val shelfRenderer = primarySections.optJSONObject(i)
                        ?.optJSONObject("musicPlaylistShelfRenderer") ?: continue
                    continuation = shelfContinuationToken(shelfRenderer)
                    if (continuation != null) break
                }
            }
        }
        if (continuation == null) {
            // The sectionListRenderer wrappers (secondary, then
            // primary) — a token here is a dead end for the liked
            // list, so it is only a fallback now.
            continuation = sectionListContinuationToken(
                twoColumn.optJSONObject("secondaryContents")
                    ?.optJSONObject("sectionListRenderer"),
            )
            if (continuation == null) {
                continuation = sectionListContinuationToken(
                    twoColumn
                        .optJSONArray("tabs")
                        ?.optJSONObject(0)
                        ?.optJSONObject("tabRenderer")
                        ?.optJSONObject("content")
                        ?.optJSONObject("sectionListRenderer"),
                )
            }
        }
        if (continuation == null) {
            // Last resort: any pagination token anywhere in the page.
            continuation = findContinuationToken(root)
        }
        return PlaylistDetail(
            browseId = browseId,
            title = playlistTitle,
            info = info,
            thumbnailUrl = thumbnailUrl,
            tracks = tracks,
            continuation = continuation,
        )
    }

    /**
     * One playlist continuation page (`/browse` with a `continuation`
     * token). Three shapes, in order:
     * 1. `continuationContents.musicPlaylistShelfContinuation` (or
     *    `musicShelfContinuation`) — the usual shelf reply.
     * 2. `continuationContents.sectionListContinuation` — the reply
     *    when the token hangs on the sectionListRenderer wrapper
     *    (2 Dec 2026: the liked sync reached 2 pages but added 0
     *    tracks, so the token came from a non-shelf spot and the
     *    reply was this shape, which the old code read as empty).
     *    The shelf renderer sits inside its `contents`, or the rows
     *    sit there directly with no shelf wrapper.
     * 3. Last resort: any `musicPlaylistShelfRenderer` /
     *    `musicShelfRenderer` anywhere in the reply tree.
     * Same row shape as the first page, plus the next token (null
     * when the list is complete). Never throws: an unrecognised
     * shape yields an empty page with no token, so the caller stops.
     */
    /**
     * Continuation-page parser (v12, 2 Dec 2026): the liked sync
     * tapped on the phone and still stopped at 100, so the
     * continuation reply's shape is not one of the known shelf /
     * section-list shapes. Try the known shapes first, then fall
     * back to a shape-agnostic whole-tree walk for rows + token,
     * and always record the reply's structure (key names only) in
     * [PlaylistContinuationPage.shape] so Diagnostics names the
     * real shape instead of us guessing a fourth one.
     */
    fun parsePlaylistShelfContinuation(root: JSONObject): PlaylistContinuationPage {
        val shape = describeShape(root)
        val known = parseKnownContinuationShapes(root)
        if (known.tracks.isNotEmpty()) return known.copy(shape = shape)
        val rows = mutableListOf<Track>()
        collectRows(root, rows)
        val token = findNextToken(root) ?: known.continuation
        return PlaylistContinuationPage(rows, token, shape)
    }

    /** Every music row anywhere in the reply (rows are not descended into). */
    private fun collectRows(node: Any?, out: MutableList<Track>) {
        when (node) {
            is JSONObject -> {
                val row = node.optJSONObject("musicResponsiveListItemRenderer")
                if (row != null) {
                    parseBrowseTrack(row, defaultArtist = "")?.let { out.add(it) }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) collectRows(node.opt(keys.next()), out)
            }
            is JSONArray -> for (i in 0 until node.length()) collectRows(node.opt(i), out)
        }
    }

    /** Next-page token, whichever wrapper carries it. Skips row subtrees. */
    private fun findNextToken(node: Any?): String? {
        when (node) {
            is JSONObject -> {
                if (node.has("musicResponsiveListItemRenderer")) return null
                node.optJSONObject("continuationItemRenderer")
                    ?.optJSONObject("continuationEndpoint")
                    ?.optJSONObject("continuationCommand")
                    ?.optString("token")?.takeIf { it.isNotBlank() }?.let { return it }
                node.optJSONObject("nextContinuationData")
                    ?.optString("continuation")?.takeIf { it.isNotBlank() }?.let { return it }
                node.optJSONObject("reloadContinuationData")
                    ?.optString("continuation")?.takeIf { it.isNotBlank() }?.let { return it }
                val keys = node.keys()
                while (keys.hasNext()) findNextToken(node.opt(keys.next()))?.let { return it }
            }
            is JSONArray -> for (i in 0 until node.length()) findNextToken(node.opt(i))?.let { return it }
        }
        return null
    }

    /** STRUCTURE ONLY — key names, never values, never track data, never the cookie. */
    private fun describeShape(root: JSONObject): String {
        fun keys(o: JSONObject?) = o?.keys()?.asSequence()?.toList()?.sorted()?.joinToString(",") ?: "-"
        val cc = root.optJSONObject("continuationContents")
        val act = root.optJSONArray("onResponseReceivedActions")?.optJSONObject(0)
        return "top=[" + keys(root) + "]" +
            " cc=[" + keys(cc) + "]" +
            " act0=[" + keys(act) + "]" +
            " items=" + (act?.optJSONObject("appendContinuationItemsAction")
                ?.optJSONArray("continuationItems")?.length() ?: 0)
    }

    private fun parseKnownContinuationShapes(root: JSONObject): PlaylistContinuationPage {
        val continuationContents = root.optJSONObject("continuationContents")
        val shelf = continuationContents
            ?.optJSONObject("musicPlaylistShelfContinuation")
            ?: continuationContents?.optJSONObject("musicShelfContinuation")
        if (shelf != null) return shelfPage(shelf)
        val sectionList = continuationContents?.optJSONObject("sectionListContinuation")
        if (sectionList != null) {
            val contents = sectionList.optJSONArray("contents")
            if (contents != null) {
                for (i in 0 until contents.length()) {
                    val item = contents.optJSONObject(i) ?: continue
                    val inner = item.optJSONObject("musicPlaylistShelfRenderer")
                        ?: item.optJSONObject("musicShelfRenderer")
                        ?: continue
                    return shelfPage(inner)
                }
                // Rows directly under the section list, no shelf wrapper.
                val direct = mutableListOf<Track>()
                for (i in 0 until contents.length()) {
                    val item = contents.optJSONObject(i)
                        ?.optJSONObject("musicResponsiveListItemRenderer")
                        ?: continue
                    parseBrowseTrack(item, defaultArtist = "")?.let { direct.add(it) }
                }
                if (direct.isNotEmpty()) {
                    return PlaylistContinuationPage(
                        direct,
                        sectionListContinuationToken(sectionList),
                    )
                }
            }
            sectionListContinuationToken(sectionList)?.let { token ->
                return PlaylistContinuationPage(emptyList(), token)
            }
        }
        findShelfRenderer(root)?.let { return shelfPage(it) }
        return PlaylistContinuationPage(emptyList(), null)
    }

    /** Rows + next token of one shelf renderer. */
    private fun shelfPage(shelf: JSONObject): PlaylistContinuationPage {
        val tracks = mutableListOf<Track>()
        val items = shelf.optJSONArray("contents") ?: JSONArray()
        for (j in 0 until items.length()) {
            val item = items.optJSONObject(j)
                ?.optJSONObject("musicResponsiveListItemRenderer")
                ?: continue
            parseBrowseTrack(item, defaultArtist = "")?.let { tracks.add(it) }
        }
        return PlaylistContinuationPage(tracks, shelfContinuationToken(shelf))
    }

    /** First playlist/music shelf renderer anywhere in the tree. */
    private fun findShelfRenderer(node: Any?): JSONObject? {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("musicPlaylistShelfRenderer")?.let { return it }
                node.optJSONObject("musicShelfRenderer")?.let { return it }
                val keys = node.keys()
                while (keys.hasNext()) {
                    findShelfRenderer(node.opt(keys.next()))?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findShelfRenderer(node.opt(i))?.let { return it }
                }
            }
        }
        return null
    }

    /**
     * The next-page token of a playlist shelf, either flavour.
     * Flavour 1 (usual): shelf.continuations[].nextContinuationData
     * (or reloadContinuationData). Flavour 2 (2 Dec 2026 — the
     * liked sync tapped on the phone and still stopped at 100, so
     * the liked page's token was never found here): YouTube
     * sometimes appends the token as the last list item instead —
     * contents[].continuationItemRenderer.continuationEndpoint.
     * continuationCommand.token (the token key is `token` inside
     * `continuationCommand`, NOT `continuationToken` on the
     * endpoint — the v12 read missed it, so the hunt fell through
     * to the section-list token and its reply dead-ended at 141
     * of 260). Both key spellings are tried, old first.
     * Without this the first page parses 100 tracks and the loop
     * never runs.
     */
    private fun shelfContinuationToken(shelf: JSONObject): String? {
        val continuations = shelf.optJSONArray("continuations")
        if (continuations != null) {
            for (i in 0 until continuations.length()) {
                val entry = continuations.optJSONObject(i) ?: continue
                val token = entry.optJSONObject("nextContinuationData")
                    ?.optString("continuation")?.takeIf { it.isNotBlank() }
                    ?: entry.optJSONObject("reloadContinuationData")
                        ?.optString("continuation")?.takeIf { it.isNotBlank() }
                    ?: entry.optJSONObject("continuationEndpoint")
                        ?.optJSONObject("continuationCommand")
                        ?.optString("token")?.takeIf { it.isNotBlank() }
                if (token != null) return token
            }
        }
        val items = shelf.optJSONArray("contents")
        if (items != null) {
            for (i in 0 until items.length()) {
                val endpoint = items.optJSONObject(i)
                    ?.optJSONObject("continuationItemRenderer")
                    ?.optJSONObject("continuationEndpoint")
                val token = endpoint?.optString("continuationToken")
                    ?.takeIf { it.isNotBlank() }
                    ?: endpoint?.optJSONObject("continuationCommand")
                        ?.optString("token")?.takeIf { it.isNotBlank() }
                if (token != null) return token
            }
        }
        return null
    }

    /**
     * The next-page token on a sectionListRenderer itself
     * (`continuations[].nextContinuationData`, or the reload
     * flavour). YouTube sometimes hangs the token on the list
     * wrapper instead of the shelf inside it.
     */
    private fun sectionListContinuationToken(sectionList: JSONObject?): String? {
        if (sectionList == null) return null
        val continuations = sectionList.optJSONArray("continuations") ?: return null
        for (i in 0 until continuations.length()) {
            val entry = continuations.optJSONObject(i) ?: continue
            val token = entry.optJSONObject("nextContinuationData")
                ?.optString("continuation")?.takeIf { it.isNotBlank() }
                ?: entry.optJSONObject("reloadContinuationData")
                    ?.optString("continuation")?.takeIf { it.isNotBlank() }
            if (token != null) return token
        }
        return null
    }

    /**
     * Last-resort token hunt (2 Dec 2026): the liked sync
     * reported "(1 pages)", so the token is in none of the
     * targeted spots. Walk the whole page tree for any
     * next/reload continuation token. Only reached when every
     * targeted spot came up empty; the liked page has one
     * shelf, so the first token found is its token.
     */
    private fun findContinuationToken(node: Any?): String? {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("nextContinuationData")
                    ?.optString("continuation")?.takeIf { it.isNotBlank() }?.let { return it }
                node.optJSONObject("reloadContinuationData")
                    ?.optString("continuation")?.takeIf { it.isNotBlank() }?.let { return it }
                node.optJSONObject("continuationItemRenderer")
                    ?.optJSONObject("continuationEndpoint")
                    ?.optString("continuationToken")?.takeIf { it.isNotBlank() }?.let { return it }
                node.optJSONObject("continuationItemRenderer")
                    ?.optJSONObject("continuationEndpoint")
                    ?.optJSONObject("continuationCommand")
                    ?.optString("token")?.takeIf { it.isNotBlank() }?.let { return it }
                val keys = node.keys()
                while (keys.hasNext()) {
                    findContinuationToken(node.opt(keys.next()))?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findContinuationToken(node.opt(i))?.let { return it }
                }
            }
        }
        return null
    }

    /**
     * The signed-in account's playlists, from the library corpus
     * page (`FEmusic_library_corpus`, fix/account-system — Echo
     * §9.2 #7, "Selected YTM playlists").
     *
     * Defensive by design: the library page's exact shelf shape
     * varies (grid vs shelf, single vs two-column), so instead of
     * assuming one path the parser walks the whole JSON tree and
     * collects every `musicTwoRowItemRenderer` whose
     * navigationEndpoint carries a `VL…` playlist browseId, with
     * its title + subtitle. A playlist that appears twice is kept
     * once. Returns empty when the page has no playlists at all —
     * the caller reports that honestly instead of inventing any.
     */
    fun parseLibraryPlaylists(root: JSONObject): List<com.mozammil.verieon.data.account.YtmPlaylist> {
        val found = LinkedHashMap<String, com.mozammil.verieon.data.account.YtmPlaylist>()
        fun visit(value: Any?) {
            when (value) {
                is JSONObject -> {
                    value.optJSONObject("musicTwoRowItemRenderer")?.let { item ->
                        val title = runsText(item.optJSONObject("title"))
                        val subtitle = runsText(item.optJSONObject("subtitle"))
                        val browseId = item.optJSONObject("navigationEndpoint")
                            ?.optJSONObject("browseEndpoint")
                            ?.optString("browseId")
                            .orEmpty()
                        if (browseId.startsWith("VL") && title.isNotBlank()) {
                            found.putIfAbsent(
                                browseId,
                                com.mozammil.verieon.data.account.YtmPlaylist(
                                    browseId = browseId,
                                    title = title,
                                    subtitle = subtitle,
                                ),
                            )
                        }
                    }
                    val keys = value.keys()
                    while (keys.hasNext()) visit(value.opt(keys.next()))
                }
                is org.json.JSONArray -> {
                    for (i in 0 until value.length()) visit(value.opt(i))
                }
            }
        }
        visit(root)
        return found.values.toList()
    }

    /**
     * Search suggestions (`POST /music/get_search_suggestions`):
     * `contents[]` of `searchSuggestionsSectionRenderer`s — the
     * first holds `searchSuggestionRenderer` text completions
     * (the `searchEndpoint.query` is the exact query to run), later
     * ones hold top-result list rows parsed by [parseListItem].
     */
    fun parseSearchSuggestions(root: JSONObject): SearchSuggestions {
        val empty = SearchSuggestions(
            emptyList(),
            SearchResult(emptyList(), emptyList(), emptyList()),
        )
        val suggestions = mutableListOf<String>()
        val songs = mutableListOf<Track>()
        val artists = mutableListOf<ArtistResult>()
        val albums = mutableListOf<AlbumResult>()
        val playlists = mutableListOf<PlaylistResult>()
        val contents = root.optJSONArray("contents") ?: return empty
        for (i in 0 until contents.length()) {
            val section = contents.optJSONObject(i)
                ?.optJSONObject("searchSuggestionsSectionRenderer") ?: continue
            val items = section.optJSONArray("contents") ?: continue
            for (j in 0 until items.length()) {
                val item = items.optJSONObject(j) ?: continue
                val suggestionRenderer = item.optJSONObject("searchSuggestionRenderer")
                if (suggestionRenderer != null) {
                    val query = suggestionRenderer
                        .optJSONObject("navigationEndpoint")
                        ?.optJSONObject("searchEndpoint")
                        ?.optString("query")
                        ?.takeIf { it.isNotBlank() }
                    val text = runsText(suggestionRenderer.optJSONObject("suggestion"))
                        .takeIf { it.isNotBlank() }
                        // Fallback: a plain-string suggestion (a server
                        // variant without runs) — never render a bare
                        // magnifier row when the server did send text.
                        // Only a real JSON string counts here: a runs
                        // object must never leak in as raw JSON text.
                        ?: (suggestionRenderer.opt("suggestion") as? String)
                            ?.takeIf { it.isNotBlank() }
                    (query ?: text)?.let { suggestions.add(it) }
                    continue
                }
                val listItem = item
                    .optJSONObject("musicResponsiveListItemRenderer") ?: continue
                try {
                    parseListItem(listItem)?.let { parsed ->
                        when (parsed) {
                            is Track -> songs.add(parsed)
                            is ArtistResult -> artists.add(parsed)
                            is AlbumResult -> albums.add(parsed)
                            is PlaylistResult -> playlists.add(parsed)
                            // A video top-result is a playable row in
                            // the dropdown, like a song row (the Videos
                            // tab is the full search results only).
                            is VideoResult -> songs.add(parsed.toTrack())
                        }
                    }
                } catch (_: Exception) {
                    // Skip this one malformed top result; keep the rest.
                }
            }
        }
        return SearchSuggestions(
            suggestions,
            SearchResult(songs, artists, albums, playlists),
        )
    }

    // ------------------------------------------------------------------
    // Queue radio — `/next` playlist panel (queue-echo-rea.md §3A).
    //
    // Shape verified live from this VM on 30 Nov 2026 (curl,
    // WEB_REMIX): the initial page lives at
    // contents.singleColumnMusicWatchNextResultsRenderer.tabbedRenderer
    // .watchNextTabbedResultsRenderer.tabs[0].tabRenderer.content
    // .musicQueueRenderer.content.playlistPanelRenderer, whose
    // contents[] are `playlistPanelVideoRenderer` rows (title runs,
    // longBylineText runs "Artist • 4B views • 30M likes", plain
    // `thumbnail.thumbnails[]`, lengthText "3:33", a top-level
    // `videoId`, and `selected = true` on the seed). A plain /next
    // with only a videoId returns just the seed + an
    // `automixPreviewVideoRenderer` row (skipped); the full radio
    // comes from playlistId "RDAMVM"+videoId (50 items,
    // isInfinite, numItemsToShow 25) with a
    // `nextRadioContinuationData` token. Paging that token returns
    // `continuationContents.playlistPanelContinuation` in the same
    // row shape (no selected row, no seed).
    // ------------------------------------------------------------------

    /**
     * Parse one `/next` response (initial page or continuation page)
     * into a [RadioQueuePage]. Defensive throughout: a missing panel
     * or an unparseable row yields an empty page, never a crash.
     * [seedVideoId] locates the current index when the response
     * carries no `selected` row (fallbacks: selected row, seed id,
     * then 0).
     */
    fun parseNextPage(root: JSONObject, seedVideoId: String? = null): RadioQueuePage {
        val panel = nextPanel(root) ?: return RadioQueuePage(emptyList(), 0, null)
        val tracks = mutableListOf<Track>()
        var selectedIndex = -1
        val contents = panel.optJSONArray("contents") ?: JSONArray()
        for (i in 0 until contents.length()) {
            val item = contents.optJSONObject(i) ?: continue
            val renderer = item.optJSONObject("playlistPanelVideoRenderer") ?: continue
            try {
                parsePanelVideo(renderer)?.let { track ->
                    if (renderer.optBoolean("selected", false) && selectedIndex < 0) {
                        selectedIndex = tracks.size
                    }
                    tracks.add(track)
                }
            } catch (_: Exception) {
                // Skip this one malformed row; keep the rest.
            }
        }
        val currentIndex = when {
            selectedIndex >= 0 -> selectedIndex
            seedVideoId != null -> tracks.indexOfFirst { it.videoId == seedVideoId }
                .takeIf { it >= 0 } ?: 0
            else -> 0
        }
        return RadioQueuePage(tracks, currentIndex, nextContinuation(panel))
    }

    /** The playlist panel of a `/next` response, initial or continuation. */
    private fun nextPanel(root: JSONObject): JSONObject? {
        // Initial page.
        val initial = root.optJSONObject("contents")
            ?.optJSONObject("singleColumnMusicWatchNextResultsRenderer")
            ?.optJSONObject("tabbedRenderer")
            ?.optJSONObject("watchNextTabbedResultsRenderer")
            ?.optJSONArray("tabs")
            ?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("musicQueueRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("playlistPanelRenderer")
        if (initial != null) return initial
        // Continuation page.
        return root.optJSONObject("continuationContents")
            ?.optJSONObject("playlistPanelContinuation")
    }

    /** The next-page token of a panel, either continuation flavour. */
    private fun nextContinuation(panel: JSONObject): String? {
        val continuations = panel.optJSONArray("continuations") ?: return null
        for (i in 0 until continuations.length()) {
            val entry = continuations.optJSONObject(i) ?: continue
            val token = entry.optJSONObject("nextContinuationData")
                ?.optString("continuation")?.takeIf { it.isNotBlank() }
                ?: entry.optJSONObject("nextRadioContinuationData")
                    ?.optString("continuation")?.takeIf { it.isNotBlank() }
            if (token != null) return token
        }
        return null
    }

    /** One `playlistPanelVideoRenderer` row → a [Track], or null when unusable. */
    private fun parsePanelVideo(renderer: JSONObject): Track? {
        val title = runsText(renderer.optJSONObject("title"))
            .takeIf { it.isNotBlank() } ?: return null
        val videoId = renderer.optString("videoId").takeIf { it.isNotBlank() }
            ?: renderer.optJSONObject("navigationEndpoint")
                ?.optJSONObject("watchEndpoint")
                ?.optString("videoId")?.takeIf { it.isNotBlank() }
            ?: return null
        val bylineRuns = runsToTextRuns(
            renderer.optJSONObject("longBylineText")?.optJSONArray("runs"),
        )
        val duration = renderer.optJSONObject("lengthText")
            ?.optJSONArray("runs")
            ?.let { runs ->
                (0 until runs.length()).firstNotNullOfOrNull { i ->
                    parseDurationSeconds(runs.optJSONObject(i)?.optString("text").orEmpty())
                }
            }
        return Track(
            videoId = videoId,
            title = title,
            // Job 8 discipline again: the byline is "Artist • 4B
            // views • 30M likes" — the count must never glue onto
            // the artist name.
            artist = artistFromRuns(bylineRuns),
            album = null,
            durationSeconds = duration,
            thumbnailUrl = largestThumbnailFromArray(
                renderer.optJSONObject("thumbnail")?.optJSONArray("thumbnails"),
            ),
            viewCount = countFromRuns(bylineRuns),
        )
    }

    /** A raw `runs` array → [TextRun]s (same shape as [flexColumnRuns]). */
    internal fun runsToTextRuns(runs: JSONArray?): List<TextRun> {
        if (runs == null) return emptyList()
        return (0 until runs.length()).mapNotNull { i ->
            val run = runs.optJSONObject(i) ?: return@mapNotNull null
            val text = run.optString("text")
            if (text.isEmpty()) return@mapNotNull null
            val pageType = run
                .optJSONObject("navigationEndpoint")
                ?.optJSONObject("browseEndpoint")
                ?.optJSONObject("browseEndpointContextSupportedConfigs")
                ?.optJSONObject("browseEndpointContextMusicConfig")
                ?.optString("pageType")
            TextRun(text, pageType)
        }
    }

    /** Largest thumbnail URL from a plain `thumbnails[]` array, or null. */
    internal fun largestThumbnailFromArray(thumbnails: JSONArray?): String? {
        if (thumbnails == null) return null
        var bestUrl: String? = null
        var bestWidth = -1
        for (i in 0 until thumbnails.length()) {
            val thumb = thumbnails.optJSONObject(i) ?: continue
            val width = thumb.optInt("width", 0)
            val url = thumb.optString("url")
            if (url.isNotBlank() && width >= bestWidth) {
                bestWidth = width
                bestUrl = url
            }
        }
        return bestUrl
    }

    /** `sectionListRenderer.contents` of a single-column browse page. */
    internal fun sectionListContents(root: JSONObject): JSONArray? =
        root.optJSONObject("contents")
            ?.optJSONObject("singleColumnBrowseResultsRenderer")
            ?.optJSONArray("tabs")
            ?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")

    /**
     * One section → one [Shelf], or null when the section is a type we
     * skip (e.g. `musicTastebuilderShelfRenderer`) or has no usable items.
     */
    internal fun parseShelfSection(section: JSONObject): Shelf? {
        val carousel = section.optJSONObject("musicCarouselShelfRenderer")
        if (carousel != null) {
            val title = carousel.optJSONObject("header")
                ?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
                ?.optJSONObject("title")
                ?.let { runsText(it) }
                ?.takeIf { it.isNotBlank() } ?: return null
            val items = parseShelfItems(carousel.optJSONArray("contents"))
            return if (items.isEmpty()) null else Shelf(title, items)
        }
        val shelf = section.optJSONObject("musicShelfRenderer")
        if (shelf != null) {
            val title = shelf.optJSONObject("header")
                ?.optJSONObject("musicShelfHeaderRenderer")
                ?.optJSONObject("title")
                ?.let { runsText(it) }
                ?.takeIf { it.isNotBlank() }
                ?: "Songs"
            val items = parseShelfItems(shelf.optJSONArray("contents"))
            return if (items.isEmpty()) null else Shelf(title, items)
        }
        return null
    }

    internal fun parseShelfItems(contents: JSONArray?): List<ShelfItem> {
        val items = mutableListOf<ShelfItem>()
        if (contents == null) return items
        for (i in 0 until contents.length()) {
            val item = contents.optJSONObject(i) ?: continue
            try {
                val twoRow = item.optJSONObject("musicTwoRowItemRenderer")
                if (twoRow != null) {
                    parseTwoRowItem(twoRow)?.let { items.add(it) }
                    continue
                }
                val listItem = item.optJSONObject("musicResponsiveListItemRenderer")
                if (listItem != null) {
                    parseListItemAsShelfItem(listItem)?.let { items.add(it) }
                }
            } catch (_: Exception) {
            }
        }
        return items
    }

    /** A carousel card (playlist, album, artist, …). */
    internal fun parseTwoRowItem(renderer: JSONObject): ShelfItem? {
        val title = runsText(renderer.optJSONObject("title")).takeIf { it.isNotBlank() }
            ?: return null
        val subtitle = runsText(renderer.optJSONObject("subtitle"))
        val thumbnailUrl = largestThumbnail(renderer.optJSONObject("thumbnailRenderer"))
        val browseEndpoint = renderer.optJSONObject("navigationEndpoint")
            ?.optJSONObject("browseEndpoint")
        val browseId = browseEndpoint?.optString("browseId")?.takeIf { it.isNotBlank() }
        val pageType = browseEndpoint
            ?.optJSONObject("browseEndpointContextSupportedConfigs")
            ?.optJSONObject("browseEndpointContextMusicConfig")
            ?.optString("pageType")
        val videoId = renderer.optJSONObject("navigationEndpoint")
            ?.optJSONObject("watchEndpoint")
            ?.optString("videoId")?.takeIf { it.isNotBlank() }
            ?: extractVideoIdFromOverlay(renderer)
        if (videoId == null && browseId == null) return null
        return ShelfItem(
            title = title,
            subtitle = subtitle,
            thumbnailUrl = thumbnailUrl,
            videoId = videoId,
            browseId = browseId,
            pageType = pageType,
        )
    }

    /** A list-row item as a shelf card (quick-picks style shelves). */
    internal fun parseListItemAsShelfItem(item: JSONObject): ShelfItem? {
        val flexColumns = item.optJSONArray("flexColumns") ?: return null
        val title = flexColumnRuns(flexColumns, 0).firstOrNull()?.text
            ?.takeIf { it.isNotBlank() } ?: return null
        val column1Runs = flexColumnRuns(flexColumns, 1)
        val subtitle = runsToText(column1Runs)
        val videoId = extractVideoId(item)
        val browseEndpoint = item.optJSONObject("navigationEndpoint")
            ?.optJSONObject("browseEndpoint")
        val browseId = browseEndpoint?.optString("browseId")?.takeIf { it.isNotBlank() }
        val pageType = browseEndpoint
            ?.optJSONObject("browseEndpointContextSupportedConfigs")
            ?.optJSONObject("browseEndpointContextMusicConfig")
            ?.optString("pageType")
        if (videoId == null && browseId == null) return null
        return ShelfItem(
            title = title,
            subtitle = subtitle,
            thumbnailUrl = largestThumbnail(item.optJSONObject("thumbnail")),
            videoId = videoId,
            browseId = browseId,
            pageType = pageType,
            // Aurora Charts ranked list: the real play count, when
            // the server sent one as its own " • "-separated segment
            // ("Artist • 219M plays") or in a third flex column.
            // Null means no count exists — the UI hides the column
            // rather than inventing a number.
            playCount = countFromRuns(column1Runs)
                ?: countFromRuns(flexColumnRuns(flexColumns, 2)),
            durationSeconds = durationFromRuns(column1Runs)
                ?: durationFromFixedColumns(item),
        )
    }

    /**
     * A track row on an artist page (top songs) or an album page.
     * Unlike search results these rows carry no type label: column 0 is
     * the title, column 1 is the artist (artist pages) or empty / play
     * counts (album pages). The videoId comes from `playlistItemData`,
     * the play overlay, or the title run's watch endpoint, in that order.
     */
    internal fun parseBrowseTrack(
        item: JSONObject,
        defaultArtist: String,
        defaultAlbum: String? = null,
        defaultThumbnail: String? = null,
    ): Track? {
        val flexColumns = item.optJSONArray("flexColumns") ?: return null
        val title = flexColumnRuns(flexColumns, 0).firstOrNull()?.text
            ?.takeIf { it.isNotBlank() } ?: return null
        val videoId = item.optJSONObject("playlistItemData")
            ?.optString("videoId")?.takeIf { it.isNotBlank() }
            ?: extractVideoId(item)
            ?: return null
        val column1 = flexColumnRuns(flexColumns, 1)
        // Job 8: artist names only — a column that is just a count
        // ("3.4M views") falls back to the default artist instead of
        // wearing the count as a name.
        val artist = artistFromRuns(column1)
            .takeIf { it.isNotBlank() } ?: defaultArtist
        return Track(
            videoId = videoId,
            title = title,
            artist = artist,
            album = defaultAlbum ?: albumFromRuns(column1),
            durationSeconds = durationFromRuns(column1)
                ?: durationFromFixedColumns(item),
            thumbnailUrl = largestThumbnail(item.optJSONObject("thumbnail")) ?: defaultThumbnail,
            viewCount = countFromRuns(column1),
        )
    }

    /** Concatenated text of a `{"runs": [...]}` object (title, subtitle…). */
    internal fun runsText(obj: JSONObject?): String {
        val runs = obj?.optJSONArray("runs") ?: return ""
        val builder = StringBuilder()
        for (i in 0 until runs.length()) {
            builder.append(runs.optJSONObject(i)?.optString("text").orEmpty())
        }
        return builder.toString().trim()
    }

    /** videoId from a two-row item's thumbnail play overlay, if any. */
    internal fun extractVideoIdFromOverlay(renderer: JSONObject): String? =
        renderer
            .optJSONObject("thumbnailOverlay")
            ?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("musicPlayButtonRenderer")
            ?.optJSONObject("playNavigationEndpoint")
            ?.optJSONObject("watchEndpoint")
            ?.optString("videoId")
            ?.takeIf { it.isNotBlank() }

    // ------------------------------------------------------------------
    // Small parsing helpers
    // ------------------------------------------------------------------

    internal data class TextRun(val text: String, val pageType: String?)

    /** The runs of flexColumns[index], with each run's browse page type. */
    internal fun flexColumnRuns(flexColumns: JSONArray, index: Int): List<TextRun> {
        val column = flexColumns.optJSONObject(index)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?: return emptyList()
        val runs = column.optJSONObject("text")?.optJSONArray("runs") ?: return emptyList()
        return (0 until runs.length()).mapNotNull { i ->
            val run = runs.optJSONObject(i) ?: return@mapNotNull null
            val text = run.optString("text")
            if (text.isEmpty()) return@mapNotNull null
            val pageType = run
                .optJSONObject("navigationEndpoint")
                ?.optJSONObject("browseEndpoint")
                ?.optJSONObject("browseEndpointContextSupportedConfigs")
                ?.optJSONObject("browseEndpointContextMusicConfig")
                ?.optString("pageType")
            TextRun(text, pageType)
        }
    }

    /**
     * Hotfix 2.2, Job 8 — split the runs into " • "-separated segments
     * (each segment keeps its ", " / " & " joins). The old code dropped
     * every " • " run, so the trailing play/view count glued onto the
     * last artist name: "… & A.M. Turaz219M plays" (live `POST /search`
     * and `get_search_suggestions` for "binte dil", 30 Nov 2026).
     * Splitting first means the separator between artists and count
     * survives, and the count can be read as its own segment.
     */
    internal fun subtitleSegments(runs: List<TextRun>): List<String> {
        val segments = mutableListOf<String>()
        val current = StringBuilder()
        fun flush() {
            val text = current.toString().trim()
            if (text.isNotBlank()) segments.add(text)
            current.clear()
        }
        for (run in runs) {
            if (run.text.trim() in BULLET_SEPARATORS) {
                flush()
            } else {
                current.append(run.text)
            }
        }
        flush()
        // A leading type label ("Song", "Video", …) is a classifier,
        // not display text — the shelf call site passes the whole
        // column. (Hotfix 2.2 merge: the playback branch's runsToText
        // dropped it; the search branch's parseListItem drops it
        // upstream. Dropping here covers both paths.)
        return if (segments.firstOrNull() in TYPE_LABELS) segments.drop(1) else segments
    }

    /** " • " / " · " / " / " runs — the boundaries between segments. */
    private val BULLET_SEPARATORS = setOf("•", "·", "/")

    /** Type-label runs that open a column — classifiers, never display text. */
    private val TYPE_LABELS = setOf(
        "Song", "Video", "Artist", "Album", "Playlist", "Profile",
        "Podcast", "Episode",
    )

    /** A play/view count exactly as the server phrases it. */
    private val COUNT_TEXT = Regex(
        """^\s*[\d.,]+\s*([KMB]|million|billion|thousand)?\s*(views|plays|listens|streams|monthly audience|monthly listeners|subscribers)\s*$""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * Rebuild display text from the runs after the type label, dropping
     * a trailing duration run if present. Segments stay joined with
     * " • " — "Artist1, Artist2 & Artist3 • 219M plays" — never glued.
     * Separator runs (", ", " & ") inside a segment are part of the
     * text, so concatenating reproduces "Artist1, Artist2 & Artist3".
     */
    internal fun runsToText(runs: List<TextRun>): String =
        subtitleSegments(runs)
            .dropLastWhile { parseDurationSeconds(it) != null }
            .joinToString(" • ")

    /**
     * The artist names: the first segment, unless the whole column is
     * just a count ("Video • 101K views" has no artist at all — the
     * count must not masquerade as one) or just a duration ("3:24").
     */
    internal fun artistFromRuns(runs: List<TextRun>): String {
        val first = subtitleSegments(runs).firstOrNull() ?: return ""
        if (COUNT_TEXT.matches(first)) return ""
        // A duration-only column is not an artist either.
        if (parseDurationSeconds(first) != null) return ""
        return first
    }

    /** The play/view count segment, if any ("219M plays", "29M views"). */
    internal fun countFromRuns(runs: List<TextRun>): String? =
        subtitleSegments(runs).lastOrNull { COUNT_TEXT.matches(it) }

    /** Album name, if any run links to an album browse page. */
    internal fun albumFromRuns(runs: List<TextRun>): String? =
        runs.firstOrNull { it.pageType == "MUSIC_PAGE_TYPE_ALBUM" }?.text

    /** "m:ss" / "h:mm:ss" run, if any (absent in observed search results). */
    internal fun durationFromRuns(runs: List<TextRun>): Long? {
        for (run in runs.asReversed()) {
            parseDurationSeconds(run.text)?.let { return it }
        }
        return null
    }

    /**
     * Duration from fixedColumns, the shelf-style location ("3:14").
     *
     * Fix (Slice 2.6): the key is
     * `musicResponsiveListItemFixedColumnRenderer` — the old code
     * looked for `…FlexColumnRenderer` (no "Fixed"), which never
     * matches, so fixed-column durations were always null. The
     * flex-column key is still tried as a fallback. The playlist
     * page (`VL…`) carries its durations here, so this path is now
     * covered by `playlistFixtureParsesHeaderAndTracks`.
     */
    internal fun durationFromFixedColumns(item: JSONObject): Long? {
        val fixed = item.optJSONArray("fixedColumns") ?: return null
        for (i in 0 until fixed.length()) {
            val column = fixed.optJSONObject(i) ?: continue
            val runs = column
                .optJSONObject("musicResponsiveListItemFixedColumnRenderer")
                ?.optJSONObject("text")
                ?.optJSONArray("runs")
                ?: column
                    .optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                    ?.optJSONObject("text")
                    ?.optJSONArray("runs")
                ?: continue
            for (j in 0 until runs.length()) {
                parseDurationSeconds(runs.optJSONObject(j)?.optString("text").orEmpty())
                    ?.let { return it }
            }
        }
        return null
    }

    /** "3:24" -> 204, "1:02:03" -> 3723, anything else -> null. */
    internal fun parseDurationSeconds(text: String): Long? {
        val trimmed = text.trim()
        if (!trimmed.matches(Regex("\\d+:\\d{2}(:\\d{2})?"))) return null
        val parts = trimmed.split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> null
        }
    }

    /**
     * Direct-URL stream formats from a /player `streamingData`
     * object. Entries that only carry a `signatureCipher` are
     * skipped — Verieon has no cipher solver, and the clients in the
     * chain normally return direct URLs for ordinary songs.
     * Both `adaptiveFormats` (audio-only + video-only) and `formats`
     * (combined) are collected; ranking is [AudioFormatPicker]'s job.
     */
    fun parseStreamingFormats(streamingData: JSONObject): List<StreamFormat> {
        val formats = mutableListOf<StreamFormat>()
        for (key in listOf("adaptiveFormats", "formats")) {
            val arr = streamingData.optJSONArray(key) ?: continue
            for (i in 0 until arr.length()) {
                val format = arr.optJSONObject(i) ?: continue
                val url = format.optString("url")
                if (url.isBlank()) continue // cipher-only: no solver
                formats.add(
                    StreamFormat(
                        itag = format.optInt("itag", 0),
                        mimeType = format.optString("mimeType"),
                        bitrate = format.optLong("bitrate", 0L),
                        url = url,
                    ),
                )
            }
        }
        return formats
    }

    /**
     * Hotfix 2.3 — the RAW /player outcome for one client (Echo's
     * `describeResponse`, behaviour only, own code): playability
     * status + reason, whether streamingData exists, format counts,
     * and the SABR-only flag. A response is SABR-only when it
     * carries neither direct URLs nor signature ciphers — a
     * different bug from "no suitable format" and from "playability
     * not OK" — so the flag is recorded, not folded into an
     * exception message. Pure, unit-tested on the JVM.
     */
    data class PlayerResponseOutcome(
        val playabilityStatus: String?,
        val playabilityReason: String?,
        val hasStreamingData: Boolean,
        val audioFormatCount: Int,
        val adaptiveFormatCount: Int,
        val directUrlCount: Int,
        val cipherCount: Int,
        val sabrOnly: Boolean,
        /** Seconds until the served URLs expire (Echo's default 21600). */
        val expiresInSeconds: Long,
    )

    fun describePlayerResponse(root: JSONObject): PlayerResponseOutcome {
        val playability = root.optJSONObject("playabilityStatus")
        val streamingData = root.optJSONObject("streamingData")
        var audio = 0
        var adaptive = 0
        var directUrls = 0
        var ciphers = 0
        if (streamingData != null) {
            for (key in listOf("adaptiveFormats", "formats")) {
                val arr = streamingData.optJSONArray(key) ?: continue
                if (key == "adaptiveFormats") adaptive += arr.length()
                for (i in 0 until arr.length()) {
                    val format = arr.optJSONObject(i) ?: continue
                    if (format.optString("url").isNotBlank()) directUrls++
                    if (format.optString("signatureCipher").isNotBlank()) ciphers++
                    if (format.optString("mimeType").startsWith("audio/")) audio++
                }
            }
        }
        val hasStreamingData = streamingData != null
        return PlayerResponseOutcome(
            playabilityStatus = playability?.optString("status")?.takeIf { it.isNotBlank() },
            playabilityReason = playability?.optString("reason")?.takeIf { it.isNotBlank() },
            hasStreamingData = hasStreamingData,
            audioFormatCount = audio,
            adaptiveFormatCount = adaptive,
            directUrlCount = directUrls,
            cipherCount = ciphers,
            sabrOnly = hasStreamingData && directUrls == 0 && ciphers == 0,
            expiresInSeconds = streamingData
                ?.optLong("expiresInSeconds", DEFAULT_STREAM_EXPIRES_SECONDS)
                // A present-but-zero expiry would mint streams
                // that are born expired (isExpired is true at
                // once) — the picker then offers nothing and the
                // player sits black with no error. Treat a
                // non-positive value like a missing one.
                ?.takeIf { it > 0 }
                ?: DEFAULT_STREAM_EXPIRES_SECONDS,
        )
    }

    /** Echo's `streamExpiresInSeconds = 21600` (6 h) default. */
    const val DEFAULT_STREAM_EXPIRES_SECONDS = 21600L
}

package com.mozammil.octave.data.innertube

import com.mozammil.octave.model.AlbumDetail
import com.mozammil.octave.model.AlbumResult
import com.mozammil.octave.model.ArtistDetail
import com.mozammil.octave.model.ArtistResult
import com.mozammil.octave.model.BrowseResult
import com.mozammil.octave.model.SearchResult
import com.mozammil.octave.model.Shelf
import com.mozammil.octave.model.ShelfItem
import com.mozammil.octave.model.Track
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
    private val SEPARATOR_RUNS = setOf(" • ", ", ", " & ", " · ", " / ")

    // ------------------------------------------------------------------
    // Search response parsing (all defensive: opt* everywhere, skip
    // malformed items instead of crashing).
    // ------------------------------------------------------------------

    fun parseSearchResponse(root: JSONObject): SearchResult {
        val songs = mutableListOf<Track>()
        val artists = mutableListOf<ArtistResult>()
        val albums = mutableListOf<AlbumResult>()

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
                        }
                    }
                } catch (_: Exception) {
                    // Skip this one malformed item; keep the rest.
                }
            }
        }
        return SearchResult(songs, artists, albums)
    }

    /**
     * Parse one musicResponsiveListItemRenderer into a [Track],
     * [ArtistResult] or [AlbumResult]; null when the item is a type we
     * do not model (playlist, profile, ...) or is unusable.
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
                (typeLabel.isEmpty() && pageType == "MUSIC_PAGE_TYPE_ARTIST") -> {
                if (browseId == null) null
                else ArtistResult(browseId = browseId, name = title, thumbnailUrl = thumbnailUrl)
            }
            typeLabel.equals("Album", ignoreCase = true) ||
                (typeLabel.isEmpty() && pageType == "MUSIC_PAGE_TYPE_ALBUM") -> {
                if (browseId == null) null
                else AlbumResult(
                    browseId = browseId,
                    title = title,
                    artist = runsToText(nameRuns),
                    thumbnailUrl = thumbnailUrl,
                )
            }
            typeLabel.equals("Song", ignoreCase = true) ||
                typeLabel.equals("Video", ignoreCase = true) ||
                (typeLabel.isEmpty() && videoId != null) -> {
                // "Video" results are playable the same way as songs.
                if (videoId == null) null
                else Track(
                    videoId = videoId,
                    title = title,
                    artist = runsToText(nameRuns),
                    album = albumFromRuns(nameRuns),
                    durationSeconds = durationFromRuns(nameRuns)
                        ?: durationFromFixedColumns(item),
                    thumbnailUrl = thumbnailUrl,
                )
            }
            else -> null // Playlist, Profile, and anything else: not modelled.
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
        val subtitle = runsToText(flexColumnRuns(flexColumns, 1))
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
        val artist = runsToText(flexColumnRuns(flexColumns, 1))
            .takeIf { it.isNotBlank() } ?: defaultArtist
        return Track(
            videoId = videoId,
            title = title,
            artist = artist,
            album = defaultAlbum ?: albumFromRuns(flexColumnRuns(flexColumns, 1)),
            durationSeconds = durationFromRuns(flexColumnRuns(flexColumns, 1))
                ?: durationFromFixedColumns(item),
            thumbnailUrl = largestThumbnail(item.optJSONObject("thumbnail")) ?: defaultThumbnail,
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
     * Rebuild display text from the runs after the type label, dropping
     * a trailing duration run if present. Separator runs (", ", " & ")
     * are part of the text, so concatenating reproduces
     * "Artist1, Artist2 & Artist3".
     */
    internal fun runsToText(runs: List<TextRun>): String {
        val withoutDuration = runs.dropLastWhile { parseDurationSeconds(it.text) != null }
        return withoutDuration
            .filter { it.text !in SEPARATOR_RUNS || it.text == ", " || it.text == " & " }
            .joinToString("") { it.text }
            .trim()
            .trimEnd('•')
            .trim()
    }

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

    /** Duration from fixedColumns, the shelf-style location ("3:24"). */
    internal fun durationFromFixedColumns(item: JSONObject): Long? {
        val fixed = item.optJSONArray("fixedColumns") ?: return null
        for (i in 0 until fixed.length()) {
            val runs = fixed.optJSONObject(i)
                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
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
}
    /**
     * Direct-URL stream formats from a /player `streamingData`
     * object. Entries that only carry a `signatureCipher` are
     * skipped — Octave has no cipher solver, and the clients in the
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
}

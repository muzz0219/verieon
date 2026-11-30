package com.mozammil.verieon.domain.backup

import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.data.repository.MusicRepository
import com.mozammil.verieon.model.Track
import org.json.JSONObject

/**
 * Playlist import from a file (Echo #280/#281/#282, fix/privacy-backup).
 *
 * REA — Echo imports playlists from Spotify, YouTube Music URLs and
 * local files (m3u/csv). Verieon's version is its own code in the
 * same shape: pick a file, parse the song list, resolve each song
 * against YouTube Music search (first song result wins — the same
 * resolve the Library import already uses for YouTube links), and
 * save the resolved songs as a Verieon playlist. A song that cannot
 * be resolved is counted as skipped, never invented: the result
 * line always says how many songs landed and how many were skipped.
 *
 * Formats:
 * - `.m3u` / `.m3u8` — `#EXTINF:<secs>,Artist - Title` lines (or
 *   just `Title`), plus YouTube watch URLs (`v=…`), which resolve
 *   without a search because the video ID is already in the line.
 * - `.csv` — header-aware (`title,artist,album,…` by column name,
 *   or positional title-first); quoted fields supported.
 * - Spotify data-export JSON — the file Spotify's "Download your
 *   data" produces: `{"playlists":[{"name":…,"items":[{"track":
 *   {"trackName":…,"artistName":…,"albumName":…}}]}]}`. One file
 *   can hold many playlists; each becomes a Verieon playlist.
 * - `.json` Verieon backup — handled by [LibraryBackup], not here.
 *
 * All parsers are pure functions on text, unit-tested on the JVM.
 * Resolution is capped ([MAX_TRACKS_PER_IMPORT]) so a 10,000-line
 * file cannot fire 10,000 searches.
 */
object PlaylistFileImport {

    /** Hard cap per import: each song costs one search call. */
    const val MAX_TRACKS_PER_IMPORT = 200

    /** One parsed song — title + artist are all resolution needs. */
    data class ImportedSong(
        val title: String,
        val artist: String,
        /** A YouTube video ID when the file already carries one. */
        val videoId: String? = null,
        val album: String? = null,
    )

    /** A parsed playlist: name + songs, before resolution. */
    data class ParsedPlaylist(
        val name: String,
        val songs: List<ImportedSong>,
    )

    /** What an import did, in plain numbers for the result line. */
    data class ImportReport(
        val playlistName: String,
        val resolved: Int,
        val skipped: Int,
        val playlistId: Long,
    ) {
        fun summary(): String =
            "Imported “$playlistName”: $resolved songs added" +
                (if (skipped > 0) ", $skipped could not be found on YouTube Music." else ".")
    }

    // ------------------------------------------------------------------
    // M3U
    // ------------------------------------------------------------------

    /**
     * Parse an .m3u / .m8u playlist. `#EXTINF` carries the metadata;
     * the line after it is the path/URL. A bare path line with no
     * EXTINF uses its file name (minus extension) as the title.
     * YouTube watch URLs keep their video ID, so they resolve
     * without a search.
     */
    fun parseM3u(text: String, fallbackName: String): ParsedPlaylist {
        val songs = mutableListOf<ImportedSong>()
        var pendingTitle: String? = null
        var pendingArtist = ""
        var pendingAlbum: String? = null
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#EXTINF:")) {
                val meta = line.removePrefix("#EXTINF:").substringAfter(",", "")
                val (artist, title) = splitArtistTitle(meta)
                pendingArtist = artist
                pendingTitle = title
                pendingAlbum = null
                continue
            }
            if (line.startsWith("#")) continue // #PLAYLIST, #EXTGRP, …
            val videoId = extractYoutubeVideoId(line)
            val title = pendingTitle
                ?: line.substringAfterLast('/').substringAfterLast('\\')
                    .substringBeforeLast('.').takeIf { it.isNotBlank() }
                ?: continue
            songs += ImportedSong(
                title = title,
                artist = pendingArtist,
                videoId = videoId,
                album = pendingAlbum,
            )
            pendingTitle = null
            pendingArtist = ""
            pendingAlbum = null
        }
        return ParsedPlaylist(fallbackName, songs)
    }

    /** "Artist - Title" → (artist, title); anything else → ("", whole). */
    fun splitArtistTitle(meta: String): Pair<String, String> {
        val dash = meta.indexOf(" - ")
        if (dash <= 0) return "" to meta.trim()
        return meta.substring(0, dash).trim() to meta.substring(dash + 3).trim()
    }

    /** Pull a YouTube video ID out of a watch / youtu.be / shorts URL. */
    fun extractYoutubeVideoId(text: String): String? {
        val lower = text.lowercase()
        if ("youtube.com" !in lower && "youtu.be" !in lower) return null
        Regex("[?&]v=([A-Za-z0-9_-]{11})").find(text)?.groupValues?.get(1)
            ?.let { return it }
        Regex("youtu\\.be/([A-Za-z0-9_-]{11})").find(text)?.groupValues?.get(1)
            ?.let { return it }
        Regex("youtube\\.com/shorts/([A-Za-z0-9_-]{11})").find(text)?.groupValues?.get(1)
            ?.let { return it }
        return null
    }

    // ------------------------------------------------------------------
    // CSV
    // ------------------------------------------------------------------

    /**
     * Parse a CSV playlist. Header-aware: when the first row names
     * columns, `title` + `artist` (+ optional `album`) are found by
     * name; otherwise the first column is the title, the second the
     * artist. Quoted fields (with `""` escapes and embedded commas)
     * are handled by [splitCsvLine]. A header row is never a song.
     */
    fun parseCsv(text: String, fallbackName: String): ParsedPlaylist {
        val rows = text.lineSequence()
            .map { it.trimEnd() }
            .filter { it.isNotBlank() }
            .map { splitCsvLine(it) }
            .filter { row -> row.any { cell -> cell.isNotBlank() } }
            .toList()
        if (rows.isEmpty()) return ParsedPlaylist(fallbackName, emptyList())
        val header = rows.first().map { it.trim().lowercase() }
        val titleIdx = header.indexOf("title").takeIf { it >= 0 }
            ?: header.indexOf("track").takeIf { it >= 0 }
            ?: header.indexOf("song").takeIf { it >= 0 }
        val artistIdx = header.indexOf("artist").takeIf { it >= 0 }
        val albumIdx = header.indexOf("album").takeIf { it >= 0 }
        val hasHeader = titleIdx != null || artistIdx != null
        val dataRows = if (hasHeader) rows.drop(1) else rows
        val songs = dataRows.mapNotNull { row ->
            val title = row.getOrNull(titleIdx ?: 0)?.trim().orEmpty()
            if (title.isBlank()) return@mapNotNull null
            val artist = row.getOrNull(artistIdx ?: 1)?.trim().orEmpty()
            val album = albumIdx?.let { row.getOrNull(it)?.trim() }
                ?.takeIf { it.isNotBlank() }
            ImportedSong(title = title, artist = artist, album = album)
        }
        return ParsedPlaylist(fallbackName, songs)
    }

    /**
     * One CSV line → cells. Handles `"quoted, field"`, `""` escapes,
     * and plain fields. A quote mid-field is treated as a literal.
     */
    fun splitCsvLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                inQuotes && c == '"' && i + 1 < line.length && line[i + 1] == '"' -> {
                    cur.append('"')
                    i += 2
                }
                c == '"' && (cur.isEmpty() || inQuotes) -> {
                    inQuotes = !inQuotes
                    i++
                }
                c == ',' && !inQuotes -> {
                    out += cur.toString().trim()
                    cur.clear()
                    i++
                }
                else -> {
                    cur.append(c)
                    i++
                }
            }
        }
        out += cur.toString().trim()
        return out
    }

    // ------------------------------------------------------------------
    // Spotify data-export JSON
    // ------------------------------------------------------------------

    /**
     * Parse Spotify's "Download your data" export. The real shape
     * is `{"playlists":[{"name":…,"items":[{"track":{"trackName":…,
     * "artistName":…,"albumName":…,"trackUri":…}}]}]}`. Also accepts
     * a bare array of playlists, a single playlist object, and a
     * flat `[{"trackName":…,"artistName":…}]` list (treated as one
     * playlist named [fallbackName]). Anything else → empty list.
     */
    fun parseSpotifyExport(text: String, fallbackName: String): List<ParsedPlaylist> {
        val root = runCatching { JSONObject(text) }.getOrNull()
            ?: return parseSpotifyExportArray(text, fallbackName)
        val playlistsJson = root.optJSONArray("playlists")
        if (playlistsJson != null) {
            val out = mutableListOf<ParsedPlaylist>()
            for (i in 0 until playlistsJson.length()) {
                val p = playlistsJson.optJSONObject(i) ?: continue
                val name = p.optString("name").takeIf { it.isNotBlank() } ?: fallbackName
                val songs = p.optJSONArray("items")?.toSpotifySongs().orEmpty()
                if (songs.isNotEmpty()) out += ParsedPlaylist(name, songs)
            }
            return out
        }
        // Single playlist object: {"name":…, "items":[…]}.
        if (root.has("items")) {
            val songs = root.optJSONArray("items")?.toSpotifySongs().orEmpty()
            val name = root.optString("name").takeIf { it.isNotBlank() } ?: fallbackName
            return if (songs.isNotEmpty()) listOf(ParsedPlaylist(name, songs)) else emptyList()
        }
        // Flat track list at the top level.
        val tracks = root.optJSONArray("tracks")?.toSpotifySongs().orEmpty()
        return if (tracks.isNotEmpty()) listOf(ParsedPlaylist(fallbackName, tracks)) else emptyList()
    }

    private fun parseSpotifyExportArray(text: String, fallbackName: String): List<ParsedPlaylist> {
        val arr = runCatching { org.json.JSONArray(text) }.getOrNull() ?: return emptyList()
        // Array of playlists, or a flat array of track objects.
        val first = arr.optJSONObject(0) ?: return emptyList()
        return if (first.has("items")) {
            val out = mutableListOf<ParsedPlaylist>()
            for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue
                val name = p.optString("name").takeIf { it.isNotBlank() } ?: fallbackName
                val songs = p.optJSONArray("items")?.toSpotifySongs().orEmpty()
                if (songs.isNotEmpty()) out += ParsedPlaylist(name, songs)
            }
            out
        } else {
            val songs = arr.toSpotifySongs()
            if (songs.isNotEmpty()) listOf(ParsedPlaylist(fallbackName, songs)) else emptyList()
        }
    }

    private fun org.json.JSONArray.toSpotifySongs(): List<ImportedSong> {
        val out = mutableListOf<ImportedSong>()
        for (i in 0 until length()) {
            val item = optJSONObject(i) ?: continue
            // Export shape: {"track": {"trackName":…, "artistName":…}}.
            // Flat shape: {"trackName":…, "artistName":…}.
            val track = item.optJSONObject("track") ?: item
            val title = track.optString("trackName")
                .takeIf { it.isNotBlank() }
                ?: track.optString("name").takeIf { it.isNotBlank() }
                ?: continue
            out += ImportedSong(
                title = title,
                artist = track.optString("artistName")
                    .takeIf { it.isNotBlank() }
                    ?: track.optString("artist").orEmpty(),
                album = track.optString("albumName").takeIf { it.isNotBlank() },
            )
        }
        return out
    }

    // ------------------------------------------------------------------
    // Resolution + save
    // ------------------------------------------------------------------

    /**
     * Resolve parsed songs to playable tracks and save them as a
     * Verieon playlist. A song with a [ImportedSong.videoId] keeps
     * it (title/artist from the file — no search needed); otherwise
     * the first YouTube Music song result for "title artist" wins.
     * Unresolvable songs are skipped and counted, never invented.
     * Stops at [MAX_TRACKS_PER_IMPORT] songs.
     */
    suspend fun importParsedPlaylist(
        parsed: ParsedPlaylist,
        musicRepository: MusicRepository,
        libraryRepository: LibraryRepository,
    ): ImportReport {
        val playlistId = libraryRepository.createPlaylist(parsed.name)
        var resolved = 0
        var skipped = 0
        val seen = mutableSetOf<String>()
        for (song in parsed.songs.take(MAX_TRACKS_PER_IMPORT)) {
            val track: Track? = if (song.videoId != null) {
                Track(
                    videoId = song.videoId,
                    title = song.title,
                    artist = song.artist,
                    album = song.album,
                    durationSeconds = null,
                    thumbnailUrl = null,
                )
            } else {
                resolveSong(song, musicRepository)
            }
            if (track == null || track.videoId in seen) {
                skipped++
                continue
            }
            seen += track.videoId
            libraryRepository.addTracksToPlaylist(playlistId, listOf(track))
            resolved++
        }
        return ImportReport(parsed.name, resolved, skipped, playlistId)
    }

    /** First YouTube Music song result for "title artist", or null. */
    suspend fun resolveSong(
        song: ImportedSong,
        musicRepository: MusicRepository,
    ): Track? {
        val query = listOf(song.title, song.artist)
            .filter { it.isNotBlank() }.joinToString(" ")
        if (query.isBlank()) return null
        return runCatching {
            musicRepository.search(query).getOrNull()?.songs?.firstOrNull()
        }.getOrNull()
    }
}

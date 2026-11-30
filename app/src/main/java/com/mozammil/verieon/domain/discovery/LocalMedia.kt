package com.mozammil.verieon.domain.discovery

import com.mozammil.verieon.model.Track

/**
 * Local media (Echo REA §1.4 — "Local media: scans device audio
 * files, plays them alongside streaming; local song picker; local
 * album radio and local mix queues", own code only).
 *
 * A local track is a file on the phone, found through MediaStore —
 * never a stream, never invented. It plays through the same
 * ExoPlayer as streaming tracks, but its bytes come from a
 * `content://` URI, it is never sent to the stream resolver, and it
 * is never written into the streaming listening history (it has no
 * videoId to resolve later). Its plays are counted separately, in
 * the `local_plays` table, and Music DNA reads those counts too.
 *
 * The `local:` videoId prefix is the one marker the whole app uses
 * to tell a local track from a streaming one: PlayerManager guards
 * history, Brain injection, radio paging and queue persistence on
 * it, so a local track can sit in the same queue as streaming
 * tracks without ever leaking into the streaming paths.
 */
data class LocalTrack(
    /** MediaStore audio id — stable across rescans of the same file. */
    val mediaId: Long,
    val title: String,
    val artist: String,
    val album: String,
    /** Duration in milliseconds (0 when MediaStore does not know it). */
    val durationMs: Long,
    /** `content://media/external/audio/media/<mediaId>` — the playable URI. */
    val uriString: String,
    /** Absolute file path, when MediaStore reports one (used only for folder filtering). */
    val path: String?,
    /** Seconds since epoch MediaStore added the file (0 when unknown). */
    val dateAddedSec: Long = 0L,
    val sizeBytes: Long = 0L,
) {
    /** The streaming-[Track] view of this file (thumbnail: none — local files have no art here). */
    fun toTrack(): Track = Track(
        videoId = LOCAL_VIDEO_ID_PREFIX + mediaId,
        title = title,
        artist = artist,
        album = album.ifBlank { null },
        durationSeconds = if (durationMs > 0) durationMs / 1000 else null,
        thumbnailUrl = null,
    )

    companion object {
        const val LOCAL_VIDEO_ID_PREFIX = "local:"

        fun isLocalVideoId(videoId: String): Boolean =
            videoId.startsWith(LOCAL_VIDEO_ID_PREFIX)

        fun mediaIdOf(videoId: String): Long? =
            videoId.removePrefix(LOCAL_VIDEO_ID_PREFIX).toLongOrNull()
    }
}

/**
 * The five local-media settings (Echo §9.9 items 255–259), as one
 * value object. The settings UI belongs to the content-settings
 * track; this is what the scanner reads, with the same defaults
 * the PreferencesStore exposes when no setting exists yet.
 */
data class LocalMediaFilter(
    /** Echo §9.9-255: skip tracks shorter than this (ms). 0 = keep all. */
    val minDurationMs: Int = 0,
    /** Echo §9.9-256: only these folders (empty = no include list). */
    val includedFolders: List<String> = emptyList(),
    /** Echo §9.9-257: never these folders (empty = no exclusions). */
    val excludedFolders: List<String> = emptyList(),
    /**
     * Echo §9.9-258: "exclude" (default) = everything except the
     * excluded folders; "include" = only the included folders;
     * "both" = included minus excluded.
     */
    val folderFilterMode: String = "exclude",
    /** Echo §9.9-259: storage locations (empty = the default external volume). */
    val storageDirs: List<String> = emptyList(),
)

/**
 * Pure folder + duration filter over raw MediaStore rows (unit-tested).
 * A track with no usable path is kept when no folder list applies to
 * it — dropping it would silently hide songs whose path MediaStore
 * did not report — except in "include" mode, where a track outside
 * every included folder is out by definition.
 */
fun applyLocalMediaFilter(tracks: List<LocalTrack>, filter: LocalMediaFilter): List<LocalTrack> {
    val minDuration = filter.minDurationMs.coerceAtLeast(0).toLong()
    return tracks.filter { track ->
        if (track.durationMs < minDuration) return@filter false
        val path = track.path
        val inIncluded = filter.includedFolders.isEmpty() ||
            (path != null && filter.includedFolders.any { folder -> isUnderFolder(path, folder) })
        val inExcluded = path != null &&
            filter.excludedFolders.any { folder -> isUnderFolder(path, folder) }
        when (filter.folderFilterMode) {
            "include" -> inIncluded
            "both" -> inIncluded && !inExcluded
            else -> !inExcluded // "exclude" + any unknown value
        }
    }
}

/** True when [path] is inside [folder] (folder itself, or any path below it). */
fun isUnderFolder(path: String, folder: String): Boolean {
    val cleanFolder = folder.trimEnd('/')
    if (cleanFolder.isEmpty()) return false
    return path == cleanFolder || path.startsWith("$cleanFolder/")
}

/**
 * Local album radio (Echo §1.1 — "local album radio"): the seed's
 * album first (in track order), then the same artist's other
 * tracks, then the rest of the library shuffled. Pure + seeded so
 * tests can pin the order. Never invents a track: every entry is a
 * scanned file.
 */
fun localRadioOrder(
    seed: LocalTrack,
    library: List<LocalTrack>,
    shuffledRest: List<LocalTrack>,
): List<LocalTrack> {
    val rest = library.filter { it.mediaId != seed.mediaId }
    val sameAlbum = rest.filter { it.album.isNotBlank() && it.album == seed.album }
    val sameArtist = rest.filter {
        it.album.isBlank() || it.album != seed.album
    }.filter { it.artist.isNotBlank() && it.artist == seed.artist }
    val used = (sameAlbum + sameArtist).map { it.mediaId }.toSet()
    val shuffled = shuffledRest.filter { it.mediaId != seed.mediaId && it.mediaId !in used }
    return listOf(seed) + sameAlbum + sameArtist + shuffled
}

/**
 * Local mix (Echo §1.1 — "local mix queue"): the whole scanned
 * library shuffled, with the most-played local files first as a
 * short "favourites first" head (at most 5, only files actually
 * played before). Pure + seeded so tests can pin the order.
 */
fun localMixOrder(
    library: List<LocalTrack>,
    playCounts: Map<Long, Int>,
    shuffled: List<LocalTrack>,
): List<LocalTrack> {
    val favourites = library
        .filter { (playCounts[it.mediaId] ?: 0) > 0 }
        .sortedByDescending { playCounts[it.mediaId] ?: 0 }
        .take(5)
    val favIds = favourites.map { it.mediaId }.toSet()
    return favourites + shuffled.filter { it.mediaId !in favIds }
}

/** Case-insensitive title/artist/album match for the local picker search box. */
fun matchesLocalQuery(track: LocalTrack, query: String): Boolean {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return true
    return track.title.lowercase().contains(q) ||
        track.artist.lowercase().contains(q) ||
        track.album.lowercase().contains(q)
}

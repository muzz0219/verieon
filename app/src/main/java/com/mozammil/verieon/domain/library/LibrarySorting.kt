package com.mozammil.verieon.domain.library

import com.mozammil.verieon.model.HistoryEntry
import com.mozammil.verieon.model.LikedEntry
import com.mozammil.verieon.model.Playlist
import com.mozammil.verieon.model.Track

/**
 * Library tabs sorting + grouping (Library slice, after 2.6;
 * ARCHITECTURE.md §2 "Library tabs + sort + multi-select").
 *
 * Pure logic — no Android, no Room — so it is unit-tested on the JVM.
 * Every sort key is a real field that exists on the merged library
 * data: `likedAt` (liked_tracks), `playedAt` / `playCount` (history),
 * `updatedAt` / `trackCount` (playlists). Nothing is invented.
 */

/** One distinct song in the library: liked and/or played. */
data class LibrarySong(
    val track: Track,
    /** When it was liked, or null when it was only ever played. */
    val likedAt: Long?,
    /** When it was last played, or null when it was only ever liked. */
    val playedAt: Long?,
    /** Plays from history; 0 when it was only ever liked. */
    val playCount: Int,
) {
    /** Most recent touch — like or play — for "Recently added". */
    val lastAddedAt: Long? get() = maxOfNullable(likedAt, playedAt)
}

internal fun maxOfNullable(a: Long?, b: Long?): Long? = when {
    a == null -> b
    b == null -> a
    else -> maxOf(a, b)
}

/**
 * Merges liked songs and history into one distinct song list, keyed
 * by videoId. A song that is both liked and played keeps both dates
 * and its real play count; a liked-only song has playCount 0; a
 * played-only song has likedAt null.
 */
fun mergeLibrarySongs(
    liked: List<LikedEntry>,
    history: List<HistoryEntry>,
): List<LibrarySong> {
    val byId = LinkedHashMap<String, LibrarySong>()
    for (entry in liked) {
        byId[entry.track.videoId] = LibrarySong(
            track = entry.track,
            likedAt = entry.likedAt,
            playedAt = null,
            playCount = 0,
        )
    }
    for (entry in history) {
        val existing = byId[entry.track.videoId]
        byId[entry.track.videoId] = if (existing == null) {
            LibrarySong(
                track = entry.track,
                likedAt = null,
                playedAt = entry.playedAt,
                playCount = entry.playCount,
            )
        } else {
            existing.copy(playedAt = entry.playedAt, playCount = entry.playCount)
        }
    }
    return byId.values.toList()
}

enum class LibrarySongSort {
    RECENTLY_ADDED,
    TITLE_A_Z,
    MOST_PLAYED,
}

fun sortLibrarySongs(songs: List<LibrarySong>, sort: LibrarySongSort): List<LibrarySong> =
    when (sort) {
        LibrarySongSort.RECENTLY_ADDED ->
            songs.sortedWith(
                compareByDescending<LibrarySong> { it.lastAddedAt ?: Long.MIN_VALUE }
                    .thenBy { it.track.title.lowercase() },
            )
        LibrarySongSort.TITLE_A_Z ->
            songs.sortedWith(
                compareBy<LibrarySong> { it.track.title.lowercase() }
                    .thenBy { it.track.artist.lowercase() },
            )
        LibrarySongSort.MOST_PLAYED ->
            songs.sortedWith(
                compareByDescending<LibrarySong> { it.playCount }
                    .thenByDescending { it.playedAt ?: Long.MIN_VALUE }
                    .thenBy { it.track.title.lowercase() },
            )
    }

/** One album in the library, grouped from its songs' `album` field. */
data class LibraryAlbum(
    val name: String,
    /** Most common artist across the album's tracks. */
    val artist: String,
    val tracks: List<LibrarySong>,
) {
    val trackCount: Int get() = tracks.size
    val latestAddedAt: Long?
        get() = tracks.mapNotNull { it.lastAddedAt }.maxOrNull()
    val thumbnailUrl: String?
        get() = tracks.firstOrNull { !it.track.thumbnailUrl.isNullOrBlank() }
            ?.track?.thumbnailUrl
}

/**
 * Groups library songs by album. Tracks with no album name are left
 * out — they still show in the Songs tab; the Albums tab never
 * invents an "Unknown album" bucket.
 */
fun groupLibraryAlbums(songs: List<LibrarySong>): List<LibraryAlbum> =
    songs.filter { !it.track.album.isNullOrBlank() }
        .groupBy { it.track.album!! }
        .map { (name, tracks) ->
            val artist = tracks.groupingBy { it.track.artist }
                .eachCount()
                .maxByOrNull { it.value }?.key ?: tracks.first().track.artist
            LibraryAlbum(name = name, artist = artist, tracks = tracks)
        }

enum class LibraryAlbumSort {
    TITLE_A_Z,
    MOST_SONGS,
    RECENTLY_ADDED,
}

fun sortLibraryAlbums(albums: List<LibraryAlbum>, sort: LibraryAlbumSort): List<LibraryAlbum> =
    when (sort) {
        LibraryAlbumSort.TITLE_A_Z ->
            albums.sortedWith(
                compareBy<LibraryAlbum> { it.name.lowercase() }
                    .thenBy { it.artist.lowercase() },
            )
        LibraryAlbumSort.MOST_SONGS ->
            albums.sortedWith(
                compareByDescending<LibraryAlbum> { it.trackCount }
                    .thenBy { it.name.lowercase() },
            )
        LibraryAlbumSort.RECENTLY_ADDED ->
            albums.sortedWith(
                compareByDescending<LibraryAlbum> { it.latestAddedAt ?: Long.MIN_VALUE }
                    .thenBy { it.name.lowercase() },
            )
    }

/** One artist in the library, grouped from its songs' `artist` field. */
data class LibraryArtist(
    val name: String,
    val tracks: List<LibrarySong>,
) {
    val trackCount: Int get() = tracks.size
    val latestAddedAt: Long?
        get() = tracks.mapNotNull { it.lastAddedAt }.maxOrNull()
    val thumbnailUrl: String?
        get() = tracks.firstOrNull { !it.track.thumbnailUrl.isNullOrBlank() }
            ?.track?.thumbnailUrl
}

fun groupLibraryArtists(songs: List<LibrarySong>): List<LibraryArtist> =
    songs.filter { it.track.artist.isNotBlank() }
        .groupBy { it.track.artist }
        .map { (name, tracks) -> LibraryArtist(name = name, tracks = tracks) }

enum class LibraryArtistSort {
    TITLE_A_Z,
    MOST_SONGS,
    RECENTLY_ADDED,
}

fun sortLibraryArtists(artists: List<LibraryArtist>, sort: LibraryArtistSort): List<LibraryArtist> =
    when (sort) {
        LibraryArtistSort.TITLE_A_Z ->
            artists.sortedWith(
                compareBy<LibraryArtist> { it.name.lowercase() },
            )
        LibraryArtistSort.MOST_SONGS ->
            artists.sortedWith(
                compareByDescending<LibraryArtist> { it.trackCount }
                    .thenBy { it.name.lowercase() },
            )
        LibraryArtistSort.RECENTLY_ADDED ->
            artists.sortedWith(
                compareByDescending<LibraryArtist> { it.latestAddedAt ?: Long.MIN_VALUE }
                    .thenBy { it.name.lowercase() },
            )
    }

enum class PlaylistSort {
    RECENTLY_UPDATED,
    NAME_A_Z,
    MOST_SONGS,
}

fun sortPlaylists(playlists: List<Playlist>, sort: PlaylistSort): List<Playlist> =
    when (sort) {
        PlaylistSort.RECENTLY_UPDATED ->
            playlists.sortedWith(
                compareByDescending<Playlist> { it.updatedAt }
                    .thenBy { it.name.lowercase() },
            )
        PlaylistSort.NAME_A_Z ->
            playlists.sortedWith(compareBy<Playlist> { it.name.lowercase() })
        PlaylistSort.MOST_SONGS ->
            playlists.sortedWith(
                compareByDescending<Playlist> { it.trackCount }
                    .thenBy { it.name.lowercase() },
            )
    }

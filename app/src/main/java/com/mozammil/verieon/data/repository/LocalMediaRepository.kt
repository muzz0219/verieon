package com.mozammil.verieon.data.repository

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.mozammil.verieon.data.local.AppDatabase
import com.mozammil.verieon.data.local.LocalPlayEntity
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.local.RecognitionEntity
import com.mozammil.verieon.domain.discovery.LocalMediaFilter
import com.mozammil.verieon.domain.discovery.LocalTrack
import com.mozammil.verieon.domain.discovery.RecognitionMatch
import com.mozammil.verieon.domain.discovery.applyLocalMediaFilter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Local media repository (Echo REA §1.4 — local media, own code).
 *
 * - [scanLocalTracks] reads the device's audio files through
 *   MediaStore (no file-system walk, no storage permission beyond
 *   the media permission the UI requests first). Only rows with
 *   `IS_MUSIC = 1` are returned; the [LocalMediaFilter] from the
 *   five local-media settings (Echo §9.9 255–259) is applied in
 *   [applyLocalMediaFilter] — min duration, include/exclude
 *   folders, folder mode. A file MediaStore cannot describe is
 *   never invented as a track.
 * - Local plays are counted in `local_plays` (never in streaming
 *   history) and feed Music DNA + Local Mix.
 * - Echo Find matches live in `recognitions`.
 *
 * Folder paths: on Android 10+ MediaStore may report only a
 * relative path (`RELATIVE_PATH` + `DISPLAY_NAME`) instead of the
 * absolute `DATA` path, so folder matching uses whichever the
 * device reports — the filter can be less precise there, and the
 * UI says so.
 */
@Singleton
class LocalMediaRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: AppDatabase,
    private val preferencesStore: PreferencesStore,
) {

    /** The current filter, from the five local-media settings (defaults when unset). */
    suspend fun currentFilter(): LocalMediaFilter = LocalMediaFilter(
        minDurationMs = runCatching { preferencesStore.localMinDurationMs.first() }.getOrDefault(0),
        includedFolders = runCatching { preferencesStore.localIncludedFolders.first() }.getOrDefault(emptyList()),
        excludedFolders = runCatching { preferencesStore.localExcludedFolders.first() }.getOrDefault(emptyList()),
        folderFilterMode = runCatching { preferencesStore.localFolderFilterMode.first() }.getOrDefault("exclude"),
        storageDirs = runCatching { preferencesStore.localStorageDirs.first() }.getOrDefault(emptyList()),
    )

    /**
     * Scan device audio files. Runs on IO; returns the filtered,
     * title-sorted list. A failure (e.g. the provider is
     * unavailable) is a [Result.failure], never an empty list
     * pretending the phone has no music.
     */
    suspend fun scanLocalTracks(filter: LocalMediaFilter? = null): Result<List<LocalTrack>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val effectiveFilter = filter ?: currentFilter()
                val raw = queryMediaStore()
                applyLocalMediaFilter(raw, effectiveFilter)
                    .sortedBy { it.title.lowercase() }
            }
        }

    private fun queryMediaStore(): List<LocalTrack> {
        val uri: Uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_ADDED,
        )
        val hasRelativePath = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        if (hasRelativePath) projection += MediaStore.Audio.Media.RELATIVE_PATH
        val out = mutableListOf<LocalTrack>()
        context.contentResolver.query(
            uri,
            projection.toTypedArray(),
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            "${MediaStore.Audio.Media.TITLE} ASC",
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
            val displayCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
            val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
            val addedCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
            val relativeCol = if (hasRelativePath) {
                cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
            } else -1
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val title = cursor.getString(titleCol).orEmpty().trim()
                if (title.isEmpty()) continue
                val dataPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                val relativePath = if (relativeCol >= 0) cursor.getString(relativeCol) else null
                val displayName = if (displayCol >= 0) cursor.getString(displayCol) else null
                val path = dataPath?.takeIf { it.isNotBlank() }
                    ?: if (!relativePath.isNullOrBlank() && !displayName.isNullOrBlank()) {
                        "/storage/emulated/0/$relativePath$displayName"
                    } else relativePath
                out += LocalTrack(
                    mediaId = id,
                    title = title,
                    artist = cursor.getString(artistCol).orEmpty().trim()
                        .ifBlank { "Unknown artist" },
                    album = cursor.getString(albumCol).orEmpty().trim(),
                    durationMs = if (durationCol >= 0) cursor.getLong(durationCol).coerceAtLeast(0L) else 0L,
                    uriString = ContentUris.withAppendedId(uri, id).toString(),
                    path = path,
                    dateAddedSec = if (addedCol >= 0) cursor.getLong(addedCol) else 0L,
                    sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L,
                )
            }
        } ?: throw IllegalStateException("MediaStore did not answer the audio query.")
        return out
    }

    // --- Local play counts (Music DNA + Local Mix) --------------------

    fun localPlays(): Flow<List<LocalPlayEntity>> = database.localPlayDao().getAll()

    /** One counted play for a local file (called by PlayerManager when a local track starts). */
    suspend fun recordLocalPlay(mediaId: Long) {
        withContext(Dispatchers.IO) {
            val dao = database.localPlayDao()
            val now = System.currentTimeMillis()
            val existing = runCatching { dao.get(mediaId) }.getOrNull()
            dao.insert(
                LocalPlayEntity(
                    mediaId = mediaId,
                    playCount = (existing?.playCount ?: 0) + 1,
                    lastPlayedAt = now,
                ),
            )
        }
    }

    // --- Echo Find history --------------------------------------------

    fun recognitions(): Flow<List<RecognitionEntity>> = database.recognitionDao().getAll()

    suspend fun saveRecognition(match: RecognitionMatch): Long {
        val entity = RecognitionEntity(
            title = match.title,
            artist = match.artist,
            album = match.album,
            matchedAt = System.currentTimeMillis(),
            videoId = null,
        )
        return withContext(Dispatchers.IO) { database.recognitionDao().insert(entity) }
    }

    suspend fun setRecognitionVideoId(id: Long, videoId: String) {
        withContext(Dispatchers.IO) { database.recognitionDao().setVideoId(id, videoId) }
    }

    suspend fun deleteRecognition(id: Long) {
        withContext(Dispatchers.IO) { database.recognitionDao().delete(id) }
    }

    suspend fun clearRecognitions() {
        withContext(Dispatchers.IO) { database.recognitionDao().deleteAll() }
    }
}

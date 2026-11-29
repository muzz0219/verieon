package com.mozammil.octave.domain.player

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.mozammil.octave.data.innertube.ArtworkUrls
import com.mozammil.octave.data.repository.DownloadsRepository
import com.mozammil.octave.model.DownloadItem
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * MediaLibraryService exposing the [PlayerManager]'s ExoPlayer to the
 * system (notification, lock screen, Bluetooth, Assistant) — and, from
 * Slice 2.3, a browsable library tree (ARCHITECTURE.md §7.3:
 * MediaLibraryService owns downloads).
 *
 * The service is started by the system / MediaSession, never from
 * PlayerManager. It does NOT own the player: on destroy it closes the
 * MediaSession only and leaves the player to PlayerManager.
 *
 * Browse tree (minimal but real): root "Octave" → "Downloads" →
 * every downloaded track as a playable item (file URI). Browsing a
 * downloaded track plays the file through the same player; the
 * PlayerManager picks the track up from the media metadata even
 * though it never entered the queue.
 */
@AndroidEntryPoint
class PlaybackService : MediaLibraryService() {

    @Inject
    lateinit var playerManager: PlayerManager

    @Inject
    lateinit var downloadsRepository: DownloadsRepository

    private var mediaLibrarySession: MediaLibrarySession? = null

    override fun onGetSession(
        controllerInfo: MediaSession.ControllerInfo,
    ): MediaLibrarySession? =
        // Slice 2.3d: this is still lazy by design — but it no longer
        // waits for an *external* controller. PlayerManager connects
        // its own MediaController on the first transition to playing,
        // which triggers this, registers the session with the system,
        // and makes the QS tile / lock screen / notification real.
        //
        // Hotfix 2.1: this runs on the main thread of the service
        // (same process as playback), and it touches the lazy
        // player — a throw here is a process death on first play,
        // not a failed controller connection. A null return just
        // fails this one connection; playback continues untouched,
        // and the next connect retries (mediaLibrarySession is only
        // set after a successful build).
        try {
            mediaLibrarySession ?: MediaLibrarySession.Builder(
                this,
                playerManager.player,
                librarySessionCallback,
            )
                .setId("octave_session")
                .build()
                .also { mediaLibrarySession = it }
        } catch (_: Throwable) {
            null
        }

    override fun onDestroy() {
        mediaLibrarySession?.release()
        mediaLibrarySession = null
        super.onDestroy()
    }

    private val librarySessionCallback = object : MediaLibrarySession.Callback {

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val root = MediaItem.Builder()
                .setMediaId(ROOT_ID)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle("Octave")
                        .setIsBrowsable(true)
                        .build(),
                )
                .build()
            return Futures.immediateFuture(LibraryResult.ofItem(root, params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            // Hotfix 2.1: the browse callbacks run on the session
            // thread — a throw here (DB read, a download row whose
            // file is gone) is a process death, not a browse error.
            return try {
                val items: List<MediaItem> = when (parentId) {
                    ROOT_ID -> listOf(
                        MediaItem.Builder()
                            .setMediaId(DOWNLOADS_ID)
                            .setMediaMetadata(
                                MediaMetadata.Builder()
                                    .setTitle("Downloads")
                                    .setIsBrowsable(true)
                                    .build(),
                            )
                            .build(),
                    )
                    DOWNLOADS_ID -> downloadsRepository.getAllSync()
                        .mapNotNull { it.toMediaItem() }
                    else -> emptyList()
                }
                Futures.immediateFuture(
                    LibraryResult.ofItemList(ImmutableList.copyOf(items), params),
                )
            } catch (_: Throwable) {
                Futures.immediateFuture(
                    LibraryResult.ofError(LibraryResult.RESULT_ERROR_IO, params),
                )
            }
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            // Hotfix 2.1: same guard as onGetChildren — a DB failure
            // is an error result, never a throw off the callback.
            return try {
                val item = downloadsRepository.getAllSync()
                    .firstOrNull { it.track.videoId == mediaId }
                    ?.toMediaItem()
                if (item != null) {
                    Futures.immediateFuture(LibraryResult.ofItem(item, null))
                } else {
                    Futures.immediateFuture(
                        LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE, null),
                    )
                }
            } catch (_: Throwable) {
                Futures.immediateFuture(
                    LibraryResult.ofError(LibraryResult.RESULT_ERROR_IO, null),
                )
            }
        }
    }

    companion object {
        private const val ROOT_ID = "octave_root"
        private const val DOWNLOADS_ID = "octave_downloads"
    }
}

/** A downloaded track as a browsable, playable media item (file URI). Null when the file is gone. */
private fun DownloadItem.toMediaItem(): MediaItem? {
    val file = file ?: return null
    return MediaItem.Builder()
        .setMediaId(track.videoId)
        .setUri(Uri.fromFile(file))
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album)
                // Slice 2.3d: hi-res artwork in the browsable item's
                // metadata too, so the QS tile / lock screen render
                // art when a downloaded track starts from browsing.
                .setArtworkUri(
                    ArtworkUrls.highResArtworkUrl(
                        track.thumbnailUrl,
                        track.videoId,
                    )?.let(Uri::parse),
                )
                .build(),
        )
        .build()
}

package com.mozammil.verieon.domain.player

import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.LibraryResult
import com.google.common.collect.ImmutableList
import com.mozammil.verieon.model.DownloadItem
import com.mozammil.verieon.model.DownloadStatus
import com.mozammil.verieon.model.Track
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Hotfix 2.5 — regression tests for the second proven crash
 * (user's Copy report, 30 Nov: 10 occurrences, 03:20–04:35):
 * `IllegalArgumentException: mediaMetadata must specify isPlayable`
 * thrown by Media3's `LibraryResult.verifyMediaItem` when a
 * browser connects and `onGetLibraryRoot` returns a root item
 * whose MediaMetadata never set `isPlayable`.
 *
 * Each test builds the item exactly as [PlaybackService] does and
 * pushes it through the same `LibraryResult.ofItem` / `ofItemList`
 * verification that kills the process on the phone — so a missing
 * `isPlayable` fails here instead of on the user's phone.
 *
 * Robolectric because the track item carries `android.net.Uri`s.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaybackServiceLibraryItemsTest {

    @Test
    fun `library root item passes LibraryResult verification`() {
        val root = PlaybackService.buildLibraryRootItem()
        // Throws IllegalArgumentException if isPlayable is unset —
        // the exact crash from the user's log.
        val result = LibraryResult.ofItem(root, null)
        assertTrue(result.value is MediaItem)
        assertFalse(root.mediaMetadata.isPlayable!!)
        assertTrue(root.mediaMetadata.isBrowsable!!)
    }

    @Test
    fun `downloads folder item passes LibraryResult verification`() {
        val folder = PlaybackService.buildDownloadsFolderItem()
        val result = LibraryResult.ofItemList(
            ImmutableList.of(folder),
            null,
        )
        assertEquals(1, result.value?.size)
        assertFalse(folder.mediaMetadata.isPlayable!!)
        assertTrue(folder.mediaMetadata.isBrowsable!!)
    }

    @Test
    fun `rootResultFor turns a broken item into an error result instead of throwing`() {
        // An item with no isPlayable set is exactly what killed the
        // process in the user's log — verifyMediaItem throws on it.
        // The callback must answer with an error result, never a
        // throw off the main thread.
        val broken = MediaItem.Builder()
            .setMediaId("broken")
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle("Broken")
                    .setIsBrowsable(true)
                    .build(),
            )
            .build()
        val result = PlaybackService.rootResultFor(broken, null)
        assertTrue(result.get().resultCode == LibraryResult.RESULT_ERROR_UNKNOWN)
    }

    @Test
    fun `downloaded track item is playable and passes verification`() {
        val item = DownloadItem(
            track = Track(
                videoId = "dQw4w9WgXcQ",
                title = "Test track",
                artist = "Test artist",
                album = "Test album",
                durationSeconds = 200L,
                thumbnailUrl = null,
            ),
            status = DownloadStatus.COMPLETED,
            bytesDownloaded = 100L,
            totalBytes = 100L,
            file = File("/tmp/octave-test-track.mp3"),
            itag = 251,
            errorMessage = null,
            downloadedAt = 1_700_000_000_000L,
        ).toMediaItem()
            ?: error("expected a track item for a completed download")
        val result = LibraryResult.ofItem(item, null)
        assertTrue(result.value is MediaItem)
        assertTrue(item.mediaMetadata.isPlayable!!)
        assertFalse(item.mediaMetadata.isBrowsable!!)
    }
}

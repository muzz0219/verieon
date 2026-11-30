package com.mozammil.verieon.domain.player

import androidx.media3.session.LibraryResult
import com.google.common.collect.ImmutableList
import com.mozammil.verieon.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * fix/features-platform — Android Auto browse tree regression
 * tests, same shape as PlaybackServiceLibraryItemsTest (Hotfix
 * 2.5): every item the car can receive must pass Media3's
 * `LibraryResult` verification, or the process dies the moment a
 * car browses Verieon.
 *
 * - The Liked / Recently Played / Now Playing folders are
 *   browsable, never playable.
 * - A library track becomes a playable item carrying the SAME
 *   seed URI PlayerManager feeds the player, so the car plays it
 *   through the normal resolver — no second playback path.
 *
 * Robolectric because the track item carries `android.net.Uri`s.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AutoBrowseTreeTest {

    private fun sampleTrack() = Track(
        videoId = "dQw4w9WgXcQ",
        title = "Never Gonna Give You Up",
        artist = "Rick Astley",
        album = "Whenever You Need Somebody",
        durationSeconds = 213L,
        thumbnailUrl = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
    )

    @Test
    fun `auto folders pass LibraryResult verification`() {
        val folders = listOf(
            PlaybackService.buildFolderItem(PlaybackService.LIKED_ID, "Liked Songs"),
            PlaybackService.buildFolderItem(PlaybackService.RECENT_ID, "Recently Played"),
            PlaybackService.buildFolderItem(PlaybackService.QUEUE_ID, "Now Playing"),
        )
        val result = LibraryResult.ofItemList(ImmutableList.copyOf(folders), null)
        assertEquals(3, result.value?.size)
        folders.forEach { folder ->
            assertTrue(folder.mediaMetadata.isBrowsable!!)
            assertFalse(folder.mediaMetadata.isPlayable!!)
        }
        assertEquals(
            PlaybackService.LIKED_ID,
            folders[0].mediaId,
        )
    }

    @Test
    fun `library track item is playable and carries the seed uri`() {
        val item = sampleTrack().toAutoMediaItem()
        val result = LibraryResult.ofItem(item, null)
        assertTrue(result.value != null)
        assertEquals("dQw4w9WgXcQ", item.mediaId)
        assertFalse(item.mediaMetadata.isBrowsable!!)
        assertTrue(item.mediaMetadata.isPlayable!!)
        assertEquals(
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
            item.localConfiguration?.uri.toString(),
        )
        assertEquals("dQw4w9WgXcQ", item.localConfiguration?.customCacheKey)
        assertEquals("Never Gonna Give You Up", item.mediaMetadata.title.toString())
        assertEquals("Rick Astley", item.mediaMetadata.artist.toString())
    }
}

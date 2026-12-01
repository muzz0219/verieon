package com.mozammil.verieon.ui.share

import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.mozammil.verieon.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Share intents: actions, extras, packages, availability gates. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShareIntentsTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val videoUri = Uri.parse("content://com.mozammil.verieon.fileprovider/share_videos/x.mp4")
    private val track = Track(
        videoId = "TiP72S9tf7o",
        title = "Teri Meri Kahani",
        artist = "Arijit Singh & Palak Muchhal",
        album = null,
        durationSeconds = 300L,
        thumbnailUrl = null,
    )

    @Test
    fun systemShareIntentCarriesVideoAndCaption() {
        val intent = ShareIntents.systemShareIntent(videoUri, track)
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("video/mp4", intent.type)
        assertEquals(videoUri, intent.getParcelableExtra(Intent.EXTRA_STREAM))
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)!!
        assertTrue(text.contains("Teri Meri Kahani"))
        assertTrue(text.contains("https://verieon.pages.dev/song.html?v=TiP72S9tf7o"))
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun instagramStoryIntentHasMetaExtras() {
        val intent = ShareIntents.instagramStoryIntent(videoUri, track, "123456789")
        assertEquals(ShareIntents.INSTAGRAM_STORY_ACTION, intent.action)
        assertEquals(ShareIntents.INSTAGRAM_PACKAGE, intent.`package`)
        assertEquals("123456789", intent.getStringExtra("source_application"))
        assertEquals(
            "https://verieon.pages.dev/song.html?v=TiP72S9tf7o",
            intent.getStringExtra("content_url"),
        )
        // Video background: no interactive_asset_uri sticker — Meta's
        // sticker must be an image, and the video already carries
        // the full card.
        assertFalse(intent.hasExtra("interactive_asset_uri"))
        assertEquals(videoUri, intent.data)
        assertEquals("video/mp4", intent.type)
    }

    @Test
    fun snapchatShareIntentTargetsSnapchatWithCappedCaption() {
        val intent = ShareIntents.snapchatShareIntent(videoUri, track)
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals(ShareIntents.SNAPCHAT_PACKAGE, intent.`package`)
        assertEquals("video/mp4", intent.type)
        assertEquals(videoUri, intent.getParcelableExtra(Intent.EXTRA_STREAM))
        val caption = intent.getStringExtra(Intent.EXTRA_TEXT)!!
        assertTrue(caption.length <= 250)
        assertTrue(caption.contains("verieon.pages.dev/song.html?v="))
    }

    @Test
    fun instagramHiddenWhenAppIdEmpty() {
        assertFalse(
            ShareIntents.canShareToInstagram(context.packageManager, ""),
        )
    }

    @Test
    fun instagramHiddenWhenAppNotInstalled() {
        assertFalse(
            ShareIntents.canShareToInstagram(context.packageManager, "123456789"),
        )
    }

    @Test
    fun snapchatHiddenWhenClientIdEmpty() {
        assertFalse(
            ShareIntents.canShareToSnapchat(context.packageManager, ""),
        )
    }

    @Test
    fun snapchatHiddenWhenAppNotInstalled() {
        assertFalse(
            ShareIntents.canShareToSnapchat(context.packageManager, "some-client-id"),
        )
    }

    @Test
    fun isAppInstalledFalseForUnknownPackage() {
        assertFalse(
            ShareIntents.isAppInstalled(context.packageManager, "com.example.does.not.exist"),
        )
    }
}

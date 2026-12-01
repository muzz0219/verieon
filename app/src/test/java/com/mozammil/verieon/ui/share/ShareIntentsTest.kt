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
    private val cardUri = Uri.parse("content://com.mozammil.verieon.fileprovider/share_cards/x.png")
    private val track = Track(
        videoId = "TiP72S9tf7o",
        title = "Teri Meri Kahani",
        artist = "Arijit Singh & Palak Muchhal",
        album = null,
        durationSeconds = 300L,
        thumbnailUrl = null,
    )

    @Test
    fun systemShareIntentCarriesImageAndCaption() {
        val intent = ShareIntents.systemShareIntent(cardUri, track)
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("image/png", intent.type)
        assertEquals(cardUri, intent.getParcelableExtra(Intent.EXTRA_STREAM))
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)!!
        assertTrue(text.contains("Teri Meri Kahani"))
        assertTrue(text.contains("https://verieon.pages.dev/song.html?v=TiP72S9tf7o"))
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun instagramStoryIntentHasMetaExtras() {
        val intent = ShareIntents.instagramStoryIntent(cardUri, track, "123456789")
        assertEquals(ShareIntents.INSTAGRAM_STORY_ACTION, intent.action)
        assertEquals(ShareIntents.INSTAGRAM_PACKAGE, intent.`package`)
        assertEquals("123456789", intent.getStringExtra("source_application"))
        assertEquals(
            "https://verieon.pages.dev/song.html?v=TiP72S9tf7o",
            intent.getStringExtra("content_url"),
        )
        assertEquals(cardUri, intent.getParcelableExtra("interactive_asset_uri"))
        assertEquals(cardUri, intent.data)
    }

    @Test
    fun snapchatShareIntentTargetsSnapchatWithCappedCaption() {
        val intent = ShareIntents.snapchatShareIntent(cardUri, track)
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals(ShareIntents.SNAPCHAT_PACKAGE, intent.`package`)
        assertEquals("image/png", intent.type)
        assertEquals(cardUri, intent.getParcelableExtra(Intent.EXTRA_STREAM))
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

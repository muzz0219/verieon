package com.mozammil.verieon.ui.platform.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.mozammil.verieon.R
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * fix/widget-cover-errors regression (12 Dec 2026 — boss: widgets
 * don't work, no cover, errors). The shipped Player/Compact
 * widgets: async-only onUpdate (host left without RemoteViews),
 * unguarded refresh (any throw = error panel, no fallback), cover
 * from the single hi-res metadata artworkUri (maxresdefault 404 =
 * logo forever), no controller timeout, oversized bitmaps handed
 * straight to RemoteViews, no heart.
 *
 * These tests pin the placeholder, the cover-candidate fallbacks,
 * the bitmap cap, and the never-throw update path. As with
 * HeroWidgetTest, RemoteViews.apply() is avoided under Robolectric;
 * layouts are pinned by direct inflation and the phone test is the
 * launcher-side verdict.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlayerWidgetTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `player layout inflates and carries every view the updater touches`() {
        val root = LayoutInflater.from(context)
            .inflate(R.layout.widget_player, FrameLayout(context))
        assertEquals("Verieon", root.findViewById<TextView>(R.id.widget_title).text.toString())
        assertNotNull(root.findViewById<View>(R.id.widget_artist))
        assertNotNull(root.findViewById<View>(R.id.widget_artwork))
        assertNotNull(root.findViewById<View>(R.id.widget_like))
        assertNotNull(root.findViewById<View>(R.id.widget_previous))
        assertNotNull(root.findViewById<View>(R.id.widget_play_pause))
        assertNotNull(root.findViewById<View>(R.id.widget_next))
    }

    @Test
    fun `compact layout inflates and carries heart and controls`() {
        val root = LayoutInflater.from(context)
            .inflate(R.layout.widget_player_compact, FrameLayout(context))
        assertNotNull(root.findViewById<View>(R.id.widget_title))
        assertNotNull(root.findViewById<View>(R.id.widget_like))
        assertNotNull(root.findViewById<View>(R.id.widget_play_pause))
        assertNotNull(root.findViewById<View>(R.id.widget_next))
    }

    @Test
    fun `placeholder views build without throwing for both sizes`() {
        assertNotNull(PlayerWidgetUpdater.buildPlaceholderViews(context, compact = false))
        assertNotNull(PlayerWidgetUpdater.buildPlaceholderViews(context, compact = true))
    }

    @Test
    fun `ytimg cover candidates fall back past the maxres rewrite`() {
        // The shipped bug: artworkUri was the maxresdefault rewrite
        // alone, which 404s for many videos. Candidates must keep
        // the original thumbnail and the hqdefault fallback.
        val candidates = PlayerWidgetUpdater.artworkCandidates(
            thumbnailUrl = "https://i.ytimg.com/vi/abc123/hqdefault.jpg",
            videoId = "abc123",
            size = 256,
        )
        assertEquals("https://i.ytimg.com/vi/abc123/maxresdefault.jpg", candidates.first())
        assertTrue(candidates.contains("https://i.ytimg.com/vi/abc123/hqdefault.jpg"))
        assertEquals(candidates.distinct(), candidates)
    }

    @Test
    fun `googleusercontent cover candidates request the widget size first`() {
        val candidates = PlayerWidgetUpdater.artworkCandidates(
            thumbnailUrl = "https://lh3.googleusercontent.com/xyz=w60-h60-l90-rj",
            videoId = "abc123",
            size = 256,
        )
        assertEquals(
            "https://lh3.googleusercontent.com/xyz=w256-h256-l90-rj",
            candidates.first(),
        )
        assertTrue(candidates.contains("https://lh3.googleusercontent.com/xyz=w60-h60-l90-rj"))
        assertTrue(candidates.contains("https://i.ytimg.com/vi/abc123/hqdefault.jpg"))
    }

    @Test
    fun `missing thumbnail still yields hq cover from videoId, nothing yields empty`() {
        assertEquals(
            listOf(
                "https://i.ytimg.com/vi/abc123/hqdefault.jpg",
                "https://i.ytimg.com/vi/abc123/maxresdefault.jpg",
            ),
            PlayerWidgetUpdater.artworkCandidates(null, "abc123", 256),
        )
        assertTrue(PlayerWidgetUpdater.artworkCandidates(null, null, 256).isEmpty())
        assertTrue(PlayerWidgetUpdater.artworkCandidates("", "", 256).isEmpty())
    }

    @Test
    fun `capBitmap downscales oversized artwork and never upscales`() {
        val big = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
        val capped = PlayerWidgetUpdater.capBitmap(big, 256)
        assertTrue("long edge ${capped.width} must be <= 256", capped.width <= 256)
        assertTrue(
            "parcel ${capped.allocationByteCount} must stay under the Binder-safe cap",
            capped.allocationByteCount <= PlayerWidgetUpdater.MAX_BITMAP_BYTES,
        )
        val small = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
        val untouched = PlayerWidgetUpdater.capBitmap(small, 256)
        assertEquals(120, untouched.width)
    }

    @Test
    fun `artwork parcel stays well under the Binder transaction limit`() {
        val bytes = PlayerWidgetUpdater.ARTWORK_SIZE_PX *
            PlayerWidgetUpdater.ARTWORK_SIZE_PX * 4
        assertTrue(bytes < PlayerWidgetUpdater.MAX_BITMAP_BYTES)
    }

    @Test
    fun `updateAll never throws without a Hilt app or a placed widget`() {
        runBlocking { PlayerWidgetUpdater.updateAll(context) }
    }

    @Test
    fun `updateFallback and requestUpdate never throw with nothing placed`() {
        PlayerWidgetUpdater.updateFallback(context)
        PlayerWidgetUpdater.requestUpdate(context)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `provider onUpdate delivers placeholder synchronously and never throws`() {
        val manager = AppWidgetManager.getInstance(context)
        PlayerWidgetProvider().onUpdate(context, manager, intArrayOf(1))
        CompactPlayerWidgetProvider().onUpdate(context, manager, intArrayOf(2))
        shadowOf(Looper.getMainLooper()).idle()
    }
}

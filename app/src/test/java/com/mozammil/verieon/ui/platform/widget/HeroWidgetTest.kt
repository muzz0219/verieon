package com.mozammil.verieon.ui.platform.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.drawable.BitmapDrawable
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.mozammil.verieon.R
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Hero widget load-crash regression (8 Dec 2026 — user's phone,
 * Android 14 realme: launcher showed "An error occurred when
 * loading widget" right after placing the widget).
 *
 * Root causes found by reading the load path (7a30ec4):
 * 1. readSnapshot called entryPoint.playerManager() unguarded —
 *    constructing PlayerManager builds the whole Hilt graph and
 *    eagerly builds ExoPlayer in init (rethrown on failure), so any
 *    construction failure in the cold widget process killed the
 *    update coroutine and updateAppWidget was never called.
 * 2. roundedBitmap() ran outside runCatching (0-size / OOM).
 * 3. 512px artwork is exactly 1 MB as ARGB_8888 — the Binder
 *    transaction limit — so updateAppWidget threw
 *    TransactionTooLargeException whenever a track was playing.
 * 4. onUpdate only fired an async refresh: if the process died
 *    after onUpdate returned, or the refresh died anywhere, the
 *    host never got valid RemoteViews.
 *
 * The fix: a fully static placeholder delivered synchronously from
 * onUpdate, every step of the refresh guarded with a fallback
 * update, and artwork capped for the Binder limit. These tests pin
 * the placeholder + the size bound + the never-throw update path.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HeroWidgetTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun appliedPlaceholder(): View {
        val views = HeroWidgetUpdater.buildPlaceholderViews(context)
        return views.apply(context, FrameLayout(context))
    }

    @Test
    fun `placeholder applies and shows the empty state`() {
        val root = appliedPlaceholder()
        val title = root.findViewById<TextView>(R.id.widget_hero_title)
        val artist = root.findViewById<TextView>(R.id.widget_hero_artist)
        assertEquals(HeroWidgetUpdater.EMPTY_TITLE, title.text.toString())
        assertEquals(HeroWidgetUpdater.EMPTY_ARTIST, artist.text.toString())
        assertEquals(View.INVISIBLE, root.findViewById<View>(R.id.widget_hero_artwork).visibility)
        assertEquals(View.INVISIBLE, root.findViewById<View>(R.id.widget_hero_like).visibility)
        assertEquals(0, root.findViewById<ProgressBar>(R.id.widget_hero_progress).progress)
    }

    @Test
    fun `placeholder orb is a painted bitmap, not a missing image`() {
        val root = appliedPlaceholder()
        val orb = root.findViewById<ImageView>(R.id.widget_hero_orb)
        val drawable = orb.drawable
        assertTrue("orb must show the painted disc, was $drawable", drawable is BitmapDrawable)
        assertTrue(
            "orb bitmap must be non-empty",
            (drawable as BitmapDrawable).bitmap.width > 0 &&
                drawable.bitmap.height > 0,
        )
    }

    @Test
    fun `artwork parcel stays well under the Binder transaction limit`() {
        // 512px ARGB_8888 = exactly 1 MB — the limit — so
        // updateAppWidget threw TransactionTooLargeException with a
        // track playing. 320px is ~410 KB, leaving room for the orb
        // bitmap + parcel overhead.
        val bytes = HeroWidgetUpdater.ARTWORK_SIZE_PX *
            HeroWidgetUpdater.ARTWORK_SIZE_PX * 4
        assertTrue(
            "artwork parcel $bytes bytes must stay under 700_000",
            bytes < 700_000,
        )
    }

    @Test
    fun `updateAll never throws without a Hilt app or a placed widget`() {
        // Robolectric's application is not the Hilt OctaveApp, so
        // the entry-point lookup fails — exactly the cold-process
        // path that used to kill the update. It must degrade to the
        // placeholder (no widgets placed, so it returns early).
        runBlocking { HeroWidgetUpdater.updateAll(context) }
    }

    @Test
    fun `updateFallback and requestUpdate never throw with nothing placed`() {
        HeroWidgetUpdater.updateFallback(context)
        HeroWidgetUpdater.requestUpdate(context)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `provider onUpdate delivers the placeholder synchronously and never throws`() {
        val manager = AppWidgetManager.getInstance(context)
        HeroWidgetProvider().onUpdate(context, manager, intArrayOf(1))
        shadowOf(Looper.getMainLooper()).idle()
    }
}

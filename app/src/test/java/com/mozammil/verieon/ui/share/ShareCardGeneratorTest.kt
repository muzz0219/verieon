package com.mozammil.verieon.ui.share

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import androidx.test.core.app.ApplicationProvider
import com.mozammil.verieon.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Share-card generator tests (Robolectric, NATIVE graphics so the
 * Canvas drawing is real, not stubbed).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ShareCardGeneratorTest {

    private val fonts = ShareCardGenerator.ShareCardFonts(
        wordmark = Typeface.SERIF,
        title = Typeface.SERIF,
        body = Typeface.DEFAULT,
        button = Typeface.DEFAULT_BOLD,
    )

    private val track = Track(
        videoId = "TiP72S9tf7o",
        title = "Teri Meri Kahani",
        artist = "Arijit Singh & Palak Muchhal",
        album = null,
        durationSeconds = 300L,
        thumbnailUrl = null,
    )

    @Test
    fun drawShareCardIs1080x1920() {
        val art = Bitmap.createBitmap(800, 800, Bitmap.Config.ARGB_8888)
        val card = ShareCardGenerator.drawShareCard(art, track, fonts)
        assertEquals(1080, card.width)
        assertEquals(1920, card.height)
    }

    @Test
    fun drawShareCardWithoutArtUsesPlaceholder() {
        val card = ShareCardGenerator.drawShareCard(null, track, fonts)
        assertEquals(1080, card.width)
        assertEquals(1920, card.height)
        // The placeholder block is drawn where the art goes — the
        // pixels there must not be the flat background colour.
        val centre = card.getPixel(540, 700)
        assertTrue(centre != 0xFF0B0B0F.toInt())
    }

    @Test
    fun saveShareCardWritesAReadablePng() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val art = Bitmap.createBitmap(800, 800, Bitmap.Config.ARGB_8888)
        val card = ShareCardGenerator.drawShareCard(art, track, fonts)
        val file = ShareCardGenerator.saveShareCard(context, card, track.videoId)
        assertTrue(file.exists())
        assertTrue(file.length() > 0)
        val decoded = file.inputStream().use { BitmapFactory.decodeStream(it) }
        assertNotNull(decoded)
        assertEquals(1080, decoded!!.width)
        assertEquals(1920, decoded.height)
        val uri = ShareCardGenerator.shareCardUri(context, file)
        assertEquals("com.mozammil.verieon.fileprovider", uri.authority)
        // The FileProvider URI carries the <cache-path> NAME
        // ("share_cards"), not the on-disk directory ("share-cards").
        assertTrue(uri.path!!.contains("share_cards/TiP72S9tf7o.png"))
    }

    @Test
    fun wrapTextKeepsShortTextOnOneLine() {
        val lines = ShareCardGenerator.wrapText("Soni Soni", 920f, 2) { it.length * 10f }
        assertEquals(listOf("Soni Soni"), lines)
    }

    @Test
    fun wrapTextSplitsLongTitlesAcrossTwoLinesWithEllipsis() {
        val lines = ShareCardGenerator.wrapText(
            "This is a very long song title that will never fit on one line at all",
            200f,
            2,
        ) { it.length * 10f }
        assertEquals(2, lines.size)
        assertTrue(lines[1].endsWith("…"))
    }

    @Test
    fun wrapTextHardSplitsOneOverlongWord() {
        val lines = ShareCardGenerator.wrapText("A".repeat(100), 200f, 2) { it.length * 10f }
        assertTrue(lines.size <= 2)
        assertTrue(lines.all { it.length * 10f <= 200f || it.endsWith("…") })
    }

    @Test
    fun wrapTextEmptyGivesOneBlankLine() {
        assertEquals(listOf(""), ShareCardGenerator.wrapText("", 920f, 2) { 0f })
    }
}

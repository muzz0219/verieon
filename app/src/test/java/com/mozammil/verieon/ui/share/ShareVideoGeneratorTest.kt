package com.mozammil.verieon.ui.share

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.mozammil.verieon.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Share video frame layout (Full art): pixel-level checks on a
 * Bitmap-backed Canvas, plus the pure helpers. The MediaCodec
 * encode itself cannot run on the JVM — the phone test is the
 * verdict for the actual MP4.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShareVideoGeneratorTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val fonts = ShareVideoGenerator.loadFonts(context)
    private val track = Track(
        videoId = "TiP72S9tf7o",
        title = "Teri Meri Kahani",
        artist = "Arijit Singh & Palak Muchhal",
        album = null,
        durationSeconds = 300L,
        thumbnailUrl = null,
    )

    /** Solid red square art so every pixel expectation is deterministic. */
    private fun redArt(): Bitmap {
        val art = Bitmap.createBitmap(800, 800, Bitmap.Config.ARGB_8888)
        art.eraseColor(Color.RED)
        return art
    }

    private fun frame(art: Bitmap?, progress: Float): Bitmap {
        val bitmap = Bitmap.createBitmap(
            ShareVideoGenerator.WIDTH, ShareVideoGenerator.HEIGHT, Bitmap.Config.ARGB_8888,
        )
        ShareVideoGenerator.drawShareVideoFrame(
            Canvas(bitmap), art, track, fonts, progress,
        )
        return bitmap
    }

    @Test
    fun frameIs1080x1920() {
        val bitmap = frame(redArt(), 0f)
        assertEquals(1080, bitmap.width)
        assertEquals(1920, bitmap.height)
    }

    @Test
    fun bottomGradientDarkensTheArt() {
        val bitmap = frame(redArt(), 0f)
        // Above the gradient (y=500): the red art shows through.
        assertTrue(Color.red(bitmap.getPixel(540, 500)) > 200)
        // At the very bottom the gradient is ~87% black over red.
        assertTrue(Color.red(bitmap.getPixel(540, 1900)) < 60)
    }

    @Test
    fun progressBarFillAdvancesWithProgress() {
        val early = frame(redArt(), 0.1f)
        val late = frame(redArt(), 0.9f)
        // x=800 on the bar: dim track at 10% (green channel low),
        // solid white fill at 90% (green channel high).
        assertTrue(Color.green(early.getPixel(800, 1604)) < 150)
        assertTrue(Color.green(late.getPixel(800, 1604)) > 200)
    }

    @Test
    fun playPillIsWhite() {
        val bitmap = frame(redArt(), 0f)
        // The pill sits right, y 1654..1746: some pixel in that
        // region must be near-white (the pill body, not its text).
        var foundWhite = false
        for (x in 700..970 step 10) {
            for (y in 1660..1740 step 10) {
                val pixel = bitmap.getPixel(x, y)
                if (Color.red(pixel) > 200 && Color.green(pixel) > 200 && Color.blue(pixel) > 200) {
                    foundWhite = true
                }
            }
        }
        assertTrue(foundWhite)
    }

    @Test
    fun frameWithNoArtStillDraws() {
        val bitmap = frame(null, 0.5f)
        assertEquals(1080, bitmap.width)
        // Bottom stays dark, bar fill still white at 50%.
        assertTrue(Color.green(bitmap.getPixel(500, 1604)) > 200)
    }

    @Test
    fun formatTimeIsMinutesSeconds() {
        assertEquals("0:00", ShareVideoGenerator.formatTime(0))
        assertEquals("0:07", ShareVideoGenerator.formatTime(7))
        assertEquals("0:15", ShareVideoGenerator.formatTime(15))
        assertEquals("1:05", ShareVideoGenerator.formatTime(65))
    }

    @Test
    fun wrapTextKeepsShortTextOnOneLine() {
        val lines = ShareVideoGenerator.wrapText("Soni Soni", 920f, 2) { it.length * 10f }
        assertEquals(listOf("Soni Soni"), lines)
    }

    @Test
    fun wrapTextSplitsLongText() {
        val lines = ShareVideoGenerator.wrapText("Teri Meri Kahani Suno Zara", 100f, 2) {
            it.length * 10f
        }
        assertEquals(2, lines.size)
        assertTrue(lines[0].length <= 10)
    }

    @Test
    fun wrapTextSplitsOverlongWord() {
        val lines = ShareVideoGenerator.wrapText("Supercalifragilistic", 50f, 2) {
            it.length * 10f
        }
        assertEquals(2, lines.size)
        assertEquals("Super", lines[0])
        // The overflow is marked with "..." — the last line is
        // longer than the raw cut because of the ellipsis.
        assertTrue(lines[1].endsWith("..."))
    }

    @Test
    fun shareVideoFileIsMp4UnderShareVideos() {
        val file = ShareVideoGenerator.shareVideoFile(context, "TiP72S9tf7o")
        assertTrue(file.path.contains("share-videos/TiP72S9tf7o.mp4"))
    }

    @Test
    fun shareVideoUriUsesFileProvider() {
        val file = ShareVideoGenerator.shareVideoFile(context, "TiP72S9tf7o")
        val uri = ShareVideoGenerator.shareVideoUri(context, file)
        assertEquals("com.mozammil.verieon.fileprovider", uri.authority)
        // The FileProvider URI carries the <cache-path> NAME
        // ("share_videos"), not the on-disk directory ("share-videos").
        assertTrue(uri.path!!.contains("share_videos/TiP72S9tf7o.mp4"))
    }
}

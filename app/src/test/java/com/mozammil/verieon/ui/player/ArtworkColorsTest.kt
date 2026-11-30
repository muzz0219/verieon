package com.mozammil.verieon.ui.player

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Per-song colour evidence (30 Nov 2026): the Now Playing controls,
 * the mini-player progress line and the Home ambient are driven by
 * [dominantArtworkColor] — the dominant colour of the playing
 * song's artwork bitmap. A red album (Padmaavat / Binte Dil) must
 * come out reddish; a grey, unsaturated album must fall back to the
 * plain average instead of a bogus saturated pick; a fully
 * transparent bitmap yields the plain average. Robolectric NATIVE
 * graphics so Bitmap pixels are real.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ArtworkColorsTest {

    private fun bitmap(width: Int, height: Int, fill: (x: Int, y: Int) -> Int): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        for (y in 0 until height) {
            for (x in 0 until width) {
                bmp.setPixel(x, y, fill(x, y))
            }
        }
        return bmp
    }

    @Test
    fun `red artwork yields a reddish dominant colour`() {
        // Solid red album art, like Padmaavat's red/maroon cover.
        val red = bitmap(60, 60) { _, _ -> AndroidColor.rgb(200, 30, 30) }
        val color = dominantArtworkColor(red)
        assertTrue("red channel should dominate", color.red > 0.6f)
        assertTrue("green channel should stay low", color.green < 0.35f)
        assertTrue("blue channel should stay low", color.blue < 0.35f)
    }

    @Test
    fun `grey artwork falls back to the plain average`() {
        // Unsaturated grey has no pixel passing the saturation gate,
        // so the plain average (grey) is returned — never a fake hue.
        val grey = bitmap(60, 60) { _, _ -> AndroidColor.rgb(120, 120, 120) }
        val color = dominantArtworkColor(grey)
        assertEquals(120 / 255f, color.red, 0.02f)
        assertEquals(120 / 255f, color.green, 0.02f)
        assertEquals(120 / 255f, color.blue, 0.02f)
    }

    @Test
    fun `fully transparent bitmap yields the plain average, not a hue`() {
        // A 1x1 transparent pixel has no saturated pixel, so the
        // plain average (black) is returned. The purple default in
        // dominantArtworkColor only fires for a 0-size bitmap, which
        // Bitmap.createBitmap cannot construct.
        val transparent = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        assertEquals(Color.Black, dominantArtworkColor(transparent))
    }

    @Test
    fun `mixed artwork picks the saturated region, not the grey background`() {
        // Mostly grey with a saturated blue corner — the dominant
        // colour must come from the saturated pixels, not the grey
        // majority.
        val mixed = bitmap(60, 60) { x, y ->
            if (x < 15 && y < 15) AndroidColor.rgb(30, 60, 220)
            else AndroidColor.rgb(128, 128, 128)
        }
        val color = dominantArtworkColor(mixed)
        assertTrue("blue channel should dominate", color.blue > 0.6f)
        assertTrue("red channel should stay low", color.red < 0.35f)
    }
}

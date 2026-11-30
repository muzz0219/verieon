package com.mozammil.verieon.ui.player

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import kotlin.math.max
import kotlin.math.min

/**
 * Artwork-driven colours for Now Playing (ARCHITECTURE.md §11,
 * Slice 2.1b): the controls and glow are recoloured from the album
 * art. Pure functions + one Coil-backed composable; no new
 * dependency (no Palette library — a small sampler is enough for a
 * glow + accent, and it keeps the build lean).
 */

/** Dominant colour of a bitmap: average of the saturated, mid-tone pixels. */
fun dominantArtworkColor(bitmap: Bitmap): Color {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) return Color(0xFF7C4DFF)
    // Sample a coarse grid (at most ~15x15 points).
    val stepX = max(1, width / 15)
    val stepY = max(1, height / 15)
    var rSum = 0L
    var gSum = 0L
    var bSum = 0L
    var count = 0L
    var rAll = 0L
    var gAll = 0L
    var bAll = 0L
    var countAll = 0L
    var y = 0
    while (y < height) {
        var x = 0
        while (x < width) {
            val pixel = bitmap.getPixel(x, y)
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            rAll += r
            gAll += g
            bAll += b
            countAll++
            val maxChannel = max(r, max(g, b))
            val minChannel = min(r, min(g, b))
            // Saturated and neither near-black nor near-white.
            if (maxChannel - minChannel > 30 && maxChannel in 40..235) {
                rSum += r
                gSum += g
                bSum += b
                count++
            }
            x += stepX
        }
        y += stepY
    }
    if (count > 0) {
        return Color(
            red = (rSum / count).toInt(),
            green = (gSum / count).toInt(),
            blue = (bSum / count).toInt(),
        )
    }
    if (countAll > 0) {
        return Color(
            red = (rAll / countAll).toInt(),
            green = (gAll / countAll).toInt(),
            blue = (bAll / countAll).toInt(),
        )
    }
    return Color(0xFF7C4DFF)
}

/** Readable content colour (white or black) on top of [background]. */
fun onArtworkColor(background: Color): Color =
    if (background.luminance() < 0.5f) Color.White else Color.Black

/**
 * Loads [url] once and returns its dominant colour (or [default]
 * while loading / when there is no artwork). The image itself is
 * loaded separately by the artwork view — Coil's memory cache
 * serves this second request, so the image is fetched once.
 *
 * Slice 2.1c: the returned colour animates smoothly (600 ms) when
 * the track — and its art — changes, instead of snapping. The
 * caller gates on `ambient_mode`: when Ambient Mode is off it uses
 * the theme colour instead and this animation is bypassed.
 */
@Composable
fun rememberArtworkColor(
    url: String?,
    default: Color,
): Color {
    val painter = rememberAsyncImagePainter(model = url)
    val state = painter.state
    val target = remember(state) {
        val drawable = (state as? AsyncImagePainter.State.Success)
            ?.result?.drawable
        val bitmap = (drawable as? BitmapDrawable)?.bitmap
        if (bitmap != null) dominantArtworkColor(bitmap) else default
    }
    val animated by animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 600),
        label = "artworkColor",
    )
    return animated
}

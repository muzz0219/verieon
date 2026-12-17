package com.mozammil.verieon.ui.player

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import com.mozammil.verieon.data.innertube.ArtworkUrls
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Artwork-driven colours for Now Playing (ARCHITECTURE.md §11,
 * Slice 2.1b): the controls and glow are recoloured from the album
 * art. Pure functions + one Coil-backed composable; no new
 * dependency (no Palette library — a small sampler is enough for a
 * glow + accent, and it keeps the build lean).
 */

/**
 * Dominant + secondary colours of an artwork bitmap, for skins
 * that need a two-colour split. Secondary = the average of the
 * saturated pixels farthest from the dominant colour in RGB space
 * (a genuinely different hue from the same artwork, never a
 * hardcoded second colour); when no such pixel exists it falls
 * back to a luminance-shifted dominant. Used by the Neon Grid
 * mini player's two-tone split (launch, 1 Dec 2026): the split
 * colours come from the playing song's own artwork, so every song
 * splits differently.
 */
fun artworkPalette(bitmap: Bitmap): Pair<Color, Color> {
    val dominant = dominantArtworkColor(bitmap)
    val w = bitmap.width
    val h = bitmap.height
    val dr = dominant.red
    val dg = dominant.green
    val db = dominant.blue
    var count = 0
    var sr = 0.0
    var sg = 0.0
    var sb = 0.0
    // Reuse the same coarse sampling as dominantArtworkColor.
    for (y in 0 until h step 4) {
        for (x in 0 until w step 4) {
            val pixel = bitmap.getPixel(x, y)
            val r = ((pixel shr 16) and 0xFF) / 255f
            val g = ((pixel shr 8) and 0xFF) / 255f
            val b = (pixel and 0xFF) / 255f
            val maxChannel = maxOf(r, g, b)
            val minChannel = minOf(r, g, b)
            val saturation = if (maxChannel == 0f) 0f else (maxChannel - minChannel) / maxChannel
            if (saturation < 0.45f) continue
            val luminance = 0.2126f * r + 0.7152f * g + 0.0722f * b
            if (luminance < 0.15f || luminance > 0.85f) continue
            val distance = sqrt(
                (r - dr).toDouble().pow(2.0) +
                    (g - dg).toDouble().pow(2.0) +
                    (b - db).toDouble().pow(2.0),
            )
            // Collect only pixels that are a genuinely different
            // hue from the dominant (distance > ~0.35 in RGB space).
            if (distance > 0.35) {
                sr += r
                sg += g
                sb += b
                count++
            }
        }
    }
    val secondary = if (count > 0) {
        Color(sr.toFloat() / count, sg.toFloat() / count, sb.toFloat() / count)
    } else {
        // No contrasting hue in the artwork: shift the dominant's
        // luminance so the split still reads as two colours.
        val luminance = 0.2126f * dr + 0.7152f * dg + 0.0722f * db
        val factor = if (luminance > 0.5f) 0.55f else 1.45f
        Color(
            (dr * factor).coerceIn(0f, 1f),
            (dg * factor).coerceIn(0f, 1f),
            (db * factor).coerceIn(0f, 1f),
        )
    }
    return dominant to secondary
}

/**
 * [artworkPalette] for an artwork URL, animated so a palette change
 * crossfades instead of snapping (same 600 ms as
 * [rememberArtworkColor]).
 */
@Composable
fun rememberArtworkColors(
    url: String?,
    default: Color,
): Pair<Color, Color> {
    // Same loading pattern as rememberArtworkColor: one
    // rememberAsyncImagePainter, the bitmap from its state — Coil's
    // memory cache serves this second request, so the image is
    // fetched once.
    // Fallback retry (2 Dec 2026): a maxres URL that 404s falls
    // back to hqdefault, exactly like the artwork card does — the
    // palette must come from the image that actually loads, or the
    // whole player stays on the skin accent.
    var model by remember(url) { mutableStateOf(url) }
    val painter = rememberAsyncImagePainter(model = model)
    val state = painter.state
    LaunchedEffect(state) {
        if (state is AsyncImagePainter.State.Error) {
            ArtworkUrls.fallbackArtworkUrl(model)?.let { fallback ->
                if (fallback != model) model = fallback
            }
        }
    }
    val palette = remember(state) {
        val drawable = (state as? AsyncImagePainter.State.Success)
            ?.result?.drawable
        val bitmap = (drawable as? BitmapDrawable)?.bitmap
        if (bitmap != null) artworkPalette(bitmap) else default to default
    }
    val dominant by animateColorAsState(
        targetValue = palette.first,
        animationSpec = tween(durationMillis = 600),
        label = "artworkPaletteDominant",
    )
    val secondary by animateColorAsState(
        targetValue = palette.second,
        animationSpec = tween(durationMillis = 600),
        label = "artworkPaletteSecondary",
    )
    return dominant to secondary
}

/**
 * Dominant colour of a bitmap: the winning HUE bucket's average,
 * weighted by saturation. The old plain average of every
 * saturated pixel muddied multi-colour art into green/brown
 * (boss screenshot 17 Dec: yellow art + green shirt averaged
 * to a Spotify-green Home, and the bright yellow itself was
 * excluded by the maxChannel <= 235 cap, leaving the player
 * on its white default = grey wash). Hue buckets keep the
 * colour the eye actually sees as dominant; bright saturated
 * pixels (pure yellow, max 255) now count, near-white/grey
 * pixels still do not (small channel spread).
 */
fun dominantArtworkColor(bitmap: Bitmap): Color {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) return Color(0xFF7C4DFF)
    // Sample a coarse grid (at most ~24x24 points).
    val stepX = max(1, width / 24)
    val stepY = max(1, height / 24)
    val buckets = 12
    val weight = DoubleArray(buckets)
    val rBucket = DoubleArray(buckets)
    val gBucket = DoubleArray(buckets)
    val bBucket = DoubleArray(buckets)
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
            val spread = maxChannel - minChannel
            // Saturated and not near-black. No upper cap: a pure
            // yellow (255,235,0) has spread 255 and must count;
            // near-white has tiny spread and is excluded by it.
            if (spread > 40 && maxChannel >= 40) {
                val hue = when (maxChannel) {
                    r -> ((g - b).toFloat() / spread).mod(6f)
                    g -> (b - r).toFloat() / spread + 2f
                    else -> (r - g).toFloat() / spread + 4f
                } // 0..6
                val bucket = (hue * buckets / 6f).toInt().coerceIn(0, buckets - 1)
                val w = spread.toDouble()
                weight[bucket] += w
                rBucket[bucket] += r * w
                gBucket[bucket] += g * w
                bBucket[bucket] += b * w
            }
            x += stepX
        }
        y += stepY
    }
    var best = -1
    var bestWeight = 0.0
    for (i in 0 until buckets) {
        if (weight[i] > bestWeight) {
            bestWeight = weight[i]
            best = i
        }
    }
    if (best >= 0 && bestWeight > 0.0) {
        return Color(
            red = (rBucket[best] / bestWeight).toInt().coerceIn(0, 255),
            green = (gBucket[best] / bestWeight).toInt().coerceIn(0, 255),
            blue = (bBucket[best] / bestWeight).toInt().coerceIn(0, 255),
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
 * colour is always used (Ambient Mode retired 30 Nov 2026 — no
 * gate); [default] is the skin accent while the art loads.
 */
@Composable
fun rememberArtworkColor(
    url: String?,
    default: Color,
): Color {
    // Fallback retry (2 Dec 2026): the artwork card recovers a
    // failed hi-res URL via fallbackArtworkUrl (maxres 404 →
    // hqdefault) but this extractor did not — so a song whose
    // maxres image is missing (Gehra Hua) left the whole player
    // on the skin accent while its card showed the art. Retry
    // once with the fallback URL when the first load errors.
    var model by remember(url) { mutableStateOf(url) }
    val painter = rememberAsyncImagePainter(model = model)
    val state = painter.state
    LaunchedEffect(state) {
        if (state is AsyncImagePainter.State.Error) {
            ArtworkUrls.fallbackArtworkUrl(model)?.let { fallback ->
                if (fallback != model) model = fallback
            }
        }
    }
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

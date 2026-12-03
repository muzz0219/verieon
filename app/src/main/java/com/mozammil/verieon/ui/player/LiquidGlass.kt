package com.mozammil.verieon.ui.player

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.provider.Settings
import android.util.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.mozammil.verieon.model.LiquidGlassIntensity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Verieon's own Liquid Glass (ARCHITECTURE.md §11, Slice 2.1e).
 * Own code only — no Echo/InnerTubeX code or assets, no Palette
 * library, no RenderEffect (minSdk 26; RenderEffect needs API 31).
 *
 * How the real blur works: the artwork bitmap is downscaled to a
 * small copy (48–96 px wide, by intensity), box-blurred once on a
 * background thread, and cached in memory keyed by artwork URL +
 * intensity. The blurred copy is drawn stretched as the backdrop —
 * never re-blurred per frame, never re-blurred on recomposition.
 * At 64 px wide the blur costs a few milliseconds, once per song.
 *
 * Layers, bottom to top:
 *  1. blurred artwork backdrop (crossfades ~300 ms on song change)
 *  2. artwork tint wash (Ambient Mode supplies the colour; neutral
 *     dark glass when tint is off or Ambient Mode is off)
 *  3. dark scrim — alpha set by the contrast guard
 *     ([scrimAlphaForContrast]), so white text always clears 4.5:1
 *  4. top-edge light streak (gloss) + subtle bottom shade (depth)
 *
 * Degrade rules: on low-RAM devices ([isLowRamDevice]) and when the
 * system asks for reduced transparency ([reduceTransparencyRequested])
 * the caller falls back to the plain gradient instead of this.
 */

// ------------------------------------------------------------------
// Blur (own implementation: separable box blur, 2 passes)
// ------------------------------------------------------------------

/** Downscale [source] to [targetWidth] and box-blur it once. */
fun blurArtworkBitmap(source: Bitmap, intensity: LiquidGlassIntensity): Bitmap {
    val targetWidth = intensity.downscaleWidth
    val scale = targetWidth.toFloat() / source.width.coerceAtLeast(1)
    val targetHeight = (source.height * scale).toInt().coerceAtLeast(1)
    val small = Bitmap.createScaledBitmap(source, targetWidth, targetHeight, true)
    val pixels = IntArray(targetWidth * targetHeight)
    small.getPixels(pixels, 0, targetWidth, 0, 0, targetWidth, targetHeight)
    boxBlur(pixels, targetWidth, targetHeight, intensity.blurRadius)
    val out = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
    out.setPixels(pixels, 0, targetWidth, 0, 0, targetWidth, targetHeight)
    if (small != out) small.recycle()
    return out
}

/**
 * Separable box blur: one horizontal pass then one vertical pass,
 * each with a sliding window (O(n) per pass, edge pixels clamped).
 * Applied to the downscaled copy, a box blur at radius 8–14 reads
 * as a soft photographic blur once stretched.
 */
private fun boxBlur(pixels: IntArray, width: Int, height: Int, radius: Int) {
    if (radius < 1 || width < 1 || height < 1) return
    val tmp = IntArray(pixels.size)
    val window = radius * 2 + 1
    // Horizontal pass: pixels -> tmp.
    for (y in 0 until height) {
        val row = y * width
        var a = 0
        var r = 0
        var g = 0
        var b = 0
        for (x in -radius..radius) {
            val p = pixels[row + x.coerceIn(0, width - 1)]
            a += (p ushr 24) and 0xFF
            r += (p ushr 16) and 0xFF
            g += (p ushr 8) and 0xFF
            b += p and 0xFF
        }
        for (x in 0 until width) {
            tmp[row + x] =
                ((a / window) shl 24) or ((r / window) shl 16) or
                ((g / window) shl 8) or (b / window)
            val outP = pixels[row + (x - radius).coerceIn(0, width - 1)]
            val inP = pixels[row + (x + radius + 1).coerceIn(0, width - 1)]
            a += ((inP ushr 24) and 0xFF) - ((outP ushr 24) and 0xFF)
            r += ((inP ushr 16) and 0xFF) - ((outP ushr 16) and 0xFF)
            g += ((inP ushr 8) and 0xFF) - ((outP ushr 8) and 0xFF)
            b += (inP and 0xFF) - (outP and 0xFF)
        }
    }
    // Vertical pass: tmp -> pixels.
    for (x in 0 until width) {
        var a = 0
        var r = 0
        var g = 0
        var b = 0
        for (y in -radius..radius) {
            val p = tmp[y.coerceIn(0, height - 1) * width + x]
            a += (p ushr 24) and 0xFF
            r += (p ushr 16) and 0xFF
            g += (p ushr 8) and 0xFF
            b += p and 0xFF
        }
        for (y in 0 until height) {
            pixels[y * width + x] =
                ((a / window) shl 24) or ((r / window) shl 16) or
                ((g / window) shl 8) or (b / window)
            val outP = tmp[(y - radius).coerceIn(0, height - 1) * width + x]
            val inP = tmp[(y + radius + 1).coerceIn(0, height - 1) * width + x]
            a += ((inP ushr 24) and 0xFF) - ((outP ushr 24) and 0xFF)
            r += ((inP ushr 16) and 0xFF) - ((outP ushr 16) and 0xFF)
            g += ((inP ushr 8) and 0xFF) - ((outP ushr 8) and 0xFF)
            b += (inP and 0xFF) - (outP and 0xFF)
        }
    }
}

// ------------------------------------------------------------------
// Cache + loading (blur once per artwork, never per frame)
// ------------------------------------------------------------------

/**
 * In-memory cache of blurred artwork. Six entries at most — each
 * entry is a ≤96 px bitmap (~37 KB), so the whole cache stays
 * under ~250 KB. Key: "$artworkUrl|${intensity.key}".
 */
private object BlurredArtworkCache {
    private val cache = object : LruCache<String, Bitmap>(6) {
        override fun sizeOf(key: String, bitmap: Bitmap): Int = 1
    }

    fun get(key: String): Bitmap? = cache.get(key)
    fun put(key: String, bitmap: Bitmap) {
        cache.put(key, bitmap)
    }
}

private suspend fun loadArtworkBitmap(context: Context, url: String): Bitmap? {
    val request = ImageRequest.Builder(context)
        .data(url)
        .allowHardware(false)
        .build()
    val result = context.imageLoader.execute(request)
    val drawable = (result as? SuccessResult)?.drawable ?: return null
    return (drawable as? BitmapDrawable)?.bitmap
}

/**
 * Blurred artwork for [url] at [intensity], or null while it loads
 * / when there is no artwork. The previous song's blur stays on
 * screen until the new one is ready, so the [Crossfade] in
 * [LiquidGlassBackground] animates old -> new instead of flashing.
 * Runs on Dispatchers.Default; the result is cached per URL.
 */
@Composable
fun rememberBlurredArtwork(
    url: String?,
    intensity: LiquidGlassIntensity,
): Bitmap? {
    val context = LocalContext.current
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(url, intensity) {
        if (url.isNullOrBlank()) {
            bitmap = null
            return@LaunchedEffect
        }
        val key = "$url|${intensity.key}"
        BlurredArtworkCache.get(key)?.let {
            bitmap = it
            return@LaunchedEffect
        }
        val loaded = withContext(Dispatchers.IO) { loadArtworkBitmap(context, url) }
            ?: return@LaunchedEffect
        val blurred = withContext(Dispatchers.Default) {
            blurArtworkBitmap(loaded, intensity)
        }
        BlurredArtworkCache.put(key, blurred)
        bitmap = blurred
    }
    return bitmap
}

// ------------------------------------------------------------------
// Device capability gates
// ------------------------------------------------------------------

/**
 * True on low-RAM devices (ActivityManager.isLowRamDevice — the
 * platform's own signal, typically ≤1–2 GB class devices). The
 * glass degrades to the plain gradient there: no blur work, no
 * extra bitmap, no jank risk. Intensity is capped by the same
 * gate — there is no level below "off" on these devices.
 */
fun isLowRamDevice(context: Context): Boolean {
    val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    return manager?.isLowRamDevice ?: false
}

/**
 * Android has no public "reduce transparency" toggle (that is an
 * iOS setting). The closest system signals are high-text-contrast
 * and animations-disabled (both in Settings, both user-chosen
 * accessibility preferences). When either is on, the glass falls
 * back to the plain gradient — the same outcome the user asked
 * for: no translucent layer between them and the text.
 */
fun reduceTransparencyRequested(context: Context): Boolean {
    val resolver = context.contentResolver
    val highContrast = runCatching {
        Settings.Secure.getInt(resolver, "high_text_contrast_enabled", 0) == 1
    }.getOrDefault(false)
    val animationsOff = runCatching {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)
    return highContrast || animationsOff
}

/**
 * Reduced motion (redesign Stage 1): true when the user turned
 * animations off system-wide (animator duration scale 0 — the same
 * signal [reduceTransparencyRequested] already reads). The ambient
 * falls back to plain dark and its crossfade becomes instant.
 */
fun reduceMotionRequested(context: Context): Boolean {
    return runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }.getOrDefault(false)
}

// ------------------------------------------------------------------
// Composables
// ------------------------------------------------------------------

/**
 * The Liquid Glass background for Now Playing. Draws the blurred
 * artwork (crossfaded ~300 ms on song change), the artwork tint
 * wash, the contrast-guard scrim and the gloss streak. [tint] is
 * the artwork colour when tint is enabled (Ambient Mode supplies
 * it); pass the neutral glass colour when tint is off. [scrimAlpha]
 * comes from [scrimAlphaForContrast] on the tinted backdrop.
 */
@Composable
fun LiquidGlassBackground(
    artworkUrl: String?,
    tint: Color,
    intensity: LiquidGlassIntensity,
    scrimAlpha: Float,
    modifier: Modifier = Modifier,
) {
    val blurred = rememberBlurredArtwork(artworkUrl, intensity)
    Box(modifier = modifier.fillMaxSize()) {
        // Layer 1 — blurred artwork, crossfaded on song change.
        Crossfade(
            targetState = blurred,
            animationSpec = tween(durationMillis = 300),
            label = "glassBlurCrossfade",
            modifier = Modifier.fillMaxSize(),
        ) { bitmap ->
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                // No art yet: plain dark base until the blur arrives.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF121212)),
                )
            }
        }
        // Layer 2 — artwork tint wash.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(tint.copy(alpha = intensity.tintAlpha)),
        )
        // Layer 3 — contrast-guard scrim (darkens until white text
        // clears 4.5:1; the glass never wins over legibility).
        if (scrimAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = scrimAlpha)),
            )
        }
        // Layer 4 — gloss: light streak across the top edge, subtle
        // shade at the bottom for depth.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = intensity.glossAlpha),
                            Color.Transparent,
                        ),
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.18f),
                        ),
                    ),
                ),
        )
    }
}

/**
 * A translucent glass card for the controls (transport + actions).
 * Layered surfaces give the depth: a tinted translucent fill, a
 * hairline light border, and a top-edge light streak. The fill
 * stays translucent — the blurred backdrop shows through — while
 * the icons themselves sit on the plain theme colours, so control
 * legibility never depends on the glass.
 *
 * When [enabled] is false the card renders as a plain container:
 * the 2.1b layout, unchanged — no styling, no extra spacing.
 */
@Composable
fun GlassControlsCard(
    enabled: Boolean,
    tint: Color,
    intensity: LiquidGlassIntensity,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    if (!enabled) {
        Box(modifier = modifier) { content() }
        return
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(tint.copy(alpha = 0.14f))
            .border(
                width = 1.dp,
                color = Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(24.dp),
            ),
    ) {
        // Top-edge light streak (gloss), inside the card.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = intensity.glossAlpha * 0.8f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )
        content()
    }
}

/** Neutral glass tint when artwork tint is off — dark, desaturated. */
val NEUTRAL_GLASS_TINT: Color = Color(0xFF2A2A3E)

/**
 * Backdrop colour the contrast guard runs against: the tint wash
 * composited over the dark theme background, in ARGB. The caller
 * passes the result into [scrimAlphaForContrast].
 */
fun glassBackdropArgb(tint: Color, intensity: LiquidGlassIntensity): Int =
    compositeOver(
        foregroundArgb = tint.toArgb(),
        foregroundAlpha = intensity.tintAlpha,
        backgroundArgb = 0xFF121212.toInt(),
    )

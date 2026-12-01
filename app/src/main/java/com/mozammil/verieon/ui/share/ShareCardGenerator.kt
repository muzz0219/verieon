package com.mozammil.verieon.ui.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.graphics.drawable.BitmapDrawable
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.mozammil.verieon.R
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.model.Track
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Share-card generator (1 Dec 2026, fix/share-as-card).
 *
 * Renders a 1080x1920 (9:16) card for Instagram/Snapchat Stories
 * and the system share sheet, with plain Canvas drawing — no
 * screenshot of a Composable, so the card looks identical on every
 * phone and never depends on the current skin:
 *
 *   Verieon wordmark (gold Cormorant) — cover art — title —
 *   artist — gold "Play on Verieon" pill — verieon.pages.dev.
 *
 * HONEST LIMIT: the card is SILENT. Instagram's audio preview on
 * stories is a Spotify-only partnership; Verieon cannot get it.
 * Tapping the card opens the song link, which plays in Verieon
 * (deep link) or on YouTube — the card itself never carries audio.
 */
object ShareCardGenerator {
    const val CARD_WIDTH = 1080
    const val CARD_HEIGHT = 1920
    private const val ART_SIZE = 880
    private const val ART_CORNER_RADIUS = 48f

    private const val COLOR_BACKGROUND = "#0B0B0F"
    private const val COLOR_GOLD = "#ECD292"
    private const val COLOR_TITLE = "#F5F1E8"
    private const val COLOR_ARTIST = "#A8A29A"
    private const val COLOR_PILL_TEXT = "#0B0B0F"

    /** Typefaces for [drawShareCard]; real fonts are loaded by [generateShareCard]. */
    data class ShareCardFonts(
        val wordmark: Typeface,
        val title: Typeface,
        val body: Typeface,
        val button: Typeface,
    )

    /**
     * Full pipeline: load the cover art (Coil, software bitmap —
     * hardware bitmaps cannot be drawn on a Canvas), draw the card,
     * save it as PNG under cache/share-cards/<videoId>.png.
     * Returns null when anything fails — the caller falls back to
     * sharing the link alone, never a half-made card.
     */
    suspend fun generateShareCard(context: Context, track: Track): File? =
        withContext(Dispatchers.IO) {
            runCatching {
                val art = loadArtwork(context, track)
                val fonts = loadFonts(context)
                val bitmap = drawShareCard(art, track, fonts)
                saveShareCard(context, bitmap, track.videoId)
            }.getOrNull()
        }

    /** Coil load of the hi-res art; null when the URL is missing or the load fails. */
    internal suspend fun loadArtwork(context: Context, track: Track): Bitmap? {
        val url = ArtworkUrls.highResArtworkUrl(track.thumbnailUrl, track.videoId)
            ?: return null
        val request = ImageRequest.Builder(context)
            .data(url)
            .size(ART_SIZE, ART_SIZE)
            .allowHardware(false)
            .build()
        val result = context.imageLoader.execute(request)
        val drawable = (result as? SuccessResult)?.drawable ?: return null
        return (drawable as? BitmapDrawable)?.bitmap ?: drawable.toBitmap()
    }

    private fun loadFonts(context: Context): ShareCardFonts {
        fun font(resId: Int, fallback: Typeface): Typeface =
            runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull() ?: fallback
        return ShareCardFonts(
            // Cormorant ships in res/font on this base; the body and
            // button faces use the system Roboto (Typeface.DEFAULT)
            // — the bundled Roboto TTFs live on the font branch
            // (fix/standard-body-font), not on this base, so they
            // must not be referenced here or the build breaks.
            wordmark = font(R.font.cormorant_garamond_bold, Typeface.SERIF),
            title = font(R.font.cormorant_garamond_bold, Typeface.SERIF),
            body = Typeface.DEFAULT,
            button = Typeface.DEFAULT_BOLD,
        )
    }

    /** The card file location; the FileProvider serves cache/share-cards/. */
    fun shareCardFile(context: Context, videoId: String): File =
        File(File(context.cacheDir, "share-cards"), "$videoId.png")

    fun shareCardUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )

    /** Draw the finished card; the FileProvider serves cache/share-cards/. */
    internal fun saveShareCard(context: Context, bitmap: Bitmap, videoId: String): File {
        val file = shareCardFile(context, videoId)
        file.parentFile?.mkdirs()
        file.outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return file
    }

    /**
     * Pure drawing — unit-tested on the JVM (Robolectric). `art`
     * may be null (no thumbnail / load failed): a gold placeholder
     * block takes its place so the card never ships art-less.
     */
    fun drawShareCard(art: Bitmap?, track: Track, fonts: ShareCardFonts): Bitmap {
        val bitmap = Bitmap.createBitmap(CARD_WIDTH, CARD_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Background: Verieon dark + a soft gold glow at the top.
        canvas.drawColor(Color.parseColor(COLOR_BACKGROUND))
        val glow = Paint().apply {
            shader = RadialGradient(
                CARD_WIDTH / 2f,
                240f,
                900f,
                Color.parseColor("#3A2F14"),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(), glow)

        // Wordmark.
        val wordmarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fonts.wordmark
            textSize = 96f
            color = Color.parseColor(COLOR_GOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Verieon", CARD_WIDTH / 2f, 190f, wordmarkPaint)

        // Cover art: center-cropped square, rounded corners.
        val artTop = 280f
        val artRect = RectF(100f, artTop, 100f + ART_SIZE, artTop + ART_SIZE)
        canvas.save()
        canvas.clipPath(
            android.graphics.Path().apply {
                addRoundRect(
                    artRect,
                    ART_CORNER_RADIUS,
                    ART_CORNER_RADIUS,
                    android.graphics.Path.Direction.CW,
                )
            },
        )
        if (art != null) {
            drawCenterCrop(canvas, art, artRect)
        } else {
            val placeholder = Paint().apply {
                shader = android.graphics.LinearGradient(
                    artRect.left,
                    artRect.top,
                    artRect.left,
                    artRect.bottom,
                    Color.parseColor("#3A2F14"),
                    Color.parseColor("#171208"),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(artRect, placeholder)
            val letterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = fonts.title
                textSize = 420f
                color = Color.parseColor(COLOR_GOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("V", artRect.centerX(), artRect.centerY() + 150f, letterPaint)
        }
        canvas.restore()
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.parseColor("#3A2F14")
        }
        canvas.drawRoundRect(artRect, ART_CORNER_RADIUS, ART_CORNER_RADIUS, borderPaint)

        // Title (up to 2 lines) + artist, both centered.
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fonts.title
            textSize = 84f
            color = Color.parseColor(COLOR_TITLE)
            textAlign = Paint.Align.CENTER
        }
        val titleLines = wrapText(track.title, 920f, 2) { text ->
            titlePaint.measureText(text)
        }
        var textY = 1330f
        titleLines.forEach { line ->
            canvas.drawText(line, CARD_WIDTH / 2f, textY, titlePaint)
            textY += 96f
        }
        val artistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fonts.body
            textSize = 54f
            color = Color.parseColor(COLOR_ARTIST)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(track.artist, CARD_WIDTH / 2f, textY + 30f, artistPaint)

        // Gold "Play on Verieon" pill.
        val buttonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fonts.button
            textSize = 54f
            color = Color.parseColor(COLOR_PILL_TEXT)
            textAlign = Paint.Align.CENTER
        }
        val buttonText = "Play on Verieon"
        val pillWidth = buttonPaint.measureText(buttonText) + 190f
        val pillHeight = 120f
        val pillTop = 1620f
        val pillRect = RectF(
            (CARD_WIDTH - pillWidth) / 2f,
            pillTop,
            (CARD_WIDTH + pillWidth) / 2f,
            pillTop + pillHeight,
        )
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(COLOR_GOLD)
        }
        canvas.drawRoundRect(pillRect, pillHeight / 2f, pillHeight / 2f, pillPaint)
        val triangle = android.graphics.Path().apply {
            val cx = pillRect.left + 62f
            val cy = pillRect.centerY()
            moveTo(cx, cy - 20f)
            lineTo(cx, cy + 20f)
            lineTo(cx + 32f, cy)
            close()
        }
        val trianglePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(COLOR_PILL_TEXT)
            style = Paint.Style.FILL
        }
        canvas.drawPath(triangle, trianglePaint)
        canvas.drawText(
            buttonText,
            pillRect.centerX() + 20f,
            pillRect.centerY() + 19f,
            buttonPaint,
        )

        // Footer.
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fonts.body
            textSize = 40f
            color = Color.parseColor(COLOR_ARTIST)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("verieon.pages.dev", CARD_WIDTH / 2f, 1860f, footerPaint)

        return bitmap
    }

    /** Draw [bitmap] center-cropped into [dst] (no distortion, edges cut). */
    private fun drawCenterCrop(canvas: Canvas, bitmap: Bitmap, dst: RectF) {
        val srcAspect = bitmap.width.toFloat() / bitmap.height
        val dstAspect = dst.width() / dst.height()
        val src = if (srcAspect > dstAspect) {
            val w = (bitmap.height * dstAspect).toInt()
            val left = (bitmap.width - w) / 2
            Rect(left, 0, left + w, bitmap.height)
        } else {
            val h = (bitmap.width / dstAspect).toInt()
            val top = (bitmap.height - h) / 2
            Rect(0, top, bitmap.width, top + h)
        }
        canvas.drawBitmap(bitmap, src, dst, null)
    }

    /**
     * Greedy word wrap, pure and unit-tested: at most [maxLines]
     * lines, each no wider than [maxWidth] by [measure]; a single
     * over-long word is hard-split, and overflow is cut with "…".
     */
    fun wrapText(
        text: String,
        maxWidth: Float,
        maxLines: Int,
        measure: (String) -> Float,
    ): List<String> {
        val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return listOf("")
        val lines = mutableListOf<String>()
        var current = ""
        var truncated = false
        outer@ for (word in words) {
            var rest = word
            while (true) {
                val candidate = if (current.isEmpty()) rest else "$current $rest"
                if (measure(candidate) <= maxWidth) {
                    current = candidate
                    break
                }
                if (current.isNotEmpty()) {
                    lines.add(current)
                    current = ""
                    if (lines.size == maxLines) {
                        truncated = true
                        break@outer
                    }
                    continue
                }
                // One word wider than the line: hard-split it.
                var cut = rest.length
                while (cut > 1 && measure(rest.substring(0, cut)) > maxWidth) cut--
                lines.add(rest.substring(0, cut))
                rest = rest.substring(cut)
                if (lines.size == maxLines) {
                    truncated = true
                    break@outer
                }
            }
        }
        if (!truncated && current.isNotEmpty()) lines.add(current)
        if (truncated && lines.isNotEmpty()) {
            var last = lines.last()
            while (last.isNotEmpty() && measure("$last…") > maxWidth) {
                last = last.dropLast(1)
            }
            lines[lines.lastIndex] = "$last…"
        }
        return lines.ifEmpty { listOf("") }
    }
}

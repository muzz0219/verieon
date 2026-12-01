package com.mozammil.verieon.ui.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import com.mozammil.verieon.R
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.model.Track
import java.io.File
import kotlin.math.roundToInt

/**
 * The 15-second share VIDEO (fix/share-as-card, redirected 1 Dec 2026).
 *
 * The still 1080x1920 card was REJECTED by the user ("ghatiya"), and a
 * still card is silent — he wants the music playing WITHOUT a tap.
 * A video is the only mechanism for that: the file carries a
 * 15-SECOND AUDIO PREVIEW of the song, so the story plays music the
 * moment it opens. That is the honest limit — it is a preview, never
 * the full song, and no audio is hosted anywhere: the 15 seconds are
 * cut from the same stream the app already plays for that track
 * ([ShareVideoEncoder] downloads at most the first ~15 seconds).
 *
 * Visual layout = "Full art" (his pick, 1 Dec 2026; reference mockup
 * share-video-a-fullart-cover.png): the cover art fills the whole
 * 1080x1920 frame, a dark gradient at the bottom, VERIEON wordmark
 * top-centre, "NOW PLAYING" in gold small caps, the big bold song
 * title, the artist line, a thin white progress bar, and a white
 * pill button "Play on Verieon". The video actually moves: the art
 * slow-zooms (1.00x -> 1.08x over the 15 seconds) and the progress
 * bar advances — a frozen frame is not a video.
 *
 * [drawShareVideoFrame] is pure Canvas drawing on a caller-supplied
 * canvas (a Bitmap canvas in tests, the encoder input surface at
 * runtime), so the layout is unit-testable without MediaCodec.
 */
object ShareVideoGenerator {

    const val WIDTH = 1080
    const val HEIGHT = 1920
    const val DURATION_SEC = 15
    const val FRAME_RATE = 30
    const val TOTAL_FRAMES = DURATION_SEC * FRAME_RATE // 450

    private const val MARGIN = 100f
    private const val BAR_Y = 1600f
    private const val BAR_HEIGHT = 8f
    private const val ROW_Y = 1700f // timestamp + pill row (baseline area)
    private const val PILL_HEIGHT = 92f
    private const val PILL_TOP = 1654f

    data class ShareVideoFonts(
        val wordmark: Typeface,
        val title: Typeface,
        val body: Typeface,
        val button: Typeface,
    )

    fun loadFonts(context: Context): ShareVideoFonts {
        fun font(resId: Int, fallback: Typeface): Typeface =
            runCatching {
                androidx.core.content.res.ResourcesCompat.getFont(context, resId)
            }.getOrNull() ?: fallback
        return ShareVideoFonts(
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

    /**
     * Draws ONE frame of the share video on [canvas] (1080x1920).
     * [progress] is 0..1 across the 15 seconds: it drives the slow
     * zoom (1.00x -> 1.08x), the progress-bar fill, and the
     * "0:07 / 0:15" timestamp. [art] is the song's cover; null draws
     * a plain dark background instead of failing.
     */
    fun drawShareVideoFrame(
        canvas: Canvas,
        art: Bitmap?,
        track: Track,
        fonts: ShareVideoFonts,
        progress: Float,
    ) {
        val p = progress.coerceIn(0f, 1f)
        val w = WIDTH.toFloat()
        val h = HEIGHT.toFloat()

        // --- Full-bleed cover art, slow zoom about the centre ---
        canvas.drawColor(Color.BLACK)
        if (art != null) {
            val zoom = 1f + 0.08f * p
            canvas.save()
            canvas.scale(zoom, zoom, w / 2f, h / 2f)
            val src = centreCropSrc(art)
            canvas.drawBitmap(art, src, RectF(0f, 0f, w, h), null)
            canvas.restore()
        }

        // --- Dark gradient over the bottom ~45% ---
        val gradient = LinearGradient(
            0f, 1000f, 0f, h,
            intArrayOf(Color.TRANSPARENT, Color.argb(222, 0, 0, 0)),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        val gradientPaint = Paint().apply { shader = gradient }
        canvas.drawRect(0f, 1000f, w, h, gradientPaint)

        // --- VERIEON wordmark, top-centre ---
        val wordmarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = fonts.wordmark
            textSize = 52f
            letterSpacing = 0.35f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("VERIEON", w / 2f, 112f, wordmarkPaint)

        // --- NOW PLAYING, gold small caps ---
        // Verieon brand gold (#ECD292, same as the website) — the
        // share video is skin-independent, so no skin token here.
        val nowPlayingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0xEC, 0xD2, 0x92)
            typeface = fonts.button
            textSize = 38f
            letterSpacing = 0.35f
            textAlign = Paint.Align.LEFT
        }
        canvas.drawText("NOW PLAYING", MARGIN, 1308f, nowPlayingPaint)

        // --- Big bold title (max 2 lines) + artist ---
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = fonts.title
            textSize = 84f
            textAlign = Paint.Align.LEFT
        }
        val titleLines = wrapText(track.title, w - MARGIN * 2f, 2) {
            titlePaint.measureText(it)
        }
        var y = 1408f
        for (line in titleLines) {
            canvas.drawText(line, MARGIN, y, titlePaint)
            y += 96f
        }
        val artistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(217, 255, 255, 255)
            typeface = fonts.body
            textSize = 48f
            textAlign = Paint.Align.LEFT
        }
        canvas.drawText(track.artist, MARGIN, y + 22f, artistPaint)

        // --- Thin white progress bar ---
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(64, 255, 255, 255)
        }
        val barRect = RectF(MARGIN, BAR_Y, w - MARGIN, BAR_Y + BAR_HEIGHT)
        canvas.drawRoundRect(barRect, BAR_HEIGHT / 2f, BAR_HEIGHT / 2f, trackPaint)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val fillWidth = (w - MARGIN * 2f) * p
        if (fillWidth > 0f) {
            canvas.drawRoundRect(
                RectF(MARGIN, BAR_Y, MARGIN + fillWidth, BAR_Y + BAR_HEIGHT),
                BAR_HEIGHT / 2f, BAR_HEIGHT / 2f, fillPaint,
            )
        }

        // --- "0:07 / 0:15" timestamp, left ---
        val elapsedSec = (p * DURATION_SEC).roundToInt()
        val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(204, 255, 255, 255)
            typeface = fonts.body
            textSize = 40f
            textAlign = Paint.Align.LEFT
        }
        canvas.drawText(
            "${formatTime(elapsedSec)} / ${formatTime(DURATION_SEC)}",
            MARGIN, ROW_Y + 46f, timePaint,
        )

        // --- White pill: play triangle + "Play on Verieon" ---
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = fonts.button
            textSize = 44f
            textAlign = Paint.Align.LEFT
        }
        val label = "Play on Verieon"
        val labelWidth = pillPaint.measureText(label)
        val triangleWidth = 34f
        val gap = 18f
        val padX = 48f
        val pillWidth = padX + triangleWidth + gap + labelWidth + padX
        val pillLeft = w - MARGIN - pillWidth
        val pillRect = RectF(pillLeft, PILL_TOP, pillLeft + pillWidth, PILL_TOP + PILL_HEIGHT)
        canvas.drawRoundRect(pillRect, PILL_HEIGHT / 2f, PILL_HEIGHT / 2f, fillPaint)
        val trianglePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0x0B, 0x0B, 0x0F)
            style = Paint.Style.FILL
        }
        val triCx = pillLeft + padX + triangleWidth / 2f
        val triCy = PILL_TOP + PILL_HEIGHT / 2f
        val tri = android.graphics.Path().apply {
            moveTo(triCx - 11f, triCy - 15f)
            lineTo(triCx - 11f, triCy + 15f)
            lineTo(triCx + 15f, triCy)
            close()
        }
        canvas.drawPath(tri, trianglePaint)
        pillPaint.color = Color.rgb(0x0B, 0x0B, 0x0F)
        canvas.drawText(
            label,
            pillLeft + padX + triangleWidth + gap,
            PILL_TOP + PILL_HEIGHT / 2f + 15f,
            pillPaint,
        )
    }

    /** Centre-crop source rect of [bitmap] for a 9:16 destination. */
    fun centreCropSrc(bitmap: Bitmap): Rect {
        val targetRatio = WIDTH.toFloat() / HEIGHT.toFloat()
        val srcRatio = bitmap.width.toFloat() / bitmap.height.toFloat()
        return if (srcRatio > targetRatio) {
            val cropWidth = (bitmap.height * targetRatio).roundToInt()
            val x = (bitmap.width - cropWidth) / 2
            Rect(x, 0, x + cropWidth, bitmap.height)
        } else {
            val cropHeight = (bitmap.width / targetRatio).roundToInt()
            val y = (bitmap.height - cropHeight) / 2
            Rect(0, y, bitmap.width, y + cropHeight)
        }
    }

    /** "0:07" — seconds formatted m:ss. */
    fun formatTime(totalSeconds: Int): String {
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return "$minutes:${seconds.toString().padStart(2, '0')}"
    }

    /**
     * Greedy word wrap: packs as many words per line as fit, splits a
     * single over-long word across lines, appends "..." when the text
     * still overflows [maxLines]. Pure — unit-tested.
     */
    fun wrapText(
        text: String,
        maxWidth: Float,
        maxLines: Int,
        measure: (String) -> Float,
    ): List<String> {
        if (text.isEmpty() || maxLines <= 0) return emptyList()
        val words = text.split(" ").filter { it.isNotEmpty() }
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        fun flush() {
            if (current.isNotEmpty()) {
                lines.add(current.toString())
                current = StringBuilder()
            }
        }
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (measure(candidate) <= maxWidth) {
                current = StringBuilder(candidate)
                continue
            }
            if (current.isNotEmpty()) flush()
            var rest = word
            while (measure(rest) > maxWidth && lines.size < maxLines) {
                var cut = rest.length
                while (cut > 1 && measure(rest.substring(0, cut)) > maxWidth) cut--
                lines.add(rest.substring(0, cut))
                rest = rest.substring(cut)
                if (lines.size >= maxLines) break
            }
            if (lines.size >= maxLines) {
                if (rest.isNotEmpty() && lines.isNotEmpty()) {
                    val last = lines.last()
                    lines[lines.lastIndex] = last.dropLast(1) + "..."
                }
                return lines.take(maxLines)
            }
            current = StringBuilder(rest)
        }
        flush()
        if (lines.size > maxLines) {
            val kept = lines.take(maxLines).toMutableList()
            kept[kept.lastIndex] = kept.last().dropLast(1) + "..."
            return kept
        }
        return lines
    }

    /** Loads the track's artwork as a software bitmap (never a hardware one — Canvas cannot draw those). */
    suspend fun loadArtwork(context: Context, track: Track): Bitmap? {
        val url = ArtworkUrls.highResArtworkUrl(track.thumbnailUrl, track.videoId) ?: return null
        val request = ImageRequest.Builder(context)
            .data(url)
            .allowHardware(false)
            .build()
        val result = ImageLoader(context).execute(request)
        val drawable = (result as? SuccessResult)?.drawable ?: return null
        val bitmap = createBitmap(drawable.intrinsicWidth, drawable.intrinsicHeight)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    /** The share video file: cache/share-videos/<videoId>.mp4 (videoId is YouTube-safe). */
    fun shareVideoFile(context: Context, videoId: String): File =
        File(context.cacheDir, "share-videos/$videoId.mp4").apply {
            parentFile?.mkdirs()
        }

    /** FileProvider URI for a generated share video (authority must match the manifest provider). */
    fun shareVideoUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

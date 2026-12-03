package com.mozammil.verieon.ui.stats

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.domain.ai.ListeningStats
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.plural
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.time.format.DateTimeFormatter
import java.util.Locale

/** How long each Wrapped story card stays up before auto-advancing. */
private const val CARD_MS = 5_000L

/** Shared story image size — the 1080×1920 story format. */
private const val SHARE_WIDTH = 1080
private const val SHARE_HEIGHT = 1920

/** Wrapped 2025 design (Dec 2026): ONE purple→blue gradient on every
 *  card — 158deg, #8B2FF7 → #4A2FD6 → #1E1B6E → #12124A — with lime
 *  #C8F542 accents, white ✦ sparkles, huge 900-weight type and tilted
 *  lime sticker pills. No Spotify logo, wordmark or name anywhere —
 *  the look only, with Verieon's own name and footer. */
private val WRAPPED_LIME = Color(0xFFC8F542)
private val WRAPPED_STICKER_TEXT = Color(0xFF1A1033)

private val WRAPPED_GRADIENT_STOPS = arrayOf(
    0f to Color(0xFF8B2FF7),
    0.42f to Color(0xFF4A2FD6),
    0.78f to Color(0xFF1E1B6E),
    1f to Color(0xFF12124A),
)

/** One sparkle: position as a fraction of the card, radius in dp. */
private data class WrappedStar(
    val x: Float,
    val y: Float,
    val radiusDp: Float,
    val alpha: Float,
)

private val WRAPPED_STARS = listOf(
    WrappedStar(0.074f, 0.094f, 9f, 0.9f),
    WrappedStar(0.898f, 0.219f, 6f, 0.7f),
    WrappedStar(0.056f, 0.469f, 5f, 0.6f),
    WrappedStar(0.935f, 0.677f, 9f, 0.8f),
    WrappedStar(0.111f, 0.833f, 7f, 0.5f),
)

/** Which sparkles show on each card (index 0..6) — mirrors the
 *  reference mockups. */
private val STARS_PER_CARD = listOf(
    listOf(0, 1, 2, 3, 4),
    listOf(0, 1, 3),
    listOf(1, 2, 3),
    listOf(4),
    listOf(1, 3),
    listOf(0, 2, 4),
    listOf(0, 1, 2, 3, 4),
)

/** "18,432" — comma-grouped, US locale, deterministic. */
private fun comma(value: Long): String = String.format(Locale.US, "%,d", value)

/** The track whose art stands in for [artistName] — the artist's own
 *  top track from the Wrapped top-5, matched loosely either way. */
private fun artistArtTrack(stats: ListeningStats.WrappedStats, artistName: String) =
    stats.topTracks.firstOrNull { ranked ->
        ranked.track.artist.equals(artistName, ignoreCase = true) ||
            ranked.track.artist.contains(artistName, ignoreCase = true) ||
            artistName.contains(ranked.track.artist, ignoreCase = true)
    }?.track

/** Tilted lime sticker pill — the Wrapped 2025 signature label. */
@Composable
private fun WrappedSticker(text: String) {
    Box(
        modifier = Modifier
            .rotate(-3f)
            .background(WRAPPED_LIME, RoundedCornerShape(999.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = WRAPPED_STICKER_TEXT,
            fontSize = 14.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
        )
    }
}

/** A 4-point sparkle (concave diamond, curved sides), drawn on a
 *  Canvas — never a ✦ text glyph, so it cannot tofu on any font. */
private fun DrawScope.drawSparkle(center: Offset, radius: Float, color: Color) {
    val r = radius
    val path = Path().apply {
        moveTo(center.x, center.y - r)
        quadraticTo(center.x, center.y, center.x + r, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + r)
        quadraticTo(center.x, center.y, center.x - r, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - r)
        close()
    }
    drawPath(path, color)
}

private const val CARD_COUNT = 7
private const val LAST_INDEX = CARD_COUNT - 1

/**
 * Verieon Wrapped as a Spotify-style story player (Echo REA §9.16,
 * item 340) — full-screen animated cards, one at a time, with
 * Instagram-style progress segments, tap left/right to move,
 * ~5s auto-advance, and a Share button on every card that renders
 * the current card to a 1080×1920 PNG and opens the share sheet
 * (Instagram Story first when Instagram is installed).
 *
 * All numbers come from the local play log via [ListeningStats] —
 * no genres, moods or numbers are invented. Below
 * [ListeningStats.WRAPPED_MIN_PLAYS] plays the screen says so
 * plainly with the real count — a recap is never invented from
 * thin history.
 */
@Composable
fun WrappedScreen(
    playerManager: PlayerManager,
    onBack: () -> Unit = {},
    viewModel: ListeningStatsViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val loading by viewModel.loading.collectAsState()
    val wrapped by viewModel.wrapped.collectAsState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(color = Color.White)
            return@Box
        }

        val stats = wrapped
        if (stats == null) {
            WrappedPlainState(
                title = "No listening yet",
                message = "Play some songs and your year in sound will build up here.",
                onBack = onBack,
            )
            return@Box
        }

        if (!stats.enoughData) {
            WrappedPlainState(
                title = "Your ${stats.year} Wrapped is still forming",
                message = "Only ${stats.totalPlays} ${plural(stats.totalPlays, "play")} " +
                    "so far this year — Wrapped needs at least " +
                    "${ListeningStats.WRAPPED_MIN_PLAYS} plays before it " +
                    "can tell your story. Keep listening.",
                onBack = onBack,
            )
            return@Box
        }

        WrappedStoryPlayer(stats = stats, playerManager = playerManager, onBack = onBack)
    }
}

/** Loading / empty states stay plain full-screen — never a fake story.
 *  Explicit white text: the story screen is black in both themes, so
 *  theme-coloured helpers (EmptyState) would go unreadable in light mode. */
@Composable
private fun WrappedPlainState(title: String, message: String, onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Back",
                    tint = Color.White,
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.MusicNote,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.padding(bottom = 12.dp),
            )
            Text(
                text = title,
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = message,
                color = Color.White.copy(alpha = 0.75f),
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun WrappedStoryPlayer(
    stats: ListeningStats.WrappedStats,
    playerManager: PlayerManager,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var currentIndex by remember { mutableIntStateOf(0) }
    var sharing by remember { mutableStateOf(false) }

    // The auto-advance timer pauses whenever the app is not in the
    // foreground — that includes while the share sheet is open.
    var resumed by remember { mutableStateOf(true) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    resumed = true
                    sharing = false
                }
                Lifecycle.Event.ON_PAUSE -> resumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val paused = !resumed

    val progress = remember { Animatable(0f) }
    LaunchedEffect(currentIndex) { progress.snapTo(0f) }
    LaunchedEffect(currentIndex, paused) {
        if (paused) {
            progress.stop()
            return@LaunchedEffect
        }
        val remainingMs = ((1f - progress.value) * CARD_MS).toInt().coerceAtLeast(0)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = remainingMs, easing = LinearEasing),
        )
        // The end card fills its segment and stays — no auto-advance past it.
        if (currentIndex < LAST_INDEX) currentIndex++
    }

    // Wrapped 2025: one gradient for every card, so there is no
    // per-card crossfade — and no drifting orbs (the sparkles are
    // static, drawn on the background Canvas below).
    // (The old per-card gradients + infinite orb drift were removed
    // with the restyle; the captureRequested crash fix below is
    // untouched.)

    // Capture layer: only the card itself is recorded — the progress
    // segments, buttons and share CTA stay out of the shared image.
    val captureLayer = rememberGraphicsLayer()

    // Crash fix (Dec 2026): the layer used to be recorded on EVERY
    // draw — with the infinite orb drift + progress animation running,
    // that meant a full-screen offscreen render every frame, which
    // killed the app as soon as Wrapped opened. Now it records only
    // while a share is actually in flight (see shareCurrentCard).
    var captureRequested by remember { mutableStateOf(false) }

    fun goTo(index: Int) {
        currentIndex = index.coerceIn(0, LAST_INDEX)
    }

    fun shareCurrentCard() {
        if (sharing) return
        sharing = true
        scope.launch {
            // Record one draw into the capture layer, then read it
            // back. Two frame waits: the first lets the flag's
            // recomposition land, the second guarantees the recorded
            // draw has completed before toImageBitmap() reads it.
            // The flag clears in `finally`, even on early return.
            captureRequested = true
            try {
                withFrameNanos { }
                withFrameNanos { }
                val file = withContext(Dispatchers.IO) {
                    runCatching {
                        val captured = captureLayer.toImageBitmap().asAndroidBitmap()
                        val scaled = centerCropToStory(captured)
                        val dir = File(context.cacheDir, "wrapped").apply { mkdirs() }
                        val out = File(dir, "wrapped-card-${currentIndex + 1}.png")
                        FileOutputStream(out).use { stream ->
                            scaled.compress(Bitmap.CompressFormat.PNG, 100, stream)
                        }
                        out
                    }.getOrNull()
                }
                if (file == null) {
                    sharing = false
                    return@launch
                }
                val uri = runCatching {
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file,
                    )
                }.getOrNull()
                if (uri == null) {
                    sharing = false
                    return@launch
                }
                val instagramIntent = Intent("com.instagram.share.ADD_TO_STORY").apply {
                    setDataAndType(uri, "image/png")
                    putExtra("source_application", context.packageName)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    context.startActivity(instagramIntent)
                } catch (_: ActivityNotFoundException) {
                    val chooser = Intent.createChooser(
                        Intent(Intent.ACTION_SEND).apply {
                            type = "image/png"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        },
                        "Share your Wrapped",
                    )
                    runCatching { context.startActivity(chooser) }
                        .onFailure { sharing = false }
                }
                // `sharing` clears on ON_RESUME; if the sheet never opened
                // (no app handled it), the timer restarts on next resume.
            } finally {
                captureRequested = false
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // ---- Captured card: gradient + content.
        // The card is recorded into `captureLayer` ONLY while a
        // share is in flight (captureRequested — see the crash fix
        // above). Ordinary draws just draw to screen, so opening
        // Wrapped costs no offscreen render at all. `record` /
        // `toImageBitmap` / `rememberGraphicsLayer` are the Compose
        // 1.7 APIs that resolve; drawLayer / the
        // Modifier.graphicsLayer(layer) overload do not — both were
        // added later. The card itself is drawn to screen with
        // drawContent(), so the layer holds a copy Share can read
        // back with toImageBitmap(). The progress segments, buttons
        // and share CTA live in the overlay below and are never
        // part of the shared image. ----
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(currentIndex) {
                    detectTapGestures(
                        onTap = { offset ->
                            if (offset.x < size.width * 0.3f) {
                                if (currentIndex > 0) goTo(currentIndex - 1)
                            } else {
                                if (currentIndex < LAST_INDEX) goTo(currentIndex + 1)
                            }
                        },
                    )
                }
                .drawWithContent {
                    if (captureRequested) {
                        captureLayer.record { this@drawWithContent.drawContent() }
                    }
                    drawContent()
                },
        ) {
            // Wrapped 2025 background: one diagonal purple→blue
            // gradient + white sparkles (Canvas-drawn, never a text
            // glyph). 158deg in CSS runs mostly top→bottom, slightly
            // right — start top, end bottom, offset a little right.
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                // BoxWithConstraintsScope is not a Density receiver
                // here — convert through LocalDensity explicitly.
                val density = LocalDensity.current
                val wPx = with(density) { maxWidth.toPx() }
                val hPx = with(density) { maxHeight.toPx() }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colorStops = WRAPPED_GRADIENT_STOPS,
                                start = Offset(wPx * 0.35f, 0f),
                                end = Offset(wPx * 0.65f, hPx),
                            ),
                        ),
                )
                Canvas(modifier = Modifier.fillMaxSize()) {
                    STARS_PER_CARD[currentIndex].forEach { i ->
                        val star = WRAPPED_STARS[i]
                        drawSparkle(
                            center = Offset(size.width * star.x, size.height * star.y),
                            radius = star.radiusDp.dp.toPx(),
                            color = Color.White.copy(alpha = star.alpha),
                        )
                    }
                }
            }
            // Vertical edge text on the top-artist card only:
            // "2026 WRAPPED • 1ST TOP ARTIST", reading bottom→top
            // along the right edge. rotate(-90°) on a fixed-width
            // Text inside a narrow box — no negative padding, and
            // the text is shorter than the box, so it never clips.
            if (currentIndex == 2) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Box(
                        modifier = Modifier.size(width = 26.dp, height = 460.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${stats.year} WRAPPED  •  1ST TOP ARTIST",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 2.sp,
                            maxLines = 1,
                            modifier = Modifier
                                .width(460.dp)
                                .rotate(-90f),
                        )
                    }
                }
            }
            when (currentIndex) {
                0 -> WrappedIntroCard(year = stats.year)
                1 -> WrappedMinutesCard(stats = stats)
                2 -> WrappedTopArtistCard(stats = stats)
                3 -> WrappedTopSongsCard(
                    stats = stats,
                    onPlay = { index ->
                        playerManager.playQueue(stats.topTracks.take(5).map { it.track }, index)
                    },
                )
                4 -> WrappedTopArtistsCard(stats = stats)
                5 -> WrappedDayCard(stats = stats)
                else -> WrappedEndCard(year = stats.year)
            }
            Text(
                text = "VERIEON",
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 3.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 18.dp),
            )
        }

        // ---- Overlay (never captured): progress, top bar, end CTA ----
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            WrappedProgressSegments(currentIndex = currentIndex, progress = progress)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "VERIEON WRAPPED",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                )
                IconButton(onClick = { shareCurrentCard() }) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = "Share this card",
                        tint = Color.White,
                    )
                }
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close Wrapped",
                        tint = Color.White,
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            if (currentIndex == LAST_INDEX) {
                Button(
                    onClick = { shareCurrentCard() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color.Black,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                ) {
                    Text(
                        text = "Share your Wrapped",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

/** Progress segments, isolated in their own scope so the 5s fill
 *  animation recomposes only this row, not the whole player. */
@Composable
private fun WrappedProgressSegments(
    currentIndex: Int,
    progress: Animatable<Float, AnimationVector1D>,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        repeat(CARD_COUNT) { i ->
            val fill = when {
                i < currentIndex -> 1f
                i == currentIndex -> progress.value
                else -> 0f
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.35f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fill)
                        .background(Color.White),
                )
            }
        }
    }
}

/** Centre-crop [src] to the 1080×1920 story frame. */
private fun centerCropToStory(src: Bitmap): Bitmap {
    val scale = maxOf(
        SHARE_WIDTH / src.width.toFloat(),
        SHARE_HEIGHT / src.height.toFloat(),
    )
    val scaledW = (src.width * scale).toInt().coerceAtLeast(SHARE_WIDTH)
    val scaledH = (src.height * scale).toInt().coerceAtLeast(SHARE_HEIGHT)
    val scaled = Bitmap.createScaledBitmap(src, scaledW, scaledH, true)
    val x = (scaledW - SHARE_WIDTH) / 2
    val y = (scaledH - SHARE_HEIGHT) / 2
    val cropped = Bitmap.createBitmap(scaled, x, y, SHARE_WIDTH, SHARE_HEIGHT)
    if (scaled != src) scaled.recycle()
    return cropped
}

/** Card 1 — intro. Wrapped 2025: lime "VERIEON PRESENTS" label,
 *  huge white YOUR / year, lime WRAPPED, tilted sticker, subline. */
@Composable
private fun WrappedIntroCard(year: Int) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Top,
    ) {
        Spacer(modifier = Modifier.height(84.dp))
        Text(
            text = "VERIEON PRESENTS",
            color = WRAPPED_LIME,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 2.sp,
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "YOUR",
            color = Color.White,
            fontSize = 64.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 62.sp,
        )
        Text(
            text = "$year",
            color = Color.White,
            fontSize = 64.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 62.sp,
        )
        Text(
            text = "WRAPPED",
            color = WRAPPED_LIME,
            fontSize = 64.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 62.sp,
        )
        Spacer(modifier = Modifier.height(22.dp))
        WrappedSticker("it's here")
        Spacer(modifier = Modifier.height(26.dp))
        Text(
            text = "Your year in music,\nall wrapped up.",
            color = Color.White.copy(alpha = 0.95f),
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 26.sp,
        )
    }
}

/** Card 2 — minutes listened: one huge lime number, then the hours /
 *  days line and a sticker. All values are the real WrappedStats —
 *  the number is the raw minute count, comma-grouped. */
@Composable
private fun WrappedMinutesCard(stats: ListeningStats.WrappedStats) {
    val hours = (stats.minutesListened / 60).toInt()
    val days = (stats.minutesListened / 1440).toInt()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Top,
    ) {
        Spacer(modifier = Modifier.height(100.dp))
        Text(
            text = "MINUTES LISTENED",
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 2.sp,
        )
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = comma(stats.minutesListened),
            color = WRAPPED_LIME,
            // Six digits at 84sp just fits a 360dp screen; seven+
            // digits step down so the number never clips.
            fontSize = if (stats.minutesListened >= 100_000) 64.sp else 84.sp,
            fontWeight = FontWeight.Black,
            lineHeight = 84.sp,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "That's $hours ${plural(hours, "hour")}.",
            color = Color.White,
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 30.sp,
        )
        Text(
            text = "$days ${plural(days, "day")} of non-stop music.",
            color = Color.White,
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 30.sp,
        )
        Spacer(modifier = Modifier.height(22.dp))
        WrappedSticker("press play")
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "${stats.totalPlays} ${plural(stats.totalPlays, "play")} · " +
                "${stats.distinctSongs} different ${plural(stats.distinctSongs, "song")}",
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 15.sp,
        )
    }
}

/** Card 3 — top artist #1: circular portrait with a lime ring, huge
 *  centred name, plays as a sticker. The vertical edge text lives in
 *  the player (only on this card). */
@Composable
private fun WrappedTopArtistCard(stats: ListeningStats.WrappedStats) {
    val top = stats.topArtists.firstOrNull()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "YOUR TOP ARTIST",
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 2.sp,
        )
        Spacer(modifier = Modifier.height(24.dp))
        if (top != null) {
            val artTrack = artistArtTrack(stats, top.name)
            Box(
                modifier = Modifier
                    .size(208.dp)
                    .border(4.dp, WRAPPED_LIME, CircleShape)
                    .padding(4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Artwork(
                    url = artTrack?.thumbnailUrl,
                    videoId = artTrack?.videoId,
                    sizePx = ArtworkUrls.HERO_SIZE,
                    cornerRadiusDp = 200.dp,
                    modifier = Modifier.size(200.dp),
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = top.name,
                color = Color.White,
                fontSize = 40.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 42.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(14.dp))
            WrappedSticker("${top.plays} ${plural(top.plays, "play")}")
        }
    }
}

/** Card 4 — top 5 songs countdown; tap one to play it. Wrapped 2025:
 *  lime rank numbers, #1 bigger in every way (rank, art, title). */
@Composable
private fun WrappedTopSongsCard(
    stats: ListeningStats.WrappedStats,
    onPlay: (Int) -> Unit,
) {
    val tracks = stats.topTracks.take(5)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Top,
    ) {
        Spacer(modifier = Modifier.height(76.dp))
        Text(
            text = "YOUR TOP SONGS",
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 2.sp,
        )
        Text(
            text = "Tap one to play it",
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 14.sp,
        )
        Spacer(modifier = Modifier.height(16.dp))
        tracks.forEachIndexed { index, ranked ->
            val first = index == 0
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPlay(index) }
                    .padding(vertical = if (first) 10.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${index + 1}",
                    color = WRAPPED_LIME,
                    fontSize = if (first) 30.sp else 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.width(36.dp),
                )
                Artwork(
                    url = ranked.track.thumbnailUrl,
                    videoId = ranked.track.videoId,
                    sizePx = if (first) ArtworkUrls.HERO_SIZE else ArtworkUrls.ROW_SIZE,
                    cornerRadiusDp = 10.dp,
                    modifier = Modifier.size(if (first) 76.dp else 52.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = ranked.track.title,
                        color = Color.White,
                        fontSize = if (first) 21.sp else 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${ranked.plays} ${plural(ranked.plays, "play")}",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 13.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Card 5 — top 5 artists: white rank numbers, circular art with a
 *  lime ring, name + plays. */
@Composable
private fun WrappedTopArtistsCard(stats: ListeningStats.WrappedStats) {
    val artists = stats.topArtists.take(5)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Top,
    ) {
        Spacer(modifier = Modifier.height(76.dp))
        Text(
            text = "YOUR TOP ARTISTS",
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 2.sp,
        )
        Spacer(modifier = Modifier.height(18.dp))
        artists.forEachIndexed { index, (name, plays) ->
            val artTrack = artistArtTrack(stats, name)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${index + 1}",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.width(32.dp),
                )
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .border(2.dp, WRAPPED_LIME, CircleShape)
                        .padding(2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Artwork(
                        url = artTrack?.thumbnailUrl,
                        videoId = artTrack?.videoId,
                        sizePx = ArtworkUrls.ROW_SIZE,
                        cornerRadiusDp = 100.dp,
                        modifier = Modifier.size(50.dp),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = name,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "$plays ${plural(plays, "play")}",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 13.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Card 6 — biggest day + longest streak (+ first listen). Wrapped
 *  2025: huge date, lime plays line, divider, streak, sticker. */
@Composable
private fun WrappedDayCard(stats: ListeningStats.WrappedStats) {
    // English always — the device locale must never turn the date
    // into another language on a shared Wrapped image.
    val dayFormat = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)
    val shortFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Top,
    ) {
        Spacer(modifier = Modifier.height(92.dp))
        Text(
            text = "YOUR BIGGEST DAY",
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 2.sp,
        )
        Spacer(modifier = Modifier.height(16.dp))
        stats.topDay?.let { (day, plays) ->
            Text(
                text = day.format(dayFormat),
                color = Color.White,
                fontSize = 44.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 46.sp,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "$plays ${plural(plays, "play")} in one day",
                color = WRAPPED_LIME,
                fontSize = 32.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 34.sp,
            )
        }
        Spacer(modifier = Modifier.height(28.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.White.copy(alpha = 0.35f)),
        )
        if (stats.streakDays > 0) {
            Spacer(modifier = Modifier.height(28.dp))
            Text(
                text = "${stats.streakDays}-day streak",
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }
        stats.firstListenDay?.let { day ->
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "First listen · ${day.format(shortFormat)}",
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 15.sp,
            )
        }
        Spacer(modifier = Modifier.height(28.dp))
        WrappedSticker("your ears did overtime")
    }
}

/** Card 7 — end card: centred THANKS / FOR / LISTENING (lime),
 *  "Your {year} Wrapped", sticker. */
@Composable
private fun WrappedEndCard(year: Int) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Top,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.height(140.dp))
        Text(
            text = "THANKS",
            color = Color.White,
            fontSize = 50.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 52.sp,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "FOR",
            color = Color.White,
            fontSize = 50.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 52.sp,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "LISTENING",
            color = WRAPPED_LIME,
            fontSize = 50.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 52.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "Your $year Wrapped",
            color = Color.White.copy(alpha = 0.95f),
            fontSize = 17.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(26.dp))
        WrappedSticker("see you in ${year + 1}")
    }
}

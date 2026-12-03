package com.mozammil.verieon.ui.stats

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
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

/** How long each Wrapped story card stays up before auto-advancing. */
private const val CARD_MS = 5_000L

/** Shared story image size — the 1080×1920 story format. */
private const val SHARE_WIDTH = 1080
private const val SHARE_HEIGHT = 1920

private data class CardGradient(val top: Color, val bottom: Color)

/** Bold Spotify-style gradient per card (top → bottom). */
private val CARD_GRADIENTS = listOf(
    CardGradient(Color(0xFF7B2FBE), Color(0xFFE94057)), // 0 intro — purple → pink
    CardGradient(Color(0xFF1DB954), Color(0xFF0B3D2E)), // 1 minutes — green → deep green
    CardGradient(Color(0xFFFF4E8D), Color(0xFF8A1E3C)), // 2 top artist — pink → deep rose
    CardGradient(Color(0xFF2D7DFF), Color(0xFF0B2A5B)), // 3 top songs — blue → deep navy
    CardGradient(Color(0xFFFF8A3D), Color(0xFF7A1E00)), // 4 top artists — orange → deep rust
    CardGradient(Color(0xFF6A5CFF), Color(0xFF1E2A78)), // 5 day + streak — violet → deep blue
    CardGradient(Color(0xFF00B09B), Color(0xFF0B3D2E)), // 6 end — teal → deep green
)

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

    // Animated per-card gradient: colours crossfade on every card change.
    val gradient = CARD_GRADIENTS[currentIndex]
    val topColor by animateColorAsState(
        targetValue = gradient.top,
        animationSpec = tween(700),
        label = "wrappedTop",
    )
    val bottomColor by animateColorAsState(
        targetValue = gradient.bottom,
        animationSpec = tween(700),
        label = "wrappedBottom",
    )

    // Slow-drifting glow orbs over the gradient.
    val drift = rememberInfiniteTransition(label = "wrappedDrift")
    val orbX by drift.animateFloat(
        initialValue = -40f,
        targetValue = 40f,
        animationSpec = infiniteRepeatable(
            animation = tween(6000),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "wrappedOrbX",
    )
    val orbY by drift.animateFloat(
        initialValue = 0f,
        targetValue = -60f,
        animationSpec = infiniteRepeatable(
            animation = tween(8000),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "wrappedOrbY",
    )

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
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(listOf(topColor, bottomColor))),
            )
            // Glow orbs: offset (not padding) — padding must be
            // non-negative and threw on open. Offset accepts
            // negative Dp, so the orbs keep their intended
            // partially-off-screen positions while drifting.
            // Top orb: end padding -60+orbX meant the orb's right
            // edge sat 60-orbX dp PAST the right edge, so the
            // offset x is +(60-orbX), not -60+orbX.
            Box(
                modifier = Modifier
                    .size(320.dp)
                    .align(Alignment.TopEnd)
                    .offset(x = 60.dp - orbX.dp, y = 90.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                listOf(Color.White.copy(alpha = 0.28f), Color.Transparent),
                            ),
                        ),
                )
            }
            Box(
                modifier = Modifier
                    .size(280.dp)
                    .align(Alignment.BottomStart)
                    .offset(x = (-50).dp + orbY.dp, y = (-140).dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                            ),
                        ),
                )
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
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 4.sp,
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

/** Card 1 — intro. */
@Composable
private fun WrappedIntroCard(year: Int) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start,
    ) {
        Text(
            text = "Your $year",
            color = Color.White,
            fontSize = 56.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 60.sp,
        )
        Text(
            text = "Wrapped",
            color = Color.White,
            fontSize = 56.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 60.sp,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Your year in sound.",
            color = Color.White.copy(alpha = 0.9f),
            fontSize = 22.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

/** Card 2 — minutes listened, the headline number. */
@Composable
private fun WrappedMinutesCard(stats: ListeningStats.WrappedStats) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "You listened for",
            color = Color.White.copy(alpha = 0.9f),
            fontSize = 22.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = formatMinutes(stats.minutesListened),
            color = Color.White,
            fontSize = 72.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 76.sp,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "this year.",
            color = Color.White.copy(alpha = 0.9f),
            fontSize = 22.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "${stats.totalPlays} ${plural(stats.totalPlays, "play")} · " +
                "${stats.distinctSongs} different ${plural(stats.distinctSongs, "song")}",
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 17.sp,
        )
    }
}

/** Card 3 — top artist #1, big, with artwork. */
@Composable
private fun WrappedTopArtistCard(stats: ListeningStats.WrappedStats) {
    val top = stats.topArtists.firstOrNull()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Your top artist",
            color = Color.White.copy(alpha = 0.9f),
            fontSize = 22.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(modifier = Modifier.height(24.dp))
        if (top != null) {
            val artTrack = stats.topTracks.firstOrNull { ranked ->
                ranked.track.artist.equals(top.name, ignoreCase = true) ||
                    ranked.track.artist.contains(top.name, ignoreCase = true) ||
                    top.name.contains(ranked.track.artist, ignoreCase = true)
            }?.track
            Artwork(
                url = artTrack?.thumbnailUrl,
                videoId = artTrack?.videoId,
                sizePx = ArtworkUrls.HERO_SIZE,
                cornerRadiusDp = 140.dp,
                modifier = Modifier.size(260.dp),
            )
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = top.name,
                color = Color.White,
                fontSize = 40.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 44.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "${top.plays} ${plural(top.plays, "play")}",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 18.sp,
            )
        }
    }
}

/** Card 4 — top 5 songs countdown; tap one to play it. */
@Composable
private fun WrappedTopSongsCard(
    stats: ListeningStats.WrappedStats,
    onPlay: (Int) -> Unit,
) {
    val tracks = stats.topTracks.take(5)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "Your top songs",
            color = Color.White,
            fontSize = 34.sp,
            fontWeight = FontWeight.ExtraBold,
        )
        Text(
            text = "Tap one to play it",
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 16.sp,
        )
        Spacer(modifier = Modifier.height(20.dp))
        tracks.forEachIndexed { index, ranked ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPlay(index) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${index + 1}",
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.width(36.dp),
                )
                Artwork(
                    url = ranked.track.thumbnailUrl,
                    videoId = ranked.track.videoId,
                    sizePx = ArtworkUrls.ROW_SIZE,
                    cornerRadiusDp = 8.dp,
                    modifier = Modifier.size(56.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = ranked.track.title,
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = ranked.track.artist,
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = plural(ranked.plays, "play"),
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 14.sp,
                )
            }
        }
    }
}

/** Card 5 — top 5 artists. */
@Composable
private fun WrappedTopArtistsCard(stats: ListeningStats.WrappedStats) {
    val artists = stats.topArtists.take(5)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "Your top artists",
            color = Color.White,
            fontSize = 34.sp,
            fontWeight = FontWeight.ExtraBold,
        )
        Spacer(modifier = Modifier.height(20.dp))
        artists.forEachIndexed { index, (name, plays) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${index + 1}",
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.width(36.dp),
                )
                Text(
                    text = name,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = plural(plays, "play"),
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 15.sp,
                )
            }
        }
    }
}

/** Card 6 — biggest day + longest streak (+ first listen). */
@Composable
private fun WrappedDayCard(stats: ListeningStats.WrappedStats) {
    val dateFormat = DateTimeFormatter.ofPattern("d MMM yyyy")
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "Your biggest day",
            color = Color.White.copy(alpha = 0.9f),
            fontSize = 22.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(modifier = Modifier.height(8.dp))
        stats.topDay?.let { (day, plays) ->
            Text(
                text = day.format(dateFormat),
                color = Color.White,
                fontSize = 44.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 48.sp,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "$plays ${plural(plays, "play")} in one day.",
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 20.sp,
            )
        }
        if (stats.streakDays > 0) {
            Spacer(modifier = Modifier.height(32.dp))
            Text(
                text = "${stats.streakDays}",
                color = Color.White,
                fontSize = 64.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 68.sp,
            )
            Text(
                text = "${plural(stats.streakDays, "day")} in a row — your longest streak.",
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 20.sp,
            )
        }
        stats.firstListenDay?.let { day ->
            Spacer(modifier = Modifier.height(32.dp))
            Text(
                text = "First listen of the year: ${day.format(dateFormat)}.",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 17.sp,
            )
        }
    }
}

/** Card 7 — end card. */
@Composable
private fun WrappedEndCard(year: Int) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Thanks for",
            color = Color.White,
            fontSize = 48.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 52.sp,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "listening.",
            color = Color.White,
            fontSize = 48.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 52.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Your $year in sound — only on Verieon.",
            color = Color.White.copy(alpha = 0.9f),
            fontSize = 19.sp,
            textAlign = TextAlign.Center,
        )
    }
}

package com.mozammil.octave.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.mozammil.octave.data.innertube.ArtworkUrls
import com.mozammil.octave.data.innertube.displayLabel
import com.mozammil.octave.model.AudioQuality

/** Format milliseconds as m:ss. */
/**
 * Full-screen now-playing screen.
 *
 * Layout fix (Slice 2.1b — the v3 phone verdict: NO transport
 * controls were visible). Root cause: the old screen was a plain
 * `Column` with a fixed 320 dp artwork, fixed spacers, title, like
 * row, seek bar, transport row and an unbounded `LazyColumn` queue
 * — no weights, no scroll. The total height exceeded the viewport,
 * so the transport row was pushed off-screen (the screenshot shows
 * the seek bar at ~65% height, then a black gap, with the queue
 * peeking at the very bottom). The buttons existed; they did not
 * render.
 *
 * The fix: a [BoxWithConstraints] sizes the artwork from the space
 * actually available (at most 40% of the height, 340 dp), and the
 * artwork sits in a `weight(1f)` box that absorbs all slack — so
 * the seek bar, transport row, action row and quality caption are
 * always laid out on one screen, nothing below the fold.
 *
 * Richness (§11): controls and the play button are recoloured from
 * the album art, with an ambient radial glow behind the artwork.
 * Shuffle + repeat are new in 2.1b (wired at the PlayerManager
 * queue level). Queue opens as a bottom sheet with the real Up next
 * list. Lyrics open the Lyrics tab (Slice 2.4). Timer / EQ open the
 * real Slice 2.5 sheets (sleep timer + alarm, full equalizer).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    viewModel: PlayerViewModel = hiltViewModel(),
    onBack: () -> Unit,
) {
    val currentTrack by viewModel.currentTrack.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val positionMs by viewModel.positionMs.collectAsState()
    val durationMs by viewModel.durationMs.collectAsState()
    val queue by viewModel.queue.collectAsState()
    val currentIndex by viewModel.currentIndex.collectAsState()
    val error by viewModel.error.collectAsState()
    val isLiked by viewModel.isLiked.collectAsState()
    val audioQuality by viewModel.audioQuality.collectAsState()
    val shuffleEnabled by viewModel.shuffleEnabled.collectAsState()
    val repeatMode by viewModel.repeatMode.collectAsState()
    val currentStream by viewModel.currentStream.collectAsState()
    val ambientMode by viewModel.ambientMode.collectAsState()
    val showCodec by viewModel.showCodec.collectAsState()
    val liquidGlass by viewModel.liquidGlass.collectAsState()
    val glassIntensity by viewModel.liquidGlassIntensity.collectAsState()
    val tintFromArtwork by viewModel.liquidGlassTintFromArtwork.collectAsState()
    // Slice 2.5: A-B loop points + playback speed (badge when ≠ 1×).
    val abLoop by viewModel.abLoop.collectAsState()
    val playbackSpeed by viewModel.playbackSpeed.collectAsState()

    // Like-button animation state (Slice 2.2, §11 heart-burst).
    val heartScale = remember { Animatable(1f) }
    var burstTrigger by remember { mutableIntStateOf(0) }
    var seenFirstLikeState by remember { mutableStateOf(false) }
    LaunchedEffect(isLiked) {
        // Don't burst when the screen first loads on an already-liked
        // song — only when the user taps like.
        if (!seenFirstLikeState) {
            seenFirstLikeState = true
            return@LaunchedEffect
        }
        if (isLiked) {
            burstTrigger++
            heartScale.animateTo(1.35f, tween(120))
            heartScale.animateTo(1f, tween(200))
        }
    }

    // Local drag state so the slider follows the finger while scrubbing.
    var sliderPosition by remember { mutableStateOf<Float?>(null) }

    var showQueueSheet by remember { mutableStateOf(false) }
    // Lyrics sheet (Slice 2.4) + karaoke view. Timer / EQ open the
    // real Slice 2.5 sheets (sleep timer + alarm, full equalizer).
    var showLyricsSheet by remember { mutableStateOf(false) }
    var showKaraoke by remember { mutableStateOf(false) }
    var showTimerSheet by remember { mutableStateOf(false) }
    var showEqSheet by remember { mutableStateOf(false) }

    val track = currentTrack
    if (track == null) {
        // Empty state: nothing has been played yet.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            IconButton(onClick = onBack, modifier = Modifier.align(Alignment.Start)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Nothing playing — search for a song to start.",
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
            }
        }
        return
    }

    // Slice 2.3d — hi-res artwork for the big card + glass backdrop.
    // The search thumb is usually only 60–120 px; the same image
    // serves at 540 px (googleusercontent rewrite, verified live)
    // and i.ytimg serves 1280x720 (maxresdefault). Small rows keep
    // the small thumbs — only the big surfaces upgrade. The palette
    // extraction above keeps the small thumb (it needs no pixels).
    // If the hi-res URL fails (a video with no maxres image → 404),
    // the card falls back one step to hqdefault (480x360).
    val hiresArtworkUrl = remember(track.videoId, track.thumbnailUrl) {
        ArtworkUrls.highResArtworkUrl(track.thumbnailUrl, track.videoId)
    }
    var bigArtworkUrl by remember(track.videoId, track.thumbnailUrl) {
        mutableStateOf(hiresArtworkUrl)
    }

    // Artwork-driven colours (glow + play button). Falls back to the
    // theme primary while the art loads or when there is no art.
    // Slice 2.1c: when Ambient Mode is OFF, the player uses the
    // default dark-theme colours — no artwork tint, no glow. The
    // colours adapt within the dark theme only, never a light
    // background. The artwork colour itself animates smoothly on
    // track change (see rememberArtworkColor).
    val defaultAccent = MaterialTheme.colorScheme.primary
    val rawArtColor = rememberArtworkColor(
        url = track.thumbnailUrl,
        default = defaultAccent,
    )
    val artColor = if (ambientMode) rawArtColor else defaultAccent
    val onArtColor = onArtworkColor(artColor)

    // Liquid Glass (Slice 2.1e): on by setting, off on low-RAM
    // devices and when the system asks for reduced transparency —
    // both degrade to the plain gradient below, no jank, no blur
    // work. The tint comes from the artwork only when Ambient Mode
    // supplies the colours and tint is on; otherwise neutral glass.
    val context = LocalContext.current
    val glassEnabled = liquidGlass &&
        !isLowRamDevice(context) &&
        !reduceTransparencyRequested(context)
    val glassTint = if (ambientMode && tintFromArtwork) {
        artColor
    } else {
        NEUTRAL_GLASS_TINT
    }
    // Contrast guard (beat-echo T10/C4): the scrim alpha that
    // brings white text over the tinted backdrop up to 4.5:1.
    // Recomputed only when the tint or intensity changes.
    val scrimAlpha = remember(glassTint, glassIntensity) {
        scrimAlphaForContrast(glassBackdropArgb(glassTint, glassIntensity))
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
    ) {
        // Background: blurred-artwork glass when enabled, otherwise
        // the existing gradient (2.1b/2.1c behaviour, unchanged).
        if (glassEnabled) {
            LiquidGlassBackground(
                artworkUrl = hiresArtworkUrl,
                tint = glassTint,
                intensity = glassIntensity,
                scrimAlpha = scrimAlpha,
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (ambientMode) {
                            Brush.verticalGradient(
                                colors = listOf(
                                    artColor.copy(alpha = 0.30f),
                                    MaterialTheme.colorScheme.background,
                                ),
                            )
                        } else {
                            // Ambient Mode off: plain default dark background.
                            Brush.verticalGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.background,
                                    MaterialTheme.colorScheme.background,
                                ),
                            )
                        },
                    ),
            )
        }
        // Artwork gets at most 40% of the height (340 dp cap); the
        // weight(1f) box below absorbs the rest, so the controls
        // can never be pushed off-screen.
        val artSize = minOf(maxWidth * 0.92f, maxHeight * 0.40f, 340.dp)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp)
                .padding(top = 8.dp, bottom = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                    )
                }
                Text(
                    text = "Now Playing",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                // Balances the back button so the title stays centred.
                Spacer(modifier = Modifier.size(48.dp))
            }

            // Artwork + ambient glow (Ambient Mode only — off means
            // plain artwork on the default dark background). This box
            // takes all leftover space; when the screen is short it
            // shrinks instead of pushing the controls down.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                if (ambientMode) {
                    Box(
                        modifier = Modifier
                            .size(artSize * 1.18f)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        artColor.copy(alpha = 0.55f),
                                        Color.Transparent,
                                    ),
                                ),
                                shape = CircleShape,
                            ),
                    )
                }
                AsyncImage(
                    model = bigArtworkUrl,
                    contentDescription = "Album artwork for ${track.title}",
                    contentScale = ContentScale.Crop,
                    onError = {
                        ArtworkUrls.fallbackArtworkUrl(bigArtworkUrl)?.let { fallback ->
                            if (fallback != bigArtworkUrl) bigArtworkUrl = fallback
                        }
                    },
                    modifier = Modifier
                        .size(artSize)
                        .clip(RoundedCornerShape(20.dp)),
                )
            }

            // Title / artist / album + like, on one row.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!track.album.isNullOrBlank()) {
                        Text(
                            text = track.album,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                LikeButton(
                    isLiked = isLiked,
                    artColor = artColor,
                    heartScale = heartScale,
                    burstTrigger = burstTrigger,
                    onToggleLike = { viewModel.toggleLike() },
                )
            }

            error?.let { message ->
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            SeekBarSection(
                positionMs = positionMs,
                durationMs = durationMs,
                sliderPosition = sliderPosition,
                onSliderChange = { sliderPosition = it },
                onSeekFinished = {
                    sliderPosition?.let { viewModel.seekTo(it.toLong()) }
                    sliderPosition = null
                },
                artColor = artColor,
            )

            // A-B loop (Slice 2.5): loop one section for practice.
            // Set A at the current position, then B; the player
            // loops A→B until cleared or the track changes.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = when {
                        abLoop.isActive -> "Loop ${formatTime(abLoop.pointA!!)} – " +
                            formatTime(abLoop.pointB!!)
                        abLoop.isArmed -> "A set at ${formatTime(abLoop.pointA!!)} — set B"
                        else -> "A–B loop"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { viewModel.setLoopPointA() }) {
                    Text("Set A")
                }
                TextButton(
                    onClick = { viewModel.setLoopPointB() },
                    enabled = abLoop.isArmed,
                ) {
                    Text("Set B")
                }
                if (abLoop.isActive || abLoop.isArmed) {
                    TextButton(onClick = { viewModel.clearLoop() }) {
                        Text("Clear")
                    }
                }
            }

            // Resolved stream (Slice 2.1c, `show_codec`, default ON):
            // e.g. "Opus 251 · ~160 kbps". Hidden while the stream
            // is still resolving or when the setting is off. Slice
            // 2.5 adds the speed badge when the speed is not 1×.
            if (showCodec) {
                currentStream?.let { stream ->
                    Spacer(modifier = Modifier.height(2.dp))
                    val speedBadge = if (playbackSpeed != 1.0f) {
                        " · ${"%.2f".format(playbackSpeed)}×"
                    } else {
                        ""
                    }
                    Text(
                        text = stream.format.displayLabel() + speedBadge,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Transport + actions sit on one surface (Slice 2.1e):
            // a layered translucent glass card when Liquid Glass is
            // on, a plain container when it is off or degraded.
            GlassControlsCard(
                enabled = glassEnabled,
                tint = glassTint,
                intensity = glassIntensity,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = if (glassEnabled) 8.dp else 0.dp),
                ) {
                    TransportControls(
                        isPlaying = isPlaying,
                        shuffleEnabled = shuffleEnabled,
                        repeatMode = repeatMode,
                        artColor = artColor,
                        onArtColor = onArtColor,
                        onTogglePlayPause = { viewModel.togglePlayPause() },
                        onNext = { viewModel.next() },
                        onPrevious = { viewModel.previous() },
                        onToggleShuffle = { viewModel.toggleShuffle() },
                        onCycleRepeatMode = { viewModel.cycleRepeatMode() },
                    )

                Spacer(modifier = Modifier.height(8.dp))

                // Action row: queue works now; lyrics open the
                // Lyrics tab (Slice 2.4); timer / EQ open the real
                // Slice 2.5 sheets (sleep timer + alarm, equalizer).
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    PlayerAction(
                        label = "Queue",
                        icon = Icons.AutoMirrored.Filled.QueueMusic,
                        onClick = { showQueueSheet = true },
                    )
                    PlayerAction(
                        label = "Lyrics",
                        icon = Icons.Filled.MusicNote,
                        onClick = { showLyricsSheet = true },
                    )
                    PlayerAction(
                        label = "Timer",
                        icon = Icons.Filled.Timer,
                        onClick = { showTimerSheet = true },
                    )
                    PlayerAction(
                        label = "EQ",
                        icon = Icons.Filled.Equalizer,
                        onClick = { showEqSheet = true },
                    )
                }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = when (audioQuality) {
                    AudioQuality.HIGH -> "Best quality • up to ~160 kbps Opus"
                    AudioQuality.AUTO -> "Auto quality • best unless Data saver is on"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showQueueSheet) {
        val sheetState = rememberModalBottomSheetState()
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            sheetState = sheetState,
        ) {
            Text(
                text = "Up next",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .padding(horizontal = 20.dp),
            ) {
                itemsIndexed(queue) { index, queuedTrack ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.playQueue(queue, index)
                                showQueueSheet = false
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = queuedTrack.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (index == currentIndex) {
                                    artColor
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = queuedTrack.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showLyricsSheet) {
        val sheetState = rememberModalBottomSheetState()
        ModalBottomSheet(
            onDismissRequest = { showLyricsSheet = false },
            sheetState = sheetState,
        ) {
            LyricsSheetContent(
                positionMs = positionMs,
                onOpenKaraoke = {
                    showLyricsSheet = false
                    showKaraoke = true
                },
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showKaraoke) {
        KaraokeDialog(
            positionMs = positionMs,
            onClose = { showKaraoke = false },
        )
    }

    // Slice 2.5 sheets (replacing the old "lands in Slice 2.5"
    // placeholder dialogs).
    if (showTimerSheet) {
        SleepTimerSheet(
            viewModel = viewModel,
            onDismiss = { showTimerSheet = false },
        )
    }

    if (showEqSheet) {
        EqualizerSheet(
            viewModel = viewModel,
            onDismiss = { showEqSheet = false },
        )
    }
}

@Composable
private fun PlayerAction(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        IconButton(onClick = onClick, modifier = Modifier.size(44.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}


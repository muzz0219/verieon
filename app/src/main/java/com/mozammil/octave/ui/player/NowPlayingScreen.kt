package com.mozammil.octave.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.mozammil.octave.data.innertube.displayLabel
import com.mozammil.octave.domain.player.RepeatMode
import com.mozammil.octave.model.AudioQuality
import kotlin.math.roundToInt

/** Format milliseconds as m:ss. */
private fun formatTime(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1_000).toInt()
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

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
 * list. Lyrics / Timer / EQ are entry points only in this slice —
 * the features land in Slice 2.4 (lyrics) and Slice 2.5 (timer,
 * EQ), and the dialogs say so.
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
    // "lyrics" | "timer" | "eq" — entry-point info dialogs (the
    // features themselves land in Slice 2.4 / 2.5).
    var infoDialog by remember { mutableStateOf<String?>(null) }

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
                artworkUrl = track.thumbnailUrl,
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
                    model = track.thumbnailUrl,
                    contentDescription = "Album artwork for ${track.title}",
                    contentScale = ContentScale.Crop,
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
                Box(contentAlignment = Alignment.Center) {
                    IconButton(onClick = { viewModel.toggleLike() }) {
                        Icon(
                            imageVector = if (isLiked) {
                                Icons.Filled.Favorite
                            } else {
                                Icons.Outlined.FavoriteBorder
                            },
                            contentDescription = if (isLiked) "Unlike" else "Like",
                            tint = if (isLiked) artColor else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier
                                .size(30.dp)
                                .scale(heartScale.value),
                        )
                    }
                    HeartBurst(trigger = burstTrigger)
                }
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

            val duration = durationMs.coerceAtLeast(0L)
            val displayedPosition = sliderPosition ?: positionMs.toFloat()
            Slider(
                value = displayedPosition.coerceIn(0f, duration.toFloat().coerceAtLeast(1f)),
                onValueChange = { sliderPosition = it },
                onValueChangeFinished = {
                    sliderPosition?.let { viewModel.seekTo(it.toLong()) }
                    sliderPosition = null
                },
                valueRange = 0f..duration.toFloat().coerceAtLeast(1f),
                colors = SliderDefaults.colors(
                    thumbColor = artColor,
                    activeTrackColor = artColor,
                    inactiveTrackColor = artColor.copy(alpha = 0.25f),
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatTime(sliderPosition?.toLong() ?: positionMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = formatTime(duration),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Resolved stream (Slice 2.1c, `show_codec`, default ON):
            // e.g. "Opus 251 · ~160 kbps". Hidden while the stream
            // is still resolving or when the setting is off.
            if (showCodec) {
                currentStream?.let { stream ->
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stream.format.displayLabel(),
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
                    // Transport: shuffle, previous, big central play/pause,
                    // next, repeat — always visible, nothing below the fold.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { viewModel.toggleShuffle() },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shuffle,
                            contentDescription = if (shuffleEnabled) {
                                "Shuffle on"
                            } else {
                                "Shuffle off"
                            },
                            tint = if (shuffleEnabled) {
                                artColor
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    IconButton(
                        onClick = { viewModel.previous() },
                        modifier = Modifier.size(56.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipPrevious,
                            contentDescription = "Previous",
                            modifier = Modifier.size(38.dp),
                        )
                    }
                    Surface(
                        color = artColor,
                        shape = CircleShape,
                        modifier = Modifier.size(72.dp),
                    ) {
                        IconButton(
                            onClick = { viewModel.togglePlayPause() },
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Icon(
                                imageVector = if (isPlaying) {
                                    Icons.Filled.Pause
                                } else {
                                    Icons.Filled.PlayArrow
                                },
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = onArtColor,
                                modifier = Modifier.size(42.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = { viewModel.next() },
                        modifier = Modifier.size(56.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = "Next",
                            modifier = Modifier.size(38.dp),
                        )
                    }
                    IconButton(
                        onClick = { viewModel.cycleRepeatMode() },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = when (repeatMode) {
                                RepeatMode.ONE -> Icons.Filled.RepeatOne
                                else -> Icons.Filled.Repeat
                            },
                            contentDescription = when (repeatMode) {
                                RepeatMode.OFF -> "Repeat off"
                                RepeatMode.ONE -> "Repeat one"
                                RepeatMode.ALL -> "Repeat all"
                            },
                            tint = if (repeatMode == RepeatMode.OFF) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                artColor
                            },
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Action row: queue works now; lyrics / timer / EQ are
                // entry points — the features land in Slice 2.4 / 2.5.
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
                        onClick = { infoDialog = "lyrics" },
                    )
                    PlayerAction(
                        label = "Timer",
                        icon = Icons.Filled.Timer,
                        onClick = { infoDialog = "timer" },
                    )
                    PlayerAction(
                        label = "EQ",
                        icon = Icons.Filled.Equalizer,
                        onClick = { infoDialog = "eq" },
                    )
                }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = when (audioQuality) {
                    AudioQuality.HIGH -> "Best quality • up to 256 kbps AAC"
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

    infoDialog?.let { dialog ->
        val (title, message) = when (dialog) {
            "lyrics" -> "Lyrics" to
                "Synced lyrics with translation and Hinglish " +
                "romanization land in Slice 2.4."
            "timer" -> "Sleep timer" to
                "Sleep timer with fade-out, shake-to-extend and a " +
                "wake-up alarm lands in Slice 2.5."
            else -> "Equalizer" to
                "Full equalizer — 5 bands, presets, bass boost and " +
                "speed — lands in Slice 2.5."
        }
        AlertDialog(
            onDismissRequest = { infoDialog = null },
            title = { Text(title) },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { infoDialog = null }) { Text("Got it") }
            },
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

/**
 * Heart-burst on like (ARCHITECTURE.md §11): six small hearts fly out
 * from the like button and fade. Hand-rolled Compose only — no
 * animation library. A new [trigger] value replays the burst.
 */
@Composable
private fun HeartBurst(trigger: Int, modifier: Modifier = Modifier) {
    if (trigger == 0) return
    key(trigger) {
        val progress = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            progress.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
        }
        val p = progress.value
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            // (dx, dy) offsets in dp from the button centre.
            listOf(
                -36f to -28f, 36f to -28f, -44f to 6f,
                44f to 6f, -20f to -44f, 20f to -44f,
            ).forEach { (dx, dy) ->
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary.copy(
                        alpha = (1f - p).coerceIn(0f, 1f),
                    ),
                    modifier = Modifier
                        .size((14 * (1f - p * 0.4f)).dp)
                        .offset {
                            IntOffset((dx * p).roundToInt(), (dy * p).roundToInt())
                        },
                )
            }
        }
    }
}

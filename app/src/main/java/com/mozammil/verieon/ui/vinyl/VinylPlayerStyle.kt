package com.mozammil.verieon.ui.vinyl

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mozammil.verieon.domain.player.RepeatMode
import com.mozammil.verieon.model.DownloadStatus
import com.mozammil.verieon.model.PlayerSliderStyle
import com.mozammil.verieon.ui.player.AbLoopRow
import com.mozammil.verieon.ui.player.PlaybackErrorBlock
import com.mozammil.verieon.ui.player.PlayerStyleCallbacks
import com.mozammil.verieon.ui.player.PlayerStyleState
import com.mozammil.verieon.ui.player.StyledSeekTrack
import com.mozammil.verieon.ui.player.SeekStepButtonsRow
import com.mozammil.verieon.ui.player.VolumeSlider
import com.mozammil.verieon.ui.player.formatTime
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Vinyl Flow player (redesign Stage 4 — VINYL FLOW).
 *
 * The current track is a big spinning vinyl disc — black with
 * groove rings, the artwork as the gold-ringed label — spinning
 * only while the track plays. Under it a dashed lyrics-ticker
 * pill ("Now spinning • title • artist"), the title/artist on a
 * warm label card, an amber seek slider with mono times, chunky
 * rounded-rectangle brown transport buttons with a big round
 * amber play button (the reference mockup's transport), and an
 * "UP NEXT • QUEUE" panel of mini-vinyl rows. Queue / Lyrics /
 * Download / Timer / EQ are five amber chips that open the same
 * sheets every other style uses.
 *
 * Own code only. The queue / lyrics / timer / EQ sheets stay in
 * [com.mozammil.verieon.ui.player.NowPlayingScreen] and open
 * through the same callbacks as every other style.
 */

/** Disc angle: spins one revolution per [VinylTokens.DiscSpinMs] while playing, still when paused. */
@Composable
private fun vinylPlayingRotation(isPlaying: Boolean): Float {
    val angle = remember { Animatable(0f) }
    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            angle.animateTo(
                angle.value + 360f,
                animationSpec = tween(
                    durationMillis = VinylTokens.DiscSpinMs,
                    easing = LinearEasing,
                ),
            )
            angle.snapTo(angle.value % 360f)
        }
    }
    return angle.value
}

@Composable
fun VinylPlayerStyle(
    state: PlayerStyleState,
    callbacks: PlayerStyleCallbacks,
    modifier: Modifier = Modifier,
) {
    val track = state.track
    // Per-song colours (30 Nov 2026): the CONTROL accents follow
    // the playing song's artwork colour — like, ticker pill, seek
    // slider, play disc, shuffle/repeat, tool chips, volume
    // slider, A-B loop. The disc, brown transport and TURNTABLE
    // wordmark stay Vinyl. Fallback is the skin accent.
    val song = state.artColor
    val onSong = state.onArtColor
    val durationMs = state.durationMs.coerceAtLeast(0L)
    val progress = if (durationMs > 0L) {
        (state.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val rotation = vinylPlayingRotation(state.isPlaying)
    var scrub by remember { mutableStateOf<Float?>(null) }
    val sliderValue = scrub ?: progress
    val upNext = remember(state.queue, state.currentIndex) {
        state.queue.drop(state.currentIndex).take(4)
    }
    val scrollState = rememberScrollState()

    Box(modifier = modifier.fillMaxSize()) {
        // Warm dark background + a subtle artwork-tinted glow.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(VinylTokens.Background),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to state.artColor.copy(alpha = 0.20f),
                        0.45f to state.artColor.copy(alpha = 0.06f),
                        1f to Color.Transparent,
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = DesignTokens.ScreenPadding)
                .padding(top = 8.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Header: back + TURNTABLE + like.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = callbacks.onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = VinylTokens.Cream,
                    )
                }
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    VinylMiniDisc(size = 24.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "TURNTABLE",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Black,
                            letterSpacing = 2.sp,
                        ),
                        color = VinylTokens.AmberText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = callbacks.onToggleLike) {
                    Icon(
                        imageVector = if (state.isLiked) {
                            Icons.Filled.Favorite
                        } else {
                            Icons.Filled.FavoriteBorder
                        },
                        contentDescription = if (state.isLiked) "Unlike" else "Like",
                        tint = if (state.isLiked) {
                            song
                        } else {
                            VinylTokens.Cream.copy(alpha = 0.8f)
                        },
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // The disc.
            VinylDisc(
                thumbnailUrl = track.thumbnailUrl,
                videoId = track.videoId,
                size = VinylTokens.PlayerDiscSize,
                rotation = rotation,
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Lyrics-ticker pill: dashed border, "Now spinning • …".
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(VinylTokens.Surface, RoundedCornerShape(24.dp))
                    .border(
                        1.dp,
                        song.copy(alpha = 0.55f),
                        RoundedCornerShape(24.dp),
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = song,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Now spinning • ${track.title} • ${track.artist}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = VinylTokens.Cream,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Title / artist.
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Black,
                    fontSize = 28.sp,
                ),
                color = VinylTokens.Cream,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodyLarge,
                color = VinylTokens.Cream.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Seek slider + mono times.
            // Appearance core (#52–55, Dec 2026): hide-the-slider
            // removes the bar (times stay); WAVY/SLIM — or the
            // squiggly toggle — draw the styled track instead of
            // the Material Slider. DEFAULT keeps this exact look.
            if (!state.hidePlayerSlider) {
                if (state.sliderStyle == PlayerSliderStyle.DEFAULT &&
                    !state.squigglySlider
                ) {
                    Slider(
                        value = sliderValue,
                        onValueChange = { scrub = it },
                        onValueChangeFinished = {
                            scrub?.let { callbacks.onSeekTo((it * durationMs).toLong()) }
                            scrub = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = SliderDefaults.colors(
                            thumbColor = song,
                            activeTrackColor = song,
                            inactiveTrackColor = Color.White.copy(alpha = 0.2f),
                        ),
                    )
                } else {
                    StyledSeekTrack(
                        positionMs = state.positionMs,
                        durationMs = durationMs,
                        sliderPosition = scrub?.let { it * durationMs },
                        onSliderChange = {
                            scrub = it / durationMs.toFloat().coerceAtLeast(1f)
                        },
                        onSeekFinished = {
                            scrub?.let { callbacks.onSeekTo((it * durationMs).toLong()) }
                            scrub = null
                        },
                        artColor = song,
                        wavy = state.sliderStyle == PlayerSliderStyle.WAVY ||
                            state.squigglySlider,
                        inactiveColor = Color.White.copy(alpha = 0.2f),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatTime(state.positionMs),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = VinylTokens.Cream.copy(alpha = 0.85f),
                )
                Text(
                    text = "-${formatTime((durationMs - state.positionMs).coerceAtLeast(0L))}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = VinylTokens.Cream.copy(alpha = 0.85f),
                )
            }

            PlaybackErrorBlock(
                state = state,
                callbacks = callbacks,
                messageColor = Color(0xFFFF8A80),
            )

            AbLoopRow(
                abLoop = state.abLoop,
                callbacks = callbacks,
                textColor = VinylTokens.Cream.copy(alpha = 0.75f),
                buttonColor = song,
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Transport: chunky brown rounded-rect prev/next, big round amber play.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 76.dp, height = 56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(VinylTokens.Brown, RoundedCornerShape(16.dp))
                        .clickable(onClick = callbacks.onPrevious),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipPrevious,
                        contentDescription = "Previous",
                        tint = VinylTokens.Cream,
                        modifier = Modifier.size(32.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .shadow(12.dp, CircleShape)
                        .clip(CircleShape)
                        .background(song, CircleShape)
                        .clickable(onClick = callbacks.onTogglePlayPause),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) {
                            Icons.Filled.Pause
                        } else {
                            Icons.Filled.PlayArrow
                        },
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        tint = onSong,
                        modifier = Modifier.size(42.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(width = 76.dp, height = 56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(VinylTokens.Brown, RoundedCornerShape(16.dp))
                        .clickable(onClick = callbacks.onNext),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = "Next",
                        tint = VinylTokens.Cream,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }

            // Fix/player-audio (#159): 10-second seek buttons.
            if (state.showSeekButtons) {
                SeekStepButtonsRow(
                    onSeekBack10 = callbacks.onSeekBack10,
                    onSeekForward10 = callbacks.onSeekForward10,
                    tint = VinylTokens.Cream,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Shuffle / repeat as corner pips under the transport.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = callbacks.onToggleShuffle,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (state.shuffleEnabled) {
                            song
                        } else {
                            VinylTokens.Cream.copy(alpha = 0.7f)
                        },
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(modifier = Modifier.width(24.dp))
                IconButton(
                    onClick = callbacks.onCycleRepeatMode,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = if (state.repeatMode == RepeatMode.ONE) {
                            Icons.Filled.RepeatOne
                        } else {
                            Icons.Filled.Repeat
                        },
                        contentDescription = "Repeat",
                        tint = if (state.repeatMode != RepeatMode.OFF) {
                            song
                        } else {
                            VinylTokens.Cream.copy(alpha = 0.7f)
                        },
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Up Next panel: current + next three, mini-vinyl rows.
            if (upNext.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(VinylTokens.CardRadius))
                        .background(
                            VinylTokens.Surface,
                            RoundedCornerShape(VinylTokens.CardRadius),
                        )
                        .border(
                            1.dp,
                            VinylTokens.CardBorder,
                            RoundedCornerShape(VinylTokens.CardRadius),
                        )
                        .padding(12.dp),
                ) {
                    Text(
                        text = "UP NEXT • QUEUE",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 2.sp,
                        ),
                        color = VinylTokens.AmberText,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(
                            VinylTokens.QueueCardGap,
                        ),
                    ) {
                        itemsIndexed(upNext) { offset, item ->
                            VinylQueueRow(
                                track = item,
                                isCurrent = offset == 0,
                                onClick = {
                                    callbacks.onPlayQueueAt(state.currentIndex + offset)
                                },
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            // Five tool chips: Queue / Lyrics / Download / Timer / EQ.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VinylToolChip(
                    accent = song,
                    label = "Queue",
                    icon = Icons.AutoMirrored.Filled.QueueMusic,
                    onAction = callbacks.onOpenQueue,
                    modifier = Modifier.weight(1f),
                )
                // Show lyrics (Echo #86): the Lyrics chip is hidden
                // when the setting is off — no dead entry point.
                if (state.showLyrics) {
                    VinylToolChip(
                        accent = song,
                        label = "Lyrics",
                        icon = Icons.Filled.MusicNote,
                        onAction = callbacks.onOpenLyrics,
                        modifier = Modifier.weight(1f),
                    )
                }
                VinylToolChip(
                    accent = song,
                    label = when (state.downloadState?.status) {
                        DownloadStatus.COMPLETED -> "Saved"
                        DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> "Saving"
                        DownloadStatus.PAUSED -> "Paused"
                        DownloadStatus.FAILED -> "Retry"
                        null -> "Download"
                    },
                    icon = when (state.downloadState?.status) {
                        DownloadStatus.COMPLETED -> Icons.Filled.DownloadDone
                        DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED ->
                            Icons.Filled.Downloading
                        else -> Icons.Filled.Download
                    },
                    onAction = callbacks.onDownloadAction,
                    modifier = Modifier.weight(1f),
                )
                VinylToolChip(
                    accent = song,
                    label = "Timer",
                    icon = Icons.Filled.Timer,
                    onAction = callbacks.onOpenTimer,
                    modifier = Modifier.weight(1f),
                )
                VinylToolChip(
                    accent = song,
                    label = "EQ",
                    icon = Icons.Filled.Equalizer,
                    onAction = callbacks.onOpenEq,
                    modifier = Modifier.weight(1f),
                )
            }

            if (state.showVolumeSlider) {
                Spacer(modifier = Modifier.height(8.dp))
                VolumeSlider(
                    iconTint = VinylTokens.Cream,
                    sliderColor = song,
                )
            }

            state.codecLabel?.let { label ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = VinylTokens.Cream.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** One amber-bordered tool chip. */
@Composable
private fun VinylToolChip(
    accent: Color,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(VinylTokens.Surface, RoundedCornerShape(12.dp))
            .border(1.dp, VinylTokens.CardBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onAction)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                fontWeight = FontWeight.SemiBold,
            ),
            color = VinylTokens.Cream,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

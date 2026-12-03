package com.mozammil.verieon.ui.cassette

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import com.mozammil.verieon.ui.common.formatDuration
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
 * Retro Cassette player (redesign Stage 4 — RETRO CASSETTE).
 *
 * The current track is a big orange cassette — cream "SIDE A"
 * label, dark window with two reels that spin only while the
 * track plays, the tape strip between them — under an orange
 * "MIXTAPE PLAYER" header bar. The title is chunky orange caps
 * (the reference mockup's "RADIO DAZE"), the progress is an
 * orange slider with "NOW PLAYING • SIDE A" between the mono
 * times, the queue is a dashed track-list panel with numbered
 * tracks, and the transport is three round orange buttons with
 * SHUFFLE / REPEAT labels underneath. Queue / Lyrics / Download
 * / Timer / EQ are five orange chips that open the same sheets
 * every other style uses.
 *
 * Own code only. The queue / lyrics / timer / EQ sheets stay in
 * [com.mozammil.verieon.ui.player.NowPlayingScreen] and open
 * through the same callbacks as every other style.
 */

/** Reel angle: spins one revolution per [CassetteTokens.ReelSpinMs] while playing, still when paused. */
@Composable
private fun cassetteReelRotation(isPlaying: Boolean): Float {
    val angle = remember { Animatable(0f) }
    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            angle.animateTo(
                angle.value + 360f,
                animationSpec = tween(
                    durationMillis = CassetteTokens.ReelSpinMs,
                    easing = LinearEasing,
                ),
            )
            angle.snapTo(angle.value % 360f)
        }
    }
    return angle.value
}

@Composable
fun CassettePlayerStyle(
    state: PlayerStyleState,
    callbacks: PlayerStyleCallbacks,
    modifier: Modifier = Modifier,
) {
    val track = state.track
    // Per-song colours (30 Nov 2026): the CONTROL accents follow
    // the playing song's artwork colour — seek slider, transport
    // discs, shuffle/repeat, tool chips, volume slider, A-B loop.
    // The orange header bar and tape body stay Cassette. Glyphs
    // on song-coloured discs use onArtColor for contrast.
    // Fallback is the skin accent.
    val song = state.artColor
    val onSong = state.onArtColor
    val durationMs = state.durationMs.coerceAtLeast(0L)
    val progress = if (durationMs > 0L) {
        (state.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val reelRotation = cassetteReelRotation(state.isPlaying)
    var scrub by remember { mutableStateOf<Float?>(null) }
    val sliderValue = scrub ?: progress
    val trackList = remember(state.queue, state.currentIndex) {
        state.queue.drop(state.currentIndex).take(6)
    }
    val scrollState = rememberScrollState()

    Box(modifier = modifier.fillMaxSize()) {
        // Dark warm background + a subtle artwork-tinted glow.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CassetteTokens.Background),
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
            // Header bar: back + MIXTAPE PLAYER + like.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CassetteTokens.Orange, RoundedCornerShape(12.dp))
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = callbacks.onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = CassetteTokens.Cream,
                    )
                }
                Text(
                    text = "MIXTAPE PLAYER",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp,
                    ),
                    color = CassetteTokens.Cream,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                IconButton(onClick = callbacks.onToggleLike) {
                    Icon(
                        imageVector = if (state.isLiked) {
                            Icons.Filled.Favorite
                        } else {
                            Icons.Filled.FavoriteBorder
                        },
                        contentDescription = if (state.isLiked) "Unlike" else "Like",
                        tint = CassetteTokens.Cream,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // The tape.
            CassetteTape(
                sideLabel = "SIDE A",
                reelRotation = reelRotation,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Chunky orange caps title.
            Text(
                text = track.title.uppercase(),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Black,
                    fontSize = 32.sp,
                    letterSpacing = 1.sp,
                ),
                color = CassetteTokens.OrangeText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodyLarge,
                color = CassetteTokens.Cream.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Seek slider + mono times with NOW PLAYING • SIDE A.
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
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formatTime(state.positionMs),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = CassetteTokens.Cream.copy(alpha = 0.85f),
                )
                Text(
                    text = "NOW PLAYING • SIDE A",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = CassetteTokens.OrangeText,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = formatTime(durationMs),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = CassetteTokens.Cream.copy(alpha = 0.85f),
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
                textColor = CassetteTokens.Cream.copy(alpha = 0.75f),
                buttonColor = song,
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Dashed track-list panel: current + next tracks.
            if (trackList.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            CassetteTokens.DashedBorder,
                            RoundedCornerShape(CassetteTokens.CardRadius),
                        )
                        .padding(16.dp),
                ) {
                    Text(
                        text = "TRACK LIST • MIXTAPE VOL. 02",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = CassetteTokens.OrangeText,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        trackList.forEachIndexed { offset, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        callbacks.onPlayQueueAt(state.currentIndex + offset)
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${offset + 1}.",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = if (offset == 0) {
                                        CassetteTokens.OrangeText
                                    } else {
                                        CassetteTokens.Cream.copy(alpha = 0.7f)
                                    },
                                    modifier = Modifier.width(28.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        item.title.uppercase(),
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontWeight = if (offset == 0) {
                                                FontWeight.Black
                                            } else {
                                                FontWeight.SemiBold
                                            },
                                        ),
                                        color = if (offset == 0) {
                                            CassetteTokens.OrangeText
                                        } else {
                                            CassetteTokens.Cream
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (item.artist.isNotBlank()) {
                                        Text(
                                            item.artist,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = CassetteTokens.Cream.copy(alpha = 0.7f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                item.durationSeconds?.let { seconds ->
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = formatDuration(seconds),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = FontFamily.Monospace,
                                        ),
                                        color = CassetteTokens.Cream.copy(alpha = 0.85f),
                                    )
                                }
                            }
                            if (offset < trackList.lastIndex) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(
                                            CassetteTokens.DashedBorder.copy(alpha = 0.5f),
                                        ),
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Transport: three round orange buttons.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(song, CircleShape)
                        .border(1.dp, CassetteTokens.Cream.copy(alpha = 0.4f), CircleShape)
                        .clickable(onClick = callbacks.onPrevious),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipPrevious,
                        contentDescription = "Previous",
                        tint = onSong,
                        modifier = Modifier.size(32.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .shadow(12.dp, CircleShape)
                        .clip(CircleShape)
                        .background(song, CircleShape)
                        .border(2.dp, CassetteTokens.Cream.copy(alpha = 0.4f), CircleShape)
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
                        modifier = Modifier.size(44.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(song, CircleShape)
                        .border(1.dp, CassetteTokens.Cream.copy(alpha = 0.4f), CircleShape)
                        .clickable(onClick = callbacks.onNext),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = "Next",
                        tint = onSong,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }

            // Fix/player-audio (#159): 10-second seek buttons.
            if (state.showSeekButtons) {
                SeekStepButtonsRow(
                    onSeekBack10 = callbacks.onSeekBack10,
                    onSeekForward10 = callbacks.onSeekForward10,
                    tint = CassetteTokens.Cream,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // SHUFFLE / REPEAT labels under the transport.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable(onClick = callbacks.onToggleShuffle),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shuffle,
                        contentDescription = null,
                        tint = if (state.shuffleEnabled) {
                            song
                        } else {
                            CassetteTokens.Cream.copy(alpha = 0.7f)
                        },
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "SHUFFLE",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp,
                        ),
                        color = if (state.shuffleEnabled) {
                            CassetteTokens.OrangeText
                        } else {
                            CassetteTokens.Cream.copy(alpha = 0.7f)
                        },
                    )
                }
                Spacer(modifier = Modifier.width(32.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable(onClick = callbacks.onCycleRepeatMode),
                ) {
                    Icon(
                        imageVector = if (state.repeatMode == RepeatMode.ONE) {
                            Icons.Filled.RepeatOne
                        } else {
                            Icons.Filled.Repeat
                        },
                        contentDescription = null,
                        tint = if (state.repeatMode != RepeatMode.OFF) {
                            song
                        } else {
                            CassetteTokens.Cream.copy(alpha = 0.7f)
                        },
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "REPEAT",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp,
                        ),
                        color = if (state.repeatMode != RepeatMode.OFF) {
                            CassetteTokens.OrangeText
                        } else {
                            CassetteTokens.Cream.copy(alpha = 0.7f)
                        },
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Five tool chips: Queue / Lyrics / Download / Timer / EQ.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CassetteToolChip(
                    accent = song,
                    label = "Queue",
                    icon = Icons.AutoMirrored.Filled.QueueMusic,
                    onAction = callbacks.onOpenQueue,
                    modifier = Modifier.weight(1f),
                )
                // Show lyrics (Echo #86): the Lyrics chip is hidden
                // when the setting is off — no dead entry point.
                if (state.showLyrics) {
                    CassetteToolChip(
                        accent = song,
                        label = "Lyrics",
                        icon = Icons.Filled.MusicNote,
                        onAction = callbacks.onOpenLyrics,
                        modifier = Modifier.weight(1f),
                    )
                }
                CassetteToolChip(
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
                CassetteToolChip(
                    accent = song,
                    label = "Timer",
                    icon = Icons.Filled.Timer,
                    onAction = callbacks.onOpenTimer,
                    modifier = Modifier.weight(1f),
                )
                CassetteToolChip(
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
                    iconTint = CassetteTokens.Cream,
                    sliderColor = song,
                )
            }

            state.codecLabel?.let { label ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = CassetteTokens.Cream.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** One orange-bordered tool chip. */
@Composable
private fun CassetteToolChip(
    accent: Color,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(CassetteTokens.Surface, RoundedCornerShape(12.dp))
            .border(1.dp, CassetteTokens.CardBorder, RoundedCornerShape(12.dp))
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
            color = CassetteTokens.Cream,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

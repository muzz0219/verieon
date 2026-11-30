package com.mozammil.verieon.ui.frost

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.mozammil.verieon.domain.player.RepeatMode
import com.mozammil.verieon.model.DownloadStatus
import com.mozammil.verieon.ui.player.AbLoopRow
import com.mozammil.verieon.ui.player.LyricsSheetContent
import com.mozammil.verieon.ui.player.PlaybackErrorBlock
import com.mozammil.verieon.ui.player.PlayerStyleCallbacks
import com.mozammil.verieon.ui.player.PlayerStyleState
import com.mozammil.verieon.ui.player.SeekStepButtonsRow
import com.mozammil.verieon.ui.player.VolumeSlider
import com.mozammil.verieon.ui.player.formatTime
import com.mozammil.verieon.ui.player.seekBarGestures
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Frost player (redesign Stage 4, Direction 10 — FROST).
 *
 * The reference, over dark: a letterspaced serif "NOW
 * PLAYING", ice-framed artwork with snowflake accents, the
 * title in serif, a thin blue progress line with a round
 * thumb, and the frosted circular play button between plain
 * prev/next buttons. Shuffle / repeat sit as small ice icons
 * at the title's sides. Below, a frosted Up Next card holds
 * the queue rows; Queue / Lyrics / Download / Timer / EQ are
 * five frosted glass pills — Queue and Lyrics open inline
 * panels (the queue list, the synced lyrics) instead of
 * flipping a fan.
 *
 * Own code only. The queue / timer / EQ sheets stay in
 * [com.mozammil.verieon.ui.player.NowPlayingScreen] and open
 * through the same callbacks as every other style.
 */

private enum class FrostPanel { NONE, QUEUE, LYRICS }

@Composable
fun FrostPlayerStyle(
    state: PlayerStyleState,
    callbacks: PlayerStyleCallbacks,
    modifier: Modifier = Modifier,
) {
    val track = state.track
    // Per-song colours (30 Nov 2026): the CONTROL accents follow
    // the playing song's artwork colour — shuffle/repeat, seek
    // fill + knob, play glyph, volume slider, A-B loop, selected
    // tool pills. Snowflakes and the glass frame stay Frost ice.
    // Fallback is the skin accent.
    val song = state.artColor
    val durationMs = state.durationMs.coerceAtLeast(0L)
    val progress = if (durationMs > 0L) {
        (state.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    // Phone-verdict fix #4 (30 Nov 2026): the in-progress scrub
    // fraction, or null while not scrubbing — same contract as the
    // Slider skins' sliderPosition. The line, thumb and times below
    // show it while a drag is in flight; the seek itself lands on
    // release (see seekBarGestures).
    var scrubProgress by remember { mutableStateOf<Float?>(null) }
    val displayedProgress = scrubProgress ?: progress
    val displayedPositionMs = scrubProgress?.let {
        (it * durationMs).toLong()
    } ?: state.positionMs
    var panel by remember { mutableStateOf(FrostPanel.NONE) }

    // Phone-verdict fix (30 Nov 2026): same structural fault as
    // the Concert player — the fixed 320 dp artwork + ~456 dp of
    // other fixed content overflowed the bottom sheet on shorter
    // phones, clipping the Queue / Lyrics / Download / Timer / EQ
    // pills. The artwork now takes whatever height is left after
    // the rest of the content (plus a 16 dp safety margin), so the
    // player fits on a normal phone; the column also scrolls, which
    // the inline Queue / Lyrics panel needs when it is open.
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(FrostTokens.Background),
    ) {
        val artHeight = (maxHeight - 472.dp).coerceIn(160.dp, 320.dp)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DesignTokens.ScreenPadding)
                .padding(top = 8.dp, bottom = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = callbacks.onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = FrostTokens.Ink,
                    )
                }
                Text(
                    text = "N O W   P L A Y I N G",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 4.sp,
                    ),
                    color = FrostTokens.Muted,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                FrostSnowflake(
                    color = FrostTokens.Ice.copy(alpha = 0.8f),
                    modifier = Modifier.size(24.dp),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Ice-framed artwork with snowflake corners (adaptive
            // height — see the phone-verdict fix note at the top of
            // this function).
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(artHeight)
                        .shadow(
                            12.dp,
                            RoundedCornerShape(FrostTokens.PlayerArtRadius),
                        )
                        .clip(RoundedCornerShape(FrostTokens.PlayerArtRadius))
                        .border(
                            2.dp,
                            FrostTokens.IceFrame,
                            RoundedCornerShape(FrostTokens.PlayerArtRadius),
                        ),
                ) {
                    AsyncImage(
                        model = state.hiresArtworkUrl,
                        contentDescription = "Album artwork for ${state.track.title}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                FrostSnowflake(
                    color = FrostTokens.Ice.copy(alpha = 0.9f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(x = (-4).dp, y = (-4).dp)
                        .size(24.dp),
                )
                FrostSnowflake(
                    color = FrostTokens.Ice.copy(alpha = 0.9f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 4.dp, y = 4.dp)
                        .size(24.dp),
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Serif title, cool grey-blue artist line.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = callbacks.onToggleShuffle,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (state.shuffleEnabled) {
                            song
                        } else {
                            FrostTokens.Muted
                        },
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = FontFamily.Serif,
                        letterSpacing = 2.sp,
                        fontSize = 26.sp,
                    ),
                    color = FrostTokens.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = callbacks.onCycleRepeatMode,
                    modifier = Modifier.size(36.dp),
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
                            FrostTokens.Muted
                        },
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = FrostTokens.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Thin ice progress line with a round thumb at the fill end.
            // Phone-verdict fix #4 (30 Nov 2026): this line + thumb
            // were display-only — tapping them did nothing (same
            // dead bar as the Deck skin). They are now a tap + drag
            // scrubber (see seekBarGestures): the line, the thumb
            // row, the time numerals and the gaps between them are
            // one touch strip, so the 4 dp line itself never has to
            // be hit pixel-perfect. No height changes — the strip
            // is exactly the line + thumb + spacer + numerals that
            // were already there.
            // Appearance core (#55, Dec 2026): hide-the-slider
            // hides this bar (times hide with it).
            if (!state.hidePlayerSlider) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .seekBarGestures(
                        durationMs = durationMs,
                        onScrub = { scrubProgress = it },
                        onSeekTo = callbacks.onSeekTo,
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(FrostTokens.Track, RoundedCornerShape(2.dp)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(displayedProgress)
                            .height(4.dp)
                            .background(song, RoundedCornerShape(2.dp)),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(displayedProgress)
                            .height(12.dp),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(song, CircleShape),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = formatTime(displayedPositionMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = FrostTokens.Muted,
                    )
                    Text(
                        text = "-${formatTime((durationMs - displayedPositionMs).coerceAtLeast(0L))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = FrostTokens.Muted,
                    )
                }
            }
            }

            PlaybackErrorBlock(
                state = state,
                callbacks = callbacks,
                messageColor = Color(0xFFFF8A80),
            )

            Spacer(modifier = Modifier.height(4.dp))

            AbLoopRow(
                abLoop = state.abLoop,
                callbacks = callbacks,
                textColor = FrostTokens.Muted,
                buttonColor = song,
            )

            // Transport: plain prev/next, frosted circular play button.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = callbacks.onPrevious,
                    modifier = Modifier.size(56.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipPrevious,
                        contentDescription = "Previous",
                        tint = FrostTokens.Ink,
                        modifier = Modifier.size(32.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(FrostTokens.PlayButtonSize)
                        .shadow(12.dp, CircleShape)
                        .clip(CircleShape)
                        .background(FrostTokens.GlassTop, CircleShape)
                        .border(1.5.dp, FrostTokens.IceFrame, CircleShape)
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
                        tint = song,
                        modifier = Modifier.size(40.dp),
                    )
                }
                IconButton(
                    onClick = callbacks.onNext,
                    modifier = Modifier.size(56.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = "Next",
                        tint = FrostTokens.Ink,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }

            // Fix/player-audio (#159): 10-second seek buttons.
            if (state.showSeekButtons) {
                SeekStepButtonsRow(
                    onSeekBack10 = callbacks.onSeekBack10,
                    onSeekForward10 = callbacks.onSeekForward10,
                    tint = FrostTokens.Ink,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Five frosted pills: Queue / Lyrics / Download / Timer / EQ.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FrostToolPill(
                    accent = song,
                    label = "Queue",
                    icon = Icons.AutoMirrored.Filled.QueueMusic,
                    selected = panel == FrostPanel.QUEUE,
                    onAction = {
                        panel = if (panel == FrostPanel.QUEUE) {
                            FrostPanel.NONE
                        } else {
                            FrostPanel.QUEUE
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                // Show lyrics (Echo #86): the Lyrics pill is hidden
                // when the setting is off.
                if (state.showLyrics) {
                    FrostToolPill(
                        accent = song,
                        label = "Lyrics",
                        icon = Icons.Filled.MusicNote,
                        selected = panel == FrostPanel.LYRICS,
                        onAction = {
                            panel = if (panel == FrostPanel.LYRICS) {
                                FrostPanel.NONE
                            } else {
                                FrostPanel.LYRICS
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                FrostToolPill(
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
                    selected = false,
                    onAction = callbacks.onDownloadAction,
                    modifier = Modifier.weight(1f),
                )
                FrostToolPill(
                    accent = song,
                    label = "Timer",
                    icon = Icons.Filled.Timer,
                    selected = false,
                    onAction = callbacks.onOpenTimer,
                    modifier = Modifier.weight(1f),
                )
                FrostToolPill(
                    accent = song,
                    label = "EQ",
                    icon = Icons.Filled.Equalizer,
                    selected = false,
                    onAction = callbacks.onOpenEq,
                    modifier = Modifier.weight(1f),
                )
            }

            if (state.showVolumeSlider) {
                Spacer(modifier = Modifier.height(8.dp))
                VolumeSlider(
                    iconTint = FrostTokens.Ink,
                    sliderColor = song,
                )
            }

            state.codecLabel?.let { label ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = FrostTokens.Muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Inline panel: the queue inside one frosted Up Next card, or the lyrics.
            when (panel) {
                FrostPanel.QUEUE -> {
                    Spacer(modifier = Modifier.height(16.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(FrostTokens.CardRadius))
                            .background(
                                FrostTokens.Glass,
                                RoundedCornerShape(FrostTokens.CardRadius),
                            )
                            .border(
                                1.dp,
                                FrostTokens.FrostBorder,
                                RoundedCornerShape(FrostTokens.CardRadius),
                            )
                            .padding(12.dp),
                    ) {
                        Text(
                            text = "UP NEXT",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 2.sp,
                            ),
                            color = FrostTokens.Muted,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(
                                FrostTokens.QueueRowGap,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp),
                        ) {
                            itemsIndexed(
                                state.queue,
                                key = { _, item -> item.videoId },
                            ) { index, item ->
                                FrostQueueRow(
                                    track = item,
                                    isCurrent = index == state.currentIndex,
                                    onClick = { callbacks.onPlayQueueAt(index) },
                                )
                            }
                        }
                    }
                }
                FrostPanel.LYRICS -> {
                    Spacer(modifier = Modifier.height(16.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .clip(RoundedCornerShape(FrostTokens.CardRadius))
                            .background(
                                FrostTokens.Glass,
                                RoundedCornerShape(FrostTokens.CardRadius),
                            )
                            .border(
                                1.dp,
                                FrostTokens.FrostBorder,
                                RoundedCornerShape(FrostTokens.CardRadius),
                            )
                            .padding(12.dp),
                    ) {
                        LyricsSheetContent(
                            positionMs = state.positionMs,
                            onOpenKaraoke = { panel = FrostPanel.NONE },
                        )
                    }
                }
                FrostPanel.NONE -> Unit
            }
        }
    }
}

/** One frosted glass pill (Queue / Lyrics / Download / Timer / EQ). */
@Composable
private fun FrostToolPill(
    accent: Color,
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(64.dp)
            .clip(RoundedCornerShape(FrostTokens.CardRadius))
            .background(
                if (selected) {
                    FrostTokens.GlassTop
                } else {
                    FrostTokens.Glass
                },
                RoundedCornerShape(FrostTokens.CardRadius),
            )
            .border(
                1.dp,
                if (selected) {
                    FrostTokens.IceFrame
                } else {
                    FrostTokens.FrostBorder
                },
                RoundedCornerShape(FrostTokens.CardRadius),
            )
            .clickable(onClick = onAction),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) {
                    accent
                } else {
                    FrostTokens.Ink
                },
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) {
                    accent
                } else {
                    FrostTokens.Ink
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

package com.mozammil.verieon.ui.aurora

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.domain.player.RepeatMode
import com.mozammil.verieon.model.DownloadStatus
import com.mozammil.verieon.ui.common.SongOverflowMenu
import com.mozammil.verieon.ui.player.AbLoopRow
import com.mozammil.verieon.ui.player.LikeButtonWithBurst
import com.mozammil.verieon.ui.player.PlaybackErrorBlock
import com.mozammil.verieon.ui.player.PlayerStyleCallbacks
import com.mozammil.verieon.ui.player.PlayerStyleState
import com.mozammil.verieon.ui.player.VolumeSlider
import com.mozammil.verieon.ui.player.formatTime
import com.mozammil.verieon.ui.player.reduceMotionRequested
import com.mozammil.verieon.ui.player.reduceTransparencyRequested
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Aurora player (redesign Stage 2, Direction 2 — AURORA).
 *
 * Full-screen aurora (artwork palette + Mood Dial offset, slow
 * drift). Artwork is a large rounded card (24 dp, soft shadow) that
 * gently scales up ~2% while playing and settles when paused. Title
 * in large serif, artist in small caps. The seek bar is a glowing
 * hairline brightening at the playhead, with elapsed / remaining
 * times. Big gold play disc, prev/next as glass circles,
 * shuffle/repeat as small glass pills that fill gold when active.
 * Queue / Lyrics / Download / Timer / EQ are glass pills — tapping
 * Lyrics replaces the artwork card with the ribbon lyrics view on
 * the same screen (crossfade, no separate sheet); tapping Queue
 * slides up the frosted glass sheet ([QueueSheet], owned by
 * [com.mozammil.verieon.ui.player.NowPlayingScreen]).
 *
 * Own code only — the layout is Verieon's; the breathing artwork and
 * artwork-derived gradient are ideas from Apple Music, recombined
 * here with the Mood Dial and ribbon lyrics.
 */
@Composable
fun AuroraPlayerStyle(
    state: PlayerStyleState,
    callbacks: PlayerStyleCallbacks,
    modifier: Modifier = Modifier,
) {
    val track = state.track
    // Per-song colours (30 Nov 2026): the CONTROL accents follow
    // the playing song's artwork colour — like button, seek bar,
    // play disc, shuffle/repeat pills, action pills, volume
    // slider. The skin keeps its aurora layout + glass; only the
    // accent changes per song. Fallback is the skin accent.
    val song = state.artColor
    val onSong = state.onArtColor
    var sliderPosition by remember { mutableStateOf<Float?>(null) }
    var artworkUrl by remember(track.videoId, track.thumbnailUrl) {
        mutableStateOf(state.hiresArtworkUrl)
    }
    // Lyrics live on this screen: tapping the Lyrics pill swaps the
    // artwork card for the ribbon view (crossfade), never a sheet.
    var showLyrics by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val reduceMotion = reduceMotionRequested(context)
    val reduceTransparency = reduceTransparencyRequested(context)
    val contentScale = if (state.cropArtwork) ContentScale.Crop else ContentScale.Fit
    val cornerShape = RoundedCornerShape(AuroraTokens.PlayerArtRadius)
    // Breathing artwork: ~2% larger while playing, settling on pause.
    // Reduced motion holds it still at full size.
    val artScaleTarget = if (state.isPlaying && !reduceMotion) 1.02f else 1f
    val artScale by animateFloatAsState(
        targetValue = artScaleTarget,
        animationSpec = tween(
            durationMillis = DesignTokens.AmbientCrossfadeMs,
            easing = DesignTokens.StandardEasing,
        ),
        label = "auroraArtBreath",
    )

    Box(modifier = modifier.fillMaxSize()) {
        AuroraBackground(
            palette = state.auroraPalette,
            moodOffset = state.moodOffset,
            reduceMotion = reduceMotion,
            reduceTransparency = reduceTransparency,
        )
        // Readability scrim: the aurora is bright, the text is white.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.18f)),
        )

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val artSize = minOf(maxWidth * 0.92f, maxHeight * 0.40f, 340.dp)

            Column(
                modifier = Modifier
                    .fillMaxSize()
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
                            tint = Color.White,
                        )
                    }
                    Text(
                        text = "Now Playing",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                    )
                    // Verdict fix (30 Nov 2026): the song-options
                    // control was gone from the player header (back
                    // + "Now Playing" + Mood Dial only). The ⋮ opens
                    // the existing song menu for the current track
                    // (Like / Add to playlist / Download) — the same
                    // menu track rows use, no new menu invented.
                    SongOverflowMenu(track = track)
                    // The Mood Dial, top right — the glowing dial
                    // from the mockup. Same component as Home.
                    MoodDialButton()
                }

                // Artwork card OR ribbon lyrics, same slot, crossfade.
                // Show lyrics on player (Echo #87): when off, the
                // ribbon never opens — the Lyrics pill below is
                // hidden too, so there is no dead entry point.
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedContent(
                        targetState = showLyrics && state.showLyricsOnPlayer,
                        transitionSpec = {
                            fadeIn(
                                tween(
                                    DesignTokens.TransitionAnimationMs,
                                    easing = DesignTokens.StandardEasing,
                                ),
                            ) togetherWith fadeOut(
                                tween(
                                    DesignTokens.TransitionAnimationMs,
                                    easing = DesignTokens.StandardEasing,
                                ),
                            )
                        },
                        label = "auroraArtworkLyrics",
                    ) { lyricsVisible ->
                        if (lyricsVisible) {
                            RibbonLyricsView(
                                positionMs = state.positionMs,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else if (!state.hideThumbnail) {
                            AsyncImage(
                                model = artworkUrl,
                                contentDescription = "Album artwork for ${track.title}",
                                contentScale = contentScale,
                                onError = {
                                    ArtworkUrls.fallbackArtworkUrl(artworkUrl)?.let { fallback ->
                                        if (fallback != artworkUrl) artworkUrl = fallback
                                    }
                                },
                                modifier = Modifier
                                    .size(artSize)
                                    .graphicsLayer {
                                        scaleX = artScale
                                        scaleY = artScale
                                    }
                                    .shadow(16.dp, cornerShape)
                                    .clip(cornerShape),
                            )
                        } else {
                            Spacer(modifier = Modifier.size(artSize))
                        }
                    }
                }

                // Title in large serif, artist in small caps, like at the side.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            // titleLarge is the serif display face.
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = track.artist.uppercase(),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                letterSpacing = 2.sp,
                            ),
                            color = Color.White.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!track.album.isNullOrBlank()) {
                            Text(
                                text = track.album,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.65f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    LikeButtonWithBurst(
                        isLiked = state.isLiked,
                        artColor = song,
                        onToggleLike = callbacks.onToggleLike,
                    )
                }

                PlaybackErrorBlock(
                    state = state,
                    callbacks = callbacks,
                    messageColor = Color(0xFFFF8A80),
                )

                Spacer(modifier = Modifier.height(12.dp))

                AuroraSeekBar(
                    accent = song,
                    positionMs = state.positionMs,
                    durationMs = state.durationMs,
                    sliderPosition = sliderPosition,
                    onSliderChange = { sliderPosition = it },
                    onSeekFinished = {
                        sliderPosition?.let { callbacks.onSeekTo(it.toLong()) }
                        sliderPosition = null
                    },
                )

                AbLoopRow(
                    abLoop = state.abLoop,
                    callbacks = callbacks,
                    textColor = Color.White.copy(alpha = 0.75f),
                    buttonColor = song,
                )

                Spacer(modifier = Modifier.height(4.dp))

                // Transport: glass prev/next circles, big gold play disc.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AuroraGlassCircleButton(
                        icon = Icons.Filled.SkipPrevious,
                        description = "Previous",
                        onClick = callbacks.onPrevious,
                    )
                    Surface(
                        color = song,
                        shape = CircleShape,
                        shadowElevation = 12.dp,
                        modifier = Modifier.size(76.dp),
                    ) {
                        IconButton(
                            onClick = callbacks.onTogglePlayPause,
                            modifier = Modifier.fillMaxSize(),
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
                    }
                    AuroraGlassCircleButton(
                        icon = Icons.Filled.SkipNext,
                        description = "Next",
                        onClick = callbacks.onNext,
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Shuffle / repeat as small glass pills, gold when active.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    AuroraTogglePill(
                        accent = song,
                        onAccent = onSong,
                        label = "Shuffle",
                        icon = Icons.Filled.Shuffle,
                        active = state.shuffleEnabled,
                        onClick = callbacks.onToggleShuffle,
                    )
                    Spacer(modifier = Modifier.size(12.dp))
                    AuroraTogglePill(
                        accent = song,
                        onAccent = onSong,
                        label = when (state.repeatMode) {
                            RepeatMode.OFF -> "Repeat"
                            RepeatMode.ONE -> "Repeat 1"
                            RepeatMode.ALL -> "Repeat all"
                        },
                        icon = when (state.repeatMode) {
                            RepeatMode.ONE -> Icons.Filled.RepeatOne
                            else -> Icons.Filled.Repeat
                        },
                        active = state.repeatMode != RepeatMode.OFF,
                        onClick = callbacks.onCycleRepeatMode,
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Queue / Lyrics / Download / Timer / EQ as glass pills.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    AuroraActionPill(
                        accent = song,
                        onAccent = onSong,
                        label = "Queue",
                        icon = Icons.AutoMirrored.Filled.QueueMusic,
                        active = false,
                        onClick = callbacks.onOpenQueue,
                    )
                    // Show lyrics on player (Echo #87): the inline
                    // ribbon pill is hidden when the setting is off.
                    if (state.showLyricsOnPlayer) {
                        AuroraActionPill(
                            accent = song,
                            onAccent = onSong,
                            label = "Lyrics",
                            icon = Icons.Filled.MusicNote,
                            active = showLyrics,
                            onClick = { showLyrics = !showLyrics },
                        )
                    }
                    AuroraActionPill(
                        accent = song,
                        onAccent = onSong,
                        label = when (state.downloadState?.status) {
                            DownloadStatus.COMPLETED -> "Downloaded"
                            DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> "Downloading"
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
                        active = state.downloadState?.status == DownloadStatus.COMPLETED,
                        onClick = callbacks.onDownloadAction,
                    )
                    AuroraActionPill(
                        accent = song,
                        onAccent = onSong,
                        label = "Timer",
                        icon = Icons.Filled.Timer,
                        active = false,
                        onClick = callbacks.onOpenTimer,
                    )
                    AuroraActionPill(
                        accent = song,
                        onAccent = onSong,
                        label = "EQ",
                        icon = Icons.Filled.Equalizer,
                        active = false,
                        onClick = callbacks.onOpenEq,
                    )
                }

                if (state.showVolumeSlider) {
                    Spacer(modifier = Modifier.height(8.dp))
                    VolumeSlider(
                        iconTint = Color.White,
                        sliderColor = song,
                    )
                }

                state.codecLabel?.let { label ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/**
 * Glowing hairline seek bar: a thin gold line that brightens at the
 * playhead, with elapsed / remaining times in small numerals.
 */
@Composable
private fun AuroraSeekBar(
    accent: Color,
    positionMs: Long,
    durationMs: Long,
    sliderPosition: Float?,
    onSliderChange: (Float) -> Unit,
    onSeekFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        val duration = durationMs.coerceAtLeast(0L)
        val displayedPosition = sliderPosition ?: positionMs.toFloat()
        Slider(
            value = displayedPosition.coerceIn(0f, duration.toFloat().coerceAtLeast(1f)),
            onValueChange = onSliderChange,
            onValueChangeFinished = onSeekFinished,
            valueRange = 0f..duration.toFloat().coerceAtLeast(1f),
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = Color.White.copy(alpha = 0.25f),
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
                color = Color.White.copy(alpha = 0.85f),
            )
            val remaining = (duration - (sliderPosition?.toLong() ?: positionMs))
                .coerceAtLeast(0L)
            Text(
                text = "-${formatTime(remaining)}",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.85f),
            )
        }
    }
}

/** Prev/next as a glass circle (frosted fill + hairline border). */
@Composable
private fun AuroraGlassCircleButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f), CircleShape)
            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = Color.White,
            modifier = Modifier.size(30.dp),
        )
    }
}

/** Shuffle / repeat pill: glass by default, solid gold when active. */
@Composable
private fun AuroraTogglePill(
    label: String,
    icon: ImageVector,
    active: Boolean,
    accent: Color,
    onAccent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .then(
                if (active) {
                    Modifier.background(accent, RoundedCornerShape(16.dp))
                } else {
                    Modifier
                        .background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) onAccent else Color.White,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = if (active) onAccent else Color.White,
        )
    }
}

/** One Queue / Lyrics / Download / Timer / EQ glass pill. */
@Composable
private fun AuroraActionPill(
    label: String,
    icon: ImageVector,
    active: Boolean,
    accent: Color,
    onAccent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .then(
                if (active) {
                    Modifier.background(accent, RoundedCornerShape(16.dp))
                } else {
                    Modifier
                        .background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) onAccent else Color.White,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) onAccent else Color.White,
        )
    }
}

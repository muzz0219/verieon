package com.mozammil.verieon.ui.neon

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.domain.player.RepeatMode
import com.mozammil.verieon.model.PlayerSliderStyle
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.formatDuration
import com.mozammil.verieon.ui.player.PlayerStyleCallbacks
import com.mozammil.verieon.ui.player.PlayerStyleState
import com.mozammil.verieon.ui.player.StyledSeekTrack
import com.mozammil.verieon.ui.player.SeekStepButtonsRow
import com.mozammil.verieon.ui.player.VolumeSlider
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Neon Grid player (redesign Stage 4 — NEON GRID).
 *
 * The reference mockup, rebuilt as a player: black + cyan grid,
 * the "NOW PLAYING" mono header, the artwork in an angular
 * double frame (cyan outer, magenta inner), magenta mono title,
 * cyan mono artist, a cyan seek line with mono times, the glowing
 * cyan-ring play button (filled cyan disc, black triangle),
 * shuffle / repeat in magenta, and a cyan waveform strip under
 * the transport. Queue / Lyrics / Timer / EQ stay in
 * [com.mozammil.verieon.ui.player.NowPlayingScreen] and open
 * through the same callbacks as every other style.
 *
 * Own code only.
 */
@Composable
fun NeonPlayerStyle(
    state: PlayerStyleState,
    callbacks: PlayerStyleCallbacks,
    modifier: Modifier = Modifier,
) {
    val track = state.track
    // Per-song colours (30 Nov 2026): the CONTROL accents follow
    // the playing song's artwork colour — seek bar, transport,
    // play disc, shuffle/repeat, download, retry, volume slider.
    // The neon grid frame, header wordmark and magenta secondary
    // stay Neon. Fallback is the skin accent.
    val song = state.artColor
    val onSong = state.onArtColor
    val durationMs = state.durationMs.coerceAtLeast(0L)
    val progress = if (durationMs > 0L) {
        (state.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    var sliderValue by remember(progress) { mutableFloatStateOf(progress) }
    val scrollState = rememberScrollState()

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(NeonTokens.Background),
        )
        NeonGridBackground()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to state.artColor.copy(alpha = 0.18f),
                        0.45f to Color.Transparent,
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
            // ---- Header: back / NOW PLAYING / queue ----
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = callbacks.onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = song,
                    )
                }
                Text(
                    text = "NOW PLAYING",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 3.sp,
                    ),
                    color = NeonTokens.Cyan,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                IconButton(onClick = callbacks.onOpenQueue) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = "Open queue",
                        tint = song,
                    )
                }
            }

            // ---- Queue position, real data only ----
            if (state.queue.isNotEmpty()) {
                Text(
                    text = "TRACK — %02d/%02d".format(
                        (state.currentIndex + 1).coerceAtLeast(1),
                        state.queue.size,
                    ),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 2.sp,
                    ),
                    color = NeonTokens.CyanText,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // ---- Artwork in the angular double frame ----
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .clip(NeonTokens.FrameCut)
                    .background(NeonTokens.Panel, NeonTokens.FrameCut)
                    .border(2.dp, NeonTokens.Cyan, NeonTokens.FrameCut)
                    .padding(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .border(1.dp, NeonTokens.Magenta, NeonTokens.CardCut)
                        .padding(6.dp),
                ) {
                    Artwork(
                        url = state.hiresArtworkUrl ?: track.thumbnailUrl,
                        videoId = track.videoId,
                        sizePx = ArtworkUrls.HERO_SIZE,
                        cornerRadiusDp = 0.dp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // ---- Title / artist ----
            Text(
                text = track.title.uppercase(),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                ),
                color = NeonTokens.Magenta,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            if (track.artist.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = track.artist.uppercase(),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 2.sp,
                    ),
                    color = NeonTokens.CyanText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // ---- Seek ----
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
                        onValueChange = { sliderValue = it },
                        onValueChangeFinished = {
                            callbacks.onSeekTo((sliderValue * durationMs).toLong())
                        },
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = song,
                            activeTrackColor = song,
                            inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    StyledSeekTrack(
                        positionMs = state.positionMs,
                        durationMs = durationMs,
                        sliderPosition = sliderValue * durationMs,
                        onSliderChange = {
                            sliderValue = it / durationMs.toFloat().coerceAtLeast(1f)
                        },
                        onSeekFinished = {
                            callbacks.onSeekTo((sliderValue * durationMs).toLong())
                        },
                        artColor = song,
                        wavy = state.sliderStyle == PlayerSliderStyle.WAVY ||
                            state.squigglySlider,
                        inactiveColor = Color.White.copy(alpha = 0.25f),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = formatDuration(state.positionMs / 1000),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = NeonTokens.CyanText,
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = formatDuration(durationMs / 1000),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = NeonTokens.MagentaText,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // ---- Transport ----
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = callbacks.onToggleShuffle) {
                    Icon(
                        imageVector = Icons.Filled.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (state.shuffleEnabled) {
                            song
                        } else {
                            NeonTokens.Magenta.copy(alpha = 0.8f)
                        },
                        modifier = Modifier.size(28.dp),
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = callbacks.onPrevious) {
                    Icon(
                        imageVector = Icons.Filled.SkipPrevious,
                        contentDescription = "Previous",
                        tint = song,
                        modifier = Modifier.size(40.dp),
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                // Glowing cyan ring play button.
                Box(
                    modifier = Modifier
                        .size(NeonTokens.PlayButtonSize)
                        .shadow(16.dp, androidx.compose.foundation.shape.CircleShape)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(song, androidx.compose.foundation.shape.CircleShape)
                        .border(
                            2.dp,
                            Color.White.copy(alpha = 0.6f),
                            androidx.compose.foundation.shape.CircleShape,
                        )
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
                        modifier = Modifier.size(40.dp),
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(onClick = callbacks.onNext) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = "Next",
                        tint = song,
                        modifier = Modifier.size(40.dp),
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = callbacks.onCycleRepeatMode) {
                    Icon(
                        imageVector = if (state.repeatMode == RepeatMode.ONE) {
                            Icons.Filled.RepeatOne
                        } else {
                            Icons.Filled.Repeat
                        },
                        contentDescription = "Repeat",
                        tint = if (state.repeatMode == RepeatMode.OFF) {
                            NeonTokens.Magenta.copy(alpha = 0.8f)
                        } else {
                            song
                        },
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            // Fix/player-audio (#159): 10-second seek buttons.
            if (state.showSeekButtons) {
                SeekStepButtonsRow(
                    onSeekBack10 = callbacks.onSeekBack10,
                    onSeekForward10 = callbacks.onSeekForward10,
                    tint = song,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // ---- Waveform strip + like / download ----
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(NeonTokens.CardCut)
                    .background(NeonTokens.Panel, NeonTokens.CardCut)
                    .border(1.dp, NeonTokens.LineMagenta, NeonTokens.CardCut)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Column {
                    NeonWaveformStrip(
                        seed = track.videoId,
                        isPlaying = state.isPlaying,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = callbacks.onToggleLike) {
                            Icon(
                                imageVector = if (state.isLiked) {
                                    Icons.Filled.Favorite
                                } else {
                                    Icons.Filled.FavoriteBorder
                                },
                                contentDescription = if (state.isLiked) {
                                    "Unlike"
                                } else {
                                    "Like"
                                },
                                tint = NeonTokens.Magenta,
                            )
                        }
                        IconButton(onClick = callbacks.onDownloadAction) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = "Download",
                                tint = song,
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = "QUEUE // LYRICS // FX",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 2.sp,
                            ),
                            color = Color.White.copy(alpha = 0.6f),
                        )
                    }
                }
            }

            if (state.error != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = state.error!!,
                    style = MaterialTheme.typography.bodyMedium,
                    color = NeonTokens.MagentaText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                state.errorCodeText?.let { code ->
                    Text(
                        text = code,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = Color.White.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = callbacks.onRetryPlayback,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = song,
                        contentColor = onSong,
                    ),
                    shape = NeonTokens.ChipCut,
                ) { Text("Retry") }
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


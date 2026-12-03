package com.mozammil.verieon.ui.waveform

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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mozammil.verieon.domain.player.RepeatMode
import com.mozammil.verieon.model.PlayerSliderStyle
import com.mozammil.verieon.ui.common.formatDuration
import com.mozammil.verieon.ui.player.PlayerStyleCallbacks
import com.mozammil.verieon.ui.player.PlayerStyleState
import com.mozammil.verieon.ui.player.StyledSeekTrack
import com.mozammil.verieon.ui.player.SeekStepButtonsRow
import com.mozammil.verieon.ui.player.VolumeSlider
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Waveform Live player (redesign Stage 4 — WAVEFORM LIVE).
 *
 * The reference mockup, rebuilt as a player: a full-screen live
 * waveform (the current track's seeded bars, pulsing while it
 * plays, frozen when paused), "NOW PLAYING" in green small caps,
 * a bold white title, the artist in green small caps, the glowing
 * green ring play button, and Up Next rows with mini waveform
 * icons instead of artwork. Queue / Lyrics / Timer / EQ stay in
 * [com.mozammil.verieon.ui.player.NowPlayingScreen] and open
 * through the same callbacks as every other style.
 *
 * The waveform is a visual pulse driven by playback state —
 * never a claim of live audio analysis.
 *
 * Own code only.
 */
@Composable
fun WaveformPlayerStyle(
    state: PlayerStyleState,
    callbacks: PlayerStyleCallbacks,
    modifier: Modifier = Modifier,
) {
    val track = state.track
    // Per-song colours (30 Nov 2026): the CONTROL accents follow
    // the playing song's artwork colour — seek slider, play ring
    // + glyph, shuffle/repeat, like, retry, volume slider, header
    // icons. The live waveform bars and the top wash stay
    // Waveform green (the skin's signature). Fallback is the skin
    // accent.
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
    val upNext = remember(state.queue, state.currentIndex) {
        state.queue.drop(state.currentIndex + 1).take(3)
    }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(WaveformTokens.Background),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to WaveformTokens.Green.copy(alpha = 0.10f),
                        0.4f to Color.Transparent,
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
            // ---- Header ----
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
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = callbacks.onOpenQueue) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = "Open queue",
                        tint = song,
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "NOW PLAYING",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 3.sp,
                ),
                color = WaveformTokens.GreenText,
            )
            Spacer(modifier = Modifier.height(16.dp))

            // ---- The live waveform ----
            WaveformBars(
                seed = track.videoId,
                isPlaying = state.isPlaying,
                barCount = 64,
                height = 240.dp,
                barWidth = 3.dp,
                gap = 3.dp,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(16.dp))

            // ---- Title / artist ----
            Text(
                text = track.title,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = Color.White,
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
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 2.sp,
                    ),
                    color = WaveformTokens.GreenText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // ---- Glowing green ring play button ----
            Box(
                modifier = Modifier
                    .size(WaveformTokens.PlayButtonSize)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .border(
                        2.dp,
                        song,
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
                    tint = song,
                    modifier = Modifier.size(44.dp),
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
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.8f),
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = formatDuration(durationMs / 1000),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.8f),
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
                            Color.White.copy(alpha = 0.6f)
                        },
                        modifier = Modifier.size(28.dp),
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = callbacks.onPrevious) {
                    Icon(
                        imageVector = Icons.Filled.SkipPrevious,
                        contentDescription = "Previous",
                        tint = Color.White,
                        modifier = Modifier.size(40.dp),
                    )
                }
                Spacer(modifier = Modifier.width(16.dp))
                IconButton(onClick = callbacks.onNext) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = "Next",
                        tint = Color.White,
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
                            Color.White.copy(alpha = 0.6f)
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
                    tint = Color.White,
                )
            }

            // ---- Like / download ----
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = callbacks.onToggleLike) {
                    Icon(
                        imageVector = if (state.isLiked) {
                            Icons.Filled.Favorite
                        } else {
                            Icons.Filled.FavoriteBorder
                        },
                        contentDescription = if (state.isLiked) "Unlike" else "Like",
                        tint = if (state.isLiked) song else Color.White.copy(alpha = 0.7f),
                    )
                }
                IconButton(onClick = callbacks.onDownloadAction) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = "Download",
                        tint = Color.White,
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                // Show lyrics (Echo #86): the LYRICS button is
                // hidden when the setting is off.
                if (state.showLyrics) {
                    IconButton(onClick = callbacks.onOpenLyrics) {
                        Text(
                            text = "LYRICS",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 2.sp,
                            ),
                            color = WaveformTokens.GreenText,
                        )
                    }
                }
            }

            if (state.error != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = state.error!!,
                    style = MaterialTheme.typography.bodyMedium,
                    color = WaveformTokens.GreenText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                state.errorCodeText?.let { code ->
                    Text(
                        text = code,
                        style = MaterialTheme.typography.bodySmall,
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
                ) { Text("Retry") }
            }

            if (state.showVolumeSlider) {
                Spacer(modifier = Modifier.height(8.dp))
                VolumeSlider(
                    iconTint = Color.White,
                    sliderColor = song,
                )
            }

            // ---- Up Next (mini waveform icons, as in the mockup) ----
            if (upNext.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "UP NEXT",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 2.sp,
                    ),
                    color = WaveformTokens.GreenText,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                )
                upNext.forEachIndexed { offset, nextTrack ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                callbacks.onPlayQueueAt(state.currentIndex + 1 + offset)
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MiniWaveformIcon(
                            seed = nextTrack.videoId,
                            isPlaying = false,
                            modifier = Modifier.size(48.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                nextTrack.title,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (nextTrack.artist.isNotBlank()) {
                                Text(
                                    nextTrack.artist.uppercase(),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        letterSpacing = 1.sp,
                                    ),
                                    color = WaveformTokens.GreenText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        nextTrack.durationSeconds?.let { seconds ->
                            Text(
                                text = formatDuration(seconds),
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.8f),
                            )
                        }
                    }
                }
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


package com.mozammil.verieon.ui.ytmusic

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.mozammil.verieon.domain.player.RepeatMode
import com.mozammil.verieon.ui.player.LikeButtonWithBurst
import com.mozammil.verieon.ui.player.PlaybackErrorBlock
import com.mozammil.verieon.ui.player.PlayerActionsRow
import com.mozammil.verieon.ui.player.PlayerStyleCallbacks
import com.mozammil.verieon.ui.player.PlayerStyleState
import com.mozammil.verieon.ui.player.SeekBarSection

/**
 * YouTube Music full player (boss order, 17 Dec 2026) — the YT
 * Music Now Playing look in our own code: black canvas, Song/Video
 * pill, big square art, title + artist, thin white progress,
 * shuffle / prev / BIG white circular play / next / repeat, and
 * the Up Next / Lyrics / Related tab strip at the bottom.
 */
@Composable
fun YtMusicPlayerStyle(
    state: PlayerStyleState,
    callbacks: PlayerStyleCallbacks,
    modifier: Modifier = Modifier,
) {
    val track = state.track
    val durationMs = state.durationMs.coerceAtLeast(0L)
    // In-progress scrub fraction, or null while not scrubbing —
    // same contract as the other slider styles.
    var sliderPosition by remember { mutableStateOf<Float?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to state.artColor.copy(alpha = 0.35f),
                    0.35f to YtMusicTokens.Background,
                    1f to YtMusicTokens.Background,
                ),
            )
            .padding(horizontal = 24.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Top row: down chevron (back) + "Now Playing".
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = callbacks.onBack,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = "Back",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp),
                )
            }
            Text(
                text = "Song  •  Video",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp,
                ),
                color = YtMusicTokens.TextGrey,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.size(48.dp))
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Big square art.
        AsyncImage(
            model = state.hiresArtworkUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(8.dp)),
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Title + artist, heart at the right (YT Music layout).
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                    ),
                    color = YtMusicTokens.TextWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 16.sp,
                    ),
                    color = YtMusicTokens.TextGrey,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            LikeButtonWithBurst(
                isLiked = state.isLiked,
                artColor = Color.White,
                onToggleLike = callbacks.onToggleLike,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Thin white progress slider (YT Music slider is white).
        SeekBarSection(
            positionMs = state.positionMs,
            durationMs = durationMs,
            sliderPosition = sliderPosition,
            onSliderChange = { sliderPosition = it },
            onSeekFinished = {
                sliderPosition?.let { callbacks.onSeekTo(it.toLong()) }
                sliderPosition = null
            },
            artColor = Color.White,
            inactiveColor = Color.White.copy(alpha = 0.3f),
            labelColor = YtMusicTokens.TextGrey,
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Transport: shuffle, prev, BIG green circular play button,
        // next, repeat. Shuffle / repeat turn green when on.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = callbacks.onToggleShuffle,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Shuffle,
                    contentDescription = "Shuffle",
                    tint = if (state.shuffleEnabled) {
                        Color.White
                    } else {
                        Color.White
                    },
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            IconButton(
                onClick = callbacks.onPrevious,
                modifier = Modifier.size(56.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipPrevious,
                    contentDescription = "Previous",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp),
                )
            }
            // The signature green circle.
            androidx.compose.foundation.layout.Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color.White)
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
                    tint = Color.Black,
                    modifier = Modifier.size(36.dp),
                )
            }
            IconButton(
                onClick = callbacks.onNext,
                modifier = Modifier.size(56.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipNext,
                    contentDescription = "Next",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp),
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            IconButton(
                onClick = callbacks.onCycleRepeatMode,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = if (state.repeatMode == RepeatMode.ONE) {
                        Icons.Filled.RepeatOne
                    } else {
                        Icons.Filled.Repeat
                    },
                    contentDescription = "Repeat",
                    tint = if (state.repeatMode != RepeatMode.OFF) {
                        Color.White
                    } else {
                        Color.White
                    },
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        PlaybackErrorBlock(
            state = state,
            callbacks = callbacks,
            messageColor = Color.White,
        )

        PlayerActionsRow(
            callbacks = callbacks,
            downloadState = state.downloadState,
            tint = YtMusicTokens.TextGrey,
            labelColor = YtMusicTokens.TextGrey,
            videoId = track.videoId,
            showLyrics = state.showLyrics,
        )

        state.codecLabel?.let { codec ->
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = codec,
                style = MaterialTheme.typography.bodySmall,
                color = YtMusicTokens.TextGrey,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // YT Music bottom tab strip: Up Next / Lyrics / Related.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly,
        ) {
            listOf("Up Next", "Lyrics", "Related").forEachIndexed { i, label ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal,
                        ),
                        color = if (i == 0) Color.White else YtMusicTokens.TextGrey,
                        modifier = Modifier
                            .clickable {
                                if (i == 0) callbacks.onOpenQueue()
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                    if (i == 0) {
                        Box(
                            modifier = Modifier
                                .size(width = 36.dp, height = 2.dp)
                                .background(Color.White),
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

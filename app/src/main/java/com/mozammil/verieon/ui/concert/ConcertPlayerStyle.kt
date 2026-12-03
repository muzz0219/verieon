package com.mozammil.verieon.ui.concert

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimationRepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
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
import com.mozammil.verieon.ui.player.PlaybackErrorBlock
import com.mozammil.verieon.ui.player.PlayerStyleCallbacks
import com.mozammil.verieon.ui.player.PlayerStyleState
import com.mozammil.verieon.ui.player.SeekStepButtonsRow
import com.mozammil.verieon.ui.player.VolumeSlider
import com.mozammil.verieon.ui.player.formatTime
import com.mozammil.verieon.ui.player.seekBarGestures
import com.mozammil.verieon.ui.theme.DesignTokens
import kotlin.math.roundToInt

/**
 * Concert player (redesign Stage 4 — CONCERT STAGE).
 *
 * The reference mockup as a player: amber and purple stage-light
 * beams over dark red, the "LIVE • CONCERT MODE" header, the
 * artwork as an ornate gold-framed poster, the big condensed
 * white title, the amber dotted progress line (tap or drag to seek), the
 * glowing amber ring play button, and the crowd silhouette along
 * the bottom. No invented numbers: the subtitle is the real
 * artist only — there is no live-listener data in the app, so no
 * "listening now" line is shown. Queue / Lyrics / Download /
 * Timer / EQ are five small stage chips; the shared sheets open
 * through the same callbacks as every other style.
 *
 * Own code only. The queue / timer / EQ sheets stay in
 * [com.mozammil.verieon.ui.player.NowPlayingScreen] and open through
 * the same callbacks as every other style.
 */

private const val POSTER_HEIGHT_DP = 320

@Composable
fun ConcertPlayerStyle(
    state: PlayerStyleState,
    callbacks: PlayerStyleCallbacks,
    modifier: Modifier = Modifier,
) {
    val track = state.track
    // Per-song colours (30 Nov 2026): the CONTROL accents follow
    // the playing song's artwork colour — dotted seek, play ring,
    // shuffle/repeat, tool chips, volume slider, A-B loop. The
    // stage beams, LIVE badge and like heart stay Concert red/
    // amber (stage identity, not controls). Fallback is the skin
    // accent.
    val song = state.artColor
    val durationMs = state.durationMs.coerceAtLeast(0L)
    val progress = if (durationMs > 0L) {
        (state.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    // Phone-verdict fix #4 (30 Nov 2026): the in-progress scrub
    // fraction, or null while not scrubbing — same contract as the
    // Slider skins' sliderPosition. The dotted line and times below
    // show it while a drag is in flight; the seek itself lands on
    // release (see seekBarGestures).
    var scrubProgress by remember { mutableStateOf<Float?>(null) }
    val displayedProgress = scrubProgress ?: progress
    val displayedPositionMs = scrubProgress?.let {
        (it * durationMs).toLong()
    } ?: state.positionMs

    // Phone-verdict fix (30 Nov 2026, screenshot 1000251158):
    // the fixed 320 dp poster + ~548 dp of other fixed content
    // overflowed the bottom sheet on the user's phone, so the
    // Queue / Lyrics / Download / Timer / EQ chips were cut off at
    // the screen bottom and the crowd strip was pushed off-screen.
    // The poster now takes whatever height is left after the rest
    // of the content (header, title, progress, transport, chips,
    // crowd strip, paddings — ~548 dp incl. the codec label — plus
    // a 16 dp safety margin), so the player always fits; on tall
    // screens it stays the full 320 dp. The column also scrolls as
    // a safety net (e.g. when the volume slider is on), and the
    // crowd strip is pinned to the bottom edge outside the
    // scrollable column so it never scrolls away or gets clipped.
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val posterHeight = (maxHeight - 564.dp).coerceIn(160.dp, POSTER_HEIGHT_DP.dp)

        // Warm dark background.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ConcertTokens.Background),
        )
        // Stage-light beams + artwork-tinted glow.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // Amber beam from top-left, widening down.
            val amberBeam = Path().apply {
                moveTo(w * 0.06f, 0f)
                lineTo(w * 0.20f, 0f)
                lineTo(w * 0.52f, h * 0.72f)
                lineTo(w * 0.28f, h * 0.72f)
                close()
            }
            drawPath(amberBeam, ConcertTokens.Amber.copy(alpha = 0.16f))
            // Purple beam from top-right, widening down.
            val purpleBeam = Path().apply {
                moveTo(w * 0.80f, 0f)
                lineTo(w * 0.94f, 0f)
                lineTo(w * 0.72f, h * 0.72f)
                lineTo(w * 0.48f, h * 0.72f)
                close()
            }
            drawPath(purpleBeam, ConcertTokens.PurpleBeam.copy(alpha = 0.16f))
            // Artwork tint wash at the top.
            drawRect(
                brush = Brush.verticalGradient(
                    0f to state.artColor.copy(alpha = 0.20f),
                    0.45f to Color.Transparent,
                ),
                size = size,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DesignTokens.ScreenPadding)
                .padding(
                    top = 8.dp,
                    bottom = 8.dp + ConcertTokens.CrowdStripHeight,
                ),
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
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = Color.White,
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
                        contentDescription = if (state.isLiked) {
                            "Unlike"
                        } else {
                            "Like"
                        },
                        tint = if (state.isLiked) {
                            ConcertTokens.Red
                        } else {
                            Color.White
                        },
                    )
                }
            }

            // "LIVE • CONCERT MODE" badge — the reference header.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(ConcertTokens.Red, CircleShape),
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = "LIVE • CONCERT MODE",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                    ),
                    color = ConcertTokens.RedText,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // ---- The gold-framed poster (adaptive height — see the
            // phone-verdict fix note at the top of this function) ----
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(posterHeight),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.86f)
                        .height(posterHeight)
                        .shadow(16.dp, RoundedCornerShape(ConcertTokens.PlayerPosterRadius))
                        .clip(RoundedCornerShape(ConcertTokens.PlayerPosterRadius))
                        .background(
                            ConcertTokens.GoldFrame,
                            RoundedCornerShape(ConcertTokens.PlayerPosterRadius),
                        )
                        .padding(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .border(
                                1.dp,
                                ConcertTokens.Cream.copy(alpha = 0.7f),
                                RoundedCornerShape(8.dp),
                            )
                            .padding(3.dp),
                    ) {
                        AsyncImage(
                            model = state.hiresArtworkUrl,
                            contentDescription = "Album artwork for ${track.title}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(8.dp)),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // ---- Big condensed title + artist (real data only) ----
            Text(
                text = track.title.uppercase(),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp,
                    fontSize = 30.sp,
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = ConcertTokens.AmberText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(12.dp))

            // ---- Amber dotted progress (tap or drag to seek) ----
            // Appearance core (#55, Dec 2026): hide-the-slider
            // hides the dotted bar (the times below stay).
            if (!state.hidePlayerSlider) {
                ConcertDottedProgress(
                accent = song,
                progress = displayedProgress,
                durationMs = durationMs,
                onScrub = { scrubProgress = it },
                onSeekTo = callbacks.onSeekTo,
                modifier = Modifier.fillMaxWidth(),
            )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatTime(displayedPositionMs),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = Color.White.copy(alpha = 0.85f),
                )
                Text(
                    text = formatTime(durationMs),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = Color.White.copy(alpha = 0.85f),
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
                textColor = Color.White.copy(alpha = 0.75f),
                buttonColor = song,
            )

            // Shuffle / repeat, as stage-light pips above the transport.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = callbacks.onToggleShuffle) {
                    Icon(
                        imageVector = Icons.Filled.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (state.shuffleEnabled) {
                            song
                        } else {
                            Color.White.copy(alpha = 0.7f)
                        },
                    )
                }
                IconButton(onClick = callbacks.onCycleRepeatMode) {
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
                            Color.White.copy(alpha = 0.7f)
                        },
                    )
                }
            }

            // Transport: prev / glowing amber ring play / next.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = callbacks.onPrevious,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(ConcertTokens.Surface, CircleShape)
                        .border(1.dp, ConcertTokens.CardBorder, CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipPrevious,
                        contentDescription = "Previous",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp),
                    )
                }
                ConcertPlayRing(
                    accent = song,
                    isPlaying = state.isPlaying,
                    onToggle = callbacks.onTogglePlayPause,
                )
                IconButton(
                    onClick = callbacks.onNext,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(ConcertTokens.Surface, CircleShape)
                        .border(1.dp, ConcertTokens.CardBorder, CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = "Next",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp),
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

            Spacer(modifier = Modifier.height(12.dp))

            // Five stage chips: Queue / Lyrics / Download / Timer / EQ.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ConcertToolChip(
                    accent = song,
                    label = "Queue",
                    icon = Icons.AutoMirrored.Filled.QueueMusic,
                    onAction = callbacks.onOpenQueue,
                    modifier = Modifier.weight(1f),
                )
                // Show lyrics (Echo #86): the Lyrics chip is hidden
                // when the setting is off — no dead entry point.
                if (state.showLyrics) {
                    ConcertToolChip(
                        accent = song,
                        label = "Lyrics",
                        icon = Icons.Filled.MusicNote,
                        onAction = callbacks.onOpenLyrics,
                        modifier = Modifier.weight(1f),
                    )
                }
                ConcertToolChip(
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
                ConcertToolChip(
                    accent = song,
                    label = "Timer",
                    icon = Icons.Filled.Timer,
                    onAction = callbacks.onOpenTimer,
                    modifier = Modifier.weight(1f),
                )
                ConcertToolChip(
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

        // ---- Crowd silhouette along the bottom (pinned — outside
        // the scrollable column, so it is always at the bottom edge
        // and the chips scroll to just above it, never under it) ----
        ConcertCrowdStrip(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(ConcertTokens.CrowdStripHeight),
        )
    }
}

/** Amber dotted progress line — filled dots glow, the rest dim; tap or drag seeks. */
@Composable
private fun ConcertDottedProgress(
    accent: Color,
    progress: Float,
    durationMs: Long,
    onScrub: (Float?) -> Unit,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    BoxWithConstraints(
        modifier = modifier
            .height(24.dp)
            // Phone-verdict fix #4 (30 Nov 2026): was tap-only
            // (detectTapGestures) — now the shared tap + drag
            // scrubber, same as Deck / Clean Light / Frost.
            .seekBarGestures(
                durationMs = durationMs,
                onScrub = onScrub,
                onSeekTo = onSeekTo,
            ),
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val dotGapPx = with(density) { 10.dp.toPx() }
        val dotCount = (widthPx / dotGapPx).roundToInt().coerceAtLeast(8)
        val filledCount = (dotCount * progress).roundToInt()
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = 3.dp.toPx()
            val centerY = size.height / 2f
            for (i in 0 until dotCount) {
                val cx = dotGapPx * i + dotGapPx / 2f
                if (i < filledCount) {
                    // Glow halo + bright core.
                    drawCircle(
                        color = accent.copy(alpha = 0.35f),
                        radius = radius * 2.2f,
                        center = Offset(cx, centerY),
                    )
                    drawCircle(
                        color = accent,
                        radius = radius,
                        center = Offset(cx, centerY),
                    )
                } else {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.25f),
                        radius = radius,
                        center = Offset(cx, centerY),
                    )
                }
            }
        }
    }
}

/** The glowing amber ring play button — a soft pulsing outer ring while playing. */
@Composable
private fun ConcertPlayRing(
    accent: Color,
    isPlaying: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "concertPlayRing")
    val pulse by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
            repeatMode = AnimationRepeatMode.Reverse,
        ),
        label = "concertPlayRingPulse",
    )
    Box(
        modifier = modifier
            .size(96.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Pulsing outer glow ring.
        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(CircleShape)
                .border(
                    2.dp,
                    accent.copy(alpha = if (isPlaying) pulse else 0.5f),
                    CircleShape,
                ),
        )
        Box(
            modifier = Modifier
                .size(ConcertTokens.PlayRingSize)
                .shadow(16.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                .border(3.dp, accent, CircleShape)
                .clickable(onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isPlaying) {
                    Icons.Filled.Pause
                } else {
                    Icons.Filled.PlayArrow
                },
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = Color.White,
                modifier = Modifier.size(40.dp),
            )
        }
    }
}

/** One stage chip (Queue / Lyrics / Download / Timer / EQ). */
@Composable
private fun ConcertToolChip(
    accent: Color,
    label: String,
    icon: ImageVector,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(64.dp)
            .clip(RoundedCornerShape(ConcertTokens.CardRadius))
            .background(ConcertTokens.Surface, RoundedCornerShape(ConcertTokens.CardRadius))
            .border(
                1.dp,
                ConcertTokens.CardBorder,
                RoundedCornerShape(ConcertTokens.CardRadius),
            )
            .clickable(onClick = onAction),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Crowd silhouette: heads, shoulders and a few raised arms along
 * the bottom edge, in near-black against the stage glow.
 */
@Composable
private fun ConcertCrowdStrip(
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val headR = h * 0.24f
        val step = w / 9f
        for (i in 0 until 9) {
            val cx = step * (i + 0.5f)
            // Raised arm on every third silhouette.
            if (i % 3 == 1) {
                drawLine(
                    color = Color.Black,
                    start = Offset(cx + headR * 1.2f, h * 0.62f),
                    end = Offset(cx + headR * 1.9f, h * 0.05f),
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            drawCircle(
                color = Color.Black,
                radius = headR,
                center = Offset(cx, h * 0.30f),
            )
            drawRoundRect(
                color = Color.Black,
                topLeft = Offset(cx - headR * 1.7f, h * 0.52f),
                size = androidx.compose.ui.geometry.Size(headR * 3.4f, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(headR, headR),
            )
        }
    }
}

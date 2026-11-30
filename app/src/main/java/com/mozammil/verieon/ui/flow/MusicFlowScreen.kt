package com.mozammil.verieon.ui.flow

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.model.LrcParser
import com.mozammil.verieon.model.LyricLine
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.player.LyricsViewModel
import com.mozammil.verieon.ui.skin.LocalSkin
import kotlinx.coroutines.delay

/**
 * Music Flow (Dec 2026, Echo's swipe reel, own code): a
 * full-screen vertical reel — swipe up for the next track. Every
 * page is the player's queue in order, so the reel IS the queue:
 * swiping steers the service player, and the player's own
 * auto-advance (radio → Brain → Smart Queue) steers the reel.
 *
 * Skin rule: the reel is full-bleed artwork + scrim on every skin;
 * the skin shows in the accent (play button, active lyric line,
 * progress) and the background behind the art.
 *
 * Auto-next OFF: the reel pauses the player ~800 ms before the
 * track ends instead of advancing — the track stays on screen
 * until the user swipes or taps play. The pause is polled (250 ms)
 * because the player owns the advance and exposes no end hook.
 */
@Composable
fun MusicFlowScreen(
    viewModel: MusicFlowViewModel = hiltViewModel(),
    lyricsViewModel: LyricsViewModel = hiltViewModel(),
    onBack: () -> Unit,
) {
    val queue by viewModel.queue.collectAsState()
    val currentIndex by viewModel.currentIndex.collectAsState()
    val currentTrack by viewModel.currentTrack.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val positionMs by viewModel.positionMs.collectAsState()
    val durationMs by viewModel.durationMs.collectAsState()
    val enabled by viewModel.enabled.collectAsState()
    val autoNext by viewModel.autoNext.collectAsState()
    val animatedBg by viewModel.animatedBg.collectAsState()
    val showLyrics by viewModel.lyricsEnabled.collectAsState()
    val isLiked by viewModel.isCurrentLiked.collectAsState()
    val lyricsState by lyricsViewModel.state.collectAsState()

    val skin = LocalSkin.current
    val accent = Color(skin.accentArgb)

    val pagerState = rememberPagerState(pageCount = { queue.size })

    LaunchedEffect(Unit) { viewModel.ensureSeed() }

    // The pager follows the player (auto-advance, track end,
    // next/prev buttons) — animated, so the reel visibly moves.
    LaunchedEffect(currentIndex) {
        if (queue.isNotEmpty() && pagerState.currentPage != currentIndex) {
            pagerState.animateScrollToPage(currentIndex.coerceIn(0, queue.lastIndex))
        }
    }
    // The settled page drives the player (see ViewModel.onPageChanged).
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            viewModel.onPageChanged(page)
        }
    }
    // Auto-next OFF: pause just before the track ends.
    LaunchedEffect(currentTrack, autoNext) {
        if (autoNext) return@LaunchedEffect
        while (true) {
            val pos = viewModel.positionMs.value
            val dur = viewModel.durationMs.value
            if (dur > 0 && pos >= dur - 800 && viewModel.isPlaying.value) {
                viewModel.playerManager.pause()
            }
            delay(250L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(skin.backgroundArgb)),
    ) {
        if (!enabled) {
            // Master switch off: honest off-state, not a dead reel.
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Music Flow is off",
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Turn it on to swipe through songs full-screen.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(16.dp))
                TextButton(onClick = { viewModel.setEnabled(true) }) {
                    Text("Turn on Music Flow", color = accent)
                }
            }
            return@Box
        }

        val track = currentTrack
        if (track == null || queue.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = "Nothing playing — search for a song to start Music Flow.",
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            VerticalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val pageTrack = queue.getOrNull(page) ?: return@VerticalPager
                val isCurrentPage = page == currentIndex
                FlowPage(
                    track = pageTrack,
                    isCurrent = isCurrentPage,
                    positionMs = if (isCurrentPage) positionMs else 0L,
                    durationMs = if (isCurrentPage) durationMs else
                        (pageTrack.durationSeconds ?: 0L) * 1000L,
                    isPlaying = isPlaying && isCurrentPage,
                    animatedBg = animatedBg,
                    showLyrics = showLyrics && isCurrentPage,
                    lyricsState = lyricsState,
                    accent = accent,
                    isFirstPage = page == 0,
                    hasMore = queue.size > 1,
                    onTogglePlayPause = { viewModel.togglePlayPause() },
                    onNext = { viewModel.next() },
                    onPrevious = { viewModel.previous() },
                )
            }
        }

        // Floating top bar: back + title + like for the playing track.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White,
                )
            }
            Text(
                text = "Music Flow",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            if (track != null) {
                IconButton(onClick = { viewModel.toggleLike() }) {
                    Icon(
                        imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = if (isLiked) "Unlike" else "Like",
                        tint = if (isLiked) accent else Color.White,
                    )
                }
            }
        }
    }
}

/** One reel page: full-bleed art, scrim, lyrics, title, transport. */
@Composable
private fun FlowPage(
    track: Track,
    isCurrent: Boolean,
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    animatedBg: Boolean,
    showLyrics: Boolean,
    lyricsState: com.mozammil.verieon.ui.player.LyricsUiState,
    accent: Color,
    isFirstPage: Boolean,
    hasMore: Boolean,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
) {
    // Slow zoom (12 s, reversing) when the animated-background
    // setting is on; still art otherwise.
    val infiniteTransition = rememberInfiniteTransition(label = "flow-zoom")
    val zoom by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "flow-zoom",
    )
    val scale = if (animatedBg) zoom else 1f

    // The synced line under the playing position (current page only).
    val activeLineIndex = if (showLyrics && lyricsState.isSynced) {
        LrcParser.activeLineIndex(
            lyricsState.lines.map { LyricLine(it.startMs, it.text, it.words) },
            positionMs,
        )
    } else {
        -1
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AsyncImage(
            model = ArtworkUrls.heroArtworkUrl(track.thumbnailUrl, track.videoId),
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
            contentScale = ContentScale.Crop,
        )
        // Scrim: light at the top (the top bar reads), heavy at the
        // bottom (title / lyrics / transport read).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.35f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.85f),
                        ),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp)
                .padding(top = 72.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.Bottom,
        ) {
            // Synced lyrics: the active line big + bright, the next
            // line dimmed. Only on the playing page.
            if (showLyrics && activeLineIndex >= 0) {
                val lines = lyricsState.lines
                Text(
                    text = lines[activeLineIndex].text,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val next = lines.getOrNull(activeLineIndex + 1)
                if (next != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = next.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.55f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            Text(
                text = track.title,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Progress (the playing page's live clock).
            if (isCurrent && durationMs > 0) {
                LinearProgressIndicator(
                    progress = {
                        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    color = accent,
                    trackColor = Color.White.copy(alpha = 0.25f),
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onPrevious,
                    modifier = Modifier.size(56.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipPrevious,
                        contentDescription = "Previous",
                        tint = Color.White,
                        modifier = Modifier.size(36.dp),
                    )
                }
                Spacer(modifier = Modifier.size(8.dp))
                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier.size(72.dp),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = accent,
                        modifier = Modifier.size(56.dp),
                    )
                }
                Spacer(modifier = Modifier.size(8.dp))
                IconButton(
                    onClick = onNext,
                    modifier = Modifier.size(56.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = "Next",
                        tint = Color.White,
                        modifier = Modifier.size(36.dp),
                    )
                }
            }

            if (isFirstPage && hasMore) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Swipe up for the next song",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

package com.mozammil.verieon.ui.flow

import android.view.SurfaceView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.data.innertube.VideoQuality
import com.mozammil.verieon.domain.player.RepeatMode as PlayerRepeatMode
import com.mozammil.verieon.model.LrcParser
import com.mozammil.verieon.model.LyricLine
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.player.LyricsViewModel
import com.mozammil.verieon.ui.skin.LocalSkin
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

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
 * Video (Dec 2026): each page plays the song's real video when
 * one exists (progressive itag 22 → 18, same resolver as the Video
 * tab) on one shared ExoPlayer owned by the screen
 * ([FlowVideoController]). The service audio is paused while a
 * video owns the sound and handed back on exit; a song with no
 * video keeps the still card + lyrics. Lyrics, title and transport
 * stay on top of the video.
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
    // Quality picker state (Hotfix 1): shared choice with the
    // Video tab; the first emission is the initial Auto, not a
    // user change.
    val selectedQuality by viewModel.selectedQuality.collectAsState()
    val currentVideoQualities by viewModel.currentVideoQualities.collectAsState()
    var qualityMenuExpanded by remember { mutableStateOf(false) }
    var firstQualitySeen by remember { mutableStateOf(false) }

    val skin = LocalSkin.current
    val accent = Color(skin.accentArgb)

    // The reel's video player: one shared ExoPlayer for the visit
    // (see FlowVideoController). The service audio is paused while
    // a page's video owns the sound, and handed back on exit.
    // v1.2 — the controller reads through the shared stream cache,
    // so a prefetched page starts from cached bytes.
    val context = LocalContext.current
    val flowVideo = remember {
        FlowVideoController(context, mediaSourceFactory = viewModel.videoDataSourceFactory)
    }
    val videoState by flowVideo.state.collectAsState()
    val boundVideoId by flowVideo.boundVideoId.collectAsState()
    val activeVideoId by flowVideo.activeVideoId.collectAsState()
    val videoIsPlaying by flowVideo.isPlaying.collectAsState()
    val videoPositionMs by flowVideo.positionMs.collectAsState()
    val videoDurationMs by flowVideo.durationMs.collectAsState()
    val endedVideoId by flowVideo.endedVideoId.collectAsState()
    val repeatMode by viewModel.playerManager.repeatMode.collectAsState()

    // Wave must open on the song that is playing (2 Dec 2026): the
    // pager used to start at page 0, so opening Wave from a playlist
    // song always jumped back to the playlist's first song and the
    // current song's Wave never appeared. The index is coerced so an
    // empty queue can never crash the pager.
    val pagerState = rememberPagerState(
        initialPage = viewModel.currentIndex.value.coerceIn(0, maxOf(0, queue.size - 1)),
        pageCount = { queue.size },
    )

    LaunchedEffect(Unit) { viewModel.ensureSeed() }

    // Leaving the reel hands the sound back to the service player:
    // a playing video resumes as audio from the video's position,
    // a still-resolving video resumes from its entry point, a
    // paused video leaves the service paused. The video player is
    // released here — it never outlives the reel.
    DisposableEffect(Unit) {
        onDispose {
            // Clear the video-sound owner FIRST: the resume below
            // toggles the service, and must not route to the video
            // that is being released here.
            viewModel.playerManager.setVideoSoundOwner(null)
            val snap = flowVideo.exitSnapshot()
            flowVideo.release()
            if (snap.hasVideo || snap.wasLoading) {
                viewModel.playerManager.seekTo(snap.positionMs)
                if (snap.wasPlaying && !viewModel.isPlaying.value) {
                    viewModel.togglePlayPause()
                }
            }
        }
    }

    // The pager follows the player (auto-advance, track end,
    // next/prev buttons) — animated, so the reel visibly moves.
    LaunchedEffect(currentIndex) {
        if (queue.isNotEmpty() && pagerState.currentPage != currentIndex) {
            pagerState.animateScrollToPage(currentIndex.coerceIn(0, queue.lastIndex))
        }
    }
    // The settled page drives the player (see ViewModel.onPageChanged)
    // AND takes over the sound with its video. The reel's playing
    // state is the outgoing video's while one is bound, else the
    // service's — so a swipe from a playing video starts the next
    // video playing, and a swipe from a paused one keeps it paused.
    // The entry position is the service's only on the first page
    // (reel open); a fresh track's video always starts at 0.
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            val beforeIndex = viewModel.currentIndex.value
            viewModel.onPageChanged(page)
            // Hotfix 3: consume the auto-advance mark here, before
            // the early return, so it can never leak into a later
            // manual swipe's bind.
            val autoAdvanced = viewModel.takeAutoAdvance()
            val track = viewModel.queue.value.getOrNull(page) ?: return@collect
            val changed = viewModel.currentIndex.value != beforeIndex
            // Hotfix 3: a bind that follows a video end must play —
            // the ended video reads as not-playing, so `wasPlaying`
            // alone would bind the next video paused and the reel
            // would sit still. Manual swipes are unaffected (the
            // flag is false → the wasPlaying path below).
            val wasPlaying = if (autoAdvanced) {
                true
            } else if (flowVideo.boundVideoId.value != null) {
                flowVideo.isPlaying.value
            } else {
                viewModel.isPlaying.value
            }
            viewModel.playerManager.pause()
            flowVideo.bind(
                videoId = track.videoId,
                startPositionMs = if (changed) 0L else viewModel.positionMs.value,
                shouldPlay = wasPlaying,
                resolver = { id -> viewModel.resolveVideo(id) },
                excludeClient = { id, client -> viewModel.excludeVideoClient(id, client) },
                freshResolver = { id -> viewModel.resolveVideo(id, forceRefresh = true) },
            )
        }
    }
    // The reel's video owns the sound while one is bound — the
    // shade's play button and the in-app play buttons toggle the
    // video instead of restarting the service audio on top of it
    // (double audio, 2 Dec 2026). Cleared when no video is bound
    // (reel left, or the audio fallback takes over for a video-less
    // song). The owner stays set while the video is paused too: a
    // paused video's play command must resume the video, not start
    // the service audio.
    LaunchedEffect(boundVideoId, videoState) {
        val id = boundVideoId
        if (id != null && videoState !is FlowVideoState.Unavailable) {
            viewModel.playerManager.setVideoSoundOwner(id) { flowVideo.toggle() }
        } else {
            viewModel.playerManager.setVideoSoundOwner(null)
        }
    }
    // Quality change (Hotfix 1): re-bind the current page's video
    // at the new quality — same position, same playing state.
    // The first emission is the initial Auto, not a user change.
    LaunchedEffect(selectedQuality) {
        if (!firstQualitySeen) {
            firstQualitySeen = true
            return@LaunchedEffect
        }
        val trackId = currentTrack?.videoId ?: return@LaunchedEffect
        if (flowVideo.boundVideoId.value != trackId) return@LaunchedEffect
        if (videoState !is FlowVideoState.Ready) return@LaunchedEffect
        viewModel.playerManager.pause()
        flowVideo.bind(
            videoId = trackId,
            startPositionMs = flowVideo.positionMs.value,
            shouldPlay = videoIsPlaying,
            resolver = { id -> viewModel.resolveVideo(id) },
            excludeClient = { id, client -> viewModel.excludeVideoClient(id, client) },
            freshResolver = { id -> viewModel.resolveVideo(id, forceRefresh = true) },
        )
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

    // A video that just became Ready owns the sound: if the service
    // somehow started playing meanwhile (the reel-open autoplay
    // racing the page effect), hand playback back to the video.
    LaunchedEffect(videoState) {
        val ready = videoState as? FlowVideoState.Ready ?: return@LaunchedEffect
        if (ready.videoId != currentTrack?.videoId) return@LaunchedEffect
        if (endedVideoId == ready.videoId) return@LaunchedEffect
        if (viewModel.isPlaying.value && !videoIsPlaying) {
            viewModel.playerManager.pause()
            flowVideo.play()
        }
    }

    // The service must never play while a video owns the sound
    // (headset / media-key play while the reel is open): hand it
    // back to the video instead of double audio. Ended videos are
    // excluded — the end-of-track continuation uses the service.
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        val activeId = activeVideoId ?: return@LaunchedEffect
        if (activeId != currentTrack?.videoId) return@LaunchedEffect
        if (endedVideoId == activeId) return@LaunchedEffect
        if (!videoIsPlaying) {
            viewModel.playerManager.pause()
            flowVideo.play()
        }
    }

    // No video for this song: the service audio picks up from the
    // entry point instead of a black screen.
    LaunchedEffect(videoState) {
        val unavailable = videoState as? FlowVideoState.Unavailable
            ?: return@LaunchedEffect
        if (unavailable.videoId != currentTrack?.videoId) return@LaunchedEffect
        if (!unavailable.resumeService) return@LaunchedEffect
        viewModel.playerManager.seekTo(unavailable.entryPositionMs)
        if (!viewModel.isPlaying.value) viewModel.togglePlayPause()
    }

    // The video ended: advance like the Video tab. Repeat ONE
    // replays the video; otherwise the next queue item, or — on
    // the last item — the service's own queue-end chain, so the
    // reel stays endless. (Hotfix 3: the advancing branches mark
    // the auto-advance so the settled-page effect binds the next
    // video playing — without it the reel advanced but sat
    // paused. Repeat ONE replays in place and needs no mark; a
    // no-op continuation (unknown duration) marks nothing, so a
    // later manual swipe is never forced to play.)
    LaunchedEffect(endedVideoId) {
        val ended = endedVideoId ?: return@LaunchedEffect
        if (ended != currentTrack?.videoId) return@LaunchedEffect
        if (!autoNext) return@LaunchedEffect
        when {
            repeatMode == PlayerRepeatMode.ONE -> flowVideo.replay()
            currentIndex + 1 < queue.size -> {
                viewModel.markAutoAdvance()
                viewModel.next()
            }
            else -> {
                if (viewModel.continueAfterVideoEnded()) {
                    viewModel.markAutoAdvance()
                }
            }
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
                    text = "Wave is off",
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
                    Text("Turn on Wave", color = accent)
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
                    text = "Nothing playing — search for a song to start Wave.",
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
                // Warm this page's video when it is composed (the
                // adjacent pages too): the bind on settle is a
                // cache hit instead of a cold resolve.
                LaunchedEffect(pageTrack.videoId) {
                    viewModel.prefetchVideo(pageTrack.videoId)
                }
                val videoIsCurrent = isCurrentPage &&
                    activeVideoId == pageTrack.videoId
                val videoIsBound = boundVideoId == pageTrack.videoId
                FlowPage(
                    track = pageTrack,
                    isCurrent = isCurrentPage,
                    positionMs = when {
                        videoIsCurrent -> videoPositionMs
                        isCurrentPage -> positionMs
                        else -> 0L
                    },
                    durationMs = when {
                        videoIsCurrent -> videoDurationMs.coerceAtLeast(1L)
                        isCurrentPage -> durationMs
                        else -> (pageTrack.durationSeconds ?: 0L) * 1000L
                    },
                    isPlaying = if (videoIsBound) videoIsPlaying
                    else isPlaying && isCurrentPage,
                    animatedBg = animatedBg,
                    showLyrics = showLyrics && isCurrentPage,
                    lyricsState = lyricsState,
                    accent = accent,
                    isFirstPage = page == 0,
                    hasMore = queue.size > 1,
                    videoState = videoState,
                    flowVideo = flowVideo,
                    videoEnded = isCurrentPage &&
                        endedVideoId == pageTrack.videoId,
                    onTogglePlayPause = {
                        if (videoIsBound) flowVideo.toggle()
                        else viewModel.togglePlayPause()
                    },
                    onNext = { viewModel.next() },
                    // Previous restarts the current track when more
                    // than ~3 s in (Media3's own rule): restart the
                    // video too, or it would keep playing from where
                    // it was while the service went back to 0. When
                    // it instead goes to the previous item, the
                    // settled-page bind takes over anyway.
                    onPrevious = {
                        if (activeVideoId == pageTrack.videoId) {
                            flowVideo.restartCurrent()
                        }
                        viewModel.previous()
                    },
                    // Timeline: while this page's video owns the
                    // sound, seek the video; otherwise seek the
                    // service audio (no-video track). Seeking the
                    // service alone while a video plays would move
                    // unheard audio while the video kept its own
                    // position.
                    onSeek = { ms ->
                        if (videoIsBound) flowVideo.seekTo(ms)
                        else viewModel.playerManager.seekTo(ms)
                    },
                    // Launch (1 Dec 2026): Reels-style double-tap to
                    // like — same persisted store as the heart.
                    onDoubleTapLike = { viewModel.likeCurrent() },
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
                text = "Wave",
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
                // Quality picker (Hotfix 1): the same shared choice
                // as the Video tab. Only when this video can offer
                // more than Auto alone.
                if (currentVideoQualities.size > 1) {
                    Box {
                        TextButton(onClick = { qualityMenuExpanded = true }) {
                            Text(
                                selectedQuality.label,
                                color = Color.White,
                            )
                        }
                        DropdownMenu(
                            expanded = qualityMenuExpanded,
                            onDismissRequest = { qualityMenuExpanded = false },
                        ) {
                            currentVideoQualities.forEach { quality ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (quality == VideoQuality.AUTO) {
                                                "Auto (adaptive)"
                                            } else {
                                                quality.label
                                            },
                                        )
                                    },
                                    onClick = {
                                        qualityMenuExpanded = false
                                        viewModel.selectQuality(quality)
                                    },
                                    leadingIcon = if (quality == selectedQuality) {
                                        {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = null,
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One reel page: full-bleed art — or the song's real video when it has one. */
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
    videoState: FlowVideoState,
    flowVideo: FlowVideoController,
    videoEnded: Boolean,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    // Launch (1 Dec 2026): Reels-style double-tap to like.
    onDoubleTapLike: () -> Unit = {},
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

    // Timeline drag state (VideoTab pattern): while the user drags,
    // the slider shows the drag position; the seek lands on release.
    var draggingSeek by remember { mutableStateOf<Float?>(null) }

    // The synced line under the playing position (current page only).
    val activeLineIndex = if (showLyrics && lyricsState.isSynced) {
        LrcParser.activeLineIndex(
            lyricsState.lines.map { LyricLine(it.startMs, it.text, it.words) },
            positionMs,
        )
    } else {
        -1
    }

    // Launch (1 Dec 2026): Reels-style double-tap to like — a big
    // heart pops at the tap point, and the song is liked through
    // the same persisted store as the heart button. The burst hides
    // itself ~650 ms after the tap.
    var heartTap by remember { mutableStateOf<Offset?>(null) }
    var heartVisible by remember { mutableStateOf(false) }
    LaunchedEffect(heartTap) {
        if (heartTap == null) return@LaunchedEffect
        heartVisible = true
        delay(650)
        heartVisible = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { offset ->
                        heartTap = offset
                        onDoubleTapLike()
                    },
                )
            },
    ) {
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
        // The video is the background when this page's video is
        // ready: full-bleed, cropped to fill like the art. While
        // it resolves, the art stays with a small spinner; with no
        // video, the art simply stays — never a frozen frame
        // pretending to be video.
        val videoReady = isCurrent && videoState is FlowVideoState.Ready &&
            videoState.videoId == track.videoId
        val videoLoading = isCurrent && videoState is FlowVideoState.Loading &&
            videoState.videoId == track.videoId
        if (videoReady) {
            AndroidView(
                factory = { ctx -> SurfaceView(ctx) },
                update = { surfaceView ->
                    flowVideo.attachSurface(surfaceView)
                },
                onRelease = { surfaceView ->
                    flowVideo.detachSurface(surfaceView)
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (videoLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = accent)
            }
        }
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

            // Seek bar (VideoTab pattern): drag to scrub, the seek
            // lands on release. While dragging, the thumb follows
            // the finger instead of the live clock.
            if (isCurrent && durationMs > 0) {
                val shownPosition = draggingSeek?.toLong() ?: positionMs
                Slider(
                    value = shownPosition.toFloat().coerceIn(0f, durationMs.toFloat()),
                    onValueChange = { draggingSeek = it },
                    onValueChangeFinished = {
                        draggingSeek?.let { onSeek(it.toLong()) }
                        draggingSeek = null
                    },
                    valueRange = 0f..durationMs.toFloat(),
                    modifier = Modifier.fillMaxWidth(),
                    colors = SliderDefaults.colors(
                        thumbColor = accent,
                        activeTrackColor = accent,
                        inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                    ),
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

            if (videoEnded) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Video ended — tap play to replay",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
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

        // The double-tap heart pop, centred on the tap point, drawn
        // last so it sits above the art, video and controls.
        AnimatedVisibility(
            visible = heartVisible,
            enter = scaleIn(
                initialScale = 0.5f,
                animationSpec = tween(150),
            ) + fadeIn(animationSpec = tween(150)),
            exit = fadeOut(animationSpec = tween(300)),
            modifier = Modifier.offset {
                val tap = heartTap ?: Offset.Zero
                IntOffset(
                    (tap.x - 60.dp.toPx()).roundToInt(),
                    (tap.y - 60.dp.toPx()).roundToInt(),
                )
            },
        ) {
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(120.dp),
            )
        }
    }
}

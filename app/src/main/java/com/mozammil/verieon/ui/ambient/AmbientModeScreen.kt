package com.mozammil.verieon.ui.ambient

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.model.LrcParser
import com.mozammil.verieon.model.LyricLine
import com.mozammil.verieon.model.LyricsAnimationStyle
import com.mozammil.verieon.model.lyricsLineHeightSp
import com.mozammil.verieon.ui.aurora.ConstellationLyricsView
import com.mozammil.verieon.ui.aurora.NeedleLyricsView
import com.mozammil.verieon.ui.common.lockLandscape
import com.mozammil.verieon.ui.common.restoreOrientation
import com.mozammil.verieon.ui.common.setStatusBarHidden
import com.mozammil.verieon.ui.haptics.LocalVerieonHaptics
import com.mozammil.verieon.ui.haptics.ScrollEdgeHapticsEffect
import com.mozammil.verieon.ui.haptics.rememberVerieonHaptics
import com.mozammil.verieon.ui.player.LyricsStatus
import com.mozammil.verieon.ui.player.LyricsViewModel
import com.mozammil.verieon.ui.player.lyricsHorizontalAlignment
import com.mozammil.verieon.ui.player.lyricsSwipeToChange
import com.mozammil.verieon.ui.player.lyricsTextAlign
import com.mozammil.verieon.ui.player.rememberLyricsLineVisuals

/**
 * Ambient Mode (Echo §7.2 + §9.5.9 #120–129 — REA: the *idea* of
 * a landscape split-screen player comes from Echo; the layout,
 * gestures and settings wiring are Verieon's own code).
 *
 * Landscape, split-screen: big album art on one side, live synced
 * lyrics on the other. The screen locks the phone to landscape
 * and hides the status bar while it is open, and restores both on
 * exit. Gestures (Echo §7.5): tap the artwork to play/pause, swipe
 * the lyrics sideways to skip tracks. The ten Ambient settings
 * shape it live: art size (#120), song/artist name (#121–122),
 * lyrics on/off (#123), art on/off (#124), full-screen art (#125),
 * art–lyrics spacing (#126), lyrics size (#127), lyrics spacing
 * (#128), lyrics animation (#129).
 *
 * Honest states: no song playing shows "Nothing playing" instead
 * of a fake track; a song with no lyrics says so instead of
 * inventing lines.
 */
@Composable
fun AmbientModeScreen(
    onBack: () -> Unit,
    viewModel: AmbientModeViewModel = hiltViewModel(),
    lyricsViewModel: LyricsViewModel = hiltViewModel(),
) {
    val track by viewModel.track.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val positionMs by viewModel.positionMs.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val hapticSettings by viewModel.hapticSettings.collectAsState()
    val haptics = rememberVerieonHaptics(hapticSettings)
    val tapToSeek by lyricsViewModel.tapToSeek.collectAsState()

    // Fullscreen mode: landscape lock + hidden status bar, both
    // restored when the screen leaves composition.
    val activity = LocalContext.current as? Activity
    DisposableEffect(activity) {
        val previousOrientation = lockLandscape(activity)
        setStatusBarHidden(activity, true)
        onDispose {
            restoreOrientation(activity, previousOrientation)
            setStatusBarHidden(activity, false)
        }
    }

    CompositionLocalProvider(LocalVerieonHaptics provides haptics) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            val current = track
            if (current == null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Nothing playing — search for a song to start.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White,
                        )
                    }
                }
                return@Box
            }

            val hiresArtworkUrl = ArtworkUrls.heroArtworkUrl(
                current.thumbnailUrl,
                current.videoId,
            )

            // Full-screen art (#125): the artwork fills the screen
            // behind everything, dimmed so the lyrics stay readable.
            if (settings.fullScreenArt && settings.showArt) {
                AsyncImage(
                    model = hiresArtworkUrl,
                    contentDescription = "Album artwork for ${current.title}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.55f)),
                )
            }

            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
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
                        text = "Ambient Mode",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(
                        onClick = {
                            haptics.click()
                            viewModel.togglePlayPause()
                        },
                    ) {
                        Icon(
                            imageVector = if (isPlaying) {
                                Icons.Filled.Pause
                            } else {
                                Icons.Filled.PlayArrow
                            },
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                        )
                    }
                }

                if (settings.fullScreenArt && settings.showArt) {
                    // Overlaid content: title / artist / lyrics on
                    // top of the full-screen artwork.
                    AmbientLyricsColumn(
                        trackTitle = current.title,
                        trackArtist = current.artist,
                        positionMs = positionMs,
                        tapToSeek = tapToSeek,
                        onSeek = { viewModel.seekTo(it) },
                        onNext = { viewModel.next() },
                        onPrevious = { viewModel.previous() },
                        ambientViewModel = viewModel,
                        lyricsViewModel = lyricsViewModel,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                    )
                } else {
                    // Split-screen: artwork on the left, lyrics on
                    // the right, with the configured gap (#126).
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        // Art size (#120): the art column is 42% of
                        // the width at 1.0×, scaled 0.5–1.5×. The
                        // width is captured here: the RowScope below
                        // cannot see BoxWithConstraintsScope's
                        // maxWidth through its own receiver.
                        val artFraction = (0.42f * settings.artSize)
                            .coerceIn(0.25f, 0.6f)
                        val artWidth = maxWidth * artFraction
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 24.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (settings.showArt) {
                                Box(
                                    modifier = Modifier
                                        .width(artWidth)
                                        .fillMaxHeight(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    AsyncImage(
                                        model = hiresArtworkUrl,
                                        contentDescription =
                                            "Album artwork for ${current.title}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(16.dp))
                                            // Tap artwork = play/pause
                                            // (Ambient Mode gestures).
                                            .clickable {
                                                haptics.click()
                                                viewModel.togglePlayPause()
                                            },
                                    )
                                }
                                Spacer(
                                    modifier = Modifier.width(
                                        settings.artLyricsSpacingDp.dp,
                                    ),
                                )
                            }
                            AmbientLyricsColumn(
                                trackTitle = current.title,
                                trackArtist = current.artist,
                                positionMs = positionMs,
                                tapToSeek = tapToSeek,
                                onSeek = { viewModel.seekTo(it) },
                                onNext = { viewModel.next() },
                                onPrevious = { viewModel.previous() },
                                ambientViewModel = viewModel,
                                lyricsViewModel = lyricsViewModel,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // Transport: previous / play-pause / next.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = {
                            haptics.click()
                            viewModel.previous()
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipPrevious,
                            contentDescription = "Previous",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            haptics.click()
                            viewModel.togglePlayPause()
                        },
                    ) {
                        Icon(
                            imageVector = if (isPlaying) {
                                Icons.Filled.Pause
                            } else {
                                Icons.Filled.PlayArrow
                            },
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(44.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            haptics.click()
                            viewModel.next()
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = "Next",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Title / artist / synced lyrics column, shared by the
 * full-screen-art and split-screen layouts. The lyrics list uses
 * the Ambient lyrics settings (#123, #127–129) and the shared
 * line-visual model, so one setting changes every lyrics surface
 * the same way.
 */
@Composable
private fun AmbientLyricsColumn(
    trackTitle: String,
    trackArtist: String,
    positionMs: Long,
    tapToSeek: Boolean,
    onSeek: (Long) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    ambientViewModel: AmbientModeViewModel,
    lyricsViewModel: LyricsViewModel,
    modifier: Modifier = Modifier,
) {
    val settings by ambientViewModel.settings.collectAsState()
    val lyricsState by lyricsViewModel.state.collectAsState()
    val display by lyricsViewModel.display.collectAsState()
    // v1.3: one lyrics style for every skin and mode. The global
    // Lyrics-tab pick (display.animation) drives Ambient too, so
    // the user sets Constellation once; the Ambient tab's own
    // picker (settings.lyricsAnimation) can select it as well.
    val isConstellation = display.animation ==
        LyricsAnimationStyle.CONSTELLATION ||
        settings.lyricsAnimation == LyricsAnimationStyle.CONSTELLATION
    // v1.3 needle: same rule — either pick can select the word
    // stack, and it drives Ambient the same way.
    val isNeedle = display.animation ==
        LyricsAnimationStyle.NEEDLE ||
        settings.lyricsAnimation == LyricsAnimationStyle.NEEDLE

    val lines = lyricsState.lines
    val activeIndex = if (lyricsState.isSynced) {
        LrcParser.activeLineIndex(
            lines.map { LyricLine(it.startMs, it.text, it.words) },
            positionMs,
        )
    } else {
        -1
    }
    val listState = rememberLazyListState()
    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0) {
            listState.animateScrollToItem(maxOf(0, activeIndex - 1))
        }
    }
    ScrollEdgeHapticsEffect(listState)

    Column(
        modifier = modifier
            // Swipe the lyrics sideways to skip tracks (Ambient
            // Mode gestures — always on in this mode).
            .lyricsSwipeToChange(
                enabled = true,
                onNext = onNext,
                onPrevious = onPrevious,
            ),
    ) {
        if (settings.showSongName) {
            Text(
                text = trackTitle,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                maxLines = 2,
            )
        }
        if (settings.showArtistName) {
            Text(
                text = trackArtist,
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.75f),
                maxLines = 1,
            )
        }
        if (settings.showSongName || settings.showArtistName) {
            Spacer(modifier = Modifier.height(12.dp))
        }
        if (!settings.showLyrics) {
            // Lyrics off (#123): the column is title/artist only.
            return@Column
        }
        when (lyricsState.status) {
            LyricsStatus.Loading -> {
                Text(
                    text = "Loading lyrics…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.6f),
                )
            }
            LyricsStatus.Empty -> {
                Text(
                    text = "No lyrics for this song",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.6f),
                )
            }
            is LyricsStatus.Error -> {
                Text(
                    text = "Lyrics unavailable right now.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.6f),
                )
            }
            LyricsStatus.Ready -> {
                if (isConstellation) {
                    // v1.3: the star map replaces the line list —
                    // same view model and position as the sheet.
                    // The Ambient background, glow, title/artist
                    // header and transport stay untouched.
                    ConstellationLyricsView(
                        viewModel = lyricsViewModel,
                        positionMs = positionMs,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        showTitle = false,
                    )
                } else if (isNeedle) {
                    // v1.3: the word stack replaces the line list
                    // the same way — same view model and position.
                    NeedleLyricsView(
                        viewModel = lyricsViewModel,
                        positionMs = positionMs,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        showTitle = false,
                    )
                } else {
                    LazyColumn(
                        state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalAlignment = lyricsHorizontalAlignment(
                        // Ambient keeps the lyrics left-aligned
                        // (the standard position setting is a
                        // sheet/karaoke control); the Ambient
                        // settings own size, spacing and animation.
                        com.mozammil.verieon.model.LyricsPosition.LEFT,
                    ),
                ) {
                    itemsIndexed(lines, key = { index, line ->
                        "${line.startMs}-$index"
                    }) { index, line ->
                        val isActive = lyricsState.isSynced && index == activeIndex
                        val visuals = rememberLyricsLineVisuals(
                            isActive = isActive,
                            animation = settings.lyricsAnimation,
                        )
                        val density = LocalDensity.current
                        val glowOn = settings.lyricsAnimation ==
                            LyricsAnimationStyle.GLOW
                        val glowShadow = if (glowOn && isActive) {
                            Shadow(
                                color = MaterialTheme.colorScheme.primary,
                                offset = Offset.Zero,
                                blurRadius = 18f,
                            )
                        } else {
                            null
                        }
                        val fontSize = (settings.lyricsFontSizeSp *
                            visuals.fontScale).sp
                        val lineHeight = lyricsLineHeightSp(
                            settings.lyricsFontSizeSp,
                            settings.lyricsLineSpacing,
                        ).sp
                        Text(
                            text = line.text,
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            fontWeight = if (isActive) {
                                FontWeight.Bold
                            } else {
                                FontWeight.Normal
                            },
                            color = if (isActive) {
                                Color.White
                            } else {
                                Color.White.copy(alpha = 0.55f)
                            },
                            textAlign = lyricsTextAlign(
                                com.mozammil.verieon.model.LyricsPosition.LEFT,
                            ),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                shadow = glowShadow,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    alpha = visuals.alpha
                                    translationX = with(density) {
                                        visuals.offsetXDps.dp.toPx()
                                    }
                                }
                                .then(
                                    if (tapToSeek && lyricsState.isSynced) {
                                        Modifier.clickable {
                                            onSeek(line.startMs)
                                        }
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(vertical = 6.dp),
                        )
                    }
                }
                }
            }
        }
    }
}

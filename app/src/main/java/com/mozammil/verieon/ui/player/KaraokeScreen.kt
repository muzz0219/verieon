package com.mozammil.verieon.ui.player

import android.app.Activity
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.model.LrcParser
import com.mozammil.verieon.model.LyricLine
import com.mozammil.verieon.model.LyricsAnimationStyle
import com.mozammil.verieon.model.lyricsLineHeightSp
import com.mozammil.verieon.ui.common.DialogEnterAnimation
import com.mozammil.verieon.ui.common.setStatusBarHidden
import com.mozammil.verieon.ui.haptics.ScrollEdgeHapticsEffect

/**
 * Karaoke mode (Slice 2.4, ARCHITECTURE.md §7.4 — user-approved
 * 29 Nov ~21:00): a full-screen sing-along view built on the
 * synced-lyrics engine. Large current line, upcoming lines dimmed,
 * word-by-word highlight, tap a line to seek. Same lyrics cache —
 * no new service.
 *
 * Word-by-word highlight uses real per-word timings where the
 * lyric file carries them, otherwise the words of the current line
 * spread by word length across the line's time window
 * ([LrcParser.wordsForLine]) — and the UI says the timing is
 * estimated in that case. Never a fake bouncing ball.
 *
 * Fullscreen display settings (Echo #88–92, #95–99, applied here):
 * position (#89), line spacing (#91), glow (#92), Apple blur
 * (#93 — blurred artwork behind the fullscreen view; Verieon has
 * no separate Apple-style lyrics view, so the fullscreen view is
 * where the Apple blur lives), tap-to-seek (#95) and auto-scroll
 * (#96) are now honoured here too (they were previously ignored),
 * swipe to change song (#97), hide status bar (#99).
 */
@Composable
fun KaraokeDialog(
    viewModel: LyricsViewModel = hiltViewModel(),
    positionMs: Long,
    onClose: () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    val display by viewModel.display.collectAsState()
    val autoScroll by viewModel.autoScroll.collectAsState()
    val tapToSeek by viewModel.tapToSeek.collectAsState()
    val track by viewModel.currentTrack.collectAsState()

    val lines = state.lines
    val activeIndex = if (state.isSynced) {
        LrcParser.activeLineIndex(
            lines.map { LyricLine(it.startMs, it.text, it.words) },
            positionMs,
        )
    } else {
        -1
    }
    val listState = rememberLazyListState()
    LaunchedEffect(activeIndex) {
        if (autoScroll && activeIndex >= 0) {
            listState.animateScrollToItem(maxOf(0, activeIndex - 1))
        }
    }
    ScrollEdgeHapticsEffect(listState)

    // Hide status bar on fullscreen lyrics (Echo #99): hidden
    // while this dialog is open, restored on dismiss.
    val activity = LocalContext.current as? Activity
    DisposableEffect(display.hideStatusBar, activity) {
        if (display.hideStatusBar) setStatusBarHidden(activity, true)
        onDispose { setStatusBarHidden(activity, false) }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // Polish build (30 Nov 2026): a bare Dialog just appears
        // — the shared entrance, fade-only here because this is a
        // full-screen takeover (scaling the whole screen would read
        // as a bug, not motion).
        DialogEnterAnimation(fullScreen = true) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                // Swipe lyrics to change song (Echo #97).
                .lyricsSwipeToChange(
                    enabled = display.swipeToChange,
                    onNext = { viewModel.next() },
                    onPrevious = { viewModel.previous() },
                ),
        ) {
            // Apple Music lyrics blur (Echo #93): blurred artwork
            // behind the fullscreen lyrics. Off means the plain
            // dialog background.
            if (display.blurApple) {
                BlurredLyricsBackdrop(
                    artworkUrl = track?.thumbnailUrl,
                    intensity = com.mozammil.verieon.model.LiquidGlassIntensity.MEDIUM,
                    scrimAlpha = 0.78f,
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Karaoke",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close karaoke",
                        )
                    }
                }
                if (state.isSynced && !state.hasWordTimings) {
                    Text(
                        text = "Word-by-word timing is estimated from each line's timing for this song.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    horizontalAlignment = lyricsHorizontalAlignment(display.position),
                ) {
                    itemsIndexed(lines, key = { index, line ->
                        "${line.startMs}-$index"
                    }) { index, line ->
                        val isActive = index == activeIndex
                        val isPast = index < activeIndex
                        val nextStartMs = lines.getOrNull(index + 1)?.startMs
                        val displayWords = if (isActive) {
                            LrcParser.wordsForLine(
                                LyricLine(line.startMs, line.text, line.words),
                                nextStartMs,
                            )
                        } else {
                            emptyList()
                        }
                        val activeWord = if (isActive && displayWords.isNotEmpty()) {
                            LrcParser.activeWordIndex(
                                LyricLine(line.startMs, line.text, displayWords),
                                positionMs,
                            )
                        } else {
                            -1
                        }
                        // Animation (#88) + glow (#92) + spacing
                        // (#91) on the fullscreen lines, same model
                        // as the standard sheet.
                        val visuals = rememberLyricsLineVisuals(
                            isActive = isActive,
                            animation = display.animation,
                        )
                        val density = LocalDensity.current
                        val glowOn = display.glow ||
                            display.animation == LyricsAnimationStyle.GLOW
                        val glowShadow = if (glowOn && isActive) {
                            Shadow(
                                color = MaterialTheme.colorScheme.primary,
                                offset = Offset.Zero,
                                blurRadius = 22f,
                            )
                        } else {
                            null
                        }
                        // Karaoke base sizes are larger than the
                        // sheet (32 sp active / 22 sp idle); the
                        // line-spacing setting scales the line
                        // height the same way (Echo #91).
                        val baseSize = if (isActive) 32 else 22
                        val fontSize =
                            (baseSize * visuals.fontScale).sp
                        val lineHeight =
                            lyricsLineHeightSp(baseSize, display.lineSpacing).sp
                        Column(
                            horizontalAlignment = lyricsHorizontalAlignment(
                                display.position,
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
                                    if (tapToSeek && state.isSynced) {
                                        Modifier.clickable {
                                            viewModel.seekTo(line.startMs)
                                        }
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(vertical = 4.dp),
                        ) {
                            if (displayWords.isNotEmpty() && isActive) {
                                Text(
                                    text = buildAnnotatedString {
                                        displayWords.forEachIndexed { wordIndex, word ->
                                            when {
                                                wordIndex == activeWord -> withStyle(
                                                    SpanStyle(
                                                        color = MaterialTheme.colorScheme.primary,
                                                        fontWeight = FontWeight.Bold,
                                                        shadow = glowShadow,
                                                    ),
                                                ) { append(word.text) }
                                                wordIndex < activeWord -> append(word.text)
                                                else -> withStyle(
                                                    SpanStyle(
                                                        color = MaterialTheme.colorScheme
                                                            .onSurfaceVariant,
                                                        shadow = glowShadow,
                                                    ),
                                                ) { append(word.text) }
                                            }
                                            if (wordIndex < displayWords.lastIndex) append(" ")
                                        }
                                    },
                                    fontSize = fontSize,
                                    lineHeight = lineHeight,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = lyricsTextAlign(display.position),
                                )
                            } else {
                                Text(
                                    text = line.text,
                                    fontSize = fontSize,
                                    lineHeight = lineHeight,
                                    fontWeight = if (isActive) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Normal
                                    },
                                    color = when {
                                        isActive -> MaterialTheme.colorScheme.onSurface
                                        isPast -> MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                            alpha = 0.45f,
                                        )
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                            alpha = 0.75f,
                                        )
                                    },
                                    textAlign = lyricsTextAlign(display.position),
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        shadow = glowShadow,
                                    ),
                                )
                            }
                            line.translated?.let { translated ->
                                Text(
                                    text = translated,
                                    fontSize = if (isActive) 20.sp else 16.sp,
                                    lineHeight = lineHeight,
                                    color = MaterialTheme.colorScheme.secondary,
                                    textAlign = lyricsTextAlign(display.position),
                                )
                            }
                        }
                    }
                }
                Text(
                    text = if (tapToSeek) "Tap a line to jump to it" else "Lyrics",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        }
        }
    }
}

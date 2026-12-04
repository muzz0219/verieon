package com.mozammil.verieon.ui.aurora

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mozammil.verieon.model.LyricLine
import com.mozammil.verieon.ui.player.LyricsStatus
import com.mozammil.verieon.ui.player.LyricsViewModel
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Constellation lyrics (v1.3 — Verci-style star map).
 *
 * The synced words of the line being sung — plus the next line —
 * float as a star map: nodes joined in singing order by faint
 * lines, the sung word glowing gold and larger with a red dot
 * above it, sung words gold-dim, upcoming words dim white. The
 * map is laid out by [layoutConstellation] (deterministic per
 * song, so the same song always draws the same map) and crossfades
 * when the sung line changes. Tapping a word seeks to it, like
 * tap-to-seek on the ribbons.
 *
 * The ambient: the panel glows in the album art's colour
 * ([LyricsViewModel.glowColor], the same dominant-colour
 * extraction Home and the player glow use) — a radial wash behind
 * the map and a neon border around the panel, the way the reel's
 * red edge follows the Starboy art. With no artwork the glow
 * falls back to gold, never a broken look.
 *
 * Same data source as the ribbon view ([LyricsViewModel] + the
 * existing [com.mozammil.verieon.model.LrcParser] word timings) —
 * only the rendering is new. Unsynced lyrics fall back to the
 * plain scrolling list, because a star map needs sync.
 */
@Composable
fun ConstellationLyricsView(
    viewModel: LyricsViewModel,
    positionMs: Long,
    modifier: Modifier = Modifier,
    // The lyrics sheet already has its own "Lyrics" title above
    // the map, so it hides this one; the ribbon panel keeps it.
    showTitle: Boolean = true,
) {
    val state by viewModel.state.collectAsState()
    val textSizeSp by viewModel.textSizeSp.collectAsState()
    val tapToSeek by viewModel.tapToSeek.collectAsState()
    val glowColor by viewModel.glowColor.collectAsState()
    val currentTrack by viewModel.currentTrack.collectAsState()
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (showTitle) {
            Text(
                text = "Lyrics",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        when (val status = state.status) {
            LyricsStatus.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator(color = AuroraTokens.Gold) }
            }
            LyricsStatus.Empty -> {
                ConstellationEmptyState(
                    message = "No lyrics found for this song",
                    detail = "Lyrics come from LRCLib — not every song has them yet.",
                    onRetry = { viewModel.refresh() },
                )
            }
            is LyricsStatus.Error -> {
                ConstellationEmptyState(
                    message = status.message,
                    detail = null,
                    onRetry = { viewModel.refresh() },
                )
            }
            LyricsStatus.Ready -> {
                if (!state.isSynced) {
                    // Plain (unsynced) lyrics: a simple scrolling
                    // list — a star map needs sync, so there is no
                    // constellation here, only readable lines.
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = DesignTokens.ScreenPadding),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        itemsIndexed(state.lines, key = { index, line ->
                            "${line.startMs}-$index"
                        }) { _, line ->
                            Text(
                                text = line.text,
                                fontSize = textSizeSp.sp,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                            )
                            line.translated?.let { translated ->
                                Text(
                                    text = translated,
                                    fontSize = (textSizeSp - 4).coerceAtLeast(14).sp,
                                    color = Color.White.copy(alpha = 0.6f),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 4.dp),
                                )
                            }
                        }
                        item { Spacer(modifier = Modifier.height(16.dp)) }
                    }
                } else {
                    val lines = remember(state.lines) {
                        state.lines.map { LyricLine(it.startMs, it.text, it.words) }
                    }
                    val words = remember(lines) { buildConstellationWords(lines) }
                    val activeWord = activeWordIndex(words, positionMs)
                    // The crossfade key is the sung line: when it
                    // changes, the map fades to the next window.
                    val windowKey = if (words.isEmpty()) {
                        -1
                    } else if (activeWord < 0) {
                        0
                    } else {
                        words[activeWord].lineIndex
                    }
                    // One map per song: the seed is the track id, so
                    // the same song always draws the same stars.
                    val seed = currentTrack?.videoId?.hashCode()?.toLong() ?: 0L
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        val widthPx = constraints.maxWidth.toFloat()
                        val heightPx = constraints.maxHeight.toFloat()
                        AnimatedContent(
                            targetState = windowKey,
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
                            label = "constellationWindow",
                        ) { key ->
                            val window = remember(words, key) {
                                words.filter {
                                    it.lineIndex == key || it.lineIndex == key + 1
                                }.take(CONSTELLATION_MAX_WORDS)
                            }
                            val placed = remember(window, widthPx, heightPx, seed) {
                                layoutConstellation(window, widthPx, heightPx, seed)
                            }
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(placed, tapToSeek) {
                                        detectTapGestures { offset ->
                                            if (!tapToSeek) return@detectTapGestures
                                            val thresholdPx = with(density) { 48.dp.toPx() }
                                            val nearest = placed.minByOrNull { placedWord ->
                                                val dx = placedWord.x - offset.x
                                                val dy = placedWord.y - offset.y
                                                dx * dx + dy * dy
                                            } ?: return@detectTapGestures
                                            val dx = nearest.x - offset.x
                                            val dy = nearest.y - offset.y
                                            if (dx * dx + dy * dy <= thresholdPx * thresholdPx) {
                                                viewModel.seekTo(nearest.word.startMs)
                                            }
                                        }
                                    },
                            ) {
                                // Ambient wash: the album art's colour,
                                // strongest at the centre, fading out.
                                drawRect(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            glowColor.copy(alpha = 0.30f),
                                            Color.Transparent,
                                        ),
                                        center = center,
                                        radius = maxOf(size.width, size.height) * 0.7f,
                                    ),
                                )
                                // Neon border in the same colour — a
                                // soft outer halo, a mid ring, then
                                // the bright edge (cheap glow, no blur
                                // pass: three strokes, one rect).
                                val corner = CornerRadius(24.dp.toPx())
                                drawRoundRect(
                                    color = glowColor.copy(alpha = 0.10f),
                                    cornerRadius = corner,
                                    style = Stroke(10.dp.toPx()),
                                )
                                drawRoundRect(
                                    color = glowColor.copy(alpha = 0.25f),
                                    cornerRadius = corner,
                                    style = Stroke(4.dp.toPx()),
                                )
                                drawRoundRect(
                                    color = glowColor.copy(alpha = 0.9f),
                                    cornerRadius = corner,
                                    style = Stroke(2.dp.toPx()),
                                )
                                // Faint lines joining the nodes in
                                // singing order — the constellation.
                                for (i in 0 until placed.size - 1) {
                                    val a = placed[i]
                                    val b = placed[i + 1]
                                    drawLine(
                                        color = Color.White.copy(alpha = 0.22f),
                                        start = Offset(a.x, a.y),
                                        end = Offset(b.x, b.y),
                                        strokeWidth = 1.dp.toPx(),
                                    )
                                }
                                // The words themselves.
                                for (placedWord in placed) {
                                    val word = placedWord.word
                                    val isActive = isConstellationActive(word, activeWord)
                                    val isSung = isConstellationSung(word, activeWord)
                                    val fontSize = (textSizeSp * if (isActive) 1.25f else 1f).sp
                                    val color = when {
                                        isActive -> AuroraTokens.GoldText
                                        isSung -> AuroraTokens.GoldText.copy(alpha = 0.75f)
                                        else -> Color.White.copy(alpha = 0.5f)
                                    }
                                    val style = TextStyle(
                                        fontSize = fontSize,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                        color = color,
                                        fontFamily = FontFamily.Default,
                                    )
                                    val displayText = word.text.lowercase()
                                    val layoutResult = textMeasurer.measure(
                                        text = displayText,
                                        style = style,
                                    )
                                    val topLeft = Offset(
                                        x = placedWord.x - layoutResult.size.width / 2f,
                                        y = placedWord.y - layoutResult.size.height / 2f,
                                    )
                                    drawText(
                                        textMeasurer = textMeasurer,
                                        text = displayText,
                                        topLeft = topLeft,
                                        style = style,
                                    )
                                    // The red dot above the sung word.
                                    if (isActive) {
                                        drawCircle(
                                            color = Color(0xFFFF3B30),
                                            radius = 3.5.dp.toPx(),
                                            center = Offset(
                                                placedWord.x,
                                                placedWord.y - layoutResult.size.height / 2f - 10.dp.toPx(),
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConstellationEmptyState(
    message: String,
    detail: String?,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = DesignTokens.ScreenPadding, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        if (detail != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedButton(onClick = onRetry) { Text("Retry") }
    }
}

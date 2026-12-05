package com.mozammil.verieon.ui.aurora

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mozammil.verieon.model.LiquidGlassIntensity
import com.mozammil.verieon.model.LyricLine
import com.mozammil.verieon.ui.player.BlurredLyricsBackdrop
import com.mozammil.verieon.ui.player.LyricsStatus
import com.mozammil.verieon.ui.player.LyricsViewModel
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * How many words are on screen at once: the word being sung plus
 * the three before it. Older words leave at the top.
 */
const val NEEDLE_MAX_VISIBLE: Int = 4

/**
 * The current (newest, bottom) word's font size as a fraction of
 * the view height — the reel's word is ~7–9% of the frame.
 */
const val NEEDLE_CURRENT_SIZE_FRACTION: Float = 0.085f

/** Peak motion-blur radius (dp) during a word change. */
const val NEEDLE_TRANSITION_BLUR_DP: Float = 8f

/** Slide duration (ms) for the stack moving up one word. */
const val NEEDLE_SLIDE_MS: Int = 300

/**
 * One visible word in the Needle stack. [recency] 0 is the word
 * being sung (bottom, largest); 1 is the word before it, and so
 * on up the stack.
 */
data class NeedleWord(
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val recency: Int,
)

/**
 * The visible stack at [activeWord]: the sung word plus the
 * [NEEDLE_MAX_VISIBLE] - 1 words before it, oldest first (top) so
 * the current word is last (bottom). Empty when nothing is sung
 * yet ([activeWord] < 0) — the view shows only the blurred art
 * during a music intro.
 */
fun needleStack(
    words: List<ConstellationWord>,
    activeWord: Int,
    maxVisible: Int = NEEDLE_MAX_VISIBLE,
): List<NeedleWord> {
    if (activeWord < 0 || words.isEmpty()) return emptyList()
    val first = maxOf(0, activeWord - maxVisible + 1)
    return (first..activeWord).map { index ->
        val word = words[index]
        NeedleWord(
            text = word.text,
            startMs = word.startMs,
            endMs = word.endMs,
            recency = activeWord - index,
        )
    }
}

/**
 * Font-size factor by recency: the current word is full size, the
 * one above it half, the one above that a quarter, anything older
 * smaller still.
 */
fun needleSizeFactor(recency: Int): Float = when (recency) {
    0 -> 1.0f
    1 -> 0.5f
    2 -> 0.25f
    else -> 0.14f
}

/** Opacity by recency: same white, softer the older the word. */
fun needleAlpha(recency: Int): Float = when (recency) {
    0 -> 1.0f
    1 -> 0.78f
    2 -> 0.58f
    else -> 0.42f
}

/**
 * Needle lyrics (v1.3 — needlemac reel, "Attention").
 *
 * ONE WORD PER LINE, stacked vertically and centre-aligned: the
 * word being sung sits at the bottom at maximum size, the words
 * before it above it at half, then a quarter size — all white,
 * all heavy grotesque sans, no outline, shadow, glow, karaoke
 * fill or colour change. As each new word is sung it appears at
 * the bottom at full size and the stack slides up one step; after
 * four words the oldest leaves at the top.
 *
 * The background is the full-bleed album art, heavily blurred
 * and darkened ([BlurredLyricsBackdrop] at HIGH intensity), with
 * a slow subtle zoom and drift. The slide on every new word
 * carries a brief blur that settles sharp — true motion blur on
 * text is not available in Compose, so the transition is a fast
 * slide + a blur that snaps in and decays over ~300 ms.
 *
 * Same data source as the constellation view ([LyricsViewModel] +
 * the existing [com.mozammil.verieon.model.LrcParser] word
 * timings via [buildConstellationWords]) — only the rendering is
 * new. Unsynced lyrics fall back to the plain scrolling list,
 * because a stack needs sync. Before the first word is sung the
 * stack stays empty — blurred art only, no words — so a music
 * intro shows no lyrics.
 */
@Composable
fun NeedleLyricsView(
    viewModel: LyricsViewModel,
    positionMs: Long,
    modifier: Modifier = Modifier,
    // The lyrics sheet already has its own "Lyrics" title above
    // the stack, so it hides this one; the ribbon panel keeps it.
    showTitle: Boolean = true,
) {
    val state by viewModel.state.collectAsState()
    val textSizeSp by viewModel.textSizeSp.collectAsState()
    val tapToSeek by viewModel.tapToSeek.collectAsState()
    val currentTrack by viewModel.currentTrack.collectAsState()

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
                ) { CircularProgressIndicator(color = Color.White) }
            }
            LyricsStatus.Empty -> {
                NeedleEmptyState(
                    message = "No lyrics found for this song",
                    detail = "Lyrics come from LRCLib — not every song has them yet.",
                    onRetry = { viewModel.refresh() },
                )
            }
            is LyricsStatus.Error -> {
                NeedleEmptyState(
                    message = status.message,
                    detail = null,
                    onRetry = { viewModel.refresh() },
                )
            }
            LyricsStatus.Ready -> {
                if (!state.isSynced) {
                    // Plain (unsynced) lyrics: a simple scrolling
                    // list — a stack needs sync, so there is no
                    // Needle here, only readable lines.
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
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        // BoxWithConstraints values do not reach
                        // inside AnimatedContent's lambda (it is not
                        // a BoxWithConstraintsScope), so capture
                        // them here first.
                        val boxMaxHeight = maxHeight
                        val boxMaxWidth = maxWidth
                        // Background: full-bleed album art, heavily
                        // blurred and darkened, with a slow subtle
                        // zoom + drift — the reel's living backdrop.
                        // The scale never drops below 1.0, so the
                        // zoom never exposes an edge.
                        val drift = rememberInfiniteTransition(
                            label = "needleBackdropDrift",
                        )
                        val zoom by drift.animateFloat(
                            initialValue = 1.0f,
                            targetValue = 1.08f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(24000),
                                repeatMode = RepeatMode.Reverse,
                            ),
                            label = "needleZoom",
                        )
                        val driftY by drift.animateFloat(
                            initialValue = -6f,
                            targetValue = 6f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(24000),
                                repeatMode = RepeatMode.Reverse,
                            ),
                            label = "needleDriftY",
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = zoom
                                    scaleY = zoom
                                    translationY = driftY
                                },
                        ) {
                            BlurredLyricsBackdrop(
                                artworkUrl = currentTrack?.thumbnailUrl,
                                intensity = LiquidGlassIntensity.HIGH,
                                scrimAlpha = 0.75f,
                            )
                        }
                        // Motion-blur settle: on every new word the
                        // stack blurs briefly, then sharpens — the
                        // closest Compose gets to the reel's vertical
                        // motion blur during the slide.
                        val blurAnim = remember { Animatable(0f) }
                        LaunchedEffect(activeWord) {
                            if (activeWord >= 0) {
                                blurAnim.snapTo(NEEDLE_TRANSITION_BLUR_DP)
                                blurAnim.animateTo(0f, tween(NEEDLE_SLIDE_MS))
                            }
                        }
                        // The stack slides up one step on every new
                        // word. Key -1 (before the first word) is
                        // an empty stack — blurred art only.
                        AnimatedContent(
                            targetState = activeWord,
                            transitionSpec = {
                                (slideInVertically(tween(NEEDLE_SLIDE_MS)) { it / 3 } +
                                    fadeIn(tween(200))) togetherWith
                                    (slideOutVertically(tween(NEEDLE_SLIDE_MS)) { -it / 3 } +
                                        fadeOut(tween(200)))
                            },
                            label = "needleStack",
                            modifier = Modifier.fillMaxSize(),
                        ) { key ->
                            val visible = remember(words, key) {
                                needleStack(words, key)
                            }
                            val textMeasurer = rememberTextMeasurer()
                            val density = LocalDensity.current
                            // The user's lyrics text-size setting
                            // scales the whole stack (default 24sp
                            // = factor 1.0), so the size slider
                            // still does something in this style.
                            val userFactor = (textSizeSp / 24f)
                                .coerceIn(0.75f, 1.4f)
                            val baseSizeSp = boxMaxHeight.value *
                                NEEDLE_CURRENT_SIZE_FRACTION * userFactor
                            val maxWidthPx = with(density) {
                                boxMaxWidth.toPx()
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .blur(blurAnim.value.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                for (word in visible) {
                                    val sizeFactor = needleSizeFactor(word.recency)
                                    val targetSize = (baseSizeSp * sizeFactor).sp
                                    val style = TextStyle(
                                        fontSize = targetSize,
                                        fontWeight = FontWeight.Black,
                                        color = Color.White.copy(
                                            alpha = needleAlpha(word.recency),
                                        ),
                                    )
                                    // A very long word must not
                                    // overflow the sides: measure it
                                    // and shrink it to fit 94% of
                                    // the width. Short words keep
                                    // their full graded size.
                                    val displayText = word.text.lowercase()
                                    val measured = textMeasurer.measure(
                                        text = displayText,
                                        style = style,
                                    )
                                    val widthCap = if (measured.size.width > 0) {
                                        (maxWidthPx * 0.94f /
                                            measured.size.width)
                                            .coerceIn(0.4f, 1f)
                                    } else {
                                        1f
                                    }
                                    Text(
                                        text = displayText,
                                        fontSize = (baseSizeSp * sizeFactor * widthCap).sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color.White.copy(
                                            alpha = needleAlpha(word.recency),
                                        ),
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(
                                                if (tapToSeek) {
                                                    Modifier.clickable {
                                                        viewModel.seekTo(word.startMs)
                                                    }
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .padding(vertical = 1.dp),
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

@Composable
private fun NeedleEmptyState(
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

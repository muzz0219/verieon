package com.mozammil.verieon.ui.deck

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.formatDuration
import com.mozammil.verieon.ui.common.formatSongMeta
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Deck Up Next row (redesign Stage 3, Direction 3 — DECK).
 *
 * A stack of cards, each 68 dp tall with real 12 dp gaps (the
 * gaps live in the list, cards never touch), 56 dp art, title /
 * artist / meta on separate lines, a 48 dp drag grip (the
 * caller's [leadingContent]), and the current card stamped with a
 * gold "NOW PLAYING" corner label plus an animated equaliser bar.
 * Reorder by dragging a card out and dropping it, or by the fan;
 * remove by flicking a row left (the flick wrapper lives in
 * [com.mozammil.verieon.ui.player.QueueSheet]).
 */
@Composable
fun DeckQueueRow(
    track: Track,
    isCurrent: Boolean,
    isAi: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingContent: @Composable (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DeckTokens.QueueCardHeight)
            .clip(RoundedCornerShape(DeckTokens.CardRadius))
            .background(
                if (isCurrent) {
                    DeckTokens.CardSurfaceTop
                } else {
                    DeckTokens.CardSurface
                },
                RoundedCornerShape(DeckTokens.CardRadius),
            )
            .border(
                1.dp,
                if (isCurrent) {
                    DeckTokens.Gold.copy(alpha = 0.6f)
                } else {
                    DeckTokens.CardBorder
                },
                RoundedCornerShape(DeckTokens.CardRadius),
            )
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = DesignTokens.RowVerticalPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingContent != null) {
                leadingContent()
                Spacer(modifier = Modifier.width(4.dp))
            }
            Artwork(
                url = track.thumbnailUrl,
                videoId = track.videoId,
                modifier = Modifier.size(56.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    track.title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (track.artist.isNotBlank()) {
                    Text(
                        track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val meta = formatSongMeta(track)
                if (meta.isNotBlank()) {
                    Text(
                        meta,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = Color.White.copy(alpha = 0.6f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (isAi && !isCurrent) {
                    Text(
                        text = "✦ AI pick",
                        style = MaterialTheme.typography.bodySmall,
                        color = DeckTokens.GoldText,
                        maxLines = 1,
                    )
                }
                if (isCurrent) {
                    Text(
                        text = "Now playing",
                        style = MaterialTheme.typography.bodySmall,
                        color = DeckTokens.GoldText,
                        maxLines = 1,
                    )
                }
            }
            if (isCurrent) {
                DeckEqualiserBars(modifier = Modifier.padding(horizontal = 8.dp))
            }
            if (trailingContent != null) {
                Spacer(modifier = Modifier.width(8.dp))
                trailingContent()
            }
        }
        // Gold "NOW PLAYING" corner stamp.
        if (isCurrent) {
            Text(
                text = "NOW PLAYING",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                ),
                color = Color.Black,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .background(
                        DeckTokens.Gold,
                        RoundedCornerShape(bottomStart = 8.dp),
                    )
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
}

/** Three bars that dance while the current track plays. */
@Composable
fun DeckEqualiserBars(modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "deckEq")
    val bar1 by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(480, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "deckEq1",
    )
    val bar2 by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(620, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "deckEq2",
    )
    val bar3 by infinite.animateFloat(
        initialValue = 0.5f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(540, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "deckEq3",
    )
    Row(
        modifier = modifier.height(18.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        listOf(bar1, bar2, bar3).forEach { fraction ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height((18 * fraction).dp)
                    .background(DeckTokens.Gold, RoundedCornerShape(1.dp)),
            )
        }
    }
}

/** Mono duration, for the label card's corners. */
fun deckFormatDuration(seconds: Long?): String =
    if (seconds == null) "" else formatDuration(seconds)

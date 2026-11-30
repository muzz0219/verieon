package com.mozammil.verieon.ui.concert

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
import androidx.compose.foundation.layout.fillMaxSize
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
import com.mozammil.verieon.ui.common.formatSongMeta
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Concert Up Next row (redesign Stage 4 — CONCERT STAGE).
 *
 * A 68 dp row with real 12 dp gaps (the gaps live in the list,
 * rows never touch), 56 dp gold-framed art, title / artist / meta
 * on separate lines, a 48 dp drag grip (the caller's
 * [leadingContent]), and the current track marked with a red left
 * edge bar + a "Now playing" label + amber equaliser bars — never
 * just a tint. Reorder by long-press drag (owned by
 * [com.mozammil.verieon.ui.player.QueueSheet]).
 */
@Composable
fun ConcertQueueRow(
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
            .heightIn(min = ConcertTokens.QueueRowHeight)
            .clip(RoundedCornerShape(ConcertTokens.CardRadius))
            .background(
                if (isCurrent) {
                    ConcertTokens.SurfaceTop
                } else {
                    ConcertTokens.Surface
                },
                RoundedCornerShape(ConcertTokens.CardRadius),
            )
            .border(
                1.dp,
                if (isCurrent) {
                    ConcertTokens.Red.copy(alpha = 0.7f)
                } else {
                    ConcertTokens.CardBorder
                },
                RoundedCornerShape(ConcertTokens.CardRadius),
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
            // Gold-framed poster art.
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(ConcertTokens.PosterRadius))
                    .border(
                        2.dp,
                        ConcertTokens.GoldFrame,
                        RoundedCornerShape(ConcertTokens.PosterRadius),
                    ),
            ) {
                Artwork(
                    url = track.thumbnailUrl,
                    videoId = track.videoId,
                    cornerRadiusDp = 10.dp,
                    modifier = Modifier.fillMaxSize(),
                )
            }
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
                        color = ConcertTokens.RedText,
                        maxLines = 1,
                    )
                }
                if (isCurrent) {
                    Text(
                        text = "Now playing",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = ConcertTokens.RedText,
                        maxLines = 1,
                    )
                }
            }
            if (isCurrent) {
                ConcertEqualiserBars(modifier = Modifier.padding(horizontal = 8.dp))
            }
            if (trailingContent != null) {
                Spacer(modifier = Modifier.width(8.dp))
                trailingContent()
            }
        }
        // Red "LIVE NOW" corner tag on the current row.
        if (isCurrent) {
            Text(
                text = "LIVE NOW",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                ),
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .background(
                        ConcertTokens.Red,
                        RoundedCornerShape(bottomStart = 8.dp),
                    )
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
}

/** Three amber bars that dance while the current track plays. */
@Composable
fun ConcertEqualiserBars(modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "concertEq")
    val bar1 by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(480, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "concertEq1",
    )
    val bar2 by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(620, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "concertEq2",
    )
    val bar3 by infinite.animateFloat(
        initialValue = 0.5f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(540, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "concertEq3",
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
                    .background(ConcertTokens.Amber, RoundedCornerShape(1.dp)),
            )
        }
    }
}

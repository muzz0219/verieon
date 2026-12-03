package com.mozammil.verieon.ui.vinyl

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
import androidx.compose.foundation.shape.CircleShape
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
import com.mozammil.verieon.ui.common.formatDuration
import com.mozammil.verieon.ui.common.formatQueueSubtitle
import com.mozammil.verieon.ui.common.ArtworkPauseOverlay
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Vinyl Flow Up Next row (redesign Stage 4 — VINYL FLOW).
 *
 * A stack of 68 dp cards with real 12 dp gaps, 56 dp disc art
 * (the track artwork as the gold-ringed label), title / artist /
 * meta on separate lines, and the current card stamped with an
 * amber "NOW SPINNING" label plus animated equaliser bars.
 * Reorder by the drag grip (owned by
 * [com.mozammil.verieon.ui.player.QueueSheet]).
 */
@Composable
fun VinylQueueRow(
    track: Track,
    isCurrent: Boolean,
    isAi: Boolean = false,
    isPlaying: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingContent: @Composable (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = VinylTokens.QueueCardHeight)
            .clip(RoundedCornerShape(VinylTokens.CardRadius))
            .background(
                if (isCurrent) {
                    VinylTokens.SurfaceTop
                } else {
                    VinylTokens.Surface
                },
                RoundedCornerShape(VinylTokens.CardRadius),
            )
            .border(
                1.dp,
                if (isCurrent) {
                    VinylTokens.Amber.copy(alpha = 0.6f)
                } else {
                    VinylTokens.CardBorder
                },
                RoundedCornerShape(VinylTokens.CardRadius),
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
            // Echo queue reference: pause bars on the disc of the
            // row that is actually playing.
            Box(
                modifier = Modifier.size(56.dp),
                contentAlignment = Alignment.Center,
            ) {
                VinylDisc(
                    thumbnailUrl = track.thumbnailUrl,
                    videoId = track.videoId,
                    size = 56.dp,
                    rotation = 0f,
                )
                if (isCurrent && isPlaying) {
                    ArtworkPauseOverlay(
                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    track.title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = VinylTokens.Cream,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val queueSubtitle = formatQueueSubtitle(track)
                if (queueSubtitle.isNotBlank()) {
                    Text(
                        queueSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = VinylTokens.Cream.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (isAi && !isCurrent) {
                    Text(
                        text = "✦ AI pick",
                        style = MaterialTheme.typography.bodySmall,
                        color = VinylTokens.AmberText,
                        maxLines = 1,
                    )
                }
                if (isCurrent) {
                    Text(
                        text = "Now spinning",
                        style = MaterialTheme.typography.bodySmall,
                        color = VinylTokens.AmberText,
                        maxLines = 1,
                    )
                }
            }
            if (isCurrent) {
                VinylEqualiserBars(modifier = Modifier.padding(horizontal = 8.dp))
            }
            if (trailingContent != null) {
                Spacer(modifier = Modifier.width(8.dp))
                trailingContent()
            }
        }
        // Amber "NOW SPINNING" corner stamp.
        if (isCurrent) {
            Text(
                text = "NOW SPINNING",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                ),
                color = Color.Black,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .background(
                        VinylTokens.Amber,
                        RoundedCornerShape(bottomStart = 8.dp),
                    )
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
}

/** Three bars that dance while the current track plays. */
@Composable
fun VinylEqualiserBars(modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "vinylEq")
    val bar1 by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(480, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "vinylEq1",
    )
    val bar2 by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(620, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "vinylEq2",
    )
    val bar3 by infinite.animateFloat(
        initialValue = 0.5f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(540, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "vinylEq3",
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
                    .background(VinylTokens.Amber, RoundedCornerShape(1.dp)),
            )
        }
    }
}

/** Mono duration, for the player label's corners. */
fun vinylFormatDuration(seconds: Long?): String =
    if (seconds == null) "" else formatDuration(seconds)

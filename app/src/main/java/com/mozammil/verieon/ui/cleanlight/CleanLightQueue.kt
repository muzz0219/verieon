package com.mozammil.verieon.ui.cleanlight

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.formatQueueSubtitle
import com.mozammil.verieon.ui.common.ArtworkPauseOverlay
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Clean Light Up Next row (redesign Stage 4, Direction 6 —
 * CLEAN LIGHT).
 *
 * A clean row, 68 dp tall with real 12 dp gaps (the gaps live
 * in the list, rows never touch): 56 dp square art, bold title,
 * small grey artist line, mono meta line. The current row is
 * labelled with a pale-blue "Now playing" line — never just
 * tinted — and its border turns pale blue. No card chrome, no
 * stamp: the label is the marker, like the reference's quiet
 * "UP NEXT" list.
 */
@Composable
fun CleanLightQueueRow(
    track: Track,
    isCurrent: Boolean,
    isAi: Boolean = false,
    isPlaying: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingContent: @Composable (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = CleanLightTokens.QueueRowHeight)
            .clip(RoundedCornerShape(CleanLightTokens.CardRadius))
            .background(
                if (isCurrent) {
                    CleanLightTokens.SurfaceTop
                } else {
                    CleanLightTokens.Surface
                },
                RoundedCornerShape(CleanLightTokens.CardRadius),
            )
            .border(
                1.dp,
                if (isCurrent) {
                    CleanLightTokens.Accent.copy(alpha = 0.6f)
                } else {
                    CleanLightTokens.Hairline
                },
                RoundedCornerShape(CleanLightTokens.CardRadius),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = DesignTokens.RowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingContent != null) {
            leadingContent()
            Spacer(modifier = Modifier.width(4.dp))
        }
        Artwork(
            url = track.thumbnailUrl,
            videoId = track.videoId,
            cornerRadiusDp = CleanLightTokens.ArtRadius,
            modifier = Modifier.size(56.dp),
            overlay = if (isCurrent && isPlaying) {
                { ArtworkPauseOverlay(modifier = Modifier.fillMaxSize()) }
            } else {
                null
            },
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                track.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = CleanLightTokens.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val queueSubtitle = formatQueueSubtitle(track)
            if (queueSubtitle.isNotBlank()) {
                Text(
                    queueSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CleanLightTokens.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isAi && !isCurrent) {
                Text(
                    text = "✦ AI pick",
                    style = MaterialTheme.typography.bodySmall,
                    color = CleanLightTokens.AccentText,
                    maxLines = 1,
                )
            }
            if (isCurrent) {
                Text(
                    text = "Now playing",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = CleanLightTokens.AccentText,
                    maxLines = 1,
                )
            }
        }
        if (trailingContent != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailingContent()
        }
    }
}

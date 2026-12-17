package com.mozammil.verieon.ui.ytmusic

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.ArtworkPauseOverlay
import com.mozammil.verieon.ui.common.formatQueueSubtitle
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * YouTube Music Up Next row: square thumb (pause bars on the
 * playing row), title white, artist • duration grey, current row
 * on a dark-grey surface — the YT Music queue look.
 */
@Composable
fun YtMusicQueueRow(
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
            .heightIn(min = DesignTokens.QueueRowMinHeight)
            .background(if (isCurrent) YtMusicTokens.Surface else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(
                start = 16.dp, end = 16.dp,
                top = DesignTokens.RowVerticalPadding,
                bottom = DesignTokens.RowVerticalPadding,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingContent != null) {
            leadingContent()
            Spacer(modifier = Modifier.width(4.dp))
        }
        Artwork(
            url = track.thumbnailUrl,
            videoId = track.videoId,
            sizePx = ArtworkUrls.ROW_SIZE,
            cornerRadiusDp = 4.dp,
            modifier = Modifier.size(56.dp),
            overlay = if (isCurrent && isPlaying) {
                { ArtworkPauseOverlay() }
            } else {
                null
            },
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                track.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = formatQueueSubtitle(track)
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = YtMusicTokens.TextGrey,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isAi && !isCurrent) {
                Text(
                    text = "✦ AI pick",
                    style = MaterialTheme.typography.bodySmall,
                    color = YtMusicTokens.TextGrey,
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

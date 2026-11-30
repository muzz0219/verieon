package com.mozammil.octave.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mozammil.octave.model.Track
import com.mozammil.octave.ui.theme.DesignTokens

/** Shared song row (ARCHITECTURE.md §11): 56dp artwork, title,
 *  artist, plays/views + duration on their own line, tap to play.
 *  Screens compose this — no screen re-implements a song row.
 *  [subtitleExtra] is an optional extra line (Slice 2.4: the matched
 *  lyric line under a find-by-lyric result, so the user sees why it
 *  matched).
 *
 *  Hotfix 2.2, Job 8: the artist and the plays/views count used to
 *  share one line, glued together by the parser ("… & A.M.
 *  Turaz219M plays") and then chopped mid-word by the ellipsis. The
 *  count now lives on its own line ([formatSongMeta]) and the artist
 *  line wraps to two lines, so the two can never collide and the
 *  count is never truncated away by a long artist list. The title
 *  takes an explicit onSurface colour (Job 5): a bare default-colour
 *  title was the text that went missing in the search dropdown.
 */
@Composable
fun SongRow(
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingContent: @Composable (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    subtitleExtra: String? = null,
    /**
     * Redesign Stage 3, Orbit: circular artwork (56 dp circle)
     * instead of the 8 dp rounded square — artwork is always a
     * circle in the Orbit skin.
     */
    circularArt: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            // Design token (Stage 1, fix #5): 12 dp minimum vertical
            // padding on a tappable row — the old 8 dp is why Up Next
            // felt jammed. Title / artist / meta each on their own
            // line (see below) so the three can never collide.
            .padding(vertical = DesignTokens.RowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingContent != null) {
            leadingContent()
            Spacer(modifier = Modifier.width(12.dp))
        }
        // Hi-res via Artwork (videoId lets a missing thumb fall back
        // to the video's maxres image). Orbit renders the art as a
        // circle (28 dp radius on a 56 dp row).
        Artwork(
            url = track.thumbnailUrl,
            videoId = track.videoId,
            cornerRadiusDp = if (circularArt) 28.dp else 8.dp,
            modifier = Modifier.size(56.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                track.title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (track.artist.isNotBlank()) {
                Text(
                    track.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    // Two lines, word-wrapped: a long artist list
                    // wraps at a word boundary instead of being
                    // chopped mid-word ("… & A....").
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // Plays/views + duration, on their own line — never
            // sharing the artist's line, so they can never collide
            // with it and are never truncated away by it.
            val meta = formatSongMeta(track)
            if (meta.isNotBlank()) {
                Text(
                    meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            subtitleExtra?.let { extra ->
                Text(
                    extra,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailingContent != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailingContent()
        }
    }
}

/**
 * The meta line under a song row: plays/views + duration, in the
 * server's own words ("219M plays • 3:24"). Blank when the track
 * carries neither — the row then shows title + artist only.
 */
fun formatSongMeta(track: Track): String {
    val duration = track.durationSeconds?.let { formatDuration(it) }
    return listOfNotNull(
        track.viewCount?.takeIf { it.isNotBlank() },
        duration,
    ).joinToString(" • ")
}

/** "Artist • 219M plays • 3:24" — the old one-line subtitle, kept
 *  for callers that need the whole subtitle as a single string. */
fun formatSongSubtitle(track: Track): String {
    val duration = track.durationSeconds?.let { formatDuration(it) }
    return listOfNotNull(
        track.artist.takeIf { it.isNotBlank() },
        track.viewCount?.takeIf { it.isNotBlank() },
        duration,
    ).joinToString(" • ")
}

/** 204 -> "3:24", 3723 -> "1:02:03". */
fun formatDuration(seconds: Long): String {
    val minutes = seconds / 60
    val remaining = seconds % 60
    return if (minutes >= 60) {
        "%d:%02d:%02d".format(minutes / 60, minutes % 60, remaining)
    } else {
        "%d:%02d".format(minutes, remaining)
    }
}

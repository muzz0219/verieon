package com.mozammil.verieon.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.common.formatPlayCount
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * A play/view count glued onto the end of an artist name.
 *
 * Verdict fix (30 Nov 2026, Library screenshot): a Library row
 * showed "… & A.M. Turaz219M …" — the count glued to the last
 * artist with no separator at all. Hotfix 2.2 Job 8 fixed the
 * parser paths that build [Track] from runs
 * (`artistFromRuns` / `runsToText`), but two paths still carry the
 * glue into stored tracks: [com.mozammil.verieon.model.ShelfItem.toTrack]
 * copies the raw subtitle verbatim into `artist`, and the two-row
 * shelf parser builds that subtitle with `runsText` (runs joined
 * with ""), so a response that omits the " • " run between the last
 * artist and the count stores "Turaz219M plays" as the artist.
 * Those glued strings already sit in Room history/liked entries,
 * so the fix is at display time, here — the one shared row — not
 * in the parser: the artist prints clean and the count moves to
 * the meta line, where it belongs.
 *
 * The count phrase is a trailing number + optional compact unit +
 * a unit word ("219M plays", "101K views", "3.4M views"), glued
 * directly to the last word or separated by " • " / space; or a
 * bare compact number glued to a letter ("Turaz219M"). A plain
 * name ending in digits with no unit ("Maroon 5", "Blink-182")
 * never matches, so real names are never stripped.
 */
private val TRAILING_COUNT = Regex(
    """^(.*?)(\d[\d.,]*\s*(?:[KMB]|million|billion|thousand)?\s*(?:plays|views|listens|streams|subscribers|monthly listeners|monthly audience)|\d[\d.,]*[KMB])\s*$""",
    RegexOption.IGNORE_CASE,
)

/**
 * Split a possibly-glued artist into (clean artist, extracted
 * count). The count is null when the name carries none. A name
 * that IS only a count yields ("", count) — the row then hides
 * the artist line and shows the count on the meta line.
 */
fun splitGluedCount(artist: String): Pair<String, String?> {
    val match = TRAILING_COUNT.matchEntire(artist.trim()) ?: return artist to null
    val name = match.groupValues[1]
        .trim()
        .trimEnd('•', '·', '/')
        .trim()
    val count = match.groupValues[2].trim()
    if (name.isBlank()) return "" to count
    return name to count
}

/** The artist name with any glued trailing play/view count removed. */
fun cleanArtistName(artist: String): String = splitGluedCount(artist).first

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
@OptIn(ExperimentalFoundationApi::class)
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
    /**
     * Organisation pass, §13.3 item 2: the currently playing track
     * is highlighted (tinted background + accent title) and shows a
     * playing indicator when it is actually playing ([isPlaying]);
     * when paused it keeps the highlight with flat bars.
     */
    isActive: Boolean = false,
    isPlaying: Boolean = false,
    /**
     * Organisation pass, V2: ranked/chart rows allow 2-line titles;
     * every other row keeps the 1-line Library behaviour. Default 1
     * so existing call sites are unaffected.
     */
    titleMaxLines: Int = 1,
    /**
     * Echo queue style (1 Dec 2026, Echo queue reference): title on
     * one line, "artist • duration" on the second, no separate meta
     * line — and pause bars on the artwork of the playing row. Only
     * the queue sheet passes true; every other caller keeps the
     * library behaviour (2-line titles where asked, artist on two
     * lines, count • duration meta line).
     */
    queueStyle: Boolean = false,
    /**
     * Organisation pass, §13.3 item 6: long-press enters
     * multi-select. Null (default) keeps plain tap-only rows.
     */
    onLongClick: (() -> Unit)? = null,
) {
    val rowModifier = modifier
        .fillMaxWidth()
        .then(
            if (onLongClick != null) {
                Modifier.combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                )
            } else {
                Modifier.clickable(onClick = onClick)
            },
        )
        // Design token (Stage 1, fix #5): 12 dp minimum vertical
        // padding on a tappable row — the old 8 dp is why Up Next
        // felt jammed. Title / artist / meta each on their own
        // line (see below) so the three can never collide.
        .padding(vertical = DesignTokens.RowVerticalPadding)
        .then(
            if (isActive) {
                Modifier
                    .background(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(8.dp),
                    )
                    .padding(horizontal = 8.dp)
            } else {
                Modifier
            },
        )
    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingContent != null) {
            leadingContent()
            Spacer(modifier = Modifier.width(12.dp))
        }
        // Hi-res via Artwork (videoId lets a missing thumb fall back
        // to the video's maxres image). Orbit renders the art as a
        // circle (28 dp radius on a 56 dp row). Echo queue style:
        // pause bars on the artwork of the row that is actually
        // playing.
        Artwork(
            url = track.thumbnailUrl,
            videoId = track.videoId,
            cornerRadiusDp = if (circularArt) 28.dp else 8.dp,
            modifier = Modifier.size(56.dp),
            overlay = if (queueStyle && isActive && isPlaying) {
                { ArtworkPauseOverlay(modifier = Modifier.fillMaxSize()) }
            } else {
                null
            },
        )
        Spacer(modifier = Modifier.width(12.dp))
        if (isActive) {
            PlayingIndicator(
                playing = isPlaying,
                modifier = Modifier.padding(end = 8.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                track.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isActive) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = if (queueStyle) 1 else titleMaxLines,
                overflow = TextOverflow.Ellipsis,
            )
            if (queueStyle) {
                // Echo queue style: "artist • duration" on the
                // second line, one line, never split.
                val queueSubtitle = formatQueueSubtitle(track)
                if (queueSubtitle.isNotBlank()) {
                    Text(
                        queueSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else if (track.artist.isNotBlank()) {
                Text(
                    // Verdict fix: a stored artist can carry a glued
                    // trailing count ("…Turaz219M plays") — print the
                    // clean name; the count moves to the meta line.
                    cleanArtistName(track.artist),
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
            // with it and are never truncated away by it. Skipped
            // in queue style: the duration already rides the
            // subtitle line, and Echo's queue shows no count.
            if (!queueStyle) {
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
 *
 * Verdict fix: when the server count is absent from [Track.viewCount]
 * but glued onto the artist ("…Turaz219M plays"), the extracted
 * count is shown here in its compact form ("219M") instead — the
 * count is never lost and never glued to the name.
 */
fun formatSongMeta(track: Track): String {
    val duration = track.durationSeconds?.let { formatDuration(it) }
    val count = track.viewCount?.takeIf { it.isNotBlank() }
        ?: splitGluedCount(track.artist).second?.let { formatPlayCount(it) }
    return listOfNotNull(
        count,
        duration,
    ).joinToString(" • ")
}

/** Echo-style queue subtitle: "Artist • 3:24" — the artist and
 *  the duration on ONE line, no view count. Every queue row uses
 *  this (1 Dec 2026, Echo queue reference): title on line one,
 *  this subtitle on line two, so nothing wraps mid-word and the
 *  duration is never truncated away by a long artist list. */
fun formatQueueSubtitle(track: Track): String {
    val artist = cleanArtistName(track.artist)
    val duration = track.durationSeconds?.let { formatDuration(it) }
    return listOfNotNull(
        artist.takeIf { it.isNotBlank() },
        duration,
    ).joinToString(" • ")
}

/** "Artist • 219M plays • 3:24" — the old one-line subtitle, kept
 *  for callers that need the whole subtitle as a single string. The
 *  artist prints clean: a glued count is split out and rejoined
 *  with " • " like a proper segment, never glued to the name. */
fun formatSongSubtitle(track: Track): String {
    val duration = track.durationSeconds?.let { formatDuration(it) }
    val (cleanArtist, gluedCount) = splitGluedCount(track.artist)
    val count = track.viewCount?.takeIf { it.isNotBlank() }
        ?: gluedCount?.let { formatPlayCount(it) }
    return listOfNotNull(
        cleanArtist.takeIf { it.isNotBlank() },
        count,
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

/**
 * Playing indicator for the active row (organisation pass, §13.3
 * item 2): four accent bars. Playing = staggered heights (a still
 * frame of an equaliser); paused = four flat low bars, so the
 * highlight alone never claims the track is playing. Static draw —
 * no animation loop on a list row.
 *
 * Library rebuild (30 Nov 2026, defect 3): the old three short
 * bars (14 dp wide, 16 dp tall) read as "..." inside the text
 * block at phone scale — the user saw dots next to the artist
 * line on the playing row. Four taller bars (18 dp wide, 20 dp
 * tall, with a wider gap) read unmistakably as an equaliser, and
 * the indicator sits before the title column, never inside it.
 */
@Composable
private fun PlayingIndicator(
    playing: Boolean,
    modifier: Modifier = Modifier,
) {
    val color = MaterialTheme.colorScheme.primary
    val heights = if (playing) {
        listOf(0.45f, 1f, 0.65f, 0.85f)
    } else {
        listOf(0.25f, 0.25f, 0.25f, 0.25f)
    }
    Canvas(
        modifier = modifier
            .width(18.dp)
            .height(20.dp),
    ) {
        val barWidth = size.width / 7f
        val gap = barWidth
        heights.forEachIndexed { index, fraction ->
            val barHeight = size.height * fraction
            drawRoundRect(
                color = color,
                topLeft = androidx.compose.ui.geometry.Offset(
                    x = index * (barWidth + gap),
                    y = size.height - barHeight,
                ),
                size = androidx.compose.ui.geometry.Size(barWidth, barHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()),
            )
        }
    }
}

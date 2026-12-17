package com.mozammil.verieon.ui.ytmusic

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * YouTube Music
 *
 * Five section rows, each led by a play-disc chip.
 * Tapping one jumps to that section on the Settings screen and
 * highlights it (the screen's existing jump +
 * highlight mechanism). The mapping is onto the sections that
 * actually ship: Library has no dedicated section yet, so it
 * lands on Audio & downloads — downloads & storage.
 *
 * The persistent search field stays at the top of the Settings
 * screen (owned by the screen); this list sits directly under it.
 */
data class YtMusicSection(
    val name: String,
    val subtitle: String,
    val icon: ImageVector,
    /** Section title on the Settings screen to jump to. */
    val section: String,
)

val YT_MUSIC_SECTIONS: List<YtMusicSection> = listOf(
    YtMusicSection(
        name = "Playback",
        subtitle = "Play, queue & history",
        icon = Icons.Filled.PlayArrow,
        section = "Playback",
    ),
    YtMusicSection(
        name = "Sound",
        subtitle = "Audio quality & downloads",
        icon = Icons.Filled.VolumeUp,
        section = "Audio & downloads",
    ),
    YtMusicSection(
        name = "Look",
        subtitle = "Skin, player & glass",
        icon = Icons.Filled.Palette,
        section = "Appearance",
    ),
    YtMusicSection(
        name = "Library",
        subtitle = "Downloads & storage",
        icon = Icons.Filled.LibraryMusic,
        section = "Audio & downloads",
    ),
    YtMusicSection(
        name = "About",
        subtitle = "Version & credits",
        icon = Icons.Filled.Info,
        section = "About",
    ),
)

@Composable
fun YtMusicSettingsSections(
    onJumpToSection: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "SETTINGS",
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 2.sp,
            ),
            color = YtMusicTokens.TextGrey,
        )
        Spacer(modifier = Modifier.height(12.dp))
        YT_MUSIC_SECTIONS.forEach { section ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(YtMusicTokens.RowRadius)
                    .background(YtMusicTokens.Surface, YtMusicTokens.RowRadius)
                    .border(1.dp, YtMusicTokens.Line, YtMusicTokens.RowRadius)
                    .clickable { onJumpToSection(section.section) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(48.dp).clip(YtMusicTokens.RowRadius)
                        .background(YtMusicTokens.Chip),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = section.name,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = section.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = section.icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

/** One search-result row: thumb, chevron. */
@Composable
fun YtMusicSettingsResultRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(YtMusicTokens.RowRadius)
            .background(YtMusicTokens.Surface, YtMusicTokens.RowRadius)
            .border(1.dp, YtMusicTokens.Line, YtMusicTokens.RowRadius)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
                    modifier = Modifier.size(40.dp).clip(YtMusicTokens.RowRadius)
                        .background(YtMusicTokens.Chip),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.7f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(20.dp),
        )
    }
}

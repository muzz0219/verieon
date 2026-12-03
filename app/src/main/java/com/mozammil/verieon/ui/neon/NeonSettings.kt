package com.mozammil.verieon.ui.neon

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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Neon Grid Settings (redesign Stage 4 — NEON GRID).
 *
 * Five angular "circuit" panels in a 2-column grid — one per
 * section that actually ships today. Tapping one jumps to that
 * section on the Settings screen and highlights it in cyan (the
 * screen's existing jump + highlight mechanism). The mapping is
 * onto the sections that actually ship: Library has no dedicated
 * section yet, so it lands on Audio & downloads — downloads &
 * storage.
 *
 * The persistent search field stays at the top of the Settings
 * screen (owned by the screen); this grid sits directly under it.
 */
data class NeonCircuit(
    val name: String,
    val subtitle: String,
    val icon: ImageVector,
    /** Section title on the Settings screen to jump to. */
    val section: String,
)

val NEON_CIRCUITS: List<NeonCircuit> = listOf(
    NeonCircuit(
        name = "Playback",
        subtitle = "Play, queue & history",
        icon = Icons.Filled.PlayArrow,
        section = "Playback",
    ),
    NeonCircuit(
        name = "Sound",
        subtitle = "Audio quality & downloads",
        icon = Icons.Filled.VolumeUp,
        section = "Audio & downloads",
    ),
    NeonCircuit(
        name = "Look",
        subtitle = "Skin, player & glass",
        icon = Icons.Filled.Palette,
        section = "Appearance",
    ),
    NeonCircuit(
        name = "Library",
        subtitle = "Downloads & storage",
        icon = Icons.Filled.LibraryMusic,
        section = "Audio & downloads",
    ),
    NeonCircuit(
        name = "About",
        subtitle = "Version & credits",
        icon = Icons.Filled.Info,
        section = "About",
    ),
)

@Composable
fun NeonSettingsCircuits(
    onJumpToSection: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "SETTINGS //",
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 2.sp,
            ),
            color = NeonTokens.Cyan,
        )
        Spacer(modifier = Modifier.height(12.dp))
        NEON_CIRCUITS.chunked(2).forEach { rowCircuits ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                rowCircuits.forEach { circuit ->
                    NeonCircuitCard(
                        circuit = circuit,
                        onClick = { onJumpToSection(circuit.section) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (rowCircuits.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun NeonCircuitCard(
    circuit: NeonCircuit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(NeonTokens.CardCut)
            .background(NeonTokens.Surface, NeonTokens.CardCut)
            .border(1.dp, NeonTokens.LineCyan, NeonTokens.CardCut)
            .clickable(onClick = onClick)
            .padding(vertical = 20.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(NeonTokens.ChipCut)
                .background(NeonTokens.Cyan.copy(alpha = 0.14f), NeonTokens.ChipCut)
                .border(1.dp, NeonTokens.Cyan, NeonTokens.ChipCut),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = circuit.icon,
                contentDescription = null,
                tint = NeonTokens.Cyan,
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = circuit.name.uppercase(),
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
            ),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = circuit.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.7f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** One search-result row: angular, cyan left edge, chevron. */
@Composable
fun NeonSettingsResultRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(NeonTokens.CardCut)
            .background(NeonTokens.Surface, NeonTokens.CardCut)
            .border(1.dp, NeonTokens.LineCyan, NeonTokens.CardCut)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(32.dp)
                .background(NeonTokens.Cyan),
        )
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
            tint = NeonTokens.Cyan,
            modifier = Modifier.size(20.dp),
        )
    }
}

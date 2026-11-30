package com.mozammil.verieon.ui.orbit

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Orbit Settings (redesign Stage 3, Direction 1 — ORBIT).
 *
 * Five planet-sections as a 2-column grid of large circular-icon
 * cards. Tapping one jumps to that section on the Settings screen
 * and highlights it in gold (the screen's existing jump +
 * highlight mechanism). The mapping is onto the sections that
 * actually ship today: Library has no dedicated section yet (the
 * full registry is Stage 3.2 work), so it lands on Audio &
 * downloads — downloads & storage.
 *
 * The persistent search field stays at the top of the Settings
 * screen (owned by the screen); this grid sits directly under it.
 */
data class OrbitPlanet(
    val name: String,
    val subtitle: String,
    val icon: ImageVector,
    /** Section title on the Settings screen to jump to. */
    val section: String,
)

val ORBIT_PLANETS: List<OrbitPlanet> = listOf(
    OrbitPlanet(
        name = "Playback",
        subtitle = "Play, queue & history",
        icon = Icons.Filled.PlayArrow,
        section = "Playback",
    ),
    OrbitPlanet(
        name = "Sound",
        subtitle = "Audio quality & downloads",
        icon = Icons.Filled.VolumeUp,
        section = "Audio & downloads",
    ),
    OrbitPlanet(
        name = "Look",
        subtitle = "Skin, player & glass",
        icon = Icons.Filled.Palette,
        section = "Appearance",
    ),
    OrbitPlanet(
        name = "Library",
        subtitle = "Downloads & storage",
        icon = Icons.Filled.LibraryMusic,
        section = "Audio & downloads",
    ),
    OrbitPlanet(
        name = "About",
        subtitle = "Version & credits",
        icon = Icons.Filled.Info,
        section = "About",
    ),
)

@Composable
fun OrbitSettingsPlanets(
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
            color = OrbitTokens.GoldText,
        )
        Spacer(modifier = Modifier.height(12.dp))
        ORBIT_PLANETS.chunked(2).forEach { rowPlanets ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                rowPlanets.forEach { planet ->
                    OrbitPlanetCard(
                        planet = planet,
                        onClick = { onJumpToSection(planet.section) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (rowPlanets.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun OrbitPlanetCard(
    planet: OrbitPlanet,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(OrbitTokens.Surface, RoundedCornerShape(20.dp))
            .border(1.dp, OrbitTokens.RingGold, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 20.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(OrbitTokens.Gold.copy(alpha = 0.16f), CircleShape)
                .border(1.dp, OrbitTokens.Gold, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = planet.icon,
                contentDescription = null,
                tint = OrbitTokens.Gold,
                modifier = Modifier.size(36.dp),
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = planet.name,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.SemiBold,
            ),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Text(
            text = planet.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.7f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

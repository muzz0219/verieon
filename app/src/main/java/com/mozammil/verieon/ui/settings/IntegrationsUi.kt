package com.mozammil.verieon.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mozammil.verieon.ui.skin.LocalSkin

/**
 * Shared UI for the Integrations screens (ListenBrainz +
 * Extensions, 1 Dec 2026).
 *
 * Per-skin design language, without ten if-branches: every colour
 * comes from [LocalSkin.current] — the active skin's own
 * background, surface and signature accent (each of the ten skins
 * carries distinct ARGB values in SkinRegistry), so these screens
 * look different under Aurora, Orbit, Vinyl Flow, Deck, Neon Grid,
 * Clean Light, Waveform Live, Concert Stage, Retro Cassette and
 * Frost, and follow the skin the moment the user switches it. The
 * section card radius comes from the skin too
 * ([com.mozammil.verieon.ui.skin.Skin.cardRadiusDp]).
 * Text itself stays on MaterialTheme typography so the screens
 * read like the rest of Settings.
 */

/** Full-screen skin wash: skin background + accent tint at the top. */
@Composable
fun IntegrationsBackground() {
    val skin = LocalSkin.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(skin.backgroundArgb))
            .background(
                Brush.verticalGradient(
                    0f to Color(skin.accentArgb).copy(alpha = 0.14f),
                    1f to Color(skin.accentArgb).copy(alpha = 0.03f),
                ),
            ),
    )
}

/** One grouped section on an Integrations screen. */
@Composable
fun IntegrationsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    val skin = LocalSkin.current
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = Color(skin.accentArgb),
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(skin.cardRadiusDp.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color(skin.surfaceArgb),
            ),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                content()
            }
        }
    }
}

/** A labelled switch row (same shape as Settings' SwitchRow). */
@Composable
fun IntegrationsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

/** A radio-style option row (same shape as Settings' AudioQualityRow). */
@Composable
fun IntegrationsOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Status tone for the connection pill. */
enum class IntegrationsStatusTone {
    CONNECTED, NOT_CONNECTED, CHECKING, ERROR,
}

/**
 * A status pill: a coloured dot + text. The dot colour is semantic
 * (green = connected, amber = checking, red = error, grey = not
 * connected) so it reads the same under every skin; the pill
 * itself sits on the skin's surface colour.
 */
@Composable
fun IntegrationsStatusPill(
    text: String,
    tone: IntegrationsStatusTone,
) {
    val skin = LocalSkin.current
    val dot = when (tone) {
        IntegrationsStatusTone.CONNECTED -> Color(0xFF4ADE80)
        IntegrationsStatusTone.NOT_CONNECTED -> Color(0xFF9CA3AF)
        IntegrationsStatusTone.CHECKING -> Color(0xFFFBBF24)
        IntegrationsStatusTone.ERROR -> Color(0xFFF87171)
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(skin.backgroundArgb).copy(alpha = 0.6f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dot),
        )
        Spacer(modifier = Modifier.size(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Vertical gap between sections on Integrations screens. */
@Composable
fun IntegrationsGap() {
    Spacer(modifier = Modifier.height(24.dp))
}

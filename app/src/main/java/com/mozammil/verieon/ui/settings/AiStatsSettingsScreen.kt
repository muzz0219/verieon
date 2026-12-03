package com.mozammil.verieon.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mozammil.verieon.ui.theme.DesignTokens
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.IconButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * AI & stats hub (settings-hub reorg, 1 Dec 2026): the AI Hub,
 * Listening Summary, Verieon Wrapped and Discover destinations —
 * moved verbatim out of the old single-scroll Settings screen.
 */
@Composable
fun AiStatsSettingsScreen(
    onAiHubClick: () -> Unit = {},
    onListeningSummaryClick: () -> Unit = {},
    onWrappedClick: () -> Unit = {},
    onDiscoverClick: () -> Unit = {},
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        SettingsBackground()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = DesignTokens.ScreenPadding,
                    vertical = 16.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.SectionGap),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = "AI Hub",
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "AI Hub, Listening Summary, Wrapped and Discover.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

                SettingsSection(title = "AI & stats") {
                    // AI Hub track (Echo REA §9.4 / §9.16): the AI Hub plus
                    // the two stats screens live here, next to Lyrics —
                    // the feature they power.
                    SettingsNavRow(
                        title = "AI Hub",
                        subtitle = "AI-powered lyrics and translations",
                        onClick = onAiHubClick,
                    )
                    SettingsNavRow(
                        title = "Listening Summary",
                        subtitle = "View your music listening stats",
                        onClick = onListeningSummaryClick,
                    )
                    SettingsNavRow(
                        title = "Verieon Wrapped",
                        subtitle = "Your year in sound & personal music recap",
                        onClick = onWrappedClick,
                    )
                    HubDivider()
                    SettingsNavRow(
                        title = "Discover",
                        subtitle = "Echo Find, Music DNA, AI playlists, local media",
                        onClick = onDiscoverClick,
                    )
                }
        }
    }
}

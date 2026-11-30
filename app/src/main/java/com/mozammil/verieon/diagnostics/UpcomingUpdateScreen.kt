package com.mozammil.verieon.diagnostics

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel

/**
 * Upcoming Update screen (Echo §9.13 #289).
 *
 * Echo fetches the next release's details from GitHub; Verieon's
 * equivalent source is the `/v1/config` update object the admin
 * panel publishes (see [AppUpdater]): when a newer build exists,
 * its version + notes are the next release, shown here. When no
 * newer build is published yet the screen says so plainly and
 * shows the planned roadmap instead — planned items are labelled
 * "Planned", never presented as a shipped release.
 *
 * All rows use MaterialTheme, so every one of the 10 skins themes
 * this screen through the skin-driven colour scheme.
 */
@Composable
fun UpcomingUpdateScreen(
    viewModel: UpdatesViewModel = hiltViewModel(),
    onContributorsClick: () -> Unit = {},
    onCheckForUpdateClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val checkResult by viewModel.checkResult.collectAsState()
    val checking by viewModel.checking.collectAsState()
    val updateAvailable by viewModel.updateAvailable.collectAsState()
    val updateAvailableVersion by viewModel.updateAvailableVersion.collectAsState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text(text = "Upcoming update", style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(8.dp))

        val available = (checkResult as? AppUpdater.CheckResult.Available)?.update
        if (available != null) {
            Text(
                text = "Next release: ${available.versionName}",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(8.dp))
            if (available.notes.isNotBlank()) {
                Text(
                    text = available.notes,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            if (available.apkUrl.isBlank()) {
                Text(
                    text = "The download link isn't published yet — " +
                        "check back soon.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else if (updateAvailable) {
            Text(
                text = "Next release: $updateAvailableVersion",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "A newer build is already published — open the " +
                    "Updates screen to download it.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = onCheckForUpdateClick, enabled = !checking) {
                Text(if (checking) "Checking…" else "Check for updates")
            }
        } else {
            Text(
                text = "No next release published yet.",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "The next build's details appear here as soon as " +
                    "it is published. Meanwhile, this is what is planned:",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text(text = "Planned", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "In order — planned features, not a shipped release:",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        COMING_NEXT_ITEMS.forEach { item ->
            Text(
                text = "•  $item",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = 2.dp),
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text(text = "Contributors", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "The people who built Verieon so far — counted from " +
                "the real commit history.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Button(onClick = onContributorsClick) {
            Text("See contributors")
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

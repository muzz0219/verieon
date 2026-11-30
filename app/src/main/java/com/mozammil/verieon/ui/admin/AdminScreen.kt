package com.mozammil.verieon.ui.admin

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.data.backend.AdminStats
import com.mozammil.verieon.ui.common.SkinWashBackground

/**
 * In-app admin panel (integrations, 30 Nov 2026). Stats, content
 * (banners / featured songs / announcements) and remote settings
 * — the same admin API the web dashboard uses. The owner signs in
 * here; nothing is hardcoded.
 */
@Composable
fun AdminScreen(
    onBack: () -> Unit = {},
    viewModel: AdminViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val username by viewModel.username.collectAsState()
    Box(
        modifier = modifier.fillMaxSize(),
    ) {
        SkinWashBackground()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Filled.ArrowBack,
                        contentDescription = "Back",
                    )
                }
                Text(
                    text = "Admin panel",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            if (username == null) {
                LoginContent(viewModel)
            } else {
                AdminContent(viewModel, username!!)
            }
        }
    }
}

@Composable
private fun LoginContent(viewModel: AdminViewModel) {
    val busy by viewModel.busy.collectAsState()
    val error by viewModel.error.collectAsState()
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    Text(
        text = "Sign in with the Verieon admin account to see stats " +
            "and manage what the app shows. The session stays on " +
            "this device for 7 days.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(16.dp))
    OutlinedTextField(
        value = username,
        onValueChange = { username = it },
        label = { Text("Username") },
        singleLine = true,
        enabled = !busy,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(modifier = Modifier.height(12.dp))
    OutlinedTextField(
        value = password,
        onValueChange = { password = it },
        label = { Text("Password") },
        singleLine = true,
        enabled = !busy,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(modifier = Modifier.height(12.dp))
    Button(
        onClick = { viewModel.login(username.trim(), password) },
        enabled = !busy && username.isNotBlank() && password.isNotBlank(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(if (busy) "Signing in…" else "Sign in")
    }
    error?.let {
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = it,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun AdminContent(viewModel: AdminViewModel, username: String) {
    val tab by viewModel.tab.collectAsState()
    val error by viewModel.error.collectAsState()
    val stats by viewModel.stats.collectAsState()
    val content by viewModel.content.collectAsState()

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "Signed in as $username",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        OutlinedButton(onClick = { viewModel.logout() }) {
            Text("Sign out")
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    Row {
        AdminViewModel.Tab.entries.forEach { entry ->
            val selected = tab == entry
            OutlinedButton(
                onClick = { viewModel.setTab(entry) },
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = when (entry) {
                        AdminViewModel.Tab.STATS -> "Stats"
                        AdminViewModel.Tab.CONTENT -> "Content"
                        AdminViewModel.Tab.SETTINGS -> "Settings"
                    },
                    color = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
        }
    }
    OutlinedButton(
        onClick = { viewModel.refresh() },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text("Refresh")
    }
    error?.let {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = it,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }
    Spacer(modifier = Modifier.height(12.dp))
    when (tab) {
        AdminViewModel.Tab.STATS -> StatsContent(stats)
        AdminViewModel.Tab.CONTENT -> ContentContent(viewModel)
        AdminViewModel.Tab.SETTINGS -> SettingsContent(viewModel)
    }
    Spacer(modifier = Modifier.height(16.dp))
}

@Composable
private fun StatsContent(stats: AdminStats?) {
    if (stats == null) {
        Text(
            text = "Loading stats…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val totals = stats.totals
    val hours = totals.streamDurationMs / 3_600_000
    val minutes = (totals.streamDurationMs % 3_600_000) / 60_000
    listOf(
        "Installs" to "${totals.installs}",
        "Active today" to "${totals.activeToday}",
        "Active (7 days)" to "${totals.active7d}",
        "Active (30 days)" to "${totals.active30d}",
        "Streams" to "${totals.streams}",
        "Listening time" to "${hours}h ${minutes}m",
        "Rooms created" to "${totals.roomsCreated}",
    ).forEach { (label, value) ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Text(text = value, style = MaterialTheme.typography.bodyLarge)
        }
    }
    Spacer(modifier = Modifier.height(16.dp))
    Text(text = "Top songs", style = MaterialTheme.typography.titleMedium)
    Spacer(modifier = Modifier.height(4.dp))
    if (stats.topSongs.isEmpty()) {
        Text(
            text = "No streams counted yet.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        stats.topSongs.forEachIndexed { index, song ->
            Text(
                text = "${index + 1}. ${song.title} — ${song.streams} plays",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun ContentContent(viewModel: AdminViewModel) {
    val content by viewModel.content.collectAsState()
    var bannerTitle by remember { mutableStateOf("") }
    var bannerSubtitle by remember { mutableStateOf("") }
    var featuredVideoId by remember { mutableStateOf("") }
    var featuredTitle by remember { mutableStateOf("") }
    var featuredArtist by remember { mutableStateOf("") }
    var announcementTitle by remember { mutableStateOf("") }
    var announcementBody by remember { mutableStateOf("") }

    Text(text = "Banners (${content?.banners?.size ?: 0})", style = MaterialTheme.typography.titleMedium)
    content?.banners?.forEach { banner ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = banner.title,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = { viewModel.deleteBanner(banner.id) }) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Delete banner",
                )
            }
        }
    }
    OutlinedTextField(
        value = bannerTitle,
        onValueChange = { bannerTitle = it },
        label = { Text("New banner title") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = bannerSubtitle,
        onValueChange = { bannerSubtitle = it },
        label = { Text("Subtitle (optional)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(modifier = Modifier.height(8.dp))
    Button(
        onClick = {
            viewModel.addBanner(bannerTitle.trim(), bannerSubtitle.trim())
            bannerTitle = ""
            bannerSubtitle = ""
        },
        enabled = bannerTitle.isNotBlank(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text("Add banner")
    }

    Spacer(modifier = Modifier.height(16.dp))
    Text(text = "Featured songs (${content?.featuredSongs?.size ?: 0})", style = MaterialTheme.typography.titleMedium)
    content?.featuredSongs?.forEach { song ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${song.title} — ${song.artist}",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = { viewModel.deleteFeatured(song.id) }) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Delete featured song",
                )
            }
        }
    }
    OutlinedTextField(
        value = featuredVideoId,
        onValueChange = { featuredVideoId = it },
        label = { Text("YouTube video id") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = featuredTitle,
        onValueChange = { featuredTitle = it },
        label = { Text("Song title") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = featuredArtist,
        onValueChange = { featuredArtist = it },
        label = { Text("Artist") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(modifier = Modifier.height(8.dp))
    Button(
        onClick = {
            viewModel.addFeatured(
                featuredVideoId.trim(),
                featuredTitle.trim(),
                featuredArtist.trim(),
            )
            featuredVideoId = ""
            featuredTitle = ""
            featuredArtist = ""
        },
        enabled = featuredVideoId.isNotBlank() && featuredTitle.isNotBlank(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text("Add featured song")
    }

    Spacer(modifier = Modifier.height(16.dp))
    Text(text = "Announcements (${content?.announcements?.size ?: 0})", style = MaterialTheme.typography.titleMedium)
    content?.announcements?.forEach { announcement ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = announcement.title,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = { viewModel.deleteAnnouncement(announcement.id) }) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Delete announcement",
                )
            }
        }
    }
    OutlinedTextField(
        value = announcementTitle,
        onValueChange = { announcementTitle = it },
        label = { Text("New announcement title") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = announcementBody,
        onValueChange = { announcementBody = it },
        label = { Text("Body") },
        singleLine = false,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(modifier = Modifier.height(8.dp))
    Button(
        onClick = {
            viewModel.addAnnouncement(
                announcementTitle.trim(),
                announcementBody.trim(),
                "info",
            )
            announcementTitle = ""
            announcementBody = ""
        },
        enabled = announcementTitle.isNotBlank(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text("Add announcement")
    }
}

@Composable
private fun SettingsContent(viewModel: AdminViewModel) {
    val content by viewModel.content.collectAsState()
    val settings = content?.settings
    var updateUrl by remember { mutableStateOf("") }
    var latestVersion by remember { mutableStateOf("") }
    var minVersion by remember { mutableStateOf("") }

    Text(
        text = "These settings apply to every Verieon install as soon " +
            "as you save them — no app update needed.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(12.dp))

    fun boolSetting(key: String): Boolean =
        settings?.optBoolean(key, false) ?: false

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Listen Together on",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = boolSetting("listenTogetherEnabled"),
            onCheckedChange = { viewModel.setSetting("listenTogetherEnabled", it) },
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Maintenance mode",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = boolSetting("maintenanceMode"),
            onCheckedChange = { viewModel.setSetting("maintenanceMode", it) },
        )
    }
    Spacer(modifier = Modifier.height(12.dp))
    OutlinedTextField(
        value = latestVersion,
        onValueChange = { latestVersion = it.filter { ch -> ch.isDigit() } },
        label = { Text("Latest version code (current: ${settings?.optInt("latestVersionCode", 0) ?: 0})") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(modifier = Modifier.height(8.dp))
    Button(
        onClick = {
            latestVersion.toIntOrNull()?.let {
                viewModel.setSetting("latestVersionCode", it)
                latestVersion = ""
            }
        },
        enabled = latestVersion.isNotBlank(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text("Save latest version")
    }
    Spacer(modifier = Modifier.height(12.dp))
    OutlinedTextField(
        value = minVersion,
        onValueChange = { minVersion = it.filter { ch -> ch.isDigit() } },
        label = { Text("Minimum supported version (current: ${settings?.optInt("minSupportedVersionCode", 0) ?: 0})") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(modifier = Modifier.height(8.dp))
    Button(
        onClick = {
            minVersion.toIntOrNull()?.let {
                viewModel.setSetting("minSupportedVersionCode", it)
                minVersion = ""
            }
        },
        enabled = minVersion.isNotBlank(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text("Save minimum version")
    }
    Spacer(modifier = Modifier.height(12.dp))
    OutlinedTextField(
        value = updateUrl,
        onValueChange = { updateUrl = it },
        label = { Text("Update download URL (current: ${settings?.optString("updateUrl").orEmpty().ifBlank { "not set" }})") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(modifier = Modifier.height(8.dp))
    Button(
        onClick = {
            viewModel.setSetting("updateUrl", updateUrl.trim())
            updateUrl = ""
        },
        enabled = updateUrl.isNotBlank(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text("Save update URL")
    }
}

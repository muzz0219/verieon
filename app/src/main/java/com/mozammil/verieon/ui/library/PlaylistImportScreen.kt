package com.mozammil.verieon.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.ui.common.SkinWashBackground
import com.mozammil.verieon.ui.common.plural

/**
 * Playlist import (Library rebuild, 30 Nov 2026): paste a playlist
 * URL → import it for real. Reached from the Library source
 * toggle's Spotify side and from the FAB's Import action — the
 * toggle's Spotify segment is never a dead button, and the screen
 * is honest about what it can and cannot do:
 *
 * - YouTube Music playlist links import for real (InnerTube
 *   `browsePlaylist` → saved as a Verieon playlist, title + tracks).
 * - Spotify links cannot be imported directly — there is no Spotify
 *   API integration — so the screen says so and asks for a YouTube
 *   Music link instead. No fake import, no dead end.
 */
@Composable
fun PlaylistImportScreen(
    onBack: () -> Unit = {},
    onPlaylistClick: (String) -> Unit = {},
    initialCode: String = "",
    viewModel: PlaylistImportViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    var url by remember { mutableStateOf("") }
    val state by viewModel.state.collectAsState()

    // Deep link (verieon://playlist/<CODE>) lands here with the
    // code already filled — import it straight away.
    LaunchedEffect(initialCode) {
        if (initialCode.isNotBlank()) {
            url = initialCode
            viewModel.importPlaylist(initialCode)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        SkinWashBackground()
        Column(
            modifier = Modifier
                .fillMaxSize()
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
                    text = "Import playlist",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Paste a YouTube Music playlist link — or a " +
                    "Verieon share code — and it will be saved as a " +
                    "Verieon playlist: title and tracks, ready to play " +
                    "offline once downloaded.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = url,
                onValueChange = {
                    url = it
                    if (state is PlaylistImportViewModel.ImportState.Failed) {
                        viewModel.reset()
                    }
                },
                label = { Text("Playlist link") },
                placeholder = { Text("music.youtube.com/playlist?list=…") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Link,
                        contentDescription = null,
                    )
                },
                singleLine = true,
                enabled = state !is PlaylistImportViewModel.ImportState.Loading,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = { viewModel.importPlaylist(url) },
                enabled = url.isNotBlank() &&
                    state !is PlaylistImportViewModel.ImportState.Loading,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (state is PlaylistImportViewModel.ImportState.Loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Importing…")
                } else {
                    Text("Import playlist")
                }
            }

            when (val current = state) {
                is PlaylistImportViewModel.ImportState.Failed -> {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = current.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                is PlaylistImportViewModel.ImportState.Loaded -> {
                    Spacer(modifier = Modifier.height(16.dp))
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Imported",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = current.detail.title,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = plural(
                                    current.detail.tracks.size,
                                    "song",
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row {
                                Button(
                                    onClick = {
                                        onPlaylistClick(
                                            current.playlistId.toString(),
                                        )
                                    },
                                ) { Text("Open playlist") }
                                Spacer(modifier = Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        url = ""
                                        viewModel.reset()
                                    },
                                ) { Text("Import another") }
                            }
                        }
                    }
                }
                else -> Unit
            }

            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "Spotify links can't be imported directly — " +
                    "connect Spotify in Settings → Account first, " +
                    "then import the playlist from there. Or share " +
                    "the playlist from YouTube Music and paste that " +
                    "link here — or paste a Verieon share code " +
                    "(8 letters) from a friend.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // The field placeholder shows the expected link format;
            // no pre-fill button — a half-filled link would only
            // fail the import with the error above.
        }
    }
}

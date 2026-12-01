package com.mozammil.verieon.ui.share

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mozammil.verieon.BuildConfig
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.common.VerieonBottomSheet
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Share sheet (1 Dec 2026, fix/share-as-card).
 *
 * Opened from the song 3-dot menu ([com.mozammil.verieon.ui.common.SongOverflowMenu]).
 * Generates the 1080x1920 card once, then offers:
 * - Share card + link (system sheet — WhatsApp, Telegram,
 *   Facebook, X, Messenger, SMS…): always available.
 * - Instagram Story / Snapchat: only when configured (IDs set)
 *   and the app installed; otherwise the row hides, never a dead
 *   button.
 * - Copy link: always available, even if the card failed.
 *
 * The card is silent (see [ShareCardGenerator]) — the note at the
 * bottom says so in the app too, so the share never promises
 * music on the story itself.
 */
@Composable
fun ShareSheet(
    track: Track,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var cardFile by remember { mutableStateOf<File?>(null) }
    var generating by remember { mutableStateOf(true) }
    var copied by remember { mutableStateOf(false) }
    val instagramAvailable = remember {
        ShareIntents.canShareToInstagram(
            context.packageManager,
            BuildConfig.SHARING_FACEBOOK_APP_ID,
        )
    }
    val snapchatAvailable = remember {
        ShareIntents.canShareToSnapchat(
            context.packageManager,
            BuildConfig.SNAP_KIT_CLIENT_ID,
        )
    }

    LaunchedEffect(track.videoId) {
        generating = true
        cardFile = withContext(Dispatchers.IO) {
            ShareCardGenerator.generateShareCard(context, track)
        }
        generating = false
    }

    fun cardUri(): Uri? =
        cardFile?.let { ShareCardGenerator.shareCardUri(context, it) }

    fun launch(intent: Intent, fallbackToSystemSheet: Boolean = true) {
        runCatching { context.startActivity(intent) }.onFailure {
            if (fallbackToSystemSheet) {
                cardUri()?.let { uri ->
                    runCatching {
                        context.startActivity(
                            Intent.createChooser(
                                ShareIntents.systemShareIntent(uri, track),
                                "Share ${track.title}",
                            ),
                        )
                    }
                }
            }
        }
        onDismiss()
    }

    VerieonBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(text = "Share", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${track.title} — ${track.artist}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(16.dp))

            if (generating) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Making your card…",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            } else if (cardFile == null) {
                Text(
                    text = "Couldn't make the card — you can still share the link below.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            ShareRow(
                title = "Share card + link",
                subtitle = "WhatsApp, Telegram, Facebook, X…",
                icon = { Icon(Icons.Filled.Share, contentDescription = null) },
                enabled = cardFile != null,
                onClick = {
                    cardUri()?.let { uri ->
                        launch(
                            Intent.createChooser(
                                ShareIntents.systemShareIntent(uri, track),
                                "Share ${track.title}",
                            ),
                            fallbackToSystemSheet = false,
                        )
                    }
                },
            )
            if (instagramAvailable) {
                ShareRow(
                    title = "Instagram Story",
                    subtitle = "Card + link sticker (silent — no audio preview)",
                    icon = { Icon(Icons.Filled.CameraAlt, contentDescription = null) },
                    enabled = cardFile != null,
                    onClick = {
                        cardUri()?.let { uri ->
                            launch(
                                ShareIntents.instagramStoryIntent(
                                    uri,
                                    track,
                                    BuildConfig.SHARING_FACEBOOK_APP_ID,
                                ),
                            )
                        }
                    },
                )
            }
            if (snapchatAvailable) {
                ShareRow(
                    title = "Snapchat",
                    subtitle = "Card + caption to your Snap",
                    icon = { Icon(Icons.Filled.ChatBubble, contentDescription = null) },
                    enabled = cardFile != null,
                    onClick = {
                        cardUri()?.let { uri ->
                            launch(ShareIntents.snapchatShareIntent(uri, track))
                        }
                    },
                )
            }
            ShareRow(
                title = if (copied) "Link copied" else "Copy link",
                subtitle = ShareLinks.songUrl(track.videoId),
                icon = {
                    Icon(
                        if (copied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                        contentDescription = null,
                    )
                },
                enabled = true,
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
                        as ClipboardManager
                    clipboard.setPrimaryClip(
                        ClipData.newPlainText(
                            "Verieon song",
                            ShareLinks.songUrl(track.videoId),
                        ),
                    )
                    copied = true
                },
            )

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "The story card is silent — tapping it opens the song in Verieon.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ShareRow(
    title: String,
    subtitle: String,
    icon: @Composable () -> Unit,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                },
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

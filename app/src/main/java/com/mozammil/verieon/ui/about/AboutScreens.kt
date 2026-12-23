package com.mozammil.verieon.ui.about

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mozammil.verieon.BuildConfig
import com.mozammil.verieon.ui.theme.DisplayFont

/**
 * About (Echo §9.14 #292–298, minus Discord — excluded by the
 * user — and minus Instagram / X / donate links, which do not
 * exist for Verieon: there are no Verieon social accounts and no
 * Buy Me a Coffee / Patreon / UPI page, so linking them would be
 * dead links. Only real, working links are shown here:
 *
 * - Website: https://verieon.pages.dev (live)
 * - Source code: https://github.com/muzz0219/verieon (real repo;
 *   private, so it opens for the owner, not for everyone)
 *
 * Changelog (#293) and Commits (#294) come from the app's own
 * release history / git log — baked from the real log, with the
 * as-of date on screen. Contributors (#290) are counted from the
 * same log. Uptime (#298) is the existing service-status check,
 * reachable from here as "Service status".
 *
 * All screens use MaterialTheme, so every one of the 10 skins
 * themes them through the skin-driven colour scheme.
 */
object AboutLinks {
    const val WEBSITE = "https://verieon.pages.dev"
    /** Display text for the Website row — scheme stripped, matches the site name. */
    const val WEBSITE_DISPLAY = "verieon.pages.dev"
    const val SOURCE_CODE = "https://github.com/muzz0219/verieon"
    const val COMMITS = "https://github.com/muzz0219/verieon/commits"
}

fun openUrl(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

@Composable
private fun AboutRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    external: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = if (external) Icons.Filled.OpenInNew else Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun AboutScreen(
    onChangelogClick: () -> Unit = {},
    onCommitsClick: () -> Unit = {},
    onContributorsClick: () -> Unit = {},
    onUpcomingClick: () -> Unit = {},
    onServiceStatusClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text(
            "Verieon",
            fontFamily = DisplayFont,
            fontSize = 22.sp,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            "Verieon ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            "Commit ${BuildConfig.GIT_COMMIT} · ${BuildConfig.BUILD_DATE} " +
                "· slice ${BuildConfig.SLICE_NAME}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Developed by Mozammil Siddiqui",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            "Verieon is ad-free — no ads, no tracking. It streams songs " +
                "from YouTube Music, with Spotify account connect in Settings, and hosts " +
                "no music itself.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(24.dp))
        Text(text = "History", style = MaterialTheme.typography.titleMedium)
        AboutRow(
            title = "Changelog",
            subtitle = "What changed, from the app's own release history",
            onClick = onChangelogClick,
        )
        AboutRow(
            title = "Commits",
            subtitle = "Recent commits — newest first, as of $RECENT_COMMITS_AS_OF",
            onClick = onCommitsClick,
        )
        AboutRow(
            title = "Contributors",
            subtitle = "Who built Verieon, counted from the commit history",
            onClick = onContributorsClick,
        )
        AboutRow(
            title = "Upcoming update",
            subtitle = "The next release, when one is published",
            onClick = onUpcomingClick,
        )
        AboutRow(
            title = "Service status",
            subtitle = "Is YouTube Music, lyrics and the backend up right now",
            onClick = onServiceStatusClick,
        )

        Spacer(modifier = Modifier.height(24.dp))
        Text(text = "Links", style = MaterialTheme.typography.titleMedium)
        AboutRow(
            title = "Website",
            subtitle = AboutLinks.WEBSITE_DISPLAY,
            onClick = { openUrl(context, AboutLinks.WEBSITE) },
            external = true,
        )
        AboutRow(
            title = "Source code",
            subtitle = "github.com/muzz0219/verieon (private repo)",
            onClick = { openUrl(context, AboutLinks.SOURCE_CODE) },
            external = true,
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
fun ChangelogScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text(text = "Changelog", style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Verieon 1.0 — dated build history, as of $CHANGELOG_AS_OF. " +
                "Every entry names its real commit.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(16.dp))
        CHANGELOG.forEach { entry ->
            Text(entry.title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = "${entry.date} · ${entry.commit}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            entry.details.forEach { detail ->
                Text(
                    text = "•  $detail",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 8.dp, top = 2.dp),
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
        Text(
            text = "Full history on GitHub →",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable { openUrl(context, AboutLinks.COMMITS) },
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
fun CommitsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text(text = "Commits", style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "The 50 newest commits, as of $RECENT_COMMITS_AS_OF. " +
                "The live history is on GitHub (private repo).",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(16.dp))
        RECENT_COMMITS.forEach { commit ->
            Text(commit.subject, style = MaterialTheme.typography.titleSmall)
            Text(
                text = "${commit.hash} · ${commit.date} · ${commit.author}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
        Text(
            text = "See all commits on GitHub →",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable { openUrl(context, AboutLinks.COMMITS) },
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
fun ContributorsScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text(text = "Contributors", style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "$CONTRIBUTORS_TOTAL_COMMITS commits, counted from the " +
                "real repo history (29 Nov – 1 Dec 2026), as of " +
                "$CONTRIBUTORS_AS_OF. No photos: the repo is private, so " +
                "GitHub avatars need sign-in — initials are shown instead.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(16.dp))
        CONTRIBUTORS.forEach { contributor ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = contributor.name.firstOrNull()?.uppercase().orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(contributor.name, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = contributor.role,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${contributor.commits} commits · " +
                            "${contributor.firstCommit} – ${contributor.lastCommit}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

package com.mozammil.verieon.ui.aihub

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.domain.ai.AI_TARGET_LANGUAGES
import com.mozammil.verieon.domain.ai.AiLlmClient
import com.mozammil.verieon.domain.ai.AiTranslationMode

/**
 * AI Hub (Echo REA §9.4, items 18–32) — backend-proxy edition.
 *
 * No provider picker, no API key field, no base URL: the Verieon
 * backend is the provider and the key lives on the server, so
 * there is nothing to enter here. The sections that stay are
 * MODEL (the backend's allowlist only), TEST CONNECTION (tests
 * the backend route, and says honestly when AI is not configured
 * on the server yet or the daily limit is hit), TRANSLATION MODE,
 * and AI RECOMMENDATIONS.
 */
@Composable
fun AiHubScreen(
    onBack: () -> Unit = {},
    viewModel: AiHubViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val resolvedModel by viewModel.resolvedModel.collectAsState()
    val targetLanguage by viewModel.targetLanguage.collectAsState()
    val translationMode by viewModel.translationMode.collectAsState()
    val autoTranslate by viewModel.autoTranslate.collectAsState()
    val translateLyrics by viewModel.translateLyrics.collectAsState()
    val aiRecommendations by viewModel.aiRecommendations.collectAsState()
    val createFromTaste by viewModel.createFromTaste.collectAsState()
    val recommendationsLastDay by viewModel.recommendationsLastDay.collectAsState()
    val tasteLastDay by viewModel.tasteLastDay.collectAsState()
    val testState by viewModel.testState.collectAsState()
    val refreshState by viewModel.refreshState.collectAsState()

    var modelDialog by remember { mutableStateOf(false) }
    var languageDialog by remember { mutableStateOf(false) }
    var modeDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(imageVector = Icons.Filled.ArrowBack, contentDescription = "Back")
                }
                Text(text = "AI Hub", style = MaterialTheme.typography.titleLarge)
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(
                    text = "AI-powered lyrics and translations, plus a daily " +
                        "playlist built from your taste. No key needed — " +
                        "Verieon's own server holds the key and the app " +
                        "talks only to that server. Nothing secret ever " +
                        "lives on this phone.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
        }

        item {
            HubSectionTitle("AI service")
            HubCard {
                HubNavRow(
                    title = "Model",
                    subtitle = resolvedModel,
                    onClick = { modelDialog = true },
                )
                HubNavRow(
                    title = "Test Connection",
                    subtitle = when (val s = testState) {
                        AiTestState.Idle -> "Verify the AI service and model"
                        AiTestState.Testing -> "Testing…"
                        is AiTestState.Success -> {
                            val usage = if (s.usedToday != null && s.limit != null) {
                                " — ${s.usedToday} of ${s.limit} AI calls used today"
                            } else {
                                ""
                            }
                            "Connected — the model replied “${s.reply}”$usage"
                        }
                        is AiTestState.NotConfigured ->
                            "AI is not configured yet — ${s.message}"
                        is AiTestState.RateLimited -> s.message
                        is AiTestState.Failure -> s.message
                    },
                    onClick = { viewModel.testConnection() },
                    showProgress = testState == AiTestState.Testing,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Up to ${AiLlmClient.DAILY_LIMIT} AI calls a day on this device. " +
                    "If the service says it is not configured yet, the server key " +
                    "is still being set up — try again later.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(24.dp))
        }

        item {
            HubSectionTitle("Translation mode")
            HubCard {
                HubNavRow(
                    title = "Target Language",
                    subtitle = AI_TARGET_LANGUAGES.firstOrNull { it.code == targetLanguage }
                        ?.label ?: targetLanguage,
                    onClick = { languageDialog = true },
                )
                HubNavRow(
                    title = "Translation mode",
                    subtitle = if (translationMode == AiTranslationMode.LITERAL) {
                        "Literal — keeps the meaning, line by line"
                    } else {
                        "Transcribed — natural, singable phrasing"
                    },
                    onClick = { modeDialog = true },
                )
                HubSwitchRow(
                    title = "Auto-translate",
                    subtitle = "Translate lyrics automatically when they load",
                    checked = autoTranslate,
                    onCheckedChange = { viewModel.setAutoTranslate(it) },
                )
                HubSwitchRow(
                    title = "Translate lyrics",
                    subtitle = "Master switch for lyrics translation in the player",
                    checked = translateLyrics,
                    onCheckedChange = { viewModel.setTranslateLyrics(it) },
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
        }

        item {
            HubSectionTitle("AI recommendations")
            HubCard {
                HubSwitchRow(
                    title = "AI Recommendations",
                    subtitle = "Daily update of a custom playlist based on your taste" +
                        if (recommendationsLastDay.isNotBlank()) {
                            " — last built $recommendationsLastDay"
                        } else {
                            ""
                        },
                    checked = aiRecommendations,
                    onCheckedChange = { viewModel.setAiRecommendations(it) },
                )
                HubSwitchRow(
                    title = "Create from Taste (daily)",
                    subtitle = "A Taste Mix playlist from your listening, once a day" +
                        if (tasteLastDay.isNotBlank()) {
                            " — last built $tasteLastDay"
                        } else {
                            ""
                        },
                    checked = createFromTaste,
                    onCheckedChange = { viewModel.setCreateFromTaste(it) },
                )
                HubNavRow(
                    title = "Refresh now",
                    subtitle = when (val s = refreshState) {
                        AiRefreshState.Idle -> "Rebuild the daily playlists today"
                        AiRefreshState.Refreshing -> "Rebuilding…"
                        is AiRefreshState.Done ->
                            if (s.rebuilt.isEmpty()) {
                                "Nothing to rebuild — turn a playlist on first, or play some songs"
                            } else {
                                "Rebuilt: ${s.rebuilt.joinToString(", ")}"
                            }
                    },
                    onClick = { viewModel.refreshDaily() },
                    showProgress = refreshState == AiRefreshState.Refreshing,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Both playlists are built on this phone from your own " +
                    "listening history — no API key needed, nothing leaves the phone.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (modelDialog) {
        ChoiceDialog(
            title = "Model",
            options = viewModel.availableModels,
            selected = resolvedModel,
            onSelect = { label ->
                viewModel.setModel(label)
                modelDialog = false
            },
            onDismiss = { modelDialog = false },
        )
    }
    if (languageDialog) {
        ChoiceDialog(
            title = "Target Language",
            options = AI_TARGET_LANGUAGES.map { it.label },
            selected = AI_TARGET_LANGUAGES.firstOrNull { it.code == targetLanguage }?.label,
            onSelect = { label ->
                AI_TARGET_LANGUAGES.firstOrNull { it.label == label }?.let {
                    viewModel.setTargetLanguage(it.code)
                }
                languageDialog = false
            },
            onDismiss = { languageDialog = false },
        )
    }
    if (modeDialog) {
        ChoiceDialog(
            title = "Translation mode",
            options = listOf("Literal", "Transcribed"),
            selected = if (translationMode == AiTranslationMode.LITERAL) "Literal" else "Transcribed",
            onSelect = { label ->
                viewModel.setTranslationMode(
                    if (label == "Transcribed") AiTranslationMode.TRANSCRIBED
                    else AiTranslationMode.LITERAL,
                )
                modeDialog = false
            },
            onDismiss = { modeDialog = false },
        )
    }
}

@Composable
private fun HubSectionTitle(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
    )
}

@Composable
private fun HubCard(content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            content()
        }
    }
}

@Composable
private fun HubNavRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    showProgress: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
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
        if (showProgress) {
            CircularProgressIndicator(modifier = Modifier.width(20.dp).height(20.dp))
        } else {
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun HubSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp, top = 10.dp, bottom = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ChoiceDialog(
    title: String,
    options: List<String>,
    selected: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(option) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = option == selected,
                            onClick = { onSelect(option) },
                        )
                        Text(option, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

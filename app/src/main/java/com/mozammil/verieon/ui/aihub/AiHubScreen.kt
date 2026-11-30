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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.domain.ai.AI_TARGET_LANGUAGES
import com.mozammil.verieon.domain.ai.AiProvider
import com.mozammil.verieon.domain.ai.AiTranslationMode
import com.mozammil.verieon.domain.ai.CUSTOM_MODEL_ID
import com.mozammil.verieon.domain.ai.modelsFor

/**
 * AI Hub (Echo REA §9.4, items 18–32) — same sections as Echo's
 * screen: PROVIDER, API CREDENTIALS, TRANSLATION MODE, AI
 * RECOMMENDATIONS. The provider picker is NOT OpenRouter-only:
 * Google, OpenAI, xAI, DeepSeek and Custom are all here, each
 * with its own locally-stored key and its own model list, and
 * Test Connection verifies the selected combination for real.
 *
 * The key is never shown in full anywhere on this screen — the
 * row says "Set" or "Not set", and the edit field masks it.
 */
@Composable
fun AiHubScreen(
    onBack: () -> Unit = {},
    viewModel: AiHubViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val provider by viewModel.provider.collectAsState()
    val apiKeySet by viewModel.apiKeySet.collectAsState()
    val resolvedBaseUrl by viewModel.resolvedBaseUrl.collectAsState()
    val resolvedModel by viewModel.resolvedModel.collectAsState()
    val customModel by viewModel.customModel.collectAsState()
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

    var providerDialog by remember { mutableStateOf(false) }
    var providerInfo by remember { mutableStateOf(false) }
    var apiKeyDialog by remember { mutableStateOf(false) }
    var baseUrlDialog by remember { mutableStateOf(false) }
    var modelDialog by remember { mutableStateOf(false) }
    var customModelDialog by remember { mutableStateOf(false) }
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
                        "playlist built from your taste. Your API key stays " +
                        "on this phone — it is sent only to the provider " +
                        "you pick, and never to Verieon.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
        }

        item {
            HubSectionTitle("Provider")
            HubCard {
                HubNavRow(
                    title = "Provider",
                    subtitle = provider.label,
                    onClick = { providerDialog = true },
                    trailingInfo = { providerInfo = true },
                )
                HubNavRow(
                    title = "Base URL",
                    subtitle = resolvedBaseUrl.ifBlank { "Not set — enter one for Custom" },
                    onClick = { baseUrlDialog = true },
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
        }

        item {
            HubSectionTitle("API credentials")
            HubCard {
                HubNavRow(
                    title = "API Key",
                    subtitle = if (apiKeySet) "Set for ${provider.label}" else "Not set",
                    onClick = { apiKeyDialog = true },
                )
                HubNavRow(
                    title = "Model",
                    subtitle = resolvedModel,
                    onClick = { modelDialog = true },
                )
                HubNavRow(
                    title = "Test Connection",
                    subtitle = when (val s = testState) {
                        AiTestState.Idle -> "Verify your provider, model, and API key"
                        AiTestState.Testing -> "Testing…"
                        is AiTestState.Success -> "Connected — the model replied “${s.reply}”"
                        is AiTestState.Failure -> s.message
                    },
                    onClick = { viewModel.testConnection() },
                    showProgress = testState == AiTestState.Testing,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = provider.keyHint,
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

        item {
            HubSectionTitle("How to get a key")
            Text(
                text = "OpenRouter (free): openrouter.ai → Keys → Create Key. " +
                    "The openrouter/free model costs nothing. Google: " +
                    "aistudio.google.com → Get API key. OpenAI: " +
                    "platform.openai.com → API keys. xAI: console.x.ai → " +
                    "API Keys. DeepSeek: platform.deepseek.com → API Keys. " +
                    "Paste the key here — Verieon never sees it.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (providerDialog) {
        ChoiceDialog(
            title = "Provider",
            options = AiProvider.entries.map { it.label },
            selected = provider.label,
            onSelect = { label ->
                AiProvider.entries.firstOrNull { it.label == label }?.let {
                    viewModel.setProvider(it)
                }
                providerDialog = false
            },
            onDismiss = { providerDialog = false },
        )
    }
    if (providerInfo) {
        AlertDialog(
            onDismissRequest = { providerInfo = false },
            title = { Text(provider.label) },
            text = {
                Text(
                    provider.keyHint +
                        "\n\nOpenRouter is the default: one free key there covers " +
                        "every model in its list through routing. Picking " +
                        "another provider talks to it directly with its own key.",
                )
            },
            confirmButton = {
                TextButton(onClick = { providerInfo = false }) { Text("Got it") }
            },
        )
    }
    if (apiKeyDialog) {
        ApiKeyDialog(
            providerLabel = provider.label,
            onSave = { viewModel.setApiKey(it); apiKeyDialog = false },
            onDismiss = { apiKeyDialog = false },
        )
    }
    if (baseUrlDialog) {
        TextInputDialog(
            title = "Base URL",
            initial = resolvedBaseUrl,
            hint = "https://…/chat/completions",
            onSave = { viewModel.setBaseUrl(it); baseUrlDialog = false },
            onDismiss = { baseUrlDialog = false },
        )
    }
    if (modelDialog) {
        val options = modelsFor(provider)
        ChoiceDialog(
            title = "Model",
            options = options.map { it.label },
            selected = if (resolvedModel == customModel && customModel.isNotBlank()) {
                CUSTOM_MODEL_ID
            } else {
                resolvedModel
            },
            onSelect = { label ->
                val picked = options.firstOrNull { it.label == label }
                if (picked != null) {
                    if (picked.id == CUSTOM_MODEL_ID) {
                        modelDialog = false
                        customModelDialog = true
                    } else {
                        viewModel.setModel(picked.id)
                        modelDialog = false
                    }
                }
            },
            onDismiss = { modelDialog = false },
        )
    }
    if (customModelDialog) {
        TextInputDialog(
            title = "Custom model",
            initial = customModel,
            hint = "Exact model ID from the provider",
            onSave = {
                viewModel.setCustomModel(it)
                viewModel.setModel(CUSTOM_MODEL_ID)
                customModelDialog = false
            },
            onDismiss = { customModelDialog = false },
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
    trailingInfo: (() -> Unit)? = null,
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (trailingInfo != null) {
                    IconButton(onClick = trailingInfo) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = "About this provider",
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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

@Composable
private fun TextInputDialog(
    title: String,
    initial: String,
    hint: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(hint) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(text) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

/** API key entry — masked by default, with a show/hide toggle. Never prefilled. */
@Composable
private fun ApiKeyDialog(
    providerLabel: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("API Key — $providerLabel") },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Paste your key") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = if (visible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(
                                imageVector = if (visible) {
                                    Icons.Filled.VisibilityOff
                                } else {
                                    Icons.Filled.Visibility
                                },
                                contentDescription = if (visible) "Hide key" else "Show key",
                            )
                        }
                    },
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Entering a new key replaces the one stored for $providerLabel. " +
                        "Keys for other providers are kept.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(text) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

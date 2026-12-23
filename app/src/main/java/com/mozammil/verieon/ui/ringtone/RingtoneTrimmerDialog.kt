package com.mozammil.verieon.ui.ringtone

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.domain.ringtone.RingtoneRules
import com.mozammil.verieon.domain.ringtone.SoundType
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.skin.LocalSkin

/**
 * Ringtone trimmer dialog (own code — Echo's trimmer dialog is the
 * model, this UI is Verieon's own).
 *
 * Per-skin design: every colour comes from [LocalSkin] — background,
 * surface, accent, corner radii — so the dialog wears all ten skins
 * with no per-skin branches. The waveform selection, the range
 * slider and the primary button all use the skin accent; the rest
 * uses the skin surface.
 *
 * Flow: load → (stream-only? honest download prompt) → pick a
 * segment on the waveform / sliders / mm:ss fields → preview it →
 * choose Ringtone / Notification / Alarm → trim (real .m4a) → set
 * via RingtoneManager. Every failure and the permission step are
 * shown as themselves, never as a fake success.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RingtoneTrimmerDialog(
    track: Track,
    onDismiss: () -> Unit,
    viewModel: RingtoneTrimmerViewModel = hiltViewModel(),
) {
    val skin = LocalSkin.current
    val background = Color(skin.backgroundArgb)
    val surface = Color(skin.surfaceArgb)
    val accent = Color(skin.accentArgb)
    val onAccent = if (accent.luminance() > 0.5f) Color.Black else Color.White
    val radius = skin.cardRadiusDp.dp

    val phase by viewModel.phase.collectAsState()
    val selectedType by viewModel.selectedType.collectAsState()
    val previewPlaying by viewModel.previewPlaying.collectAsState()

    LaunchedEffect(track.videoId) { viewModel.load(track) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(vertical = 16.dp),
            shape = RoundedCornerShape(radius),
            color = surface,
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Set as ringtone",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${track.title} — ${track.artist}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close",
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))

                when (val current = phase) {
                    TrimmerPhase.Loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = accent)
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Reading the downloaded file…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    is TrimmerPhase.NoLocalFile -> {
                        Text(
                            text = "This song isn't downloaded yet, so there's no audio file to trim. " +
                                "Streaming songs can't become ringtones — download it first, then trim it here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(onClick = onDismiss) { Text("Close") }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = { viewModel.downloadTrack() },
                                enabled = !current.downloadStarted,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accent,
                                    contentColor = onAccent,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (current.downloadStarted) "Downloading…" else "Download song",
                                )
                            }
                        }
                        if (current.downloadStarted) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Downloading — open this again when it finishes and the trimmer will be ready.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    is TrimmerPhase.Ready -> {
                        TrimmerEditor(
                            phase = current,
                            selectedType = selectedType,
                            previewPlaying = previewPlaying,
                            accent = accent,
                            onAccent = onAccent,
                            background = background,
                            onRangeChange = { start, end -> viewModel.setRange(start, end) },
                            onTypeChange = { viewModel.setType(it) },
                            onPreviewToggle = {
                                if (previewPlaying) viewModel.stopPreview()
                                else viewModel.startPreview()
                            },
                            onSet = { viewModel.trimAndSet() },
                            onDismiss = onDismiss,
                        )
                    }

                    is TrimmerPhase.Trimming -> {
                        Text(
                            text = "Trimming your segment into a real audio file…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        LinearProgressIndicator(
                            progress = { current.progress },
                            modifier = Modifier.fillMaxWidth(),
                            color = accent,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "${(current.progress * 100).toInt()}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    is TrimmerPhase.NeedsPermission -> {
                        Text(
                            text = "Your ${current.type.label.lowercase()} clip is trimmed and saved. " +
                                "Android needs one more step: allow Verieon to modify system settings, " +
                                "then come back and set it.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(onClick = onDismiss) { Text("Later") }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = { viewModel.openWriteSettings() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accent,
                                    contentColor = onAccent,
                                ),
                            ) { Text("Open settings") }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(onClick = { viewModel.retryAfterPermission() }) {
                                Text("I've allowed it — set it now")
                            }
                        }
                    }

                    is TrimmerPhase.Done -> {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(40.dp),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Set as your ${current.type.label.lowercase()}.",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = current.currentDefaultTitle?.let { title ->
                                "Your phone now plays \"$title\" for ${current.type.label.lowercase()}s."
                            } ?: "Verified — your phone's default ${current.type.label.lowercase()} is now this clip.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            Button(
                                onClick = onDismiss,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accent,
                                    contentColor = onAccent,
                                ),
                            ) { Text("Done") }
                        }
                    }

                    is TrimmerPhase.Failed -> {
                        Text(
                            text = current.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(onClick = onDismiss) { Text("Close") }
                            Spacer(modifier = Modifier.width(8.dp))
                            TextButton(onClick = { viewModel.load(track) }) {
                                Text("Try again")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrimmerEditor(
    phase: TrimmerPhase.Ready,
    selectedType: SoundType,
    previewPlaying: Boolean,
    accent: Color,
    onAccent: Color,
    background: Color,
    onRangeChange: (Long, Long) -> Unit,
    onTypeChange: (SoundType) -> Unit,
    onPreviewToggle: () -> Unit,
    onSet: () -> Unit,
    onDismiss: () -> Unit,
) {
    val durationMs = phase.durationMs
    val segmentMs = phase.endMs - phase.startMs

    var startText by remember { mutableStateOf(RingtoneRules.formatTimeMs(phase.startMs)) }
    var endText by remember { mutableStateOf(RingtoneRules.formatTimeMs(phase.endMs)) }
    // Keep the fields in step with slider drags; typing is safe
    // because the phase only changes when the range itself changes.
    LaunchedEffect(phase.startMs, phase.endMs) {
        startText = RingtoneRules.formatTimeMs(phase.startMs)
        endText = RingtoneRules.formatTimeMs(phase.endMs)
    }

    fun applyField(value: String, isStart: Boolean) {
        val parsed = RingtoneRules.parseTimeMs(value) ?: return
        if (isStart) onRangeChange(parsed, phase.endMs)
        else onRangeChange(phase.startMs, parsed)
    }

    // Waveform: bars dim outside the selection, skin-accent inside
    // it, with edge lines marking the cut points.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(96.dp)
            .background(background, RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 12.dp),
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(72.dp)) {
            drawWaveform(
                peaks = phase.peaks,
                startFraction = phase.startMs.toFloat() / durationMs,
                endFraction = phase.endMs.toFloat() / durationMs,
                accent = accent,
                dim = Color.White.copy(alpha = 0.28f),
            )
        }
    }
    Spacer(modifier = Modifier.height(8.dp))

    RangeSlider(
        value = phase.startMs.toFloat()..phase.endMs.toFloat(),
        onValueChange = { range ->
            onRangeChange(range.start.toLong(), range.endInclusive.toLong())
        },
        valueRange = 0f..durationMs.toFloat(),
        modifier = Modifier.fillMaxWidth(),
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = startText,
            onValueChange = { startText = it },
            label = { Text("Start") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onDone = { applyField(startText, isStart = true) },
            ),
            modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
            value = endText,
            onValueChange = { endText = it },
            label = { Text("End") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onDone = { applyField(endText, isStart = false) },
            ),
            modifier = Modifier.weight(1f),
        )
    }
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = "Song ${RingtoneRules.formatTimeMs(durationMs)} · " +
            "Segment ${RingtoneRules.formatTimeMs(segmentMs)} (max 1:00)",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(16.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(
            onClick = onPreviewToggle,
            colors = ButtonDefaults.buttonColors(
                containerColor = accent,
                contentColor = onAccent,
            ),
        ) {
            Icon(
                imageVector = if (previewPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (previewPlaying) "Stop preview" else "Preview")
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = "Hear just the trimmed part.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(modifier = Modifier.height(16.dp))

    Text(
        text = "Set as:",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(modifier = Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (type in SoundType.entries) {
            val selected = type == selectedType
            Button(
                onClick = { onTypeChange(type) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (selected) accent else Color.Transparent,
                    contentColor = if (selected) onAccent
                    else MaterialTheme.colorScheme.onSurface,
                ),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = type.label,
                    maxLines = 1,
                    softWrap = false,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = "Saves a real audio file (AAC, .m4a) and makes it your phone's default ${selectedType.label.lowercase()}.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(16.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        TextButton(onClick = onDismiss) { Text("Cancel") }
        Spacer(modifier = Modifier.width(8.dp))
        Button(
            onClick = onSet,
            colors = ButtonDefaults.buttonColors(
                containerColor = accent,
                contentColor = onAccent,
            ),
        ) { Text("Set as ${selectedType.label.lowercase()}") }
    }
}

private fun DrawScope.drawWaveform(
    peaks: FloatArray,
    startFraction: Float,
    endFraction: Float,
    accent: Color,
    dim: Color,
) {
    if (peaks.isEmpty()) return
    val widthPx = size.width
    val heightPx = size.height
    val barWidth = widthPx / peaks.size
    for (i in peaks.indices) {
        val fraction = (i + 0.5f) / peaks.size
        val selected = fraction in startFraction..endFraction
        val barHeight = (peaks[i].coerceIn(0f, 1f) * heightPx).coerceAtLeast(2f)
        drawLine(
            color = if (selected) accent else dim,
            start = Offset(
                x = i * barWidth + barWidth / 2f,
                y = (heightPx - barHeight) / 2f,
            ),
            end = Offset(
                x = i * barWidth + barWidth / 2f,
                y = (heightPx + barHeight) / 2f,
            ),
            strokeWidth = (barWidth * 0.6f).coerceAtLeast(1f),
        )
    }
    val startX = startFraction * widthPx
    val endX = endFraction * widthPx
    drawLine(
        color = accent,
        start = Offset(startX, 0f),
        end = Offset(startX, heightPx),
        strokeWidth = 4f,
    )
    drawLine(
        color = accent,
        start = Offset(endX, 0f),
        end = Offset(endX, heightPx),
        strokeWidth = 4f,
    )
}

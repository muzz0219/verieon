package com.mozammil.verieon.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mozammil.verieon.domain.player.EqBand
import com.mozammil.verieon.domain.player.EqPresets
import com.mozammil.verieon.ui.common.VerieonBottomSheet

/**
 * Full equalizer sheet (Slice 2.5, ARCHITECTURE.md §7.2) — the real
 * EQ screen that replaces the old "lands in Slice 2.5" placeholder
 * dialog. Bands come from the device (`getNumberOfBands()`), never
 * hard-coded; presets are curves resampled to that band count.
 *
 * Also holds the audio extras that live with the EQ: night mode,
 * skip-silence (R-SILENCE), spatial audio (R-SPATIAL) and playback
 * speed — one audio-tweaks surface instead of four scattered ones.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerSheet(
    viewModel: PlayerViewModel,
    onDismiss: () -> Unit,
) {
    val eqEnabled by viewModel.eqEnabled.collectAsState()
    val supported by viewModel.eqSupported.collectAsState()
    val bands by viewModel.eqBands.collectAsState()
    val preset by viewModel.eqPreset.collectAsState()
    val bassBoost by viewModel.eqBassBoost.collectAsState()
    val speed by viewModel.playbackSpeed.collectAsState()
    val nightMode by viewModel.nightMode.collectAsState()
    val rememberForSong by viewModel.rememberEqForSong.collectAsState()
    val skipSilence by viewModel.skipSilence.collectAsState()
    val skipSilenceMode by viewModel.skipSilenceMode.collectAsState()
    val spatialAudio by viewModel.spatialAudio.collectAsState()
    val spatialWidth by viewModel.spatialWidth.collectAsState()
    val currentTrack by viewModel.currentTrack.collectAsState()

    // Polish build (30 Nov 2026): the shared VerieonBottomSheet —
    // full-expand state, drag handle, spring entrance — never a
    // bare ModalBottomSheet that pops in dead.
    VerieonBottomSheet(
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
        ) {
            Text(
                text = "Equalizer",
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(modifier = Modifier.height(8.dp))

            SettingRow(
                label = "Equalizer",
                description = "Shape the sound with bands, presets and bass boost.",
                checked = eqEnabled,
                onCheckedChange = { viewModel.setEqEnabled(it) },
            )

            if (eqEnabled && !supported) {
                Text(
                    text = "Equalizer is not supported on this device — " +
                        "playback is unaffected.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (eqEnabled && supported) {
                Spacer(modifier = Modifier.height(24.dp))
                SheetSectionHeading("Preset")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    EqPresets.PRESET_IDS.forEach { presetId ->
                        FilterChip(
                            selected = preset == presetId,
                            onClick = { viewModel.applyEqPreset(presetId) },
                            label = { Text(EqPresets.displayName(presetId)) },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                bands.forEach { band ->
                    BandSlider(
                        band = band,
                        onLevelChange = { viewModel.setEqBandLevel(band.index, it) },
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Bass boost — ${bassBoost / 10}%",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = bassBoost.toFloat(),
                    onValueChange = { viewModel.setEqBassBoost(it.toInt()) },
                    valueRange = 0f..1000f,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (currentTrack != null) {
                    SettingRow(
                        label = "Remember EQ for this song",
                        description = "Recall these settings every time this song plays.",
                        checked = rememberForSong,
                        onCheckedChange = { viewModel.setRememberEqForSong(it) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            SheetSectionHeading("Playback speed")
            Text(
                text = "${"%.2f".format(speed)}× — pitch stays the same.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
                value = speed,
                onValueChange = { viewModel.setPlaybackSpeed(it) },
                valueRange = 0.5f..2.0f,
                steps = 29,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(8.dp))
            // Hotfix 2.3 — these three effects are PAUSED while
            // playback is rebuilt on the stock player (their
            // processors are out of the audio path). The toggles are
            // disabled so nothing pretends to work; the settings
            // themselves are kept and will apply when the effects
            // return behind a proven-safe switch. EQ bands, presets,
            // bass boost and playback speed above are unaffected.
            // (30 Nov 2026: the note above the toggles used to be
            // developer jargon — "Hotfix 2.3 … stock player … proven
            // safe" — and confused the user on his phone. The text
            // below says the same thing in plain words.)
            Text(
                text = "Night mode, Skip silence and Spatial audio are " +
                    "turned off for now while the audio engine is " +
                    "being rebuilt. They will return in a future " +
                    "update — the Equalizer and playback speed above " +
                    "still work.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SettingRow(
                label = "Night mode",
                description = "Tames loud peaks for quiet-hours listening.",
                checked = nightMode,
                onCheckedChange = { viewModel.setNightMode(it) },
                enabled = false,
            )
            SettingRow(
                label = "Skip silence",
                description = "Skips quiet gaps between parts of a song.",
                checked = skipSilence,
                onCheckedChange = { viewModel.setSkipSilence(it) },
                enabled = false,
            )
            if (skipSilence) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = skipSilenceMode == "fade",
                        onClick = { viewModel.setSkipSilenceMode("fade") },
                        label = { Text("Fade") },
                    )
                    FilterChip(
                        selected = skipSilenceMode == "instant",
                        onClick = { viewModel.setSkipSilenceMode("instant") },
                        label = { Text("Instant") },
                    )
                }
                Text(
                    text = "Fade is the safe default — Instant can clip a quiet intro.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SettingRow(
                label = "Spatial audio",
                description = "Stereo widening. Wide settings can sound thin on a phone speaker.",
                checked = spatialAudio,
                onCheckedChange = { viewModel.setSpatialAudio(it) },
                enabled = false,
            )
            if (spatialAudio) {
                Text(
                    text = "Width — $spatialWidth%",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = spatialWidth.toFloat(),
                    onValueChange = { viewModel.setSpatialWidth(it.toInt()) },
                    valueRange = 0f..100f,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * Section heading for the player bottom sheets (30 Nov typography
 * fix — the same three-tier hierarchy as Settings): serif display
 * font, one step larger, accent (primary) colour, short accent rule
 * under it, so a heading can never blend into the rows below it.
 * Shared by the EQ + timer sheets and the player-style picker
 * (same package, no import needed) — one heading, one look.
 */
@Composable
fun SheetSectionHeading(title: String) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 21.sp),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
        )
        Box(
            modifier = Modifier
                .padding(start = 4.dp, bottom = 10.dp)
                .size(width = 32.dp, height = 3.dp)
                .background(
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(2.dp),
                ),
        )
    }
}

@Composable
private fun BandSlider(
    band: EqBand,
    onLevelChange: (Int) -> Unit,
) {
    val freqLabel = if (band.centerFreqHz < 1000) {
        "${band.centerFreqHz} Hz"
    } else {
        "%.1f kHz".format(band.centerFreqHz / 1000f)
    }
    val gainDb = band.levelMillibels / 100f
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = freqLabel, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = "${if (gainDb > 0) "+" else ""}${"%.1f".format(gainDb)} dB",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = band.levelMillibels.toFloat(),
            onValueChange = { onLevelChange(it.toInt()) },
            valueRange = band.minLevelMillibels.toFloat()..band.maxLevelMillibels.toFloat(),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** A labelled switch row shared by the EQ + timer sheets. */
@Composable
fun SettingRow(
    label: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = label, style = MaterialTheme.typography.titleSmall)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

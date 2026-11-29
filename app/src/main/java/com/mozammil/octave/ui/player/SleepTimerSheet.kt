package com.mozammil.octave.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mozammil.octave.domain.player.FocusSound
import com.mozammil.octave.domain.player.SleepTimerDuration

/**
 * Sleep timer + wake-up alarm + focus sounds sheet (Slice 2.5,
 * §7.2) — the real timer screen that replaces the old "lands in
 * Slice 2.5" placeholder dialog.
 *
 * - Sleep timer: 15/30/45/60 min or end-of-track; fades over the
 *   last `fade_out_seconds`, then pauses. Shake-to-extend (+10 min)
 *   is armed during the last minute when the toggle is on.
 * - Wake-up alarm: `setAlarmClock()` (no exact-alarm permission),
 *   plays the current queue with a ~30 s volume ramp, snooze/stop
 *   from the full-screen notification.
 * - Focus & sleep sounds (N5): rain / white noise / brown noise,
 *   generated on the phone — no downloads, no network. They play
 *   through the sleep timer: the timer stops them when it fires.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerSheet(
    viewModel: PlayerViewModel,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    val timerState by viewModel.sleepTimerState.collectAsState()
    val shakeEnabled by viewModel.shakeToExtendTimer.collectAsState()
    val fadeOutSeconds by viewModel.fadeOutSeconds.collectAsState()
    val alarmEnabled by viewModel.alarmEnabled.collectAsState()
    val alarmHour by viewModel.alarmHour.collectAsState()
    val alarmMinute by viewModel.alarmMinute.collectAsState()
    val alarmRepeatDaily by viewModel.alarmRepeatDaily.collectAsState()
    val focusLayers by viewModel.focusLayers.collectAsState()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
        ) {
            Text(
                text = "Sleep timer",
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SleepTimerDuration.values().forEach { duration ->
                    FilterChip(
                        selected = timerState.duration == duration,
                        onClick = { viewModel.startSleepTimer(duration) },
                        label = { Text(duration.label) },
                    )
                }
            }

            when {
                timerState.duration == SleepTimerDuration.END_OF_TRACK -> {
                    Text(
                        text = "Music stops when this track ends.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                timerState.duration != SleepTimerDuration.OFF -> {
                    val remaining = timerState.remainingMs
                    val minutes = remaining / 60_000L
                    val seconds = (remaining % 60_000L) / 1000L
                    Text(
                        text = "Stops in %d:%02d — volume fades over the last %d s.".format(
                            minutes, seconds, fadeOutSeconds,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (timerState.shakeArmed) {
                        Text(
                            text = "Last minute — shake the phone to add 10 minutes.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(onClick = { viewModel.cancelSleepTimer() }) {
                        Text("Cancel timer")
                    }
                }
                else -> {
                    Text(
                        text = "Music fades out and pauses when the timer ends.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            SettingRow(
                label = "Shake to extend",
                description = "Shake the phone in the last minute to add 10 minutes.",
                checked = shakeEnabled,
                onCheckedChange = { viewModel.setShakeToExtendTimer(it) },
            )
            Text(
                text = "Fade-out length",
                style = MaterialTheme.typography.titleMedium,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(15, 30, 60).forEach { seconds ->
                    FilterChip(
                        selected = fadeOutSeconds == seconds,
                        onClick = { viewModel.setFadeOutSeconds(seconds) },
                        label = { Text("$seconds s") },
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Wake-up alarm",
                style = MaterialTheme.typography.titleMedium,
            )
            SettingRow(
                label = "Alarm",
                description = "Plays your current queue, volume ramping up over 30 seconds.",
                checked = alarmEnabled,
                onCheckedChange = {
                    viewModel.setAlarm(it, alarmHour, alarmMinute, alarmRepeatDaily)
                },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Time",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = {
                        viewModel.setAlarm(
                            alarmEnabled,
                            (alarmHour + 23) % 24,
                            alarmMinute,
                            alarmRepeatDaily,
                        )
                    },
                ) { Text("−") }
                Text(
                    text = "%02d:%02d".format(alarmHour, alarmMinute),
                    style = MaterialTheme.typography.titleMedium,
                )
                TextButton(
                    onClick = {
                        viewModel.setAlarm(
                            alarmEnabled,
                            (alarmHour + 1) % 24,
                            alarmMinute,
                            alarmRepeatDaily,
                        )
                    },
                ) { Text("+") }
                TextButton(
                    onClick = {
                        viewModel.setAlarm(
                            alarmEnabled,
                            alarmHour,
                            (alarmMinute + 55) % 60,
                            alarmRepeatDaily,
                        )
                    },
                ) { Text("−5m") }
                TextButton(
                    onClick = {
                        viewModel.setAlarm(
                            alarmEnabled,
                            alarmHour,
                            (alarmMinute + 5) % 60,
                            alarmRepeatDaily,
                        )
                    },
                ) { Text("+5m") }
            }
            SettingRow(
                label = "Repeat daily",
                description = "Ring at the same time every day.",
                checked = alarmRepeatDaily,
                onCheckedChange = {
                    viewModel.setAlarm(alarmEnabled, alarmHour, alarmMinute, it)
                },
            )
            Text(
                text = "The alarm shows the system alarm icon while armed. " +
                    "Snooze (10 min) and Stop are on the alarm notification.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Focus & sleep sounds",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "Generated on your phone — no downloads, no network. " +
                    "They stop when the sleep timer fires.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            focusLayers.forEach { layer ->
                FocusSoundRow(
                    sound = layer.sound,
                    playing = layer.playing,
                    volume = layer.volume,
                    onToggle = { viewModel.toggleFocusSound(layer.sound) },
                    onVolumeChange = { viewModel.setFocusVolume(layer.sound, it) },
                )
            }
        }
    }
}

@Composable
private fun FocusSoundRow(
    sound: FocusSound,
    playing: Boolean,
    volume: Float,
    onToggle: () -> Unit,
    onVolumeChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = sound.label,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = onToggle) {
                Text(if (playing) "Stop" else "Play")
            }
        }
        if (playing) {
            Slider(
                value = volume,
                onValueChange = onVolumeChange,
                valueRange = 0f..1f,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

package com.mozammil.verieon.ui.avatar

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.mozammil.verieon.ui.common.DialogEnterAnimation

/**
 * Avatar picker — Style B (3D), 30 Nov 2026.
 *
 * One dialog, used in two places: the first-run popup in MainActivity
 * and the "Avatar" row in Settings → Profile. Avatars are nameless —
 * the user types their own name freely in the field below the grid.
 * Tapping an avatar only selects it (highlight ring); [onConfirm]
 * fires from Save with (avatarId, name) and the caller persists
 * both and closes the dialog. Save stays disabled until a name is
 * typed. [onDismiss] ("Not now" / back / outside tap) never picks:
 * the first-run caller assigns the default avatar and marks the
 * choice done, so the popup can never reappear; the Settings caller
 * just closes. The saved name is editable later in Settings — this
 * same dialog, prefilled with the current name.
 */
@Composable
fun AvatarPickerDialog(
    currentId: String,
    currentName: String,
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedId by remember { mutableStateOf(currentId) }
    var name by remember { mutableStateOf(currentName) }

    Dialog(onDismissRequest = onDismiss) {
        // Polish build (30 Nov 2026): a bare Dialog just appears
        // — the shared spring entrance (scale + fade) so the
        // first-run popup is visibly alive. First-run-once rule
        // and free-text name are untouched.
        DialogEnterAnimation {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            ) {
                Text(
                    text = "Choose your avatar",
                    style = MaterialTheme.typography.titleLarge,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "This face shows in the bottom navigation. " +
                        "You can change it anytime in Settings → Profile.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(16.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.height(120.dp),
                ) {
                    items(Avatar.all) { spec ->
                        val selected = spec.id == selectedId
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clickable { selectedId = spec.id }
                                .border(
                                    width = if (selected) 2.dp else 0.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    },
                                    shape = CircleShape,
                                )
                                .padding(2.dp),
                        ) {
                            AvatarView(spec = spec, size = 48.dp)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Your name") },
                    placeholder = { Text("Type your name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Not now")
                    }
                    Button(
                        onClick = { onConfirm(selectedId, name.trim()) },
                        enabled = name.trim().isNotEmpty(),
                    ) {
                        Text("Save")
                    }
                }
            }
        }
        }
    }
}

package com.mozammil.verieon.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.ui.haptics.LocalVerieonHaptics
import com.mozammil.verieon.ui.haptics.rememberVerieonHaptics
import com.mozammil.verieon.ui.theme.DesignTokens
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.IconButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * Storage settings (settings-hub reorg, 1 Dec 2026): the Storage
 * rows from PrivacyBackupSections — moved verbatim.
 */
@Composable
fun StorageSettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
    privacyBackupViewModel: PrivacyBackupViewModel = hiltViewModel(),
    onDownloadsClick: () -> Unit = {},
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val hapticSettings by viewModel.hapticSettings.collectAsState()
    val haptics = rememberVerieonHaptics(hapticSettings)

    CompositionLocalProvider(LocalVerieonHaptics provides haptics) {
        Box(modifier = modifier.fillMaxSize()) {
            SettingsBackground()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        horizontal = DesignTokens.ScreenPadding,
                        vertical = 16.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.SectionGap),
            ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = "Storage",
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "Cache sizes, clears and export folder.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

                SettingsSection(title = "Storage") {
                    // Echo §9.11 (fix/privacy-backup): live sizes, both cache
                    // caps (+ the size warning), all three clears, downloaded
                    // songs, export directory. The stream-cache cap + alerts
                    // moved here from Audio & downloads — same keys.
                    StorageRows(privacyBackupViewModel, onDownloadsClick)
                }
            }
        }
    }
}

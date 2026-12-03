package com.mozammil.verieon.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mozammil.verieon.ui.appearance.previewRes
import com.mozammil.verieon.ui.aurora.AuroraScreenBackground
import com.mozammil.verieon.ui.aurora.AuroraTokens
import com.mozammil.verieon.ui.aurora.auroraGlass
import com.mozammil.verieon.ui.cassette.CassetteTokens
import com.mozammil.verieon.ui.haptics.LocalVerieonHaptics
import com.mozammil.verieon.ui.concert.ConcertTokens
import com.mozammil.verieon.ui.cleanlight.CleanLightTokens
import com.mozammil.verieon.ui.deck.DeckTokens
import com.mozammil.verieon.ui.neon.NeonTokens
import com.mozammil.verieon.ui.frost.FrostTokens
import com.mozammil.verieon.ui.orbit.OrbitTokens
import com.mozammil.verieon.ui.waveform.WaveformTokens
import com.mozammil.verieon.ui.skin.LocalSkin
import com.mozammil.verieon.ui.skin.Skin
import com.mozammil.verieon.ui.vinyl.VinylTokens
import com.mozammil.verieon.ui.skin.SkinPreviews.SkinPreviewHost
import com.mozammil.verieon.ui.theme.DesignTokens
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * Shared settings row helpers (settings-hub reorg, 1 Dec 2026):
 * moved verbatim out of SettingsScreen.kt so the hub and every
 * sub-screen reuse the exact same row UI. Helpers that other
 * files in this package use are widened private -> internal.
 */
/** One grouped section — Echo-style hub (Dec 2026): a small
 * uppercase label above the card, rows inside separated by
 * hairline dividers, no floating gaps. The header is unmistakable
 * without shouting: caps label in the muted colour (gold serif
 * under Aurora), the card itself carries the content.
 *
 * Redesign Stage 1, fix #1: [highlighted] draws the accent border
 * a search-result jump leaves behind; [modifier] carries the
 * section's measured offset for the jump scroll. Card padding is
 * horizontal 16 dp; rows carry their own 12 dp vertical padding
 * and [HubDivider]s separate them, so the card reads as one
 * organised group, not a stack of floating rows. */
/**
 * Muted text/icon colour for settings rows (v1.2 light-mode fix).
 * The Aurora canvas is dark in both modes (AURORA_BASE_ARGB
 * 0xFF121016), so under Aurora the rows always need the dark-mode
 * muted value 0xFFCAC4D0 — exactly what onSurfaceVariant resolves
 * to in dark mode, so dark rendering is unchanged. Other skins use
 * the theme role.
 */
@Composable
private fun settingsMutedColor(): Color =
    if (LocalSkin.current.key == "aurora") Color(0xFFCAC4D0)
    else MaterialTheme.colorScheme.onSurfaceVariant

@Composable
internal fun SettingsSection(
    title: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    // Brand mark shown next to the title (Connected services cards:
    // fix/spotify-normal-logos, carried into the hub reorg merge).
    // Null keeps the plain label.
    labelIcon: @Composable (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    // Redesign Stage 2b, item 6: under Aurora a section is a frosted
    // glass panel with a gold serif title — not a flat surface card.
    val isAurora = LocalSkin.current.key == "aurora"
    Column(modifier = modifier) {
        HubSectionLabel(title, trailingIcon = labelIcon)
        if (isAurora) {
            Box(
                modifier = Modifier.auroraGlass(),
            ) {
                // Light-mode fix (v1.2): the Aurora canvas is dark in
                // both modes, so default-coloured text inside the
                // glass keeps the dark-mode onBackground value
                // (0xFFE6E0E9 — exactly what it resolves to in dark
                // mode, so dark rendering is unchanged).
                CompositionLocalProvider(
                    LocalContentColor provides Color(0xFFE6E0E9),
                ) {
                    Column(
                        modifier = Modifier.padding(
                            horizontal = DesignTokens.CardPadding,
                            vertical = 4.dp,
                        ),
                    ) {
                        content()
                    }
                }
            }
        } else {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
                shape = RoundedCornerShape(16.dp),
                border = if (highlighted) {
                    androidx.compose.foundation.BorderStroke(
                        width = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    null
                },
            ) {
                Column(
                    modifier = Modifier.padding(
                        horizontal = DesignTokens.CardPadding,
                        vertical = 4.dp,
                    ),
                ) {
                    content()
                }
            }
        }
    }
}

/** Echo-style group label: small uppercase caps, muted (gold under
 * Aurora), sitting above the card — the same label the search
 * results use for their groups. */
@Composable
internal fun HubSectionLabel(
    text: String,
    trailingIcon: @Composable (() -> Unit)? = null,
) {
    val isAurora = LocalSkin.current.key == "aurora"
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
    ) {
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelLarge.copy(
                letterSpacing = 1.5.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = if (isAurora) {
                AuroraTokens.GoldText
            } else {
                settingsMutedColor()
            },
            modifier = Modifier.weight(1f, fill = false),
        )
        if (trailingIcon != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier.size(26.dp),
                contentAlignment = Alignment.Center,
            ) {
                trailingIcon()
            }
        }
    }
}

/** Hairline divider between two rows inside a group card, inset to
 * the text column (past the 24 dp icon + 12 dp gap) — the Echo hub
 * look. Replaces the old 16 dp floating gaps. [startPadding] lets
 * the redesigned hub (Variant C, 1 Dec 2026) inset past its 44 dp
 * icon chips + 12 dp gap (56 dp) or the 52 dp avatar + 12 dp gap
 * (64 dp); the 36 dp default keeps every existing sub-screen
 * divider exactly where it was. */
@Composable
internal fun HubDivider(startPadding: androidx.compose.ui.unit.Dp = 36.dp) {
    HorizontalDivider(
        modifier = Modifier.padding(start = startPadding),
        thickness = 1.dp,
        color = settingsMutedColor().copy(alpha = 0.12f),
    )
}

/** Compact sub-label inside a group card ("Audio quality",
 * "Stream source", ...): small caps, muted, tight — a signpost,
 * not another heading competing with the section label. */
@Composable
internal fun HubSubheader(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium.copy(
            letterSpacing = 1.2.sp,
            fontWeight = FontWeight.SemiBold,
        ),
        color = settingsMutedColor(),
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
    )
}

/**
 * One skin row in the Appearance switcher (redesign Stage 2b, item
 * 7): name + one-line description + a REAL miniature preview of the
 * skin (Aurora's miniature hero card; a neutral placeholder for the
 * skins whose stages have not built theirs yet). The three-dot
 * colour swatches are gone — a skin change must change everything,
 * and the switcher must show it. Tapping applies the skin
 * immediately. 12 dp vertical padding and a 48 dp minimum height
 * keep it a proper touch target.
 */
@Composable
internal fun SkinRow(
    skin: Skin,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = DesignTokens.RowVerticalPadding)
            .heightIn(min = DesignTokens.MinTouchTarget),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SkinPreviewHost(
                skin = skin,
                modifier = Modifier.size(width = 64.dp, height = 84.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(skin.name, style = MaterialTheme.typography.bodyLarge)
                Text(
                    skin.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = settingsMutedColor(),
                )
            }
        }
        RadioButton(selected = selected, onClick = onClick)
    }
}

/** One provider row in the Lyrics providers list: toggle + move up/down. */
@Composable
internal fun ProviderOrderRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    // Click haptics (Echo #103): every settings toggle ticks once,
    // gated by the haptics settings through LocalVerieonHaptics.
    val haptics = LocalVerieonHaptics.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = settingsMutedColor(),
            )
        }
        // Compact reorder arrows (2 Dec 2026): the old wide
        // TextButtons squeezed the text column to half the row,
        // so every note wrapped into 5+ lines. Small icon buttons
        // give the text its width back.
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { haptics.click(); onMoveUp() },
                enabled = canMoveUp,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowUp,
                    contentDescription = "Move up",
                )
            }
            IconButton(
                onClick = { haptics.click(); onMoveDown() },
                enabled = canMoveDown,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = "Move down",
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
            )
        }
    }
}

/** One switch setting: title + one-line explanation + switch. */

/** One switch setting — Echo hub row: icon + title + one-line
 * explanation + switch on the right. The icon is the row's visual
 * anchor; without it every row was bare text. */
@Composable
internal fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector? = null,
) {
    val haptics = LocalVerieonHaptics.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = DesignTokens.RowVerticalPadding),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = settingsMutedColor(),
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = settingsMutedColor(),
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = { value ->
                haptics.click()
                onCheckedChange(value)
            },
        )
    }
}

/**
 * One slider setting: title + subtitle + current value + slider.
 * The slider moves a local value while dragging and commits to
 * DataStore only on release, so a drag does not write on every tick.
 */
@Composable
internal fun SliderRow(
    title: String,
    subtitle: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    valueLabel: (Float) -> String,
    onCommit: (Float) -> Unit,
) {
    var local by remember(value) { mutableStateOf(value) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                valueLabel(local),
                style = MaterialTheme.typography.bodyMedium,
                color = settingsMutedColor(),
            )
        }
        Text(
            subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = settingsMutedColor(),
        )
        Slider(
            value = local,
            onValueChange = { local = it },
            valueRange = valueRange,
            steps = steps,
            onValueChangeFinished = { onCommit(local) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** One selectable audio-quality row (Slice 2.1b). Option rows carry
 * no icon — the radio on the right is the marker, and the rows sit
 * under a [HubSubheader], so an icon per option would be noise. */
@Composable
fun AudioQualityRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = DesignTokens.RowVerticalPadding),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = settingsMutedColor(),
            )
        }
        RadioButton(selected = selected, onClick = onClick)
    }
}

/** One app-icon picker row (Appearance core, Echo §9.5.3, Dec
 *  2026): a live preview of the launcher icon, its name and a
 *  note, with a radio button. The preview is a plain raster copy
 *  in res/drawable/ ([previewRes]) — NOT the mipmap alias asset:
 *  on API 26+ the alias names resolve to adaptive-icon XML and
 *  painterResource() throws on those (hotfix 2, crash log 1 Dec
 *  2026). Same pixels as the alias, so what you see is what the
 *  home screen gets. */
@Composable
internal fun AppIconRow(
    previewRes: Int,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(id = previewRes),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp)),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = settingsMutedColor(),
            )
        }
        RadioButton(selected = selected, onClick = onClick)
    }
}

/** One navigation row (Slice F): Diagnostics / Updates. The title is
 * SemiBold (titleSmall) so a destination reads as a heading, not as
 * another body line. [badgeText] shows a small pill before the
 * chevron — the "New" badge on the Updates row when a newer build
 * exists (Echo §9.13 #287). */
@Composable
internal fun SettingsNavRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    badgeText: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = DesignTokens.RowVerticalPadding),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = settingsMutedColor(),
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = settingsMutedColor(),
            )
        }
        if (badgeText != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    badgeText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
        }
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = settingsMutedColor(),
        )
    }
}


/**
 * The per-skin full-screen wash behind every settings surface
 * (settings-hub reorg, 1 Dec 2026). Extracted verbatim from the
 * old Settings screen's root Box so the hub and every sub-screen
 * share it. The skin booleans come from the active skin key.
 */
@Composable
internal fun SettingsBackground() {
    val isAurora = LocalSkin.current.key == "aurora"
    val isOrbit = LocalSkin.current.key == "orbit"
    val isDeck = LocalSkin.current.key == "deck"
    val isVinyl = LocalSkin.current.key == "vinyl_flow"
    val isCassette = LocalSkin.current.key == "retro_cassette"
    val isConcert = LocalSkin.current.key == "concert_stage"
    val isNeon = LocalSkin.current.key == "neon_grid"
    val isWaveform = LocalSkin.current.key == "waveform_live"
    val isCleanLight = LocalSkin.current.key == "clean_light"
    val isFrost = LocalSkin.current.key == "frost"
    Box(modifier = Modifier.fillMaxSize()) {
        if (isAurora) AuroraScreenBackground()
        if (isOrbit) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to OrbitTokens.Violet.copy(alpha = 0.14f),
                            1f to OrbitTokens.Violet.copy(alpha = 0.05f),
                        ),
                    ),
            )
        }
        if (isDeck) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to DeckTokens.Gold.copy(alpha = 0.08f),
                            1f to DeckTokens.Gold.copy(alpha = 0.03f),
                        ),
                    ),
            )
        }
        if (isVinyl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to VinylTokens.Amber.copy(alpha = 0.10f),
                            1f to VinylTokens.Amber.copy(alpha = 0.04f),
                        ),
                    ),
            )
        }
        if (isCassette) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to CassetteTokens.Orange.copy(alpha = 0.10f),
                            1f to CassetteTokens.Orange.copy(alpha = 0.04f),
                        ),
                    ),
            )
        }
        if (isConcert) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to ConcertTokens.Red.copy(alpha = 0.12f),
                            1f to ConcertTokens.Red.copy(alpha = 0.04f),
                        ),
                    ),
            )
        }
        if (isNeon) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to NeonTokens.Cyan.copy(alpha = 0.10f),
                            1f to NeonTokens.Cyan.copy(alpha = 0.04f),
                        ),
                    ),
            )
        }
        if (isWaveform) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to WaveformTokens.Green.copy(alpha = 0.10f),
                            1f to WaveformTokens.Green.copy(alpha = 0.04f),
                        ),
                    ),
            )
        }
        if (isCleanLight) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to CleanLightTokens.Accent.copy(alpha = 0.10f),
                            1f to CleanLightTokens.Accent.copy(alpha = 0.04f),
                        ),
                    ),
            )
        }
        if (isFrost) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to FrostTokens.Ice.copy(alpha = 0.12f),
                            1f to FrostTokens.Ice.copy(alpha = 0.04f),
                        ),
                    ),
            )
        }
    }
}

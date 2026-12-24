/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.ui.screens.prism

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movtery.colorpicker.rememberColorPickerController
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.setting.enums.isLauncherInDarkTheme
import com.movtery.zalithlauncher.ui.components.ColorPickerDialog
import com.movtery.zalithlauncher.ui.components.SimpleEditDialog
import com.movtery.zalithlauncher.ui.components.TitleAndSummary
import com.movtery.zalithlauncher.ui.components.toColorOrNull
import com.movtery.zalithlauncher.ui.components.toHex
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.CardPosition
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SettingsCard
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SettingsCardColumn
import com.movtery.zalithlauncher.ui.theme.prism.PrismPreset
import com.movtery.zalithlauncher.ui.theme.prism.PrismSlot
import com.movtery.zalithlauncher.ui.theme.prism.currentPrismColors
import com.movtery.zalithlauncher.ui.theme.prism.prismScheme

/** Colors of the Prism style: ready-made themes, and every color on its own */
@Composable
fun PrismColorSettings(modifier: Modifier = Modifier) {
    val colors = currentPrismColors()
    val dark = isLauncherInDarkTheme()
    val current = remember(colors, dark) { prismScheme(colors, dark) }

    SettingsCardColumn(modifier = modifier) {
        SettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Top
        ) {
            Column(
                modifier = Modifier.padding(all = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TitleAndSummary(
                    title = stringResource(R.string.prism_colors_title),
                    summary = stringResource(R.string.prism_colors_summary)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PrismPreset.entries.forEach { preset ->
                        PresetTile(
                            preset = preset,
                            dark = dark,
                            selected = preset.colors == colors,
                            onClick = { preset.colors.save() }
                        )
                    }
                }
            }
        }
        PrismSlot.entries.forEach { slot ->
            ColorRow(
                slot = slot,
                chosen = colors[slot],
                shown = current.colorOf(slot),
                adjusted = slot in current.adjusted,
                position = if (slot == PrismSlot.entries.last()) CardPosition.Bottom else CardPosition.Middle
            )
        }
    }
}

/** A window in small, in the colors of the theme */
@Composable
private fun PresetTile(
    preset: PrismPreset,
    dark: Boolean,
    selected: Boolean,
    onClick: () -> Unit
) {
    val look = remember(preset, dark) { prismScheme(preset.colors, dark).scheme }
    Surface(
        modifier = Modifier.width(92.dp),
        shape = MaterialTheme.shapes.medium,
        color = look.surface,
        contentColor = look.onSurface,
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        onClick = onClick
    ) {
        Column {
            Row(modifier = Modifier.height(26.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(look.surfaceContainerLowest)
                        .padding(all = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 26.dp, height = 14.dp)
                            .background(look.primary, MaterialTheme.shapes.extraSmall)
                    )
                }
                Column(
                    modifier = Modifier
                        .width(28.dp)
                        .padding(all = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(look.onSurfaceVariant)
                        )
                    }
                }
            }
            Text(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                text = stringResource(preset.nameRes),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ColorRow(
    slot: PrismSlot,
    chosen: Int,
    shown: Color,
    adjusted: Boolean,
    position: CardPosition
) {
    var picking by remember { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    val color = if (chosen != 0) Color(chosen) else shown
    val title = stringResource(slot.titleRes)

    if (picking) {
        val before = remember { chosen }
        val controller = rememberColorPickerController(initialColor = color)
        ColorPickerDialog(
            colorController = controller,
            showAlpha = false,
            //the whole launcher shows the color while it is being chosen
            onChangeFinished = { slot.unit.updateState(controller.color.value.toArgb()) },
            onCancel = {
                slot.unit.updateState(before)
                picking = false
            },
            onConfirm = {
                slot.unit.save(it.toArgb())
                picking = false
            }
        )
    }
    if (typing) HexDialog(
        title = title,
        initial = color,
        onDismiss = { typing = false },
        onConfirm = {
            slot.unit.save(it.toArgb())
            typing = false
        }
    )

    SettingsCard(
        modifier = Modifier.fillMaxWidth(),
        position = position
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TitleAndSummary(
                modifier = Modifier.weight(1f),
                title = title,
                summary = stringResource(if (adjusted) R.string.prism_colors_adjusted else slot.summaryRes)
            )
            TextButton(onClick = { typing = true }) {
                Text(
                    modifier = Modifier.alpha(if (chosen != 0) 1f else 0.7f),
                    text = if (chosen != 0) color.toHex(false) else stringResource(R.string.prism_colors_auto),
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = if (chosen != 0) FontFamily.Monospace else null
                )
            }
            Box(
                modifier = Modifier
                    .size(width = 48.dp, height = 32.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(color)
                    .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
                    .clickable(
                        onClickLabel = stringResource(R.string.theme_color_picker_title),
                        role = Role.Button,
                        onClick = { picking = true }
                    )
            )
            IconButton(enabled = chosen != 0, onClick = { slot.unit.save(0) }) {
                Icon(
                    modifier = Modifier.size(20.dp),
                    painter = painterResource(R.drawable.ic_undo),
                    contentDescription = stringResource(R.string.generic_reset)
                )
            }
        }
    }
}

@Composable
private fun HexDialog(
    title: String,
    initial: Color,
    onDismiss: () -> Unit,
    onConfirm: (Color) -> Unit
) {
    var text by remember { mutableStateOf(initial.toHex(false)) }
    val color = remember(text) { text.toColorOrNull()?.copy(alpha = 1f) }
    SimpleEditDialog(
        title = title,
        value = text,
        onValueChange = { text = it },
        label = { Text(text = stringResource(R.string.prism_colors_hex)) },
        isError = color == null,
        supportingText = {
            if (color == null) Text(text = stringResource(R.string.prism_colors_hex_invalid))
            else Box(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .fillMaxWidth()
                    .height(16.dp)
                    .background(color, MaterialTheme.shapes.small)
                    .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
            )
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.Done
        ),
        onDismissRequest = onDismiss,
        onConfirm = { color?.let(onConfirm) }
    )
}

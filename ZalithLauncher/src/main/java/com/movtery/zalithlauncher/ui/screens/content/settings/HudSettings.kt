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

package com.movtery.zalithlauncher.ui.screens.content.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.booster.HudReader
import com.movtery.zalithlauncher.game.booster.HudReadings
import com.movtery.zalithlauncher.setting.GameUiSettings
import com.movtery.zalithlauncher.setting.enums.HudItem
import com.movtery.zalithlauncher.setting.enums.HudMode
import com.movtery.zalithlauncher.setting.enums.HudPlace
import com.movtery.zalithlauncher.setting.unit.floatRange
import com.movtery.zalithlauncher.ui.components.TitleAndSummary
import com.movtery.zalithlauncher.ui.screens.content.elements.DisabledAlpha
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.CardPosition
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.IntSliderSettingsCard
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.ListSettingsCard
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SettingsCard
import com.movtery.zalithlauncher.ui.screens.game.elements.HudBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** A smooth game with one slow frame, for the preview */
private val SampleFrames = IntArray(60) { if (it == 22) 34_000 else 16_200 + it * 7 % 5 * 260 }

/** The display over the game, as further cards of the group about the interface */
@Composable
internal fun HudSettings() {
    ListSettingsCard(
        modifier = Modifier.fillMaxWidth(),
        position = CardPosition.Middle,
        unit = GameUiSettings.hudMode,
        items = HudMode.entries,
        title = stringResource(R.string.hud_title),
        summary = stringResource(R.string.hud_summary),
        getItemText = { stringResource(it.nameRes) }
    )
    if (GameUiSettings.hudMode.state != HudMode.ADVANCED) return

    HudItemsCard(modifier = Modifier.fillMaxWidth())
    ListSettingsCard(
        modifier = Modifier.fillMaxWidth(),
        position = CardPosition.Middle,
        unit = GameUiSettings.hudPlace,
        items = HudPlace.entries,
        title = stringResource(R.string.hud_place),
        getItemText = { stringResource(it.nameRes) }
    )
    IntSliderSettingsCard(
        modifier = Modifier.fillMaxWidth(),
        position = CardPosition.Middle,
        unit = GameUiSettings.hudOpacity,
        title = stringResource(R.string.hud_opacity),
        valueRange = GameUiSettings.hudOpacity.floatRange,
        suffix = "%"
    )
}

@Composable
private fun HudItemsCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val readings by produceState<HudReadings?>(null) {
        val reader = HudReader(context)
        while (true) {
            value = withContext(Dispatchers.IO) { reader.read() }
            delay(1000)
        }
    }
    val chosen = GameUiSettings.hudItems.state

    SettingsCard(modifier = modifier, position = CardPosition.Middle) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(all = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TitleAndSummary(
                title = stringResource(R.string.hud_items),
                summary = stringResource(R.string.hud_items_summary)
            )
            HudBar(
                items = HudItem.entries.filter { it.name in chosen },
                readings = readings ?: HudReadings(),
                engine = "MobileGlues",
                fps = 60,
                frames = SampleFrames,
                opacity = GameUiSettings.hudOpacity.state / 100f
            )
            HudItem.entries.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { item ->
                        HudItemSwitch(
                            modifier = Modifier.weight(1f),
                            item = item,
                            checked = item.name in chosen,
                            hidden = readings?.hides(item) == true,
                            onChange = { on ->
                                GameUiSettings.hudItems.save(if (on) chosen + item.name else chosen - item.name)
                            }
                        )
                    }
                }
            }
        }
    }
}

/** Phones decide themselves what they let apps read */
private fun HudReadings.hides(item: HudItem) = when (item) {
    HudItem.GPU_USAGE -> gpuPercent == null
    HudItem.CPU_HEAT -> cpuCelsius == null
    else -> false
}

@Composable
private fun HudItemSwitch(
    item: HudItem,
    checked: Boolean,
    hidden: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .alpha(if (hidden) DisabledAlpha else 1f)
            .toggleable(value = checked && !hidden, enabled = !hidden, role = Role.Checkbox, onValueChange = onChange)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Checkbox(checked = checked && !hidden, enabled = !hidden, onCheckedChange = null)
        Column {
            Text(text = stringResource(item.nameRes), style = MaterialTheme.typography.bodyMedium)
            if (hidden) Text(text = stringResource(R.string.hud_hidden), style = MaterialTheme.typography.labelSmall)
        }
    }
}

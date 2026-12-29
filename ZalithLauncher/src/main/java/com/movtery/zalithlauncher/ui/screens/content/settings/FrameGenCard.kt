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

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.setting.GameSettings
import com.movtery.zalithlauncher.setting.enums.FrameGenFactor
import com.movtery.zalithlauncher.setting.enums.FrameGenMode
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.CardPosition
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.ListSettingsCard
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SettingsCardColumn

@get:StringRes
internal val FrameGenMode.summaryRes: Int
    get() = when (this) {
        FrameGenMode.OFF -> R.string.frame_gen_off_summary
        FrameGenMode.LIGHT -> R.string.frame_gen_light_summary
        FrameGenMode.SMOOTH -> R.string.frame_gen_smooth_summary
    }

/** Pictures between the frames of the game, drawn by the launcher (frame_gen.c) */
internal val FrameGenFactor.label: String
    @Composable get() = when (this) {
        FrameGenFactor.AUTO -> stringResource(R.string.settings_launcher_mirror_auto)
        FrameGenFactor.ONE_AND_A_HALF -> "1.5×"
        FrameGenFactor.DOUBLE -> "2×"
        FrameGenFactor.TRIPLE -> "3×"
    }

@get:StringRes
private val FrameGenFactor.summaryRes: Int
    get() = when (this) {
        FrameGenFactor.AUTO -> R.string.frame_gen_factor_auto_summary
        FrameGenFactor.ONE_AND_A_HALF -> R.string.frame_gen_factor_1_5_summary
        FrameGenFactor.DOUBLE -> R.string.frame_gen_factor_2_summary
        FrameGenFactor.TRIPLE -> R.string.frame_gen_factor_3_summary
    }

@Composable
internal fun FrameGenCard(modifier: Modifier = Modifier) {
    val on = GameSettings.frameGen.state != FrameGenMode.OFF
    SettingsCardColumn(modifier = modifier) {
        ListSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = if (on) CardPosition.Top else CardPosition.Single,
            unit = GameSettings.frameGen,
            items = FrameGenMode.entries,
            title = stringResource(R.string.frame_gen_title),
            summary = stringResource(R.string.frame_gen_summary),
            getItemText = { stringResource(it.nameRes) },
            getItemSummary = { Text(text = stringResource(it.summaryRes), style = MaterialTheme.typography.labelSmall) }
        )
        if (on) ListSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Bottom,
            unit = GameSettings.frameGenFactor,
            items = FrameGenFactor.entries,
            title = stringResource(R.string.frame_gen_factor_title),
            summary = stringResource(R.string.frame_gen_factor_summary),
            getItemText = { it.label },
            getItemSummary = { Text(text = stringResource(it.summaryRes), style = MaterialTheme.typography.labelSmall) }
        )
    }
}

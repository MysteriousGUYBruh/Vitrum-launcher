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

import android.os.PowerManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.booster.BoosterMode
import com.movtery.zalithlauncher.game.booster.DeviceStatus
import com.movtery.zalithlauncher.game.booster.FrameLimits
import com.movtery.zalithlauncher.game.booster.applyBoosterMode
import com.movtery.zalithlauncher.game.booster.canCloseOtherApps
import com.movtery.zalithlauncher.game.booster.LastGame
import com.movtery.zalithlauncher.game.booster.LastGameStore
import com.movtery.zalithlauncher.game.booster.cleanMemory
import com.movtery.zalithlauncher.game.booster.currentBoosterMode
import com.movtery.zalithlauncher.game.booster.readDeviceStatus
import com.movtery.zalithlauncher.setting.GameSettings
import com.movtery.zalithlauncher.setting.RendererSettings
import com.movtery.zalithlauncher.setting.enums.PerformanceProfile
import com.movtery.zalithlauncher.setting.enums.ResolutionRule
import com.movtery.zalithlauncher.setting.unit.floatRange
import com.movtery.zalithlauncher.ui.base.BaseScreen
import com.movtery.zalithlauncher.ui.components.AnimatedColumn
import com.movtery.zalithlauncher.ui.components.BackgroundCard
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.ui.components.TitleAndSummary
import com.movtery.zalithlauncher.ui.components.animated
import com.movtery.zalithlauncher.ui.components.verticalScrollWithBar
import com.movtery.zalithlauncher.ui.screens.NestedNavKey
import com.movtery.zalithlauncher.ui.screens.NormalNavKey
import com.movtery.zalithlauncher.ui.screens.TitledNavKey
import com.movtery.zalithlauncher.ui.screens.content.elements.MemoryPreview
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.CardPosition
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.IntSliderSettingsCard
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.ListSettingsCard
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SettingsCard
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SettingsCardColumn
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SwitchSettingsCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BoosterScreen(
    key: NestedNavKey.Settings,
    settingsScreenKey: TitledNavKey?,
    mainScreenKey: TitledNavKey?
) {
    val lastGame by produceState<LastGame?>(null) { value = withContext(Dispatchers.IO) { LastGameStore.read() } }
    BaseScreen(
        Triple(key, mainScreenKey, false),
        Triple(NormalNavKey.Settings.Booster, settingsScreenKey, false)
    ) { isVisible ->
        AnimatedColumn(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScrollWithBar(state = rememberScrollState())
                .padding(all = 12.dp),
            isVisible = isVisible
        ) {
            AnimatedItem { ctx ->
                ModeRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animated(ctx)
                )
            }

            AnimatedItem { ctx ->
                TurboCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animated(ctx)
                )
            }

            AnimatedItem { ctx ->
                FrameGenCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animated(ctx)
                )
            }

            AnimatedItem { ctx ->
                PerformanceModsCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animated(ctx)
                )
            }

            AnimatedItem { ctx ->
                SettingsCardColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animated(ctx)
                ) {
                    CleanMemoryCard(modifier = Modifier.fillMaxWidth())

                    SwitchSettingsCard(
                        modifier = Modifier.fillMaxWidth(),
                        position = CardPosition.Middle,
                        unit = GameSettings.cleanMemoryOnLaunch,
                        title = stringResource(R.string.booster_clean_on_launch),
                        summary = stringResource(R.string.booster_clean_on_launch_summary)
                    )

                    DeviceStatusCard(modifier = Modifier.fillMaxWidth())
                }
            }

            lastGame?.let { game ->
                AnimatedItem { ctx ->
                    LastGameCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animated(ctx),
                        game = game
                    )
                }
            }

            AnimatedItem { ctx ->
                Helpers(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animated(ctx)
                )
            }

            AnimatedItem { ctx ->
                ModeDetails(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animated(ctx)
                )
            }
        }
    }
}

@Composable
private fun ModeRow(modifier: Modifier = Modifier) {
    val selected = currentBoosterMode()
    val hasCustom = GameSettings.boosterCustom.state.isNotEmpty()

    Row(
        modifier = modifier.height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BoosterMode.entries.forEach { mode ->
            val isSelected = mode == selected
            val enabled = mode != BoosterMode.CUSTOM || isSelected || hasCustom

            BackgroundCard(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                shape = MaterialTheme.shapes.extraLarge,
                border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                enabled = enabled,
                onClick = { applyBoosterMode(mode) }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .padding(horizontal = 10.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        modifier = Modifier.size(28.dp),
                        painter = painterResource(mode.iconRes),
                        contentDescription = null,
                        tint = if (isSelected) MaterialTheme.colorScheme.primary else LocalContentColor.current
                    )
                    MarqueeText(
                        text = stringResource(mode.textRes),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        modifier = Modifier.alpha(0.75f),
                        text = stringResource(mode.summaryRes),
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun CleanMemoryCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cleaning by remember { mutableStateOf(false) }
    var freed by remember { mutableStateOf<Long?>(null) }

    SettingsCard(
        modifier = modifier,
        position = CardPosition.Top
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(all = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TitleAndSummary(
                    modifier = Modifier.weight(1f),
                    title = stringResource(R.string.booster_clean_title),
                    summary = when (val bytes = freed) {
                        null -> stringResource(
                            if (canCloseOtherApps) R.string.booster_clean_summary else R.string.booster_clean_summary_sdk34
                        )
                        else -> (bytes / 1024 / 1024).toInt().let { mb ->
                            if (mb > 0) stringResource(R.string.booster_clean_freed, mb)
                            else stringResource(R.string.booster_clean_nothing)
                        }
                    }
                )
                Button(
                    enabled = !cleaning,
                    onClick = {
                        cleaning = true
                        scope.launch {
                            freed = cleanMemory(context)
                            cleaning = false
                        }
                    }
                ) {
                    if (cleaning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(text = stringResource(R.string.booster_clean_button))
                    }
                }
            }
            MemoryPreview(
                modifier = Modifier.fillMaxWidth(),
                usedText = { used, total ->
                    stringResource(R.string.settings_game_java_memory_used_text, used.toInt(), total.toInt())
                }
            )
        }
    }
}

@Composable
private fun DeviceStatusCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val status by produceState<DeviceStatus?>(null) {
        while (true) {
            value = readDeviceStatus(context)
            delay(5000)
        }
    }

    SettingsCard(
        modifier = modifier,
        position = CardPosition.Bottom
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(all = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val unknown = "–"
            StatusItem(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.booster_status_battery),
                value = status?.batteryPercent?.let { "$it%" }?.let { text ->
                    if (status?.charging == true) stringResource(R.string.booster_status_charging, text) else text
                } ?: unknown
            )
            StatusItem(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.booster_status_temperature),
                value = status?.batteryCelsius?.let { "%.1f °C".format(it) } ?: unknown
            )
            StatusItem(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.booster_status_throttling),
                value = when (val thermal = status?.thermal) {
                    null -> unknown
                    PowerManager.THERMAL_STATUS_NONE -> stringResource(R.string.booster_throttling_none)
                    PowerManager.THERMAL_STATUS_LIGHT -> stringResource(R.string.booster_throttling_light)
                    else -> stringResource(
                        if (thermal == PowerManager.THERMAL_STATUS_MODERATE) R.string.booster_throttling_moderate
                        else R.string.booster_throttling_severe
                    )
                }
            )
        }
    }
}

/** How the latest game went, so that a change of the settings can be judged */
@Composable
private fun LastGameCard(game: LastGame, modifier: Modifier = Modifier) {
    SettingsCard(modifier = modifier, position = CardPosition.Single) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(all = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val minutes = (game.playedMs / 60_000).toInt()
            TitleAndSummary(
                title = stringResource(R.string.last_game_title),
                summary = stringResource(
                    R.string.last_game_summary,
                    game.version,
                    if (minutes < 60) stringResource(R.string.booster_forecast_minutes, minutes)
                    else stringResource(R.string.booster_forecast_hours, minutes / 60, minutes % 60)
                )
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(
                    R.string.booster_stats_average to "${game.averageFps} FPS",
                    R.string.booster_stats_low to "${game.lowFps} FPS",
                    R.string.last_game_battery to (game.batteryUsed?.let { "$it%" } ?: "–"),
                    R.string.last_game_hottest to (game.hottestCelsius?.let { "%.0f °C".format(it) } ?: "–")
                ).forEach { (label, value) ->
                    StatusItem(modifier = Modifier.weight(1f), label = stringResource(label), value = value)
                }
            }
        }
    }
}

@Composable
internal fun StatusItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        MarqueeText(
            modifier = Modifier.alpha(0.75f),
            text = label,
            style = MaterialTheme.typography.labelSmall
        )
        MarqueeText(
            text = value,
            style = MaterialTheme.typography.titleSmall
        )
    }
}

/** What the booster does by itself */
@Composable
private fun Helpers(modifier: Modifier = Modifier) {
    val switches = listOf(
        Triple(GameSettings.boosterLightGraphics, R.string.booster_light_graphics, R.string.booster_light_graphics_summary),
        Triple(GameSettings.boosterAutoResolution, R.string.booster_auto_resolution, R.string.booster_auto_resolution_summary),
        Triple(GameSettings.boosterCooling, R.string.booster_cooling, R.string.booster_cooling_summary),
        Triple(GameSettings.boosterHeatWarning, R.string.booster_heat_warning, R.string.booster_heat_warning_summary),
        Triple(GameSettings.boosterBattery, R.string.booster_battery_guard, R.string.booster_battery_guard_summary),
        Triple(GameSettings.boosterAutoClean, R.string.booster_auto_clean, R.string.booster_auto_clean_summary),
        Triple(GameSettings.boosterRest, R.string.booster_rest, R.string.booster_rest_summary)
    )
    SettingsCardColumn(modifier = modifier) {
        switches.forEachIndexed { index, (unit, title, summary) ->
            SwitchSettingsCard(
                modifier = Modifier.fillMaxWidth(),
                position = when (index) {
                    0 -> CardPosition.Top
                    switches.lastIndex -> CardPosition.Bottom
                    else -> CardPosition.Middle
                },
                unit = unit,
                title = stringResource(title),
                summary = stringResource(summary)
            )
        }
    }
}

@Composable
private fun ModeDetails(modifier: Modifier = Modifier) {
    SettingsCardColumn(modifier = modifier) {
        ListSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Top,
            items = FrameLimits,
            currentId = RendererSettings.frameLimit.state.toString(),
            defaultId = "0",
            title = stringResource(R.string.booster_frame_limit),
            summary = stringResource(R.string.booster_frame_limit_summary),
            getItemText = { frameLimitText(it) },
            getItemId = { it.toString() },
            onValueChange = { RendererSettings.frameLimit.save(it) }
        )

        IntSliderSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            unit = RendererSettings.resolutionRatio,
            title = stringResource(R.string.settings_renderer_resolution_scale_title),
            summary = stringResource(R.string.settings_renderer_resolution_scale_summary),
            valueRange = RendererSettings.resolutionRatio.floatRange,
            suffix = "%",
            fineTuningControl = true,
            enabled = RendererSettings.resolutionRule.state == ResolutionRule.PERCENTAGE
        )

        ListSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            unit = GameSettings.performanceProfile,
            items = PerformanceProfile.entries,
            title = stringResource(R.string.settings_perf_profile_title),
            summary = stringResource(R.string.settings_perf_profile_summary),
            getItemText = { stringResource(it.textRes) }
        )

        SwitchSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            unit = RendererSettings.requestMaxRefreshRate,
            title = stringResource(R.string.settings_renderer_max_refresh_rate_title),
            summary = stringResource(R.string.settings_renderer_max_refresh_rate_summary)
        )

        SwitchSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Bottom,
            unit = RendererSettings.sustainedPerformance,
            title = stringResource(R.string.settings_renderer_sustained_performance_title),
            summary = stringResource(R.string.settings_renderer_sustained_performance_summary)
        )
    }
}

@Composable
fun frameLimitText(limit: Int): String =
    if (limit == 0) stringResource(R.string.booster_frame_limit_off) else "$limit FPS"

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

package com.movtery.zalithlauncher.ui.screens.game.elements

import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.booster.BoosterGuard
import com.movtery.zalithlauncher.game.booster.BoosterMode
import com.movtery.zalithlauncher.game.booster.DeviceStatus
import com.movtery.zalithlauncher.game.booster.FrameHold
import com.movtery.zalithlauncher.game.booster.FrameLimits
import com.movtery.zalithlauncher.game.booster.FrameStats
import com.movtery.zalithlauncher.game.booster.applyBoosterMode
import com.movtery.zalithlauncher.game.booster.cleanMemory
import com.movtery.zalithlauncher.game.booster.currentBoosterMode
import com.movtery.zalithlauncher.game.booster.readDeviceStatus
import com.movtery.zalithlauncher.game.booster.readFrameStats
import com.movtery.zalithlauncher.setting.GameSettings
import com.movtery.zalithlauncher.setting.RendererSettings
import com.movtery.zalithlauncher.setting.enums.ResolutionRule
import com.movtery.zalithlauncher.setting.unit.floatRange
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.ui.components.MenuSliderLayout
import com.movtery.zalithlauncher.ui.components.MenuSwitchButton
import com.movtery.zalithlauncher.ui.components.lazyScrollWithBar
import com.movtery.zalithlauncher.ui.screens.content.elements.DisabledAlpha
import com.movtery.zalithlauncher.ui.screens.content.settings.StatusItem
import com.movtery.zalithlauncher.ui.theme.cardColor
import com.movtery.zalithlauncher.ui.theme.glass.LocalOnGlassOverlay
import com.movtery.zalithlauncher.ui.theme.glass.glassTileRim
import com.movtery.zalithlauncher.ui.theme.onCardColor
import com.movtery.zalithlauncher.utils.platform.getTotalMemory
import com.movtery.zalithlauncher.utils.platform.getUsedMemory
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val FPS_HISTORY = 15
private const val BYTES_PER_GB = 1024.0 * 1024.0 * 1024.0

/** Heading between groups of menu entries */
@Composable
fun MenuSection(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        modifier = modifier
            .padding(start = 6.dp, top = 6.dp)
            .alpha(0.8f),
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold
    )
}

/** Square-ish button for things that are done with one tap */
@Composable
fun MenuTile(
    @DrawableRes icon: Int,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    danger: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    Surface(
        modifier = modifier.then(if (selected) Modifier else Modifier.glassTileRim(shape)),
        shape = shape,
        color = cardColor(false),
        contentColor = if (danger) colors.error else onCardColor(),
        border = if (selected) BorderStroke(2.dp, colors.primary) else null,
        enabled = enabled,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .alpha(if (enabled) 1f else DisabledAlpha)
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
        ) {
            Icon(
                modifier = Modifier.size(22.dp),
                painter = painterResource(icon),
                contentDescription = null,
                tint = if (selected) colors.primary else LocalContentColor.current
            )
            MarqueeText(
                text = text,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
internal fun MenuTileRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

/** Frame rate, memory, battery and time, which a fullscreen game hides */
@Composable
internal fun GameStatusCard(
    fps: () -> Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentFps by rememberUpdatedState(fps)
    val frames by produceState(0) {
        while (true) {
            value = currentFps()
            delay(1000)
        }
    }
    val memory by produceState<Pair<Long, Long>?>(null) {
        while (true) {
            value = withContext(Dispatchers.Default) { getUsedMemory(context) to getTotalMemory(context) }
            delay(2000)
        }
    }
    val device by produceState<DeviceStatus?>(null) {
        while (true) {
            value = readDeviceStatus(context)
            delay(5000)
        }
    }
    val time by produceState("") {
        while (true) {
            //without AM and PM, the column is narrow
            value = DateFormat.format(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm", Date()).toString()
            delay(5000)
        }
    }

    val shape = MaterialTheme.shapes.large
    Surface(
        modifier = modifier.glassTileRim(shape),
        shape = shape,
        color = cardColor(false),
        contentColor = onCardColor()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatusItem(modifier = Modifier.weight(0.8f), label = "FPS", value = "$frames")
            StatusItem(
                modifier = Modifier.weight(1.3f),
                label = stringResource(R.string.game_menu_status_memory),
                value = memory?.let { (used, total) -> "%.1f/%.0f GB".format(used / BYTES_PER_GB, total / BYTES_PER_GB) } ?: "–"
            )
            StatusItem(
                modifier = Modifier.weight(1.1f),
                label = stringResource(R.string.booster_status_battery),
                value = listOfNotNull(
                    device?.batteryPercent?.let { "$it%" },
                    device?.batteryCelsius?.let { "%.0f°".format(it) }
                ).joinToString(" ").ifEmpty { "–" }
            )
            StatusItem(modifier = Modifier.weight(1f), label = stringResource(R.string.game_menu_status_time), value = time)
        }
    }
}

/** Booster tab of the game menu */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GameBoosterPage(
    fps: () -> Int,
    onRefreshWindowSize: () -> Unit,
    modifier: Modifier = Modifier
) {
    val color = cardColor(false)
    val contentColor = onCardColor()
    val listState = rememberLazyListState()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .lazyScrollWithBar(listState),
        state = listState,
        contentPadding = PaddingValues(all = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "chart") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LiveFpsChart(fps = fps)
                FrameStatsCard(color, contentColor)
            }
        }

        item(key = "modes") {
            val selected = currentBoosterMode()
            val hasCustom = GameSettings.boosterCustom.state.isNotEmpty()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BoosterMode.entries.chunked(2).forEach { row ->
                    MenuTileRow {
                        row.forEach { mode ->
                            MenuTile(
                                modifier = Modifier.weight(1f),
                                icon = mode.iconRes,
                                text = stringResource(mode.textRes),
                                selected = mode == selected,
                                enabled = mode != BoosterMode.CUSTOM || mode == selected || hasCustom,
                                onClick = {
                                    applyBoosterMode(mode)
                                    onRefreshWindowSize()
                                }
                            )
                        }
                    }
                }
            }
        }

        item(key = "limit") {
            val shape = MaterialTheme.shapes.large
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .glassTileRim(shape),
                shape = shape,
                color = color,
                contentColor = contentColor
            ) {
                Column(
                    modifier = Modifier.padding(all = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.booster_frame_limit),
                        style = MaterialTheme.typography.titleSmall
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        maxItemsInEachRow = 3
                    ) {
                        FrameLimits.forEach { limit ->
                            LimitChip(
                                modifier = Modifier.weight(1f),
                                text = if (limit == 0) stringResource(R.string.booster_frame_limit_none_short) else "$limit",
                                selected = RendererSettings.frameLimit.state == limit,
                                onClick = { RendererSettings.frameLimit.save(limit) }
                            )
                        }
                    }
                }
            }
        }

        item(key = "resolution") {
            MenuSliderLayout(
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(R.string.settings_renderer_resolution_scale_title),
                value = RendererSettings.resolutionRatio.state,
                valueRange = RendererSettings.resolutionRatio.floatRange,
                onValueChange = { RendererSettings.resolutionRatio.updateState(it) },
                onValueChangeFinished = {
                    RendererSettings.resolutionRatio.save(it)
                    onRefreshWindowSize()
                },
                suffix = "%",
                enabled = RendererSettings.resolutionRule.state == ResolutionRule.PERCENTAGE,
                color = color,
                contentColor = contentColor
            )
        }

        item(key = "clean") {
            CleanMemoryTile(color, contentColor)
        }

        item(key = "helpers") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    GameSettings.boosterCooling to R.string.booster_cooling,
                    GameSettings.boosterBattery to R.string.booster_battery_guard,
                    GameSettings.boosterAutoClean to R.string.booster_auto_clean,
                    GameSettings.boosterRest to R.string.booster_rest,
                    GameSettings.boosterLightGraphics to R.string.booster_light_graphics
                ).forEach { (unit, text) ->
                    MenuSwitchButton(
                        modifier = Modifier.fillMaxWidth(),
                        text = stringResource(text),
                        switch = unit.state,
                        onSwitch = { unit.save(it) },
                        color = color,
                        contentColor = contentColor
                    )
                }
            }
        }

        item(key = "note") {
            Text(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp)
                    .alpha(0.75f),
                text = stringResource(R.string.booster_next_start),
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

/** How smooth the game really is, and what holds it back */
@Composable
private fun FrameStatsCard(
    color: Color,
    contentColor: Color
) {
    val stats by produceState<FrameStats?>(null) {
        while (true) {
            value = withContext(Dispatchers.Default) { readFrameStats() }
            delay(1000)
        }
    }
    val limit by BoosterGuard.limit.collectAsStateWithLifecycle()
    val shape = MaterialTheme.shapes.large
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .glassTileRim(shape),
        shape = shape,
        color = color,
        contentColor = contentColor
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusItem(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.booster_stats_average),
                    value = stats?.let { "${it.average} FPS" } ?: "–"
                )
                StatusItem(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.booster_stats_low),
                    value = stats?.let { "${it.low} FPS" } ?: "–"
                )
                StatusItem(
                    modifier = Modifier.weight(1f),
                    label = stringResource(R.string.booster_stats_slowest),
                    value = stats?.let { "${it.slowestMs} ms" } ?: "–"
                )
            }
            if (limit.hold != FrameHold.NONE) {
                Text(
                    text = stringResource(
                        if (limit.hold == FrameHold.HEAT) R.string.booster_hold_heat else R.string.booster_hold_battery,
                        limit.fps
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
internal fun LimitChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = when {
            selected -> colors.primary
            LocalOnGlassOverlay.current -> Color.White.copy(alpha = 0.10f)
            else -> colors.surfaceContainerHighest
        },
        contentColor = if (selected) colors.onPrimary else LocalContentColor.current,
        selected = selected,
        onClick = onClick
    ) {
        Text(
            modifier = Modifier.padding(vertical = 7.dp),
            text = text,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@Composable
private fun LiveFpsChart(fps: () -> Int) {
    val currentFps by rememberUpdatedState(fps)
    val history by produceState(emptyList<Int>()) {
        while (true) {
            value = (value + currentFps()).takeLast(FPS_HISTORY)
            delay(1000)
        }
    }
    FpsChart(
        modifier = Modifier.fillMaxWidth(),
        history = history,
        fpsMax = history.maxOrNull() ?: 0,
        fpsMin = history.minOrNull() ?: 0
    )
}

@Composable
private fun CleanMemoryTile(
    color: Color,
    contentColor: Color
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cleaning by remember { mutableStateOf(false) }
    var freed by remember { mutableStateOf<Long?>(null) }
    val shape = MaterialTheme.shapes.large

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .glassTileRim(shape),
        shape = shape,
        color = color,
        contentColor = contentColor
    ) {
        Row(
            modifier = Modifier.padding(all = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.booster_clean_title),
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    modifier = Modifier.alpha(0.75f),
                    text = when (val mb = freed?.let { (it / 1024 / 1024).toInt() }) {
                        null -> stringResource(R.string.booster_clean_summary_game)
                        0 -> stringResource(R.string.booster_clean_nothing)
                        else -> stringResource(R.string.booster_clean_freed, mb)
                    },
                    style = MaterialTheme.typography.labelSmall
                )
            }
            Button(
                enabled = !cleaning,
                contentPadding = PaddingValues(horizontal = 14.dp),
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
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(text = stringResource(R.string.booster_clean_button))
                }
            }
        }
    }
}

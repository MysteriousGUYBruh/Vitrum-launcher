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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.movtery.zalithlauncher.bridge.ZLBridge
import com.movtery.zalithlauncher.game.booster.HudReader
import com.movtery.zalithlauncher.game.booster.HudReadings
import com.movtery.zalithlauncher.setting.GameUiSettings
import com.movtery.zalithlauncher.setting.enums.HudItem
import com.movtery.zalithlauncher.setting.enums.HudPlace
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.lwjgl.glfw.CallbackBridge

private const val GRAPH_FRAMES = 60

/** What the graph reaches up to. Slower frames are cut off */
private const val GRAPH_MS = 50f

private const val GB = 1024f * 1024f * 1024f

/** What the bar says about [item], null if the phone does not tell. The graph has no words */
internal fun hudText(item: HudItem, readings: HudReadings, engine: String?, fps: Int): Pair<String?, String>? = when (item) {
    HudItem.GPU_MODEL -> readings.gpuModel?.let { null to it }
    HudItem.ENGINE -> engine?.let { null to it }
    HudItem.CPU_USAGE -> readings.cpuPercent?.let { "CPU" to "$it%" }
    HudItem.GPU_USAGE -> readings.gpuPercent?.let { "GPU" to "$it%" }
    HudItem.POWER -> readings.watts?.let { "PWR" to "%.1f W".format(it) }
    HudItem.FRAME_RATE -> "FPS" to if (readings.shownFps > fps) "$fps → ${readings.shownFps}" else "$fps"
    HudItem.FRAME_GRAPH -> null
    HudItem.MEMORY -> "RAM" to "%.1f/%.1f GB".format(readings.usedMemory / GB, readings.totalMemory / GB)
    HudItem.CPU_HEAT -> readings.cpuCelsius?.let { "CPU" to "$it°C" }
    HudItem.BATTERY -> readings.battery?.batteryPercent?.let { percent ->
        "BAT" to listOfNotNull("$percent%", readings.battery.batteryCelsius?.let { "${it.roundToInt()}°C" }).joinToString(" ")
    }
}

/** The bar of the running game. It lets every touch through to what is below */
@Composable
internal fun GameHud(engine: String?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val items = GameUiSettings.hudItems.state
    val readings by produceState(HudReadings()) {
        val reader = HudReader(context)
        while (true) {
            value = withContext(Dispatchers.IO) { reader.read() }
            delay(1000)
        }
    }
    val fps by produceState(0) {
        while (true) {
            value = CallbackBridge.getCurrentFps()
            delay(500)
        }
    }
    val graph = HudItem.FRAME_GRAPH.name in items
    val frames by produceState(intArrayOf(), graph) {
        while (graph) {
            val times = IntArray(GRAPH_FRAMES)
            value = times.copyOf(ZLBridge.getFrameTimes(times))
            delay(250)
        }
    }
    HudBar(
        modifier = modifier,
        items = HudItem.entries.filter { it.name in items },
        readings = readings,
        engine = engine,
        fps = fps,
        frames = frames,
        opacity = GameUiSettings.hudOpacity.state / 100f
    )
}

/** At the top, on half of the width, since the buttons of most layouts are in the corners. Below the menu button if that is up there */
@Composable
internal fun BoxScope.hudPlace(place: HudPlace, menuButton: Offset?): Modifier {
    val covered = menuButton != null && menuButton.y < with(LocalDensity.current) { MenuButtonHeight.toPx() }
    val (box, side) = when (place) {
        HudPlace.LEFT -> Alignment.TopStart to Alignment.Start
        HudPlace.CENTER -> Alignment.TopCenter to Alignment.CenterHorizontally
        HudPlace.RIGHT -> Alignment.TopEnd to Alignment.End
    }
    return Modifier
        .align(box)
        .padding(horizontal = 8.dp, vertical = 4.dp)
        .padding(top = if (covered) MenuButtonHeight else 0.dp)
        .fillMaxWidth(0.5f)
        .wrapContentWidth(side)
}

private val MenuButtonHeight = 36.dp

/** @param frames times of the latest frames in microseconds, the newest one first */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HudBar(
    items: List<HudItem>,
    readings: HudReadings,
    engine: String?,
    fps: Int,
    frames: IntArray,
    opacity: Float,
    modifier: Modifier = Modifier
) {
    //figures of the same width, so that the bar does not twitch with every new value
    val style = TextStyle(fontSize = 10.sp, lineHeight = 13.sp, fontFeatureSettings = "tnum", fontWeight = FontWeight.Medium)
    val accent = MaterialTheme.colorScheme.inversePrimary.takeIf { MaterialTheme.colorScheme.primary.luminance() < 0.4f }
        ?: MaterialTheme.colorScheme.primary
    val shown = items.filter { it == HudItem.FRAME_GRAPH || hudText(it, readings, engine, fps) != null }
    if (shown.isEmpty()) return
    FlowRow(
        modifier = modifier
            .background(Color.Black.copy(alpha = opacity), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        shown.forEach { item ->
            if (item == HudItem.FRAME_GRAPH) {
                FrameGraph(frames, accent)
            } else {
                val (label, value) = hudText(item, readings, engine, fps) ?: return@forEach
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    if (label != null) Text(text = label, style = style, color = accent)
                    Text(text = value, style = style, color = Color.White, maxLines = 1)
                }
            }
        }
    }
}

/** One bar for each frame, the higher the longer it took. What took far longer than usual is marked */
@Composable
private fun FrameGraph(frames: IntArray, color: Color) {
    val usual = frames.average() / 1000
    Canvas(Modifier.size(width = 72.dp, height = 12.dp)) {
        val step = size.width / GRAPH_FRAMES
        frames.forEachIndexed { index, time ->
            val ms = time / 1000f
            val height = (ms / GRAPH_MS).coerceIn(0.06f, 1f) * size.height
            val x = size.width - (index + 0.5f) * step
            drawLine(
                color = if (ms > usual * 1.8 && ms > 20) Color(0xFFFF7043) else color,
                start = Offset(x, size.height),
                end = Offset(x, size.height - height),
                strokeWidth = step * 0.75f
            )
        }
    }
}

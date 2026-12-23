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

package com.movtery.zalithlauncher.ui.theme.glass

import android.app.Activity
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.FrameMetrics
import android.view.Window
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import com.movtery.zalithlauncher.setting.LauncherSettings
import com.movtery.zalithlauncher.setting.enums.GlassMode
import com.movtery.zalithlauncher.setting.enums.UiStyle
import com.movtery.zalithlauncher.utils.logging.Logger

/** The look that is really drawn: the chosen one, unless this device cannot keep up with it */
@Composable
fun effectiveGlassMode(): GlassMode =
    LauncherSettings.glassMode.state.reduced(LauncherSettings.glassAutoLite.state)

fun currentGlassMode(): GlassMode =
    LauncherSettings.glassMode.getValue().reduced(LauncherSettings.glassAutoLite.getValue())

private fun GlassMode.reduced(auto: Boolean): GlassMode =
    if (auto && this == GlassMode.FULL) GlassMode.LITE else this

/** Tells single hiccups from a graphics chip that is busy with every frame */
internal class FrameBudget(
    private val window: Int = 90,
    private val windowsInARow: Int = 2
) {
    private var frames = 0
    private var heavy = 0
    private var bad = 0

    /** @return whether most frames of the last windows left too little headroom */
    fun add(gpuNanos: Long, intervalNanos: Long): Boolean {
        if (gpuNanos <= 0 || intervalNanos <= 0) return false
        frames++
        if (gpuNanos > intervalNanos * 3 / 4) heavy++
        if (frames < window) return false
        bad = if (heavy * 2 >= frames) bad + 1 else 0
        frames = 0
        heavy = 0
        return bad >= windowsInARow
    }
}

/** Steps down to the lite look for good once the full one overloads the graphics chip */
@RequiresApi(Build.VERSION_CODES.S)
private class GlassGovernor(private val activity: Activity) : Window.OnFrameMetricsAvailableListener {
    private val budget = FrameBudget()

    override fun onFrameMetricsAvailable(window: Window, metrics: FrameMetrics, dropped: Int) {
        if (
            LauncherSettings.uiStyle.getValue() != UiStyle.GLASS || currentGlassMode() != GlassMode.FULL ||
            metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 1L
        ) return
        val refreshRate = activity.display?.refreshRate?.takeIf { it > 1f } ?: return
        if (budget.add(metrics.getMetric(FrameMetrics.GPU_DURATION), (1e9 / refreshRate).toLong())) {
            Logger.info("GlassGovernor", "The full glass look overloads the GPU, switching to lite")
            LauncherSettings.glassAutoLite.save(true)
        }
    }
}

/** Watches how long the GPU needs for the frames of this activity. Needs Android 12, like the full look needs 13 */
fun Activity.watchGlassPerformance() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    window.addOnFrameMetricsAvailableListener(GlassGovernor(this), Handler(Looper.getMainLooper()))
}

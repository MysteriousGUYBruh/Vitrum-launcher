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

package com.movtery.zalithlauncher.game.booster

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Process
import android.os.SystemClock
import com.movtery.zalithlauncher.bridge.ZLBridge
import com.movtery.zalithlauncher.utils.graphicsChipName
import com.movtery.zalithlauncher.utils.platform.getTotalMemory
import com.movtery.zalithlauncher.utils.platform.getUsedMemory
import java.io.File
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

/** Null wherever the phone does not tell */
data class HudReadings(
    val gpuModel: String? = null,
    val cpuPercent: Int? = null,
    val gpuPercent: Int? = null,
    val watts: Float? = null,
    val usedMemory: Long = 0,
    val totalMemory: Long = 0,
    val cpuCelsius: Int? = null,
    val battery: DeviceStatus? = null,
    /** Pictures a second including generated ones, 0 without frame generation */
    val shownFps: Int = 0
)

/** How busy the graphics chip is. Every maker has its own place for it, and many phones keep it from apps */
private val GpuUsageFiles = listOf(
    "/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage",
    "/sys/class/kgsl/kgsl-3d0/gpubusy",
    "/sys/kernel/gpu/gpu_busy",
    "/sys/kernel/ged/hal/gpu_utilization",
    "/sys/class/misc/mali0/device/utilization",
    "/sys/class/devfreq/gpufreq/mali_ondemand/utilisation"
)

/** "37 %", "37 0 63", or "busy total" in cycles */
internal fun parseGpuUsage(file: String, text: String): Int? {
    val numbers = Regex("\\d+").findAll(text).mapNotNull { it.value.toLongOrNull() }.toList()
    val percent = if (file.endsWith("/gpubusy")) {
        val (busy, total) = numbers.takeIf { it.size >= 2 } ?: return null
        if (total == 0L) 0L else busy * 100 / total
    } else numbers.firstOrNull()
    return percent?.takeIf { it in 0..100 }?.toInt()
}

/** Thousandths of a degree on most phones, degrees on others */
internal fun parseCelsius(text: String): Int? =
    text.trim().toIntOrNull()?.let { if (it.absoluteValue >= 1000) it / 1000 else it }?.takeIf { it in 10..130 }

/** Android asks for microamperes, but some phones answer in milliamperes. Those that charge say nothing about the game */
internal fun wattsOf(current: Int, millivolts: Int, charging: Boolean): Float? {
    if (charging || current == 0 || current == Int.MIN_VALUE || millivolts <= 0) return null
    val amperes = current.toDouble().absoluteValue / if (current.absoluteValue < 20_000) 1_000 else 1_000_000
    return (amperes * millivolts / 1_000).toFloat().takeIf { it < 40 }
}

private fun readOrNull(file: File): String? = runCatching { file.readText() }.getOrNull()

/** To be used by one thread that is not the main thread */
class HudReader(context: Context) {
    private val app = context.applicationContext
    private val batteryManager = app.getSystemService(BatteryManager::class.java)
    private val gpuModel by lazy { graphicsChipName() }

    private val gpuUsageFile by lazy {
        GpuUsageFiles.firstOrNull { path -> readOrNull(File(path))?.let { parseGpuUsage(path, it) } != null }
    }
    private val cpuHeatFiles by lazy {
        File("/sys/class/thermal").listFiles { file -> file.name.startsWith("thermal_zone") }.orEmpty()
            .filter { zone -> readOrNull(File(zone, "type"))?.contains("cpu", ignoreCase = true) == true }
            .map { File(it, "temp") }
            .filter { file -> readOrNull(file)?.let(::parseCelsius) != null }
    }

    private var lastTime = 0L
    private var lastCpu = 0L
    private var lastShown = 0

    fun read(): HudReadings {
        val now = SystemClock.elapsedRealtime()
        val cpu = Process.getElapsedCpuTime()
        val shown = runCatching { ZLBridge.getShownFrames() }.getOrDefault(0)
        val passed = (now - lastTime).takeIf { lastTime > 0 && it > 0 }
        val battery = readDeviceStatus(app)
        val none: BroadcastReceiver? = null
        val millivolts = app.registerReceiver(none, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        return HudReadings(
            gpuModel = gpuModel,
            //of this process, which is the game. The rest of the phone is no longer any business of apps
            cpuPercent = passed?.let { ((cpu - lastCpu) * 100 / it / Runtime.getRuntime().availableProcessors()).toInt().coerceIn(0, 100) },
            gpuPercent = gpuUsageFile?.let { path -> readOrNull(File(path))?.let { parseGpuUsage(path, it) } },
            watts = wattsOf(batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0, millivolts, battery.charging),
            usedMemory = getUsedMemory(app),
            totalMemory = getTotalMemory(app),
            cpuCelsius = cpuHeatFiles.mapNotNull { file -> readOrNull(file)?.let(::parseCelsius) }.maxOrNull(),
            battery = battery,
            shownFps = passed?.let { ((shown - lastShown) * 1000f / it).roundToInt() } ?: 0
        ).also {
            lastTime = now
            lastCpu = cpu
            lastShown = shown
        }
    }
}

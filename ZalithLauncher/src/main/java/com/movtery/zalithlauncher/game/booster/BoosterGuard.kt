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

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import com.movtery.zalithlauncher.bridge.ZLBridge
import com.movtery.zalithlauncher.setting.GameSettings
import com.movtery.zalithlauncher.setting.RendererSettings
import com.movtery.zalithlauncher.setting.enums.FrameGenMode
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val TAG = "BoosterGuard"

private const val CHECK_MS = 5_000L

/** So long has the phone to be cooler before the game gets its frames back, else they would go up and down */
private const val COOL_MS = 30_000L
private const val CLEAN_PAUSE_MS = 5 * 60_000L

private const val WARN_MINUTES = 3
private const val WARN_PAUSE_MS = 20 * 60_000L

/** Enough for the game to go on, and for an old one to keep its 20 ticks a second */
private const val AWAY_FPS = 10

data class DeviceStatus(
    val batteryPercent: Int?,
    val charging: Boolean,
    val batteryCelsius: Float?,
    /** PowerManager.THERMAL_STATUS_*, null before Android 10 */
    val thermal: Int?
)

fun readDeviceStatus(context: Context): DeviceStatus {
    val none: BroadcastReceiver? = null
    val battery = context.registerReceiver(none, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    val temperature = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
    return DeviceStatus(
        batteryPercent = if (level >= 0 && scale > 0) level * 100 / scale else null,
        charging = (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0,
        batteryCelsius = temperature.takeIf { it > 0 }?.let { it / 10f },
        thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.getSystemService(PowerManager::class.java)?.currentThermalStatus
        } else null
    )
}

/** Why a game draws fewer frames than it was allowed to */
enum class FrameHold { NONE, HEAT, BATTERY, FRAME_GEN }

/** @param fps the limit in force, 0 for none */
data class FrameLimit(val fps: Int = 0, val hold: FrameHold = FrameHold.NONE)

/** 0 while everything is fine, 1 for hot, 2 for very hot */
internal fun heatLevel(status: DeviceStatus): Int {
    val celsius = status.batteryCelsius ?: 0f
    val thermal = status.thermal ?: 0
    return when {
        thermal >= PowerManager.THERMAL_STATUS_SEVERE || celsius >= 47f -> 2
        thermal >= PowerManager.THERMAL_STATUS_MODERATE || celsius >= 44f -> 1
        else -> 0
    }
}

/** Goes up at once and down one step at a time */
internal class HeatSteps {
    var level = 0
        private set
    private var coolerSince = -1L

    fun next(heat: Int, now: Long): Int {
        when {
            heat >= level -> {
                level = heat
                coolerSince = -1L
            }
            coolerSince < 0 -> coolerSince = now
            now - coolerSince >= COOL_MS -> {
                level--
                coolerSince = now
            }
        }
        return level
    }
}

private val HeatLimits = listOf(0, 45, 30)

internal fun batteryLimit(status: DeviceStatus): Int {
    val percent = status.batteryPercent ?: return 0
    return when {
        status.charging || percent > 20 -> 0
        percent > 10 -> 45
        else -> 30
    }
}

private fun chargeLeft(context: Context): Long? =
    context.getSystemService(BatteryManager::class.java)
        ?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        ?.takeIf { it > 0 }

/** Android refuses to answer if it is asked too often, and some phones never do */
private fun thermalHeadroom(context: Context): Float? =
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) null
    else runCatching { context.getSystemService(PowerManager::class.java)?.getThermalHeadroom(60) }.getOrNull()

/** The lowest limit wins */
internal fun combineLimits(chosen: Int, heat: Int, battery: Int, frameGen: Int = 0): FrameLimit =
    listOf(FrameLimit(chosen), FrameLimit(heat, FrameHold.HEAT), FrameLimit(battery, FrameHold.BATTERY), FrameLimit(frameGen, FrameHold.FRAME_GEN))
        .filter { it.fps > 0 }
        .minByOrNull { it.fps } ?: FrameLimit()

internal fun isMemoryShort(available: Long, threshold: Long, total: Long, low: Boolean): Boolean =
    low || available < threshold * 3 / 2 || available < total / 14

/**
 * Looks after a running game: decides how many frames it may draw and frees memory before the system
 * has to. Lives as long as the game's process.
 */
object BoosterGuard {
    private val _limit = MutableStateFlow(FrameLimit())
    val limit = _limit.asStateFlow()

    private val steps = HeatSteps()
    private var heat = 0
    private var battery = 0
    private var away = false
    private var running = false

    /** The speed test wants to know what is possible */
    private var testing = false

    private val _forecast = MutableStateFlow(Forecast())
    val forecast = _forecast.asStateFlow()

    private val _warnings = MutableSharedFlow<Int>(extraBufferCapacity = 1)

    /** Minutes until the phone gets so hot that it slows down, said once in a while */
    val warnings = _warnings.asSharedFlow()
    private var warnedAt = -1L

    private val batteryTrend = BatteryTrend()
    private val heatTrend = HeatTrend()

    /** @param gameName of the running game, null as long as there is none */
    fun start(context: Context, scope: CoroutineScope, gameName: () -> String?) {
        if (running) return
        running = true
        val app = context.applicationContext
        scope.launch(Dispatchers.Default) {
            var cleaned = SystemClock.elapsedRealtime()
            var diary: GameDiary? = null
            var noted = cleaned
            while (isActive) {
                runCatching {
                    val status = readDeviceStatus(app)
                    val level = steps.next(heatLevel(status), SystemClock.elapsedRealtime())
                    synchronized(this@BoosterGuard) {
                        heat = HeatLimits[level]
                        battery = batteryLimit(status)
                    }
                    apply()
                    foresee(app, status)
                    if (diary == null) diary = gameName()?.let(::GameDiary)
                    val now = SystemClock.elapsedRealtime()
                    diary?.note(now - noted, if (away || !isInWorld()) null else readFrameStats(), status)?.let(LastGameStore::write)
                    noted = now
                    if (GameSettings.boosterAutoClean.getValue() &&
                        SystemClock.elapsedRealtime() - cleaned > CLEAN_PAUSE_MS && isMemoryShort(app)
                    ) {
                        cleaned = SystemClock.elapsedRealtime()
                        Logger.info(TAG, "Memory is running out")
                        cleanMemory(app)
                    }
                }.onFailure { Logger.warning(TAG, "Check failed", it) }
                delay(CHECK_MS)
            }
        }
    }

    private fun foresee(context: Context, status: DeviceStatus) {
        val now = SystemClock.elapsedRealtime()
        val hot = combineHeat(heatTrend.next(now, status.batteryCelsius), thermalHeadroom(context))
        _forecast.value = Forecast(
            charging = status.charging,
            batteryMinutes = batteryTrend.next(now, status.batteryPercent, chargeLeft(context), status.charging),
            hotInMinutes = hot
        )
        if (GameSettings.boosterHeatWarning.getValue() && !away && hot != null && hot <= WARN_MINUTES &&
            (warnedAt < 0 || now - warnedAt > WARN_PAUSE_MS)
        ) {
            warnedAt = now
            _warnings.tryEmit(hot)
        }
    }

    private fun isMemoryShort(context: Context): Boolean {
        val info = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(info) ?: return false
        return isMemoryShort(info.availMem, info.threshold, info.totalMem, info.lowMemory)
    }

    /** @param away nobody sees the game, another app or the screen lock is in front of it */
    fun setAway(away: Boolean) {
        synchronized(this) { this.away = away }
        apply()
    }

    fun setTesting(testing: Boolean) {
        synchronized(this) { this.testing = testing }
        apply()
    }

    /** To be called whenever one of the settings has changed */
    @Synchronized
    fun apply() {
        val factor = GameSettings.frameGenFactor.getValue()
        val limit = combineLimits(
            chosen = RendererSettings.frameLimit.getValue(),
            heat = if (GameSettings.boosterCooling.getValue()) heat else 0,
            battery = if (GameSettings.boosterBattery.getValue()) battery else 0,
            //frame_limit.c sees to that itself, here it only has to be known
            frameGen = factor.drawn(ZLBridge.getFrameGenRate().coerceAtLeast(0))
        )
        if (limit != _limit.value) Logger.info(TAG, "Frame limit: $limit")
        _limit.value = limit
        val rests = away && GameSettings.boosterRest.getValue()
        ZLBridge.setFrameGen(if (rests || testing) FrameGenMode.OFF.ordinal else GameSettings.frameGen.getValue().ordinal, factor.percent)
        ZLBridge.setFrameLimit(if (rests) AWAY_FPS else if (testing) 0 else limit.fps)
    }
}

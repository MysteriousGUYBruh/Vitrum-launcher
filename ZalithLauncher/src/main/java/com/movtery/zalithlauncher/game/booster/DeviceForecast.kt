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

/** Warm enough for most phones to slow down */
internal const val HOT_CELSIUS = 44f

private const val HEAT_WINDOW_MS = 6 * 60_000L
private const val LEAST_HEAT_MS = 2 * 60_000L
private const val LEAST_BATTERY_MS = 3 * 60_000L

/** Nobody can say what a phone will be doing in an hour */
private const val FURTHEST_HEAT_MINUTES = 30

/**
 * @param batteryMinutes how long the battery lasts if everything stays as it is, null if that is not known yet
 * @param hotInMinutes 0 if it is hot already, null if it does not look like it
 */
data class Forecast(
    val charging: Boolean = false,
    val batteryMinutes: Int? = null,
    val hotInMinutes: Int? = null
)

/** How fast the battery gets empty. Every phone reports the current of its battery differently, so only what is left counts */
internal class BatteryTrend {
    private var startedAt = -1L
    private var startedWith = 0.0
    private var startedPercent = 0

    /**
     * @param charge what is left in the battery in any unit, null if the phone does not tell
     * @return minutes until it is empty
     */
    fun next(now: Long, percent: Int?, charge: Long?, charging: Boolean): Int? {
        if (charging || percent == null) {
            startedAt = -1L
            return null
        }
        val exact = charge != null && charge > 0
        val left = if (exact) charge.toDouble() else percent.toDouble()
        if (startedAt < 0 || left > startedWith) {
            startedAt = now
            startedWith = left
            startedPercent = percent
            return null
        }
        val used = startedWith - left
        val time = now - startedAt
        //a percent can be nearly over or have just begun
        if (time < LEAST_BATTERY_MS || used <= 0 || !exact && startedPercent - percent < 2) return null
        return (left / used * time / 60_000).toInt().coerceAtMost(24 * 60)
    }
}

/** Draws a line through the temperatures of the last minutes */
internal class HeatTrend {
    private val samples = ArrayDeque<Pair<Long, Float>>()

    /** @return minutes until the phone is hot, 0 if it is, null if it does not get there soon */
    fun next(now: Long, celsius: Float?): Int? {
        if (celsius == null) return null
        samples.addLast(now to celsius)
        while (now - samples.first().first > HEAT_WINDOW_MS) samples.removeFirst()
        if (celsius >= HOT_CELSIUS) return 0
        if (now - samples.first().first < LEAST_HEAT_MS) return null
        val meanTime = samples.map { it.first - now }.average()
        val meanHeat = samples.map { it.second }.average()
        var above = 0.0
        var below = 0.0
        samples.forEach { (time, heat) ->
            val distance = time - now - meanTime
            above += distance * (heat - meanHeat)
            below += distance * distance
        }
        val perMinute = if (below == 0.0) 0.0 else above / below * 60_000
        if (perMinute < 0.05) return null
        return ((HOT_CELSIUS - celsius) / perMinute).toInt().coerceAtLeast(1).takeIf { it <= FURTHEST_HEAT_MINUTES }
    }
}

/**
 * What Android itself expects
 * @param headroom 1 is where it starts to slow the phone down a lot, see PowerManager.getThermalHeadroom
 */
internal fun combineHeat(trend: Int?, headroom: Float?): Int? {
    val android = when {
        headroom == null || headroom.isNaN() -> null
        headroom >= 1f -> 0
        headroom >= 0.95f -> 1
        else -> null
    }
    return listOfNotNull(trend, android).minOrNull()
}

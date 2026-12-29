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

import com.movtery.zalithlauncher.path.GLOBAL_JSON
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.File
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

private const val TAG = "LastGame"

/** Shorter than that is only a start that went wrong, or a look at the menu */
private const val WORTH_MS = 60_000L

/** How the latest game went, for the booster page */
@Serializable
data class LastGame(
    val version: String,
    val playedMs: Long,
    val averageFps: Int,
    /** Frame rate that the slowest hundredth of the frames has reached, in the middle of all measurements */
    val lowFps: Int,
    /** Percent of the battery, null if it was charging in between */
    val batteryUsed: Int?,
    val hottestCelsius: Float?
)

/** Collects while the player is in a world. The process of a game ends without a word, so every look can be the last one */
internal class GameDiary(private val version: String) {
    private var played = 0L
    private var frames = 0.0
    private val lows = mutableListOf<Int>()
    private var firstBattery: Int? = null
    private var charged = false
    private var hottest: Float? = null

    /** @param passed time since the last look, in which the game ran like [stats] say */
    fun note(passed: Long, stats: FrameStats?, status: DeviceStatus): LastGame? {
        charged = charged || status.charging
        if (firstBattery == null) firstBattery = status.batteryPercent
        status.batteryCelsius?.let { hottest = maxOf(hottest ?: it, it) }
        if (stats != null) {
            played += passed
            frames += stats.average * passed / 1000.0
            lows += stats.low
        }
        if (played < WORTH_MS) return null
        val first = firstBattery
        val now = status.batteryPercent
        return LastGame(
            version = version,
            playedMs = played,
            averageFps = (frames * 1000 / played).roundToInt(),
            lowFps = lows.sorted()[lows.size / 2],
            batteryUsed = if (charged || first == null || now == null) null else (first - now).coerceAtLeast(0),
            hottestCelsius = hottest
        )
    }
}

/** Written by the game and read by the launcher, which run in processes of their own */
object LastGameStore {
    private val file get() = File(PathManager.DIR_FILES_PRIVATE, "last_game.json")

    fun read(): LastGame? = runCatching {
        file.takeIf { it.isFile }?.let { GLOBAL_JSON.decodeFromString<LastGame>(it.readText()) }
    }.onFailure { Logger.warning(TAG, "Failed to read it", it) }.getOrNull()

    fun write(game: LastGame) {
        runCatching {
            val part = File(file.path + ".part")
            part.writeText(GLOBAL_JSON.encodeToString(game))
            check(part.renameTo(file))
        }.onFailure { Logger.warning(TAG, "Failed to store it", it) }
    }
}

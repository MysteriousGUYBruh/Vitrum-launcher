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

import com.movtery.zalithlauncher.bridge.ZLBridge
import kotlin.math.roundToInt

/** Less says nothing about how smooth a game is */
private const val ENOUGH_FRAMES = 100

/**
 * The frame rate alone hides stutter: a second with 59 quick frames and one slow one still counts 60.
 * @param low average frame rate of the slowest hundredth of all frames, known as "1% low"
 */
data class FrameStats(
    val average: Int,
    val low: Int,
    val slowestMs: Int
)

/** @param times of the latest frames in microseconds */
internal fun frameStats(times: IntArray, count: Int, least: Int = ENOUGH_FRAMES): FrameStats? {
    if (count < least) return null
    val sorted = times.copyOf(count).apply { sort() }
    fun rate(from: Int): Int {
        var sum = 0L
        for (index in from until count) sum += sorted[index]
        return if (sum <= 0) 0 else ((count - from) * 1_000_000.0 / sum).roundToInt()
    }
    return FrameStats(
        average = rate(0),
        low = rate(count - (count / 100).coerceAtLeast(1)),
        slowestMs = (sorted.last() / 1000.0).roundToInt()
    )
}

/** Of the running game, null before it has drawn enough */
fun readFrameStats(): FrameStats? = runCatching {
    val times = IntArray(1024)
    frameStats(times, ZLBridge.getFrameTimes(times))
}.getOrNull()

/** A thread that is this busy has no time left to wait for anybody */
private const val BUSY_PERCENT = 80

enum class Bottleneck {
    /** As many frames as are allowed, or as the player can see */
    NONE,

    /** The thread that draws cannot keep up: chunks, entities and draw calls */
    PROCESSOR,

    /** That thread waits, so the pixels take the time */
    GRAPHICS
}

/**
 * What a frame waits for
 * @param load percent of the frame that the drawing thread computes itself, negative if unknown
 */
internal fun bottleneck(load: Int, average: Int, target: Int): Bottleneck? = when {
    load < 0 || average <= 0 -> null
    average >= target * 0.93f -> Bottleneck.NONE
    load >= BUSY_PERCENT -> Bottleneck.PROCESSOR
    else -> Bottleneck.GRAPHICS
}

/** Fewer pixels would not bring a single frame */
internal fun isProcessorBusy(load: Int): Boolean = load >= BUSY_PERCENT

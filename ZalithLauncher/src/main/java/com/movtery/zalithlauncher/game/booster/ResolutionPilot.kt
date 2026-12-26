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

import kotlin.math.roundToInt

/** Shares of the resolution that the player has chosen, in percent */
internal val ResolutionSteps = listOf(100, 85, 72, 60, 50)

/** Anything below is a guessing game */
private const val LOWEST_PERCENT = 30

private const val SLOW_FOR_MS = 4_000L
private const val FAST_FOR_MS = 20_000L

/** A new resolution makes the game stumble, only what comes afterwards counts */
private const val SETTLE_MS = 2_500L
private const val TRIAL_MS = 6_000L
private const val FIRST_PAUSE_MS = 60_000L
private const val LONGEST_PAUSE_MS = 10 * 60_000L

/**
 * Finds the highest resolution that is fast enough. Fewer pixels only help if the graphics chip is what
 * holds the game back. With Minecraft it is often the processor, so every step down has to prove itself
 * and is taken back if it does not bring more frames.
 */
internal class ResolutionPilot {
    private enum class Phase { WATCH, LOWER, HIGHER }

    private var phase = Phase.WATCH
    private var since = -1L
    private var changedAt = 0L
    private var before = 0f
    private val samples = mutableListOf<Float>()
    private var lowerFrom = 0L
    private var lowerPause = FIRST_PAUSE_MS
    private var higherFrom = 0L
    private var higherPause = FIRST_PAUSE_MS

    var step = 0
        private set

    fun reset() {
        phase = Phase.WATCH
        since = -1L
        step = 0
        lowerFrom = 0L
        higherFrom = 0L
        lowerPause = FIRST_PAUSE_MS
        higherPause = FIRST_PAUSE_MS
    }

    /**
     * To be called about once a second
     * @param fps average of the last two seconds, null if it is unknown
     * @param inWorld menus and loading screens say nothing about the game
     * @param pixelsMatter false if it is known that the processor is the limit. Trying would only make the game stumble
     * @return the step to use from now on, an index of [ResolutionSteps]
     */
    fun next(now: Long, fps: Float?, target: Int, inWorld: Boolean, pixelsMatter: Boolean = true): Int {
        if (!inWorld || fps == null) {
            since = -1L
            changedAt = now
            samples.clear()
            return step
        }
        when (phase) {
            Phase.WATCH -> watch(now, fps, target, pixelsMatter)
            Phase.LOWER -> trial(now, fps)?.let { after ->
                if (after >= before * 1.06f + 1f) {
                    lowerPause = FIRST_PAUSE_MS
                } else {
                    //the processor is the limit, so give the sharpness back
                    step--
                    lowerFrom = now + lowerPause
                    lowerPause = (lowerPause * 2).coerceAtMost(LONGEST_PAUSE_MS)
                }
                watchAgain()
            }
            Phase.HIGHER -> trial(now, fps)?.let { after ->
                if (after < target * 0.92f) {
                    step++
                    higherFrom = now + higherPause
                    higherPause = (higherPause * 2).coerceAtMost(LONGEST_PAUSE_MS)
                } else {
                    higherPause = FIRST_PAUSE_MS
                }
                watchAgain()
            }
        }
        return step
    }

    private fun watch(now: Long, fps: Float, target: Int, pixelsMatter: Boolean) {
        val slow = pixelsMatter && fps < target * 0.9f && step < ResolutionSteps.lastIndex && now >= lowerFrom
        val fast = fps >= target * 0.97f && step > 0 && now >= higherFrom
        if (!slow && !fast) {
            since = -1L
            return
        }
        if (since < 0) since = now
        if (now - since < if (slow) SLOW_FOR_MS else FAST_FOR_MS) return
        before = fps
        step += if (slow) 1 else -1
        phase = if (slow) Phase.LOWER else Phase.HIGHER
        changedAt = now
        samples.clear()
    }

    private fun watchAgain() {
        phase = Phase.WATCH
        since = -1L
    }

    /** @return the frame rate after the change, once it is known */
    private fun trial(now: Long, fps: Float): Float? {
        if (now - changedAt >= SETTLE_MS) samples += fps
        if (now - changedAt < TRIAL_MS || samples.isEmpty()) return null
        return samples.average().toFloat()
    }
}

/** @param chosen resolution that the player has set, in percent of the screen */
internal fun steppedResolution(chosen: Int, step: Int): Int =
    (chosen * ResolutionSteps[step] / 100f).roundToInt().coerceAtLeast(minOf(LOWEST_PERCENT, chosen))

/** @param times the latest frames in microseconds, newest first */
internal fun recentFps(times: IntArray, count: Int, windowMicros: Long = 2_000_000L): Float? {
    var sum = 0L
    var frames = 0
    while (frames < count && sum < windowMicros) sum += times[frames++]
    return if (sum < windowMicros / 2 || frames == 0) null else frames * 1_000_000f / sum
}

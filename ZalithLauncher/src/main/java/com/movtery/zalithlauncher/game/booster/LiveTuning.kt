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

import android.os.SystemClock
import com.movtery.zalithlauncher.bridge.CURSOR_DISABLED
import com.movtery.zalithlauncher.bridge.ZLBridge
import com.movtery.zalithlauncher.bridge.ZLBridgeStates
import com.movtery.zalithlauncher.setting.GameSettings
import com.movtery.zalithlauncher.setting.RendererSettings
import com.movtery.zalithlauncher.setting.enums.ResolutionRule
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val TAG = "LiveTuning"

/** What the game is brought up to if the player has not set a limit */
internal const val USUAL_FPS = 60

internal const val TEST_SETTLE_SECONDS = 3
internal const val TEST_MEASURE_SECONDS = 7

/** How a mode did in the speed test */
data class TestResult(val mode: BoosterMode, val average: Int, val low: Int)

enum class TestAdvice {
    /** Sharp and fast at the same time */
    SMOOTH,

    /** Fewer pixels bring a lot */
    GRAPHICS,

    /** Fewer pixels bring nothing, the processor is busy */
    PROCESSOR
}

data class TestReport(val results: List<TestResult>, val best: BoosterMode, val advice: TestAdvice)

sealed interface SpeedTestState {
    data object Idle : SpeedTestState

    /** The menu is closed and the game has to be in front */
    data object Waiting : SpeedTestState
    data class Running(val mode: BoosterMode, val number: Int, val total: Int, val secondsLeft: Int) : SpeedTestState
    data class Done(val report: TestReport) : SpeedTestState

    /** The player has left the world in between */
    data object Interrupted : SpeedTestState
}

/** @param results in the order of [TestedModes] */
internal fun judge(results: List<TestResult>): TestReport {
    val balanced = results.first { it.mode == BoosterMode.BALANCED }
    val fastest = results.maxBy { it.average }
    return when {
        balanced.average >= 57 && balanced.low >= 40 -> TestReport(results, BoosterMode.BALANCED, TestAdvice.SMOOTH)
        fastest.average < balanced.average * 1.08f + 1f -> TestReport(results, BoosterMode.BALANCED, TestAdvice.PROCESSOR)
        else -> TestReport(results, BoosterMode.PERFORMANCE, TestAdvice.GRAPHICS)
    }
}

/** From sharp to coarse */
internal val TestedModes = listOf(BoosterMode.BALANCED, BoosterMode.PERFORMANCE, BoosterMode.POWER_SAVER)

/** The game has taken the mouse, so no menu is open */
internal fun isInWorld() = ZLBridgeStates.cursorMode.value == CURSOR_DISABLED

/** Decides about the resolution while the game runs, without touching what the player has set */
object LiveTuning {
    private val _percent = MutableStateFlow<Int?>(null)

    /** Resolution in force instead of the chosen one, in percent of the screen */
    val percent = _percent.asStateFlow()

    private val _test = MutableStateFlow<SpeedTestState>(SpeedTestState.Idle)
    val test = _test.asStateFlow()

    private val pilot = ResolutionPilot()
    private val times = IntArray(1024)
    private var testJob: Job? = null
    private var running = false

    @Volatile
    private var away = false

    private fun inWorld() = !away && isInWorld()

    fun setAway(away: Boolean) {
        this.away = away
    }

    fun start(scope: CoroutineScope) {
        if (running) return
        running = true
        scope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(1_000L)
                if (testJob?.isActive == true) continue
                runCatching(::tune).onFailure { Logger.warning(TAG, "Tuning failed", it) }
            }
        }
    }

    private fun tune() {
        if (!GameSettings.boosterAutoResolution.flow.value || RendererSettings.resolutionRule.flow.value != ResolutionRule.PERCENTAGE) {
            pilot.reset()
            _percent.value = null
            return
        }
        val limit = BoosterGuard.limit.value.fps
        val fps = recentFps(times, ZLBridge.getFrameTimes(times))
        val step = pilot.next(SystemClock.elapsedRealtime(), fps, if (limit > 0) limit else USUAL_FPS, inWorld(), !isProcessorBusy(ZLBridge.getRenderLoad()))
        val percent = if (step == 0) null else steppedResolution(RendererSettings.resolutionRatio.flow.value, step)
        if (percent != _percent.value) Logger.info(TAG, "Resolution: ${percent ?: "as chosen"} at $fps FPS")
        _percent.value = percent
    }

    /** Measures every mode for some seconds in the world that the player is in */
    fun startTest(scope: CoroutineScope) {
        if (testJob?.isActive == true) return
        testJob = scope.launch(Dispatchers.Default) {
            _test.value = SpeedTestState.Waiting
            try {
                //the menu closes and the game takes the finger back
                var waited = 0
                while (!inWorld()) {
                    if (waited++ >= 40) {
                        _test.value = SpeedTestState.Interrupted
                        return@launch
                    }
                    delay(250L)
                }
                BoosterGuard.setTesting(true)
                val results = TestedModes.mapIndexed { index, mode ->
                    _percent.value = mode.preset!!.resolution
                    measure { left -> _test.value = SpeedTestState.Running(mode, index + 1, TestedModes.size, left) }
                        ?.let { TestResult(mode, it.average, it.low) }
                        ?: run {
                            _test.value = SpeedTestState.Interrupted
                            return@launch
                        }
                }
                Logger.info(TAG, "Speed test: $results")
                _test.value = SpeedTestState.Done(judge(results))
            } finally {
                BoosterGuard.setTesting(false)
                pilot.reset()
                _percent.value = null
            }
        }
    }

    private suspend fun measure(onSecond: (left: Int) -> Unit): FrameStats? {
        val total = TEST_SETTLE_SECONDS + TEST_MEASURE_SECONDS
        repeat(total) { second ->
            onSecond(total - second)
            repeat(4) {
                delay(250L)
                if (!inWorld()) return null
            }
        }
        val count = ZLBridge.getFrameTimes(times)
        //only the frames of the measured seconds
        var sum = 0L
        var frames = 0
        while (frames < count && sum < TEST_MEASURE_SECONDS * 1_000_000L) sum += times[frames++]
        return frameStats(times, frames, least = 20)
    }

    fun closeTest() {
        testJob?.cancel()
        _test.update { SpeedTestState.Idle }
    }
}

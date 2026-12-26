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

import android.app.GameManager
import android.app.GameState
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.movtery.zalithlauncher.setting.GameSettings
import com.movtery.zalithlauncher.setting.enums.PerformanceProfile
import com.movtery.zalithlauncher.utils.logging.Logger

private const val TAG = "TurboMode"

/** Share of the time for a frame that the render thread may use before the phone is asked for more speed */
private const val EAGERNESS = 0.6

private const val LOADING_AFTER_LOGO_MS = 30_000L

/** One may have been the player, who did not want to wait */
private const val FAILED_STARTS = 2

/** MiB of translated shaders that are kept, so that packs load from there the next time */
internal const val TURBO_SHADER_CACHE = 128

/**
 * Experimental: takes every shortcut there is. It lies on top of the other settings without changing them,
 * so turning it off brings back exactly what was there before. The resolution and the frame limit stay with the player.
 *
 * What it does:
 * - files that were checked before and have not changed since are not read again, see [com.movtery.zalithlauncher.game.version.download.VerifiedFiles]
 * - Java loads classes without verifying them, see [com.movtery.zalithlauncher.game.launch.buildJvmPreset]
 * - Android 13+ is told while the game loads, which many phones answer with full speed
 * - the memory is tidied up while the game goes on, which would stop it for a moment otherwise
 * - the thread that draws goes first, see [DrawingFirst]
 * - the performance profile, the fastest refresh rate, no sustained mode, free memory before the start
 * - a bigger shader cache
 */
object TurboMode {
    val isOn: Boolean get() = GameSettings.turboMode.getValue()

    @Volatile
    private var isTrying = false

    fun profile(): PerformanceProfile =
        if (isOn) PerformanceProfile.PERFORMANCE else GameSettings.performanceProfile.getValue()

    /** Nanoseconds that the render thread should need at most */
    fun frameTarget(refreshRate: Float): Long =
        (1_000_000_000.0 / refreshRate * if (isOn) EAGERNESS else 1.0).toLong()

    /**
     * To be asked once for each start. If the game does not get as far as its first frame twice in a row, this
     * phone may not like it, and the usual way is taken from then on
     */
    fun mayCleanAlongside(): Boolean {
        if (!isOn) return false
        val failed = GameSettings.turboFailedStarts.getValue()
        if (failed >= FAILED_STARTS) return false
        GameSettings.turboFailedStarts.save(failed + 1)
        isTrying = true
        return true
    }

    /** Turned on by the player, so everything may be tried again */
    fun onTurnedOn() = GameSettings.turboFailedStarts.save(0)

    /** The logo is drawn long before the game is ready, so loading counts for a while longer */
    fun onFirstFrame(context: Context) {
        if (!isOn) return
        if (isTrying) GameSettings.turboFailedStarts.save(0)
        val app = context.applicationContext
        Handler(Looper.getMainLooper()).postDelayed({ tellSystem(app, loading = false) }, LOADING_AFTER_LOGO_MS)
    }

    fun tellSystem(context: Context, loading: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !isOn) return
        runCatching {
            context.getSystemService(GameManager::class.java)?.setGameState(
                GameState(loading, if (loading) GameState.MODE_NONE else GameState.MODE_GAMEPLAY_INTERRUPTIBLE)
            )
        }.onFailure { Logger.warning(TAG, "The system does not want to know", it) }
    }
}

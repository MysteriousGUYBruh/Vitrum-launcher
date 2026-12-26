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

import android.os.Process
import com.movtery.zalithlauncher.bridge.ZLBridge
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val TAG = "DrawingFirst"

/** Some versions move the drawing to another thread later on */
private const val EVERY_MS = 3_000L

/**
 * Java gives all of its threads the same rank, so on a busy phone the one that draws has to queue up with
 * those that build chunks and compile, which is what many a stutter is. It gets the rank that Android gives
 * to the thread that draws the interface of an app.
 *
 * The others keep theirs. Putting them further behind makes the frames no steadier, but the chunks appear later.
 */
internal object DrawingFirst {
    fun start(scope: CoroutineScope) {
        scope.launch(Dispatchers.Default) {
            var lifted = 0
            while (isActive) {
                val thread = ZLBridge.getRenderThread()
                if (thread != 0 && thread != lifted) {
                    runCatching { Process.setThreadPriority(thread, Process.THREAD_PRIORITY_URGENT_DISPLAY) }
                        .onSuccess { Logger.info(TAG, "Thread $thread goes first") }
                        .onFailure { Logger.warning(TAG, "Not allowed on this phone", it) }
                    lifted = thread
                }
                delay(EVERY_MS)
            }
        }
    }
}

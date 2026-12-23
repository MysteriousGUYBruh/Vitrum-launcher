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

package com.movtery.zalithlauncher.ui.screens.prism

import android.app.ActivityManager
import android.content.Context
import android.os.Process

private fun gameProcess(context: Context): ActivityManager.RunningAppProcessInfo? =
    context.getSystemService(ActivityManager::class.java)
        ?.runningAppProcesses.orEmpty()
        .firstOrNull { it.uid == Process.myUid() && it.processName == "${context.packageName}:game" }

internal fun isGameRunning(context: Context): Boolean = gameProcess(context) != null

/** Ends the game the hard way, like closing a frozen window */
internal fun killGame(context: Context) {
    gameProcess(context)?.let { Process.killProcess(it.pid) }
}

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
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Process
import android.provider.Settings
import coil3.SingletonImageLoader
import com.movtery.zalithlauncher.utils.logging.Logger
import com.movtery.zalithlauncher.utils.platform.getFreeMemory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val TAG = "MemoryCleaner"

/** Since Android 14 the system ignores requests to close other apps */
val canCloseOtherApps: Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE

/**
 * Frees what the launcher may free: its own caches and idle helper processes and, before Android 14,
 * the cached processes of other apps.
 * @return difference in available memory in bytes, 0 if nothing could be freed
 */
suspend fun cleanMemory(context: Context): Long = withContext(Dispatchers.Default) {
    val before = getFreeMemory(context)
    SingletonImageLoader.get(context).memoryCache?.clear()
    Runtime.getRuntime().gc()

    val activityManager = context.getSystemService(ActivityManager::class.java)
    if (activityManager != null) {
        closeIdleHelpers(context, activityManager)
        if (canCloseOtherApps) closeCachedApps(context, activityManager)
    }

    //the system needs a moment to take the pages back
    delay(800)
    (getFreeMemory(context) - before).coerceAtLeast(0L).also { freed ->
        Logger.info(TAG, "Freed ${freed / 1024 / 1024} MB")
    }
}

/** Only processes the system itself already considers disposable, never a running game */
private fun closeIdleHelpers(context: Context, activityManager: ActivityManager) {
    activityManager.runningAppProcesses.orEmpty()
        .filter { process ->
            process.uid == Process.myUid() &&
                    process.pid != Process.myPid() &&
                    process.importance >= ActivityManager.RunningAppProcessInfo.IMPORTANCE_CACHED &&
                    !process.processName.endsWith(":game")
        }
        .forEach { process ->
            Logger.info(TAG, "Closing idle process ${process.processName}")
            Process.killProcess(process.pid)
        }
}

private fun closeCachedApps(context: Context, activityManager: ActivityManager) {
    val packageManager = context.packageManager
    val keep = buildSet {
        add(context.packageName)
        //closing the home app or the keyboard would only make the system restart them
        packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            ?.activityInfo?.packageName?.let(::add)
        Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.substringBefore('/')?.let(::add)
    }
    runCatching {
        packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName !in keep && it.flags and ApplicationInfo.FLAG_SYSTEM == 0 }
            .forEach { activityManager.killBackgroundProcesses(it.packageName) }
    }.onFailure { Logger.warning(TAG, "Failed to close cached apps", it) }
}

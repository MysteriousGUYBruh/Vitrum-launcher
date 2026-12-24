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

package com.movtery.zalithlauncher.game.modcheck

import com.movtery.zalithlauncher.path.GLOBAL_JSON
import com.movtery.zalithlauncher.path.PathManager
import java.io.File
import kotlinx.serialization.Serializable

/** What the crash page asks the launcher to do, which has to start again for it */
@Serializable
data class AfterCrash(
    val action: Action,
    /** Name of the version */
    val version: String,
    /** Who misses what, see [CrashFinding.missing] */
    val missing: List<Pair<String, String>> = emptyList(),
    private val time: Long = System.currentTimeMillis()
) {
    enum class Action { PLAY, CHECK_MODS, FIND_MOD, NEXT_ROUND }

    fun save() = file.writeText(GLOBAL_JSON.encodeToString(this))

    companion object {
        private const val VALID_MILLIS = 60_000L
        private val file get() = File(PathManager.DIR_FILES_PRIVATE, "after_crash.json")

        /** Only answers once, and not if the launcher was opened much later */
        fun take(): AfterCrash? {
            val text = file.takeIf { it.isFile }?.readText() ?: return null
            file.delete()
            return runCatching { GLOBAL_JSON.decodeFromString<AfterCrash>(text) }.getOrNull()
                ?.takeIf { System.currentTimeMillis() - it.time in 0..VALID_MILLIS }
        }
    }
}

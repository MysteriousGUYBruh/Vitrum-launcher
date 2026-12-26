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

package com.movtery.zalithlauncher.game.version.download

import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.File
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "VerifiedFiles"

/**
 * Game files that were read and found to be right, with their size and time of the last change. As long as
 * neither has changed there is no need to read thousands of them again before every start.
 */
object VerifiedFiles {
    private data class Seal(val size: Long, val modified: Long, val hash: String)

    /** In the place of a hash for archives that were only opened, because nobody tells their hash */
    internal const val OPENED = "-"

    private val index get() = File(PathManager.DIR_FILES_PRIVATE, "verified_files.txt")
    private var seals: ConcurrentHashMap<String, Seal>? = null

    @Volatile
    private var changed = false

    @Synchronized
    private fun seals(): ConcurrentHashMap<String, Seal> = seals ?: ConcurrentHashMap<String, Seal>().also { map ->
        runCatching {
            if (index.isFile) index.forEachLine { line ->
                val parts = line.split('\t', limit = 4)
                if (parts.size == 4) map[parts[3]] = Seal(parts[0].toLong(), parts[1].toLong(), parts[2])
            }
        }.onFailure {
            Logger.warning(TAG, "Failed to read the list, everything is checked again", it)
            map.clear()
        }
        seals = map
    }

    fun isKnown(file: File, hash: String): Boolean {
        val seal = seals()[file.absolutePath] ?: return false
        return seal.hash.equals(hash, ignoreCase = true) && seal.size == file.length() && seal.modified == file.lastModified()
    }

    fun remember(file: File, hash: String) {
        val seal = Seal(file.length(), file.lastModified(), hash)
        if (seals().put(file.absolutePath, seal) != seal) changed = true
    }

    @Synchronized
    fun save() {
        if (!changed) return
        changed = false
        runCatching {
            val written = File(index.path + ".tmp")
            written.bufferedWriter().use { out ->
                seals().forEach { (path, seal) -> out.append("${seal.size}\t${seal.modified}\t${seal.hash}\t$path\n") }
            }
            check(written.renameTo(index))
        }.onFailure { Logger.warning(TAG, "Failed to save the list", it) }
    }

    /** Forgets what is in memory, as a new process would */
    @Synchronized
    internal fun reload() {
        seals = null
        changed = false
    }
}

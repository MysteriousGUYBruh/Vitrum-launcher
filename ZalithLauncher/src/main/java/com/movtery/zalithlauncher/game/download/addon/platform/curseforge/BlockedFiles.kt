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

package com.movtery.zalithlauncher.game.download.addon.platform.curseforge

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.IOException

/** A CurseForge file whose author does not allow third-party downloads */
data class BlockedFile(val name: String, val pageUrl: String)

/** Raised instead of downloading a [BlockedFile]; must never be worked around with a CDN link */
class BlockedDistributionException(val file: BlockedFile) :
    IOException("The author does not allow third-party downloads of ${file.name}")

/** CurseForge page of a single file, or of the whole project if [projectUrl] is unknown */
fun curseForgeFilePage(projectUrl: String?, projectId: String, fileId: String): String =
    projectUrl?.trimEnd('/')?.let { "$it/files/$fileId" }
        ?: "https://www.curseforge.com/projects/$projectId"

/** Files left out of the last modpack installation, shown to the user until dismissed */
object BlockedFilesNotice {
    private val _files = MutableStateFlow<List<BlockedFile>>(emptyList())
    val files: StateFlow<List<BlockedFile>> = _files.asStateFlow()

    fun add(blocked: Collection<BlockedFile>) {
        if (blocked.isNotEmpty()) _files.update { (it + blocked).distinct() }
    }

    fun clear() {
        _files.value = emptyList()
    }
}

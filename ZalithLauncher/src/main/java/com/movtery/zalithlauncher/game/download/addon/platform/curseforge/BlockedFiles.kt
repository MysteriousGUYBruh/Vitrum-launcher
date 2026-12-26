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

import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.IOException

/** A CurseForge file that could not be fetched, only opened on its page */
data class BlockedFile(val name: String, val pageUrl: String)

/** Raised when a CurseForge file has no download and only its page can be opened */
class BlockedDistributionException(val file: BlockedFile) :
    IOException("No third-party download for ${file.name}")

/** CurseForge page of a single file, or of the whole project if [projectUrl] is unknown */
fun curseForgeFilePage(projectUrl: String?, projectId: String, fileId: String): String =
    projectUrl?.trimEnd('/')?.let { "$it/files/$fileId" }
        ?: "https://www.curseforge.com/projects/$projectId"

/**
 * The public CurseForge CDN URL for a file, derived from its id, used when the API returns no
 * download link. The id splits into the two path segments that edge.forgecdn.net uses.
 */
fun curseForgeCdnUrl(fileId: Int, fileName: String): String =
    "https://edge.forgecdn.net/files/${fileId / 1000}/${fileId % 1000}/${Uri.encode(fileName)}"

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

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

package com.movtery.zalithlauncher.game.download.website

import androidx.core.net.toUri
import com.movtery.zalithlauncher.game.download.addon.platform.Platform
import com.movtery.zalithlauncher.game.download.addon.platform.PlatformClasses
import com.movtery.zalithlauncher.game.download.addon.platform.PlatformSearchFilter
import com.movtery.zalithlauncher.game.download.addon.platform.PlatformSortField
import com.movtery.zalithlauncher.game.download.addon.platform.curseforge.curseForgeApiKey
import com.movtery.zalithlauncher.game.download.addon.platform.curseforge.models.CurseForgeModLoader

private const val HOST = "curseforge.com"
private const val FILE_HOST = "forgecdn.net"

private val PlatformClasses.section: String get() = when (this) {
    PlatformClasses.MOD -> "mc-mods"
    PlatformClasses.MOD_PACK -> "modpacks"
    PlatformClasses.RESOURCE_PACK -> "texture-packs"
    PlatformClasses.SAVES -> "worlds"
    PlatformClasses.SHADERS -> "shaders"
}

/**
 * Whether the website stands in for the launcher's own list: as long as there is no key, and for everything
 * but modpacks, which need one to fetch their mods
 */
fun usesCurseForgeWebsite(platform: Platform, classes: PlatformClasses): Boolean =
    platform == Platform.CURSEFORGE && classes != PlatformClasses.MOD_PACK && curseForgeApiKey().isEmpty()

/**
 * The search page of the website with what was chosen in the launcher.
 * It is only ever shown to the user: nothing on it is read, clicked or downloaded by the launcher.
 */
fun curseForgeSearchUrl(classes: PlatformClasses, filter: PlatformSearchFilter): String =
    "https://www.$HOST/minecraft/search".toUri().buildUpon().apply {
        appendQueryParameter("page", "1")
        appendQueryParameter("pageSize", "20")
        appendQueryParameter(
            "sortBy",
            when (filter.sortField) {
                PlatformSortField.RELEVANCE -> "relevancy"
                PlatformSortField.DOWNLOADS -> "total downloads"
                PlatformSortField.POPULARITY -> "popularity"
                PlatformSortField.NEWEST -> "creation date"
                PlatformSortField.UPDATED -> "latest update"
            }
        )
        appendQueryParameter("class", classes.section)
        filter.searchName.trim().takeIf { it.isNotEmpty() }?.let { appendQueryParameter("search", it) }
        filter.gameVersion.trim().takeIf { it.isNotEmpty() }?.let { appendQueryParameter("version", it) }
        (filter.modloader as? CurseForgeModLoader)?.takeIf { it != CurseForgeModLoader.ANY }
            ?.let { appendQueryParameter("gameVersionTypeId", it.code.toString()) }
    }.build().toString()

/**
 * The files of the project that is on the page, only those for [gameVersion]. The site's big download button
 * takes the newest file, whatever version it is for.
 * @return null if [url] is no project, or its list of files already
 */
fun curseForgeFilesUrl(url: String, gameVersion: String, loader: CurseForgeModLoader?): String? {
    val page = url.toUri()
    val path = page.pathSegments
    if (gameVersion.isBlank() || !page.host.isWebsite() || path.size < 3 || path[0] != "minecraft") return null
    if (PlatformClasses.entries.none { it.section == path[1] } || path.getOrNull(3) == "files") return null
    return "https://www.$HOST/minecraft/${path[1]}/${path[2]}/files/all".toUri().buildUpon().apply {
        appendQueryParameter("page", "1")
        appendQueryParameter("pageSize", "20")
        appendQueryParameter("version", gameVersion.trim())
        if (path[1] == PlatformClasses.MOD.section && loader != null && loader != CurseForgeModLoader.ANY) {
            appendQueryParameter("gameVersionTypeId", loader.code.toString())
        }
        appendQueryParameter("showAlphaFiles", "hide")
    }.build().toString()
}

private fun String?.isWebsite() = this != null && (this == HOST || endsWith(".$HOST"))

/** What it means for the launcher when the page wants to go to an address */
enum class WebsiteStep {
    /** Just another page of the website */
    STAY,

    /**
     * A file. CurseForge lets apps download with a key only, its website is free for everyone. So the last
     * step is left to the user's browser
     */
    DOWNLOAD,

    /** Opens CurseForge's own app, which does not exist for phones */
    OTHER_APP,

    /** Some other website */
    OUTSIDE
}

fun websiteStep(url: String): WebsiteStep {
    val page = url.toUri()
    val host = page.host?.lowercase()
    val path = page.pathSegments
    return when {
        page.scheme == "curseforge" -> WebsiteStep.OTHER_APP
        host != null && (host == FILE_HOST || host.endsWith(".$FILE_HOST")) -> WebsiteStep.DOWNLOAD
        !host.isWebsite() || page.scheme != "https" -> WebsiteStep.OUTSIDE
        // /minecraft/mc-mods/<project>/download/<file>
        path.size >= 5 && path[0] == "minecraft" && path[3] == "download" -> WebsiteStep.DOWNLOAD
        // /api/v1/mods/<project>/files/<file>/download
        path.size >= 4 && path[0] == "api" && path.last() == "download" -> WebsiteStep.DOWNLOAD
        else -> WebsiteStep.STAY
    }
}

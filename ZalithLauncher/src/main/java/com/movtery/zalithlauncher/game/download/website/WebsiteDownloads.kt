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

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.system.Os
import androidx.annotation.StringRes
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.context.copyLocalFile
import com.movtery.zalithlauncher.context.getFileName
import com.movtery.zalithlauncher.game.addons.modloader.ModLoader
import com.movtery.zalithlauncher.game.version.installed.VersionFolders
import com.movtery.zalithlauncher.game.version.saves.unpackSaveZip
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.utils.hasStoragePermissions
import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "WebsiteDownloads"
private val Extensions = setOf("jar", "zip", "litemod", "mrpack")

/** Browsers save to the downloads folder, some of them to one of their own inside */
private const val MAX_DEPTH = 2

enum class DownloadKind(@StringRes val nameRes: Int, val folder: VersionFolders) {
    MOD(R.string.website_kind_mod, VersionFolders.MOD),
    RESOURCE_PACK(R.string.website_kind_resource_pack, VersionFolders.RESOURCE_PACK),
    SHADERS(R.string.website_kind_shaders, VersionFolders.SHADERS),
    WORLD(R.string.website_kind_world, VersionFolders.SAVES),

    /** Only lists its mods, which cannot be fetched without the API */
    MODPACK(R.string.website_kind_modpack, VersionFolders.NONE),
    UNKNOWN(R.string.website_kind_unknown, VersionFolders.NONE);

    val canBeAdded: Boolean get() = folder != VersionFolders.NONE
}

/** @param loaders the mod loaders a mod is made for, empty if it does not tell */
data class WebsiteDownload(
    val file: File,
    val name: String,
    val kind: DownloadKind,
    val loaders: Set<ModLoader> = emptySet()
) {
    /** Whether a mod can load on [installed], the loaders of an instance. When in doubt, it can */
    fun fits(installed: Collection<ModLoader>): Boolean {
        if (kind != DownloadKind.MOD) return true
        if (installed.none { it.isLoader || it == ModLoader.OPTIFINE }) return false
        if (loaders.isEmpty()) return true
        return installed.any { loader ->
            loader in loaders ||
                    //these also load the mods of the one they come from
                    loader == ModLoader.QUILT && ModLoader.FABRIC in loaders ||
                    loader == ModLoader.LEGACY_FABRIC && ModLoader.FABRIC in loaders ||
                    loader == ModLoader.BABRIC && ModLoader.FABRIC in loaders ||
                    loader == ModLoader.NEOFORGE && ModLoader.FORGE in loaders
        }
    }
}

private val LoaderFiles = mapOf(
    "fabric.mod.json" to ModLoader.FABRIC,
    "quilt.mod.json" to ModLoader.QUILT,
    "META-INF/neoforge.mods.toml" to ModLoader.NEOFORGE,
    "META-INF/mods.toml" to ModLoader.FORGE,
    "mcmod.info" to ModLoader.FORGE,
    "litemod.json" to ModLoader.LITE_LOADER
)

internal fun loadersOf(entries: Set<String>): Set<ModLoader> =
    LoaderFiles.filterKeys { it in entries }.values.toSet()

/** Tells by the contents what a file is. Names of downloads say little, and every kind but mods is a .zip */
internal fun kindOf(name: String, entries: Set<String>): DownloadKind {
    //packs are often zipped together with the folder they were in
    fun hasFile(file: String) = entries.any { it == file || it.substringAfter('/') == file }
    fun hasFolder(folder: String) = entries.any { it.startsWith("$folder/") || it.substringAfter('/').startsWith("$folder/") }
    return when {
        name.endsWith(".mrpack", ignoreCase = true) || "modrinth.index.json" in entries -> DownloadKind.MODPACK
        "manifest.json" in entries && ("modlist.html" in entries || hasFolder("overrides")) -> DownloadKind.MODPACK
        hasFile("level.dat") -> DownloadKind.WORLD
        loadersOf(entries).isNotEmpty() -> DownloadKind.MOD
        name.endsWith(".jar", ignoreCase = true) ->
            if (entries.any { it.endsWith(".class") }) DownloadKind.MOD else DownloadKind.UNKNOWN
        hasFolder("shaders") -> DownloadKind.SHADERS
        //data packs have the same description, but belong into a world
        hasFile("pack.mcmeta") && hasFolder("assets") -> DownloadKind.RESOURCE_PACK
        hasFile("pack.txt") -> DownloadKind.RESOURCE_PACK
        else -> DownloadKind.UNKNOWN
    }
}

/** Files that the user has downloaded from a website, on their way into an instance */
object WebsiteDownloads {
    private val downloads: File get() = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    private val picked: File get() = File(PathManager.DIR_CACHE, "website_downloads")

    /** Whether the launcher may look into the downloads folder, otherwise the files are picked by hand */
    fun canLook(context: Context): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Environment.isExternalStorageManager()
        else hasStoragePermissions(context)
    }.getOrDefault(false)

    /** @return finished downloads that are newer than [since], the latest first */
    suspend fun find(
        since: Long,
        folder: File = downloads,
        savedAt: (File) -> Long = ::savedAt
    ): List<WebsiteDownload> = withContext(Dispatchers.IO) {
        folder.walkTopDown().maxDepth(MAX_DEPTH)
            .filter { it.isFile && it.extension.lowercase() in Extensions }
            .map { it to savedAt(it) }
            .filter { (_, time) -> time >= since }
            .sortedByDescending { (_, time) -> time }
            .mapNotNull { (file, _) -> read(file) }
            .toList()
    }

    /** Some browsers give a file the date it has on the server, but cannot change when it arrived on this phone */
    private fun savedAt(file: File): Long = maxOf(
        file.lastModified(),
        runCatching { Os.stat(file.path).st_ctime * 1000L }.getOrDefault(0L)
    )

    /** Fetches files that were picked by hand */
    suspend fun open(context: Context, uris: List<Uri>): List<WebsiteDownload> = withContext(Dispatchers.IO) {
        picked.deleteRecursively()
        uris.mapNotNull { uri ->
            val name = context.getFileName(uri)?.let { File(it).name } ?: return@mapNotNull null
            val file = File(picked, name)
            runCatching { context.copyLocalFile(uri, file) }
                .onFailure { Logger.warning(TAG, "Failed to open $name", it) }
                .getOrNull() ?: return@mapNotNull null
            read(file) ?: WebsiteDownload(file, name, DownloadKind.UNKNOWN)
        }
    }

    /** @return null for what is no archive, or not a whole one yet */
    private fun read(file: File): WebsiteDownload? = runCatching {
        ZipFile(file).use { zip ->
            val entries = zip.entries().asSequence().map { it.name }.toSet()
            WebsiteDownload(file, file.name, kindOf(file.name, entries), loadersOf(entries))
        }
    }.getOrNull()

    /**
     * Copies [files] to where the game looks for them, the downloads themselves stay.
     * @return the ones that did not work
     */
    suspend fun add(files: List<WebsiteDownload>, gameDir: File): List<WebsiteDownload> = withContext(Dispatchers.IO) {
        files.filterNot { download ->
            try {
                check(download.kind.canBeAdded)
                val folder = download.kind.folder.getDir(gameDir).apply { mkdirs() }
                if (download.kind == DownloadKind.WORLD) {
                    //never into a world that is already there
                    val copy = freeName(folder, download.file)
                    download.file.copyTo(copy, overwrite = true)
                    try {
                        unpackSaveZip(copy, folder)
                    } finally {
                        copy.delete()
                    }
                } else {
                    download.file.copyTo(File(folder, download.name), overwrite = true)
                }
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.warning(TAG, "Failed to add ${download.name}", e)
                false
            }
        }.also { picked.deleteRecursively() }
    }

    /** A world is unpacked into a folder with the name of its file */
    private fun freeName(folder: File, file: File): File =
        generateSequence(1) { it + 1 }
            .map { if (it == 1) file.nameWithoutExtension else "${file.nameWithoutExtension} ($it)" }
            .first { !File(folder, it).exists() }
            .let { File(folder, "$it.${file.extension}") }
}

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

package com.movtery.zalithlauncher.game.version.saves

import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private const val TAG = "WorldBackup"
private const val PATTERN = "yyyy-MM-dd_HH-mm-ss"
private const val LEVEL = "level.dat"

/** @param world name of the world's folder */
data class WorldBackup(val file: File, val world: String, val date: Date, val size: Long)

/**
 * Copies of worlds as zip files, in the same folder and with the same names as the ones that Minecraft
 * makes itself, so each shows up at the other.
 */
object WorldBackups {
    fun folderOf(savesDir: File) = File(savesDir.absoluteFile.parentFile, "backups")

    private fun format() = SimpleDateFormat(PATTERN, Locale.ROOT).apply { isLenient = false }

    /** Newest first */
    suspend fun list(savesDir: File): List<WorldBackup> = withContext(Dispatchers.IO) {
        folderOf(savesDir).listFiles().orEmpty().filter { it.isFile && it.name.endsWith(".zip") }.mapNotNull { file ->
            val date = runCatching { format().parse(file.name.take(PATTERN.length)) }.getOrNull() ?: return@mapNotNull null
            //Minecraft counts up at the end if there are two in the same second
            WorldBackup(file, file.nameWithoutExtension.drop(PATTERN.length + 1), date, file.length())
        }.sortedByDescending { it.date }
    }

    suspend fun create(world: File, now: Date = Date()): WorldBackup = withContext(Dispatchers.IO) {
        if (!File(world, LEVEL).isFile) throw IOException("${world.name} is not a world")
        val folder = folderOf(world.absoluteFile.parentFile!!).apply { mkdirs() }
        val name = "${format().format(now)}_${world.name}"
        val target = generateSequence(1) { it + 1 }.map { File(folder, if (it == 1) "$name.zip" else "${name}_$it.zip") }.first { !it.exists() }
        val part = File(folder, "${target.name}.part")
        try {
            var files = 0
            ZipOutputStream(BufferedOutputStream(part.outputStream(), 1 shl 16)).use { zip ->
                //regions are compressed already, trying harder only takes longer
                zip.setLevel(Deflater.BEST_SPEED)
                world.walkTopDown().filter { it.isFile && it.name != "session.lock" }.forEach { file ->
                    ensureActive()
                    zip.putNextEntry(ZipEntry("${world.name}/${file.relativeTo(world).invariantSeparatorsPath}").apply { time = file.lastModified() })
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                    files++
                }
            }
            //a backup that cannot be opened is worse than none
            val readable = ZipFile(part).use { zip -> zip.entries().asSequence().count() }
            if (readable != files) throw IOException("Only $readable of $files files were saved")
            if (!part.renameTo(target)) throw IOException("Cannot name the backup")
        } finally {
            part.delete()
        }
        WorldBackup(target, world.name, now, target.length())
    }

    /**
     * Puts the world back as it was. What is there now is saved first, so this can be undone as well.
     * @return the world
     */
    suspend fun restore(backup: WorldBackup, savesDir: File): File = withContext(Dispatchers.IO) {
        val folder = folderOf(savesDir)
        val fresh = File(folder, ".restoring").apply { deleteRecursively() }
        val old = File(folder, ".replaced").apply { deleteRecursively() }
        try {
            val name = ZipFile(backup.file).use { zip ->
                val entries = zip.entries().asSequence().filter { !it.isDirectory }.toList()
                val level = entries.map { it.name }.filter { it == LEVEL || it.endsWith("/$LEVEL") }.minByOrNull { it.count { char -> char == '/' } }
                    ?: throw IOException("There is no world in ${backup.file.name}")
                val root = level.removeSuffix(LEVEL)
                fresh.mkdirs()
                val base = fresh.canonicalPath + File.separator
                entries.filter { it.name.startsWith(root) }.forEach { entry ->
                    ensureActive()
                    val target = File(fresh, entry.name.removePrefix(root))
                    if (!target.canonicalPath.startsWith(base)) throw IOException("Bad path in the backup: ${entry.name}")
                    target.parentFile?.mkdirs()
                    zip.getInputStream(entry).use { input -> target.outputStream().use { input.copyTo(it) } }
                    if (entry.time > 0) target.setLastModified(entry.time)
                }
                root.trimEnd('/').substringAfterLast('/').ifEmpty { backup.world }
            }
            val world = File(savesDir, name)
            if (world.exists()) {
                if (File(world, LEVEL).isFile) create(world)
                if (!world.renameTo(old)) throw IOException("Cannot replace $name")
            }
            savesDir.mkdirs()
            if (!fresh.renameTo(world)) {
                old.renameTo(world)
                throw IOException("Cannot put $name back")
            }
            world
        } finally {
            fresh.deleteRecursively()
            //only once the world is in its place
            if (old.exists() && !old.deleteRecursively()) Logger.warning(TAG, "Leftovers in ${folder.path}")
        }
    }
}

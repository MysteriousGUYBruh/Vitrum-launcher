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

import com.movtery.zalithlauncher.game.addons.modloader.ModLoader
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.VersionFolders
import com.movtery.zalithlauncher.path.GLOBAL_JSON
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

private const val TAG = "ModCheck"

/** The game that the mods are going to run in */
data class GameSetup(val minecraft: String, val loader: ModLoader, val loaderVersion: String?) {
    private val isOld: Boolean get() = isBefore("1.13")

    private fun isBefore(version: String): Boolean =
        ComparableVersion.parse(minecraft)?.let { it < ComparableVersion.parse(version)!! } == true

    /** Kinds of mods that this loader reads, the best one first. Empty if that is not known */
    val accepts: List<ModKind> = when (loader) {
        ModLoader.FABRIC, ModLoader.LEGACY_FABRIC, ModLoader.BABRIC -> listOf(ModKind.FABRIC)
        ModLoader.QUILT -> listOf(ModKind.QUILT, ModKind.FABRIC)
        ModLoader.FORGE -> listOf(if (isOld) ModKind.OLD_FORGE else ModKind.FORGE)
        //the file got a name of its own with 1.20.5
        ModLoader.NEOFORGE -> if (isBefore("1.20.5")) listOf(ModKind.NEOFORGE, ModKind.FORGE) else listOf(ModKind.NEOFORGE)
        else -> emptyList()
    }

    /** The name of the loader on Modrinth */
    val slug: String get() = loader.name.lowercase().replace('_', '-')
}

sealed interface ModIssue {
    /** Files that this is about */
    val files: List<String>

    /** False if the mod may work all the same, its own information is not reliable */
    val certain: Boolean get() = true

    /** The same for the same problem, to remember which ones the player does not mind */
    val key: String get() = listOf(
        when (this) {
            is WrongGame -> "game"
            is WrongLoader -> "loader"
            is OldLoader -> "old_loader"
            is Missing -> "missing $id"
            is WrongDependency -> "version ${mod.fileName}"
            is Conflict -> "conflict"
            is Duplicate -> "duplicate"
        }
    ).plus(files.sorted()).joinToString("|")

    data class WrongGame(val mod: ModFacts, val wants: String, override val certain: Boolean) : ModIssue {
        override val files get() = listOf(mod.fileName)
    }

    data class WrongLoader(val mod: ModFacts, override val certain: Boolean = true) : ModIssue {
        override val files get() = listOf(mod.fileName)
    }

    data class OldLoader(val mods: List<ModFacts>, val wants: String) : ModIssue {
        override val files get() = mods.map { it.fileName }
    }

    data class Missing(val id: String, val wants: VersionRule, val mods: List<ModFacts>) : ModIssue {
        override val files get() = mods.map { it.fileName }
    }

    data class WrongDependency(val mod: ModFacts, val other: ModFacts, val id: String, val has: String, val wants: VersionRule) : ModIssue {
        override val files get() = listOf(other.fileName)
    }

    data class Conflict(val mod: ModFacts, val other: ModFacts, val id: String, val broken: VersionRule) : ModIssue {
        override val files get() = listOf(mod.fileName, other.fileName)
    }

    data class Duplicate(val keep: ModFacts, val extra: List<ModFacts>, override val certain: Boolean = true) : ModIssue {
        override val files get() = extra.map { it.fileName }
    }
}

/** Finds out before the start what would keep the game from starting */
object ModCheck {
    /** Let mods of one loader run on another one */
    private val Bridges = mapOf("connector" to ModKind.FABRIC, "connectormod" to ModKind.FABRIC, "kilt" to ModKind.FORGE)

    /** Names that were left as they are in the example mod */
    private val Nameless = setOf("examplemod", "modid", "example", "mymod")

    fun setupOf(version: Version): GameSetup? {
        val info = version.getVersionInfo() ?: return null
        val loader = info.primaryLoader ?: return null
        return GameSetup(info.minecraftVersion, loader.loader, loader.version.takeIf { it.isNotBlank() })
    }

    fun modsDirOf(version: Version) = File(version.getGameDir(), VersionFolders.MOD.folderName)

    /**
     * @param lacking who misses what, by id, as the game itself has told. Old mods do not write it down
     * @param limitMillis gives up after this time, but remembers how far it got
     * @return null if there was not enough time
     */
    suspend fun check(version: Version, lacking: List<Pair<String, String>> = emptyList(), limitMillis: Long = Long.MAX_VALUE): List<ModIssue>? {
        val setup = setupOf(version) ?: return emptyList()
        val mods = read(modsDirOf(version), limitMillis) ?: return null
        val issues = check(setup, mods)
        val told = lacking.groupBy({ it.second }, { it.first })
            .filterKeys { id -> mods.none { id in it.provides } && issues.none { it is ModIssue.Missing && it.id == id } }
            .map { (id, users) -> ModIssue.Missing(id, VersionRule.Any, mods.filter { it.id in users }) }
        return told + issues
    }

    /** What no mod can do without, by the names of their files */
    internal fun needsOf(setup: GameSetup, mods: List<ModFacts>): Map<String, List<String>> = mods.associate { mod ->
        val needs = setup.accepts.firstNotNullOfOrNull { mod.parts[it] }?.needs.orEmpty().map { it.id }
        mod.fileName to mods.filter { other -> other != mod && needs.any { it in other.provides } }.map { it.fileName }
    }.filterValues { it.isNotEmpty() }

    internal fun enabledMods(modsDir: File): List<File> =
        modsDir.listFiles().orEmpty().filter { it.isFile && it.extension.equals("jar", ignoreCase = true) }.sortedBy { it.name.lowercase() }

    @Serializable
    private data class Remembered(val size: Long, val modified: Long, val facts: ModFacts?)

    /** Reads the enabled mods. Files that have not changed since the last time are not opened again */
    internal suspend fun read(modsDir: File, limitMillis: Long = Long.MAX_VALUE): List<ModFacts>? = withContext(Dispatchers.IO) {
        val started = System.nanoTime()
        val cache = File(PathManager.DIR_CACHE, "mod_facts.json")
        val known = runCatching { GLOBAL_JSON.decodeFromString<Map<String, Remembered>>(cache.readText()) }.getOrDefault(emptyMap())
        val files = enabledMods(modsDir)
        val now = coroutineScope {
            files.chunked((files.size / 6).coerceAtLeast(1)).map { some ->
                async {
                    some.mapNotNull { file ->
                        val same = known[file.path]?.takeIf { it.size == file.length() && it.modified == file.lastModified() }
                        if (same == null && (System.nanoTime() - started) / 1_000_000 > limitMillis) return@mapNotNull null
                        file.path to (same ?: Remembered(file.length(), file.lastModified(), ModFactsReader.read(file)))
                    }
                }
            }.awaitAll().flatten().toMap()
        }
        val others = known.filterKeys { File(it).parentFile != modsDir && File(it).isFile }
        if (now.any { known[it.key] != it.value }) runCatching {
            cache.parentFile?.mkdirs()
            cache.writeText(GLOBAL_JSON.encodeToString(others + now))
        }.onFailure { Logger.warning(TAG, "Failed to remember the mods", it) }
        if (now.size < files.size) null else now.values.mapNotNull { it.facts }
    }

    fun check(setup: GameSetup, mods: List<ModFacts>): List<ModIssue> {
        val accepts = setup.accepts.ifEmpty { return emptyList() }
        val bridged = mods.flatMap { mod -> Bridges.filterKeys { it in mod.provides }.values }.toSet()
        //old Forge passes over files that it does not know, and some mods for it make use of a newer mod's file
        val skipsOthers = ModKind.OLD_FORGE in accepts
        val fitting = mutableMapOf<ModFacts, ModPart>()
        val issues = mutableListOf<ModIssue>()

        for (mod in mods) {
            val part = accepts.firstNotNullOfOrNull { mod.parts[it] }
            if (part != null) {
                fitting[mod] = part
                continue
            }
            if (mod.parts.keys.any { it in bridged }) continue
            //the same loader changed its files with 1.13, so this is about the version of the game
            val sameLoader = mod.parts.entries.firstOrNull { it.key.label == accepts.first().label }
            val wants = sameLoader?.value?.needs?.firstOrNull { it.id == "minecraft" }?.rule
            issues += when {
                sameLoader == null -> ModIssue.WrongLoader(mod, certain = !skipsOthers)
                else -> ModIssue.WrongGame(mod, wants?.toString() ?: if (sameLoader.key == ModKind.FORGE) "1.13+" else "1.12.2", certain = !skipsOthers)
            }
        }

        val owners = mutableMapOf<String, ModFacts>()
        fitting.keys.forEach { mod -> mod.provides.keys.forEach { owners.putIfAbsent(it, mod) } }
        val loaderNames = when (setup.loader) {
            ModLoader.QUILT -> setOf("quilt_loader")
            ModLoader.FORGE -> setOf("forge")
            ModLoader.NEOFORGE -> setOf("neoforge")
            else -> setOf("fabricloader", "fabric-loader")
        }
        val builtIn = loaderNames + setOf("java", "minecraft", "forge", "fabricloader", "fabric-loader", "mixinextras", "fml", "mcp")

        val missing = linkedMapOf<String, MutableList<Pair<ModFacts, VersionRule>>>()
        val oldLoader = linkedMapOf<String, MutableList<ModFacts>>()
        for ((mod, part) in fitting) {
            val game = part.needs.firstOrNull { it.id == "minecraft" && it.rule.allows(setup.minecraft) == false }
            if (game != null) {
                issues += ModIssue.WrongGame(mod, game.rule.toString(), certain = game.rule.style != VersionRule.Style.FAMILY)
                continue
            }
            for (need in part.needs) {
                val owner = owners[need.id]
                when {
                    need.id == "minecraft" -> Unit
                    need.id in loaderNames ->
                        if (need.rule.allows(setup.loaderVersion) == false) oldLoader.getOrPut(need.rule.toString(), ::mutableListOf) += mod
                    owner != null -> {
                        val has = owner.provides[need.id]
                        if (owner != mod && has != null && need.rule.allows(has) == false) {
                            issues += ModIssue.WrongDependency(mod, owner, need.id, has, need.rule)
                        }
                    }
                    need.id in builtIn -> Unit
                    else -> missing.getOrPut(need.id, ::mutableListOf) += mod to need.rule
                }
            }
            for (enemy in part.breaks) {
                val other = owners[enemy.id]?.takeIf { it != mod } ?: continue
                if (enemy.rule.isAny || enemy.rule.allows(other.provides[enemy.id]) == true) issues += ModIssue.Conflict(mod, other, enemy.id, enemy.rule)
            }
        }
        missing.forEach { (id, wanting) ->
            //the pickiest one decides
            val rule = wanting.map { it.second }.firstOrNull { !it.isAny } ?: VersionRule.Any
            issues += ModIssue.Missing(id, rule, wanting.map { it.first })
        }
        oldLoader.forEach { (wants, some) -> issues += ModIssue.OldLoader(some, wants) }

        fitting.keys.filter { it.id !in Nameless && it.id != it.fileName }.groupBy { it.id }.values.filter { it.size > 1 }.forEach { same ->
            val newest = same.maxWithOrNull(
                compareBy({ it.version?.let(ComparableVersion::parse) }, { it.fileName })
            ) ?: return@forEach
            //add-ons for old Forge often carry a copy of what another mod says about itself
            issues += ModIssue.Duplicate(newest, same - newest, certain = !skipsOthers || same.distinctBy { it.version }.size == same.size)
        }
        return issues.sortedBy { if (it.certain) 0 else 1 }
    }
}

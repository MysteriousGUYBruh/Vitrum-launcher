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

import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.mod.DISABLED_MOD_SUFFIX
import com.movtery.zalithlauncher.path.GLOBAL_JSON
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

private const val TAG = "ModHunter"

/**
 * Carries out a [ModHunt]. It survives everything that ends the launcher, because the player gets all mods
 * and worlds back only through this.
 */
object ModHunter {
    /**
     * Where the worlds are while mods are missing. A world that is opened without a mod loses everything
     * that came from this mod, for good.
     */
    internal const val WORLDS_AWAY = "saves - put away by Vitrum"

    @Serializable
    private data class Saved(val hunt: ModHunt, val gameDir: String)

    private val file get() = File(PathManager.DIR_FILES_PRIVATE, "mod_hunt.json")

    private fun load(): Saved? = file.takeIf { it.isFile }?.let {
        runCatching { GLOBAL_JSON.decodeFromString<Saved>(it.readText()) }
            .onFailure { e -> Logger.error(TAG, "The search is lost", e) }.getOrNull()
    }

    private fun save(saved: Saved): ModHunt {
        val next = File(file.path + ".new")
        next.writeText(GLOBAL_JSON.encodeToString(saved))
        check(next.renameTo(file)) { "Cannot save the search" }
        return saved.hunt
    }

    /** The search that is going on */
    suspend fun current(): ModHunt? = withContext(Dispatchers.IO) { load()?.hunt }

    /** @return null if there is nothing to choose from or the worlds could not be put away */
    suspend fun begin(version: Version): ModHunt? = withContext(Dispatchers.IO) {
        load()?.let { return@withContext it.hunt }
        begin(version.getVersionName(), version.getGameDir(), ModCheck.setupOf(version))
    }

    internal suspend fun begin(version: String, gameDir: File, setup: GameSetup?): ModHunt? = withContext(Dispatchers.IO) {
        val modsDir = File(gameDir, "mods")
        val mods = ModCheck.enabledMods(modsDir).map { it.name }
        if (mods.isEmpty()) return@withContext null
        val needs = setup?.let { ModCheck.needsOf(it, ModCheck.read(modsDir).orEmpty()) }.orEmpty()
        bringWorldsBack(gameDir)
        //saved first: whatever happens from here on can be undone
        val hunt = save(Saved(ModHunt(version, mods, needs = needs), gameDir.path))
        val worlds = File(gameDir, "saves")
        if (worlds.isDirectory && !worlds.list().isNullOrEmpty() && !worlds.renameTo(File(gameDir, WORLDS_AWAY))) {
            file.delete()
            return@withContext null
        }
        hunt
    }

    /** Turns on the mods for the next start, unless the search is over */
    suspend fun nextRound(): ModHunt? = withContext(Dispatchers.IO) {
        val saved = load() ?: return@withContext null
        val hunt = saved.hunt.next()
        hunt.testing?.takeIf { hunt.outcome == null }?.let { turnOn(saved, it) }
        settle(saved.copy(hunt = hunt))
    }

    /** @param broken whether the problem was there */
    suspend fun answer(broken: Boolean): ModHunt? = withContext(Dispatchers.IO) {
        val saved = load() ?: return@withContext null
        if (saved.hunt.waiting) settle(saved.copy(hunt = saved.hunt.result(broken))) else saved.hunt
    }

    /**
     * The game has crashed. Finds out whether that says anything about the suspects, because without half
     * of the mods the other half may miss something.
     */
    suspend fun crashed(finding: CrashFinding, log: String): ModHunt? = withContext(Dispatchers.IO) {
        val saved = load() ?: return@withContext null
        val hunt = saved.hunt
        if (!hunt.waiting || finding.cause == CrashCause.CLOSED) return@withContext hunt
        settle(saved.copy(hunt = learn(saved, finding, log) ?: hunt.result(broken = true)))
    }

    private fun learn(saved: Saved, finding: CrashFinding, log: String): ModHunt? {
        val hunt = saved.hunt
        val modsDir = File(saved.gameDir, "mods")
        val off = hunt.all - hunt.testing.orEmpty().toSet()
        fun fileOf(name: String) = File(modsDir, name).takeIf { it.isFile } ?: File(modsDir, name + DISABLED_MOD_SUFFIX)
        val more = mutableMapOf<String, List<String>>()
        if (finding.missing.isNotEmpty()) {
            val facts = hunt.all.associateWith { ModFactsReader.read(fileOf(it)) }
            finding.missing.forEach { (user, wanted) ->
                val library = off.firstOrNull { wanted in facts[it]?.provides.orEmpty() } ?: return@forEach
                facts.filterValues { it?.id == user }.keys.forEach { more.merge(it, listOf(library), List<String>::plus) }
            }
        } else {
            //nobody knows who was looking for them, so everyone gets them
            val lost = CrashDoctor.lostClasses(log).takeLast(20).ifEmpty { return null }
            val libraries = off.filter { CrashDoctor.contains(fileOf(it), lost) != null }
            if (libraries.isNotEmpty()) hunt.all.forEach { more[it] = libraries }
        }
        return hunt.learned(more)
    }

    /** With the search over, everything is as it was before */
    private fun settle(saved: Saved): ModHunt {
        if (saved.hunt.outcome != null) restore(saved)
        return save(saved)
    }

    private fun turnOn(saved: Saved, mods: List<String>) {
        val modsDir = File(saved.gameDir, "mods")
        for (name in saved.hunt.all) {
            val on = File(modsDir, name)
            val off = File(modsDir, name + DISABLED_MOD_SUFFIX)
            if (name in mods) { if (!on.exists() && off.exists()) off.renameTo(on) }
            else if (on.exists()) on.renameTo(off)
        }
    }

    private fun restore(saved: Saved) {
        turnOn(saved, saved.hunt.all)
        bringWorldsBack(File(saved.gameDir))
    }

    /** @param turnOff leaves out the mods that were found */
    suspend fun finish(turnOff: Boolean) = withContext(Dispatchers.IO) {
        val saved = load() ?: return@withContext
        restore(saved)
        if (turnOff && saved.hunt.outcome == ModHunt.Outcome.FOUND) turnOn(saved, saved.hunt.all - saved.hunt.suspects.toSet())
        file.delete()
    }

    /** Also cleans up after a search that got lost */
    internal fun bringWorldsBack(gameDir: File) {
        val away = File(gameDir, WORLDS_AWAY)
        if (!away.isDirectory) return
        val worlds = File(gameDir, "saves")
        if (worlds.list().isNullOrEmpty()) {
            worlds.delete()
            if (away.renameTo(worlds)) return
        }
        worlds.mkdirs()
        away.listFiles().orEmpty().forEach { world ->
            //the player may have made a new world with the same name for the search
            val target = generateSequence(1) { it + 1 }.map { File(worlds, if (it == 1) world.name else "${world.name} ($it)") }.first { !it.exists() }
            if (!world.renameTo(target)) Logger.error(TAG, "Cannot bring back ${world.name}")
        }
        if (away.list().isNullOrEmpty()) away.delete()
    }

    suspend fun tidy(gameDirs: List<File>) = withContext(Dispatchers.IO) {
        if (!file.exists()) gameDirs.distinct().forEach(::bringWorldsBack)
    }
}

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

import com.movtery.zalithlauncher.game.version.mod.DISABLED_MOD_SUFFIX
import com.movtery.zalithlauncher.path.GLOBAL_CLIENT
import com.movtery.zalithlauncher.path.GLOBAL_JSON
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.utils.logging.Logger
import com.movtery.zalithlauncher.utils.network.safeBodyAsText
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import io.ktor.utils.io.jvm.javaio.toInputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

private const val TAG = "ModFixer"
private const val API = "https://api.modrinth.com/v2"

/** Downloads to try before giving up on a missing mod */
private const val MAX_TRIES = 4

/** What a mod needs may need something itself */
private const val COMPLETING_ROUNDS = 3

@Serializable
internal class FoundFile(val url: String, val filename: String, val primary: Boolean = false, val size: Long = 0L, val hashes: Map<String, String> = emptyMap())

@Serializable
internal class FoundDependency(
    @SerialName("project_id") val project: String? = null,
    @SerialName("dependency_type") val type: String = ""
)

@Serializable
internal class FoundVersion(
    @SerialName("version_type") val type: String = "release",
    val files: List<FoundFile> = emptyList(),
    val dependencies: List<FoundDependency> = emptyList()
) {
    val file: FoundFile? get() = files.firstOrNull { it.primary } ?: files.firstOrNull()
}

/** What has been done to the mods */
data class ModChange(val kind: Kind, val name: String) {
    enum class Kind { ADDED, REPLACED, TURNED_OFF }
}

/**
 * Repairs what [ModCheck] finds, with files from Modrinth. A file is only kept if it is the mod that was
 * asked for: the site goes by names and hashes, but what counts is what the mod says about itself.
 */
class ModFixer(private val setup: GameSetup, private val modsDir: File) {
    /** Ids whose page has another name */
    private val slugs = mapOf(
        "fabric" to "fabric-api", "cloth-config2" to "cloth-config", "cloth_config" to "cloth-config",
        "architectury" to "architectury-api", "quilted_fabric_api" to "qsl", "yet_another_config_lib_v3" to "yacl",
        "yet-another-config-lib" to "yacl", "kotlinforforge" to "kotlin-for-forge", "playeranimator" to "playeranimator",
        "bookshelf" to "bookshelf-lib", "puzzleslib" to "puzzles-lib", "trinkets" to "trinkets", "owo" to "owo-lib"
    )

    fun turnOff(files: List<String>): Boolean = files.map { name ->
        val file = File(modsDir, name)
        !file.isFile || file.renameTo(File(modsDir, name + DISABLED_MOD_SUFFIX))
    }.all { it }

    /**
     * @return null if there is no way to fix [issue]
     * @throws IOException if Modrinth cannot be reached
     */
    suspend fun fix(issue: ModIssue): ModChange? = when (issue) {
        is ModIssue.WrongGame -> replace(issue.mod)
        is ModIssue.WrongLoader -> replace(issue.mod)
        is ModIssue.WrongDependency -> replace(issue.other) { issue.wants.allows(it.provides[issue.id]) != false }
        is ModIssue.Conflict -> if (issue.broken.isAny) null else replace(issue.other) { issue.broken.allows(it.provides[issue.id]) == false }
        is ModIssue.Missing -> add(issue)
        is ModIssue.Duplicate -> if (turnOff(issue.files)) ModChange(ModChange.Kind.TURNED_OFF, issue.files.joinToString()) else null
        is ModIssue.OldLoader -> null
    }

    private fun fits(facts: ModFacts): Boolean {
        val part = setup.accepts.firstNotNullOfOrNull { facts.parts[it] } ?: return false
        return part.needs.none { it.id == "minecraft" && it.rule.style != VersionRule.Style.FAMILY && it.rule.allows(setup.minecraft) == false }
    }

    /** The same mod for this version of the game, recognized by its hash */
    private suspend fun replace(mod: ModFacts, accept: (ModFacts) -> Boolean = { true }): ModChange? {
        val old = File(modsDir, mod.fileName)
        val hash = withContext(Dispatchers.IO) { sha1(old) }
        val answer = quietly {
            GLOBAL_JSON.decodeFromString<Map<String, FoundVersion>>(
                GLOBAL_CLIENT.post("$API/version_files/update") {
                    contentType(ContentType.Application.Json)
                    setBody(GLOBAL_JSON.encodeToString(UpdateRequest(listOf(hash), "sha1", listOf(setup.slug), listOf(setup.minecraft))))
                }.safeBodyAsText()
            )
        }
        val file = answer?.get(hash)?.file ?: return null
        if (file.hashes["sha1"] == hash) return null
        val installed = install(file, replaced = old) { it.id == mod.id && fits(it) && accept(it) }
        return installed?.let { ModChange(ModChange.Kind.REPLACED, it.name) }
    }

    private suspend fun add(issue: ModIssue.Missing): ModChange? {
        val known = issue.mods.firstNotNullOfOrNull { mod -> projectsNeededBy(File(modsDir, mod.fileName)).takeIf { it.isNotEmpty() } }.orEmpty()
        val names = listOfNotNull(slugs[issue.id], issue.id, issue.id.replace('_', '-')).distinct()
        var tries = 0
        for (project in names + known) {
            val file = newest(project)?.file ?: continue
            if (tries++ == MAX_TRIES) break
            val installed = install(file) { facts ->
                issue.id in facts.provides && fits(facts) && issue.wants.allows(facts.provides[issue.id]) != false
            }
            if (installed != null) return ModChange(ModChange.Kind.ADDED, installed.name)
        }
        return null
    }

    /**
     * Adds the [performanceMods] that exist for this setup, and what they need to run
     * @return the names of the new mods, empty if there was nothing to add
     */
    suspend fun addPerformanceMods(): List<String> {
        val before = ModCheck.enabledMods(modsDir).map { it.name }.toSet()
        val present = ModCheck.read(modsDir).orEmpty().flatMapTo(HashSet()) { it.provides.keys + it.id }

        suspend fun add(project: String) {
            val version = newest(project, releaseOnly = true) ?: return
            val facts = install(version.file ?: return) { it.id !in present && fits(it) } ?: return
            present += facts.provides.keys + facts.id
            version.dependencies.filter { it.type == "required" }.mapNotNull { it.project }.forEach { add(it) }
        }

        try {
            //asked again for each one, because the first renderer rules out the others
            performanceMods.forEach { mod -> if (mod in wantedPerformanceMods(present)) add(mod.slug) }
            completeNewMods(before)
        } catch (e: Exception) {
            //half of them could keep the game from starting
            withContext(NonCancellable + Dispatchers.IO) { newMods(before).forEach { it.delete() } }
            throw e
        }
        val added = newMods(before).map { it.name }.toSet()
        return ModCheck.read(modsDir).orEmpty().filter { it.fileName in added }.map { it.name }
    }

    private fun newMods(before: Set<String>) = ModCheck.enabledMods(modsDir).filter { it.name !in before }

    /** The site does not know everything that a mod needs, the mods themselves do. Those that stay unhappy go again */
    private suspend fun completeNewMods(before: Set<String>) {
        suspend fun issues(): List<ModIssue> {
            val new = newMods(before).map { it.name }.toSet()
            return ModCheck.check(setup, ModCheck.read(modsDir).orEmpty()).filter { issue -> issue.files.any { it in new } }
        }
        repeat(COMPLETING_ROUNDS) {
            val missing = issues().filterIsInstance<ModIssue.Missing>().ifEmpty { return@repeat }
            missing.forEach { fix(it) }
        }
        repeat(COMPLETING_ROUNDS) {
            val unhappy = issues().flatMap { it.files }.filter { it !in before }.distinct()
            unhappy.forEach { name ->
                Logger.warning(TAG, "$name does not fit in here")
                File(modsDir, name).delete()
            }
        }
    }

    private suspend fun projectsNeededBy(mod: File): List<String> = quietly {
        val hash = withContext(Dispatchers.IO) { sha1(mod) }
        GLOBAL_JSON.decodeFromString<FoundVersion>(GLOBAL_CLIENT.get("$API/version_file/$hash?algorithm=sha1").safeBodyAsText())
            .dependencies.filter { it.type == "required" }.mapNotNull { it.project }
    }.orEmpty()

    private suspend fun newest(project: String, releaseOnly: Boolean = false): FoundVersion? = quietly {
        val loaders = if (setup.slug == "quilt") """["quilt","fabric"]""" else """["${setup.slug}"]"""
        val url = "$API/project/${project.encodeURLParameter()}/version?loaders=${loaders.encodeURLParameter()}" +
                "&game_versions=${"""["${setup.minecraft}"]""".encodeURLParameter()}"
        val versions = GLOBAL_JSON.decodeFromString<List<FoundVersion>>(GLOBAL_CLIENT.get(url).safeBodyAsText())
        versions.firstOrNull { it.type == "release" } ?: versions.firstOrNull().takeIf { !releaseOnly }
    }

    /** Nothing found is an ordinary answer here, no connection is not */
    private suspend fun <T> quietly(action: suspend () -> T): T? = try {
        action()
    } catch (e: ResponseException) {
        Logger.info(TAG, "Nothing found: ${e.response.status}")
        null
    } catch (e: SerializationException) {
        Logger.warning(TAG, "Unexpected answer", e)
        null
    }

    private suspend fun install(file: FoundFile, replaced: File? = null, accept: (ModFacts) -> Boolean): ModFacts? = withContext(Dispatchers.IO) {
        val name = file.filename.substringAfterLast('/').substringAfterLast('\\')
        if (!name.endsWith(".jar", ignoreCase = true) || !file.url.startsWith("https://")) return@withContext null
        val part = File(PathManager.DIR_CACHE, "mod_fix.jar")
        try {
            GLOBAL_CLIENT.prepareGet(file.url).execute { response ->
                part.outputStream().use { output -> response.bodyAsChannel().toInputStream().use { it.copyTo(output) } }
            }
            if (file.hashes["sha1"]?.equals(sha1(part), ignoreCase = true) != true) return@withContext null
            val facts = ModFactsReader.read(part)
            if (facts == null || !accept(facts)) return@withContext null
            val target = File(modsDir, name)
            if (target.exists() && target != replaced) return@withContext null
            if (replaced != null && !replaced.renameTo(File(replaced.path + DISABLED_MOD_SUFFIX))) return@withContext null
            modsDir.mkdirs()
            part.copyTo(target, overwrite = false)
            facts
        } finally {
            part.delete()
        }
    }

    private fun sha1(file: File): String {
        val digest = MessageDigest.getInstance("SHA-1")
        file.inputStream().use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    @Serializable
    private class UpdateRequest(
        val hashes: List<String>,
        val algorithm: String,
        val loaders: List<String>,
        @SerialName("game_versions") val games: List<String>
    )
}

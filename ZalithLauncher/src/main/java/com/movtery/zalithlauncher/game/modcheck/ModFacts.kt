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

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.stream.JsonReader
import com.moandjiezana.toml.Toml
import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.io.StringReader
import java.util.jar.Manifest
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import kotlinx.serialization.Serializable

private const val TAG = "ModFacts"

/** Mods inside of mods inside of mods */
private const val MAX_DEPTH = 3

/** What a file in the mods folder was made for. One file can be made for several */
enum class ModKind(val label: String) {
    FABRIC("Fabric"),
    QUILT("Quilt"),
    FORGE("Forge"),
    OLD_FORGE("Forge"),
    NEOFORGE("NeoForge")
}

@Serializable
data class ModNeed(val id: String, val rule: VersionRule)

@Serializable
data class ModPart(
    val needs: List<ModNeed> = emptyList(),
    /** Does not work together with these */
    val breaks: List<ModNeed> = emptyList()
)

/** What the check has to know about a mod, all of it told by the mod itself */
@Serializable
data class ModFacts(
    val fileName: String,
    val id: String,
    val name: String,
    val version: String?,
    val parts: Map<ModKind, ModPart>,
    /** Everything that is there once this mod is installed, with the version if it is known */
    val provides: Map<String, String?>
)

internal object ModFactsReader {
    private class Found {
        var id: String? = null
        var name: String? = null
        var version: String? = null
        val parts = linkedMapOf<ModKind, ModPart>()
        val provides = linkedMapOf<String, String?>()

        fun describe(id: String?, name: String?, version: String?) {
            if (id.isNullOrBlank()) return
            if (this.id == null) {
                this.id = id
                this.name = name?.takeIf { it.isNotBlank() && "\${" !in it }
                this.version = version
            }
            provides[id] = version
        }
    }

    /** @return null if the file says nothing about itself */
    fun read(file: File): ModFacts? = runCatching {
        ZipFile(file).use { zip ->
            val files = object : Files {
                override fun open(name: String): InputStream? = zip.getEntry(name)?.let(zip::getInputStream)
            }
            val found = Found()
            read(files, found, depth = 0)
            if (found.parts.isEmpty()) return null
            val id = found.id ?: file.name
            ModFacts(file.name, id, found.name ?: found.id ?: file.name.substringBeforeLast('.'), found.version, found.parts, found.provides)
        }
    }.onFailure { Logger.warning(TAG, "Cannot read ${file.name}", it) }.getOrNull()

    private interface Files {
        fun open(name: String): InputStream?

        fun text(name: String): String? = open(name)?.use { it.bufferedReader().readText().removePrefix("\uFEFF") }
    }

    private fun read(files: Files, found: Found, depth: Int) {
        fun attempt(what: String, action: () -> Unit) =
            runCatching(action).onFailure { Logger.debug(TAG, "Cannot read $what: ${it.message}") }

        attempt("fabric.mod.json") { files.text("fabric.mod.json")?.let { fabric(json(it).asJsonObject, files, found, depth) } }
        attempt("quilt.mod.json") { files.text("quilt.mod.json")?.let { quilt(json(it).asJsonObject, files, found, depth) } }
        attempt("mods.toml") { files.text("META-INF/mods.toml")?.let { toml(it, ModKind.FORGE, files, found) } }
        attempt("neoforge.mods.toml") { files.text("META-INF/neoforge.mods.toml")?.let { toml(it, ModKind.NEOFORGE, files, found) } }
        files.text("mcmod.info")?.let { text ->
            found.parts[ModKind.OLD_FORGE] = ModPart()
            attempt("mcmod.info") { oldForge(json(text), found) }
        }
        attempt("jarjar") {
            files.text("META-INF/jarjar/metadata.json")?.let { text ->
                json(text).asJsonObject.getAsJsonArray("jars").orEmpty().forEach { nested(it.asJsonObject.string("path"), files, found, depth) }
            }
        }
    }

    private fun json(text: String): JsonElement = JsonParser.parseReader(JsonReader(StringReader(text)).apply { isLenient = true })

    private fun fabric(mod: JsonObject, files: Files, found: Found, depth: Int) {
        val version = mod.string("version")
        found.describe(mod.string("id"), mod.string("name"), version)
        mod.get("provides")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { found.provides[it.asString] = version }
        fun needs(key: String) = (mod.get(key) as? JsonObject)?.entrySet().orEmpty()
            .map { (id, rule) -> ModNeed(id, VersionRule(VersionRule.Style.FABRIC, rule.texts())) }
        found.parts[ModKind.FABRIC] = ModPart(needs("depends"), needs("breaks"))
        mod.get("jars")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { nested(it.asJsonObject.string("file"), files, found, depth) }
    }

    private fun quilt(mod: JsonObject, files: Files, found: Found, depth: Int) {
        val loader = mod.getAsJsonObject("quilt_loader")
        val version = loader.string("version")
        found.describe(loader.string("id"), (loader.get("metadata") as? JsonObject)?.string("name"), version)
        loader.get("provides")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach {
            (if (it.isJsonObject) it.asJsonObject.string("id") else it.asString)?.let { id -> found.provides[id] = version }
        }
        fun needs(key: String) = loader.get(key)?.takeIf { it.isJsonArray }?.asJsonArray.orEmpty().mapNotNull {
            if (!it.isJsonObject) return@mapNotNull if (it.isJsonPrimitive) ModNeed(it.asString, VersionRule.Any) else null
            val need = it.asJsonObject
            if (need.get("optional")?.asBoolean == true || need.get("unless") != null) return@mapNotNull null
            val versions = need.get("versions")
            //nested any and all, which hardly any mod uses, count as every version
            val texts = if (versions == null || versions.isJsonObject) emptyList() else versions.texts()
            ModNeed(need.string("id")?.substringAfter(':') ?: return@mapNotNull null, VersionRule(VersionRule.Style.FABRIC, texts))
        }
        found.parts[ModKind.QUILT] = ModPart(needs("depends"), needs("breaks"))
        loader.get("jars")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { nested(it.asString, files, found, depth) }
    }

    @Suppress("UNCHECKED_CAST")
    private fun toml(text: String, kind: ModKind, files: Files, found: Found) {
        val content = Toml().read(text).toMap()
        val jarVersion by lazy {
            files.open("META-INF/MANIFEST.MF")?.use { Manifest(it).mainAttributes.getValue("Implementation-Version") }
        }
        val mods = content["mods"] as? List<Map<String, Any?>> ?: emptyList()
        mods.forEach { mod ->
            val version = (mod["version"] as? String)?.let { if (it == "\${file.jarVersion}") jarVersion else it }
            found.describe(mod["modId"] as? String, mod["displayName"] as? String, version)
            (mod["provides"] as? List<*>)?.forEach { found.provides[it.toString()] = version }
        }
        val dependencies = when (val value = content["dependencies"]) {
            is Map<*, *> -> value.values.filterIsInstance<List<Map<String, Any?>>>().flatten()
            is List<*> -> value as List<Map<String, Any?>>
            else -> emptyList()
        }
        //for clients only, a phone is no server
        val wanted = dependencies.filter { (it["side"] as? String)?.uppercase() != "SERVER" }
        fun need(map: Map<String, Any?>) = (map["modId"] as? String)?.let {
            ModNeed(it, VersionRule(VersionRule.Style.MAVEN, listOf((map["versionRange"] as? String).orEmpty())))
        }
        fun type(map: Map<String, Any?>) = (map["type"] as? String)?.lowercase()
        found.parts[kind] = ModPart(
            needs = wanted.filter { type(it)?.let { type -> type == "required" } ?: (it["mandatory"] == true) }.mapNotNull(::need),
            breaks = wanted.filter { type(it) == "incompatible" }.mapNotNull(::need)
        )
    }

    private fun oldForge(info: JsonElement, found: Found) {
        val mods = if (info.isJsonArray) info.asJsonArray else info.asJsonObject.getAsJsonArray("modList")
        val games = mutableListOf<String>()
        mods.map { it.asJsonObject }.forEach { mod ->
            found.describe(mod.string("modid"), mod.string("name"), mod.string("version")?.takeIf { "\${" !in it && "@" !in it })
            mod.string("mcversion")?.takeIf { it.any(Char::isDigit) }?.let(games::add)
        }
        //what else is in there is only shown to the player and rarely true
        val needs = if (games.isEmpty()) emptyList() else listOf(ModNeed("minecraft", VersionRule(VersionRule.Style.FAMILY, games.distinct())))
        found.parts[ModKind.OLD_FORGE] = ModPart(needs)
    }

    /** Only counts what the mod brings along, the loader sorts out the rest */
    private fun nested(path: String?, files: Files, found: Found, depth: Int) {
        if (path == null || depth >= MAX_DEPTH) return
        runCatching {
            val interesting = setOf("fabric.mod.json", "quilt.mod.json", "META-INF/mods.toml", "META-INF/neoforge.mods.toml", "META-INF/MANIFEST.MF", "META-INF/jarjar/metadata.json")
            val entries = mutableMapOf<String, ByteArray>()
            ZipInputStream(files.open(path) ?: return).use { zip ->
                generateSequence { zip.nextEntry }.forEach {
                    if (it.name in interesting || it.name.endsWith(".jar")) entries[it.name] = zip.readBytes()
                }
            }
            val inner = Found()
            read(object : Files {
                override fun open(name: String): InputStream? = entries[name]?.let(::ByteArrayInputStream)
            }, inner, depth + 1)
            inner.provides.forEach { (id, version) -> found.provides.putIfAbsent(id, version) }
        }.onFailure { Logger.debug(TAG, "Cannot read $path: ${it.message}") }
    }

    private fun JsonObject.string(key: String): String? = get(key)?.takeIf { it.isJsonPrimitive }?.asString

    private fun JsonElement.texts(): List<String> =
        if (isJsonArray) asJsonArray.filter { it.isJsonPrimitive }.map { it.asString } else if (isJsonPrimitive) listOf(asString) else emptyList()

    private fun com.google.gson.JsonArray?.orEmpty(): Iterable<JsonElement> = this ?: emptyList()
}

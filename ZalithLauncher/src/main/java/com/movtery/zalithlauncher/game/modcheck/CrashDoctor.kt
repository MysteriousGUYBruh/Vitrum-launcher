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

import java.io.File
import java.util.zip.ZipFile

enum class CrashCause {
    /** It was on its way out anyway */
    CLOSED,
    MISSING_MOD, WRONG_MOD_VERSION, DUPLICATE_MOD, INCOMPATIBLE_MODS,
    OUT_OF_MEMORY, TOO_MUCH_MEMORY, NO_SPACE,
    WRONG_JAVA, BAD_ARGUMENT, BROKEN_FILE,
    MOD, WORLD, RENDERER, UNKNOWN
}

/**
 * Why the game crashed
 * @param details what the text about it needs: names, numbers
 * @param files mods that could be turned off to get rid of it
 * @param missing who misses what, by id
 */
data class CrashFinding(
    val cause: CrashCause,
    val details: List<String> = emptyList(),
    val files: List<String> = emptyList(),
    val missing: List<Pair<String, String>> = emptyList()
)

/** Reads what the game left behind and says what it means */
object CrashDoctor {
    private const val LOG_LIMIT = 6L * 1024 * 1024

    /** Everything that is not a mod */
    private val Platform = listOf(
        "java.", "javax.", "jdk.", "sun.", "com.sun.", "kotlin.", "kotlinx.", "scala.", "groovy.",
        "net.minecraft.", "com.mojang.", "net.minecraftforge.", "net.neoforged.", "cpw.mods.", "net.fabricmc.loader.",
        "net.fabricmc.devlaunchinjector.", "org.quiltmc.loader.", "org.spongepowered.", "org.objectweb.", "com.llamalad7.",
        "org.lwjgl.", "com.google.", "com.github.benmanes.", "org.apache.", "org.slf4j.", "it.unimi.", "io.netty.", "oshi.", "org.joml.",
        "paulscode.", "git.artdeell.", "net.kdt.", "ca.weblite."
    )

    fun diagnose(log: File, gameDir: File?): CrashFinding {
        val text = readEnd(log)
        val report = gameDir?.let { File(it, "crash-reports") }?.listFiles().orEmpty()
            .filter { it.extension == "txt" && it.lastModified() >= log.lastModified() - 5 * 60_000L }
            .maxByOrNull { it.lastModified() }?.let(::readEnd)
        val mods = gameDir?.let { ModCheck.enabledMods(File(it, "mods")) }.orEmpty()
        return diagnose(text, report, mods)
    }

    internal fun readEnd(file: File): String = runCatching {
        file.inputStream().use { input ->
            val skipped = (file.length() - LOG_LIMIT).coerceAtLeast(0L)
            input.skip(skipped)
            input.bufferedReader().readText()
        }
    }.getOrDefault("")

    fun diagnose(log: String, report: String?, mods: List<File>): CrashFinding {
        val all = if (report == null) log else log + "\n" + report
        return closing(log, report) ?: environment(all) ?: dependencies(all) ?: memory(all) ?: brokenFile(all, mods)
        ?: mixin(all, mods) ?: suspects(report ?: lastException(log), mods) ?: renderer(all) ?: world(report)
        ?: CrashFinding(CrashCause.UNKNOWN)
    }

    private fun closing(log: String, report: String?): CrashFinding? {
        val end = log.lines().takeLast(200).joinToString("\n")
        val crashed = report != null || "Minecraft Crash Report" in log || "Game crashed!" in log || "This crash report has been saved" in log
        return if (!crashed && "]: Stopping!" in end) CrashFinding(CrashCause.CLOSED) else null
    }

    private fun environment(text: String): CrashFinding? {
        if ("No space left on device" in text || "ENOSPC" in text) return CrashFinding(CrashCause.NO_SPACE)
        Regex("Unrecognized (?:VM )?option:? '?([^\\s']+)").find(text)?.let {
            return CrashFinding(CrashCause.BAD_ARGUMENT, listOf(it.groupValues[1]))
        }
        val tooMuch = listOf("Could not reserve enough space", "Invalid maximum heap size", "Failed to reserve memory", "unable to create native thread", "unable to create new native thread")
        if (tooMuch.any { it in text }) return CrashFinding(CrashCause.TOO_MUCH_MEMORY)
        Regex("UnsupportedClassVersionError.{0,400}?class file version (\\d+).{0,300}?up to (\\d+)", RegexOption.DOT_MATCHES_ALL).find(text)?.let {
            //version 52 is Java 8
            val (needs, has) = it.destructured.toList().map { number -> (number.toInt() - 44).toString() }
            return CrashFinding(CrashCause.WRONG_JAVA, listOf(needs, has))
        }
        //what loads the mods up to 1.16 was written for Java 8
        if (Regex("cannot be cast to (?:class )?java\\.net\\.URLClassLoader").containsMatchIn(text)) {
            val has = Regex("Java Runtime: \\D*(\\d+)").find(text)?.groupValues?.get(1)
            return CrashFinding(CrashCause.WRONG_JAVA, listOf("8", has ?: "17"))
        }
        return null
    }

    private fun dependencies(text: String): CrashFinding? {
        val missing = linkedSetOf<Pair<String, String>>()
        //Fabric and Quilt
        Regex("Mod '[^']*' \\(([^)]+)\\)[^\\n]*? requires [^\\n]*? of (?:mod )?(?:'[^']*' \\()?([\\w-]+)\\)?, which is missing").findAll(text)
            .forEach { missing += it.groupValues[1] to it.groupValues[2] }
        //Forge since 1.13
        Regex("Mod ID: '([^']+)', Requested by: '([^']+)', Expected range: '[^']*', Actual version: '\\[MISSING]'").findAll(text)
            .forEach { missing += it.groupValues[2] to it.groupValues[1] }
        //Forge up to 1.12.2
        Regex("Mod (\\S+) \\([^\\n]*?\\) requires (?:mods )?\\[([^\\n]+?)](?: to be available|\\s*\\n|$)").findAll(text).forEach { match ->
            Regex("(?:^|, )([\\w|-]+)(?=@|,|$)").findAll(match.groupValues[2]).forEach { missing += match.groupValues[1] to it.groupValues[1] }
        }
        if (missing.isNotEmpty()) return CrashFinding(
            CrashCause.MISSING_MOD,
            listOf(missing.map { it.second }.distinct().joinToString(), missing.map { it.first }.distinct().joinToString()),
            missing = missing.toList()
        )
        Regex("Mod '([^']*)' \\(([^)]+)\\)[^\\n]*? requires ([^\\n]*?) of (?:mod )?(?:'([^']*)' \\()?([\\w-]+)\\)?, but only the wrong version is present: ([^!\\n]+)").find(text)?.let {
            val (name, _, wants, otherName, otherId, has) = it.destructured
            return CrashFinding(CrashCause.WRONG_MOD_VERSION, listOf(name, otherName.ifEmpty { otherId }, wants, has))
        }
        Regex("Mod ID: '([^']+)', Requested by: '([^']+)', Expected range: '([^']*)', Actual version: '([^']*)'").find(text)?.let {
            val (other, name, wants, has) = it.destructured
            return CrashFinding(CrashCause.WRONG_MOD_VERSION, listOf(name, other, wants, has))
        }
        Regex("Mod '([^']*)' \\([^)]+\\)[^\\n]*? is incompatible with [^\\n]*?'([^']*)' \\(").find(text)?.let {
            return CrashFinding(CrashCause.INCOMPATIBLE_MODS, it.destructured.toList())
        }
        if (listOf("DuplicateModsFoundException", "Found a duplicate mod", "Found duplicate mods", "DuplicateModsException").any { it in text }) {
            val name = Regex("[Dd]uplicate mods? (?:found: )?'?([\\w-]+)'? (?:at|in|from)|Mod ID: '([\\w-]+)' from mod files").find(text)
                ?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }
            return CrashFinding(CrashCause.DUPLICATE_MOD, listOfNotNull(name))
        }
        return null
    }

    private fun memory(text: String): CrashFinding? =
        if (Regex("OutOfMemoryError: (Java heap space|GC overhead|Metaspace)").containsMatchIn(text)) CrashFinding(CrashCause.OUT_OF_MEMORY) else null

    private fun brokenFile(text: String, mods: List<File>): CrashFinding? {
        val signs = listOf("ZipException", "ZipError", "END header not found", "error in opening zip file", "invalid LOC header", "invalid CEN header")
        val lines = text.lines()
        val at = lines.indexOfLast { line -> signs.any { it in line } }.takeIf { it >= 0 } ?: return null
        //a loader that finds such a file goes on without it in some versions, so the name has to be one of the mods
        val near = lines.subList((at - 3).coerceAtLeast(0), (at + 4).coerceAtMost(lines.size)).joinToString("\n")
        val broken = mods.filter { it.name in near && !opens(it) }.ifEmpty { mods.filter { !opens(it) } }.ifEmpty { return null }
        return CrashFinding(CrashCause.BROKEN_FILE, listOf(broken.joinToString { it.name }), broken.map { it.name })
    }

    private fun opens(file: File) = runCatching { ZipFile(file).use { it.entries().hasMoreElements() } }.getOrDefault(false)

    private fun mixin(text: String, mods: List<File>): CrashFinding? {
        val failure = Regex("(?:Mixin apply (?:for mod (\\S+) )?failed|MixinApplyError|InvalidInjectionException|InjectionError|MixinTransformerError)[^\\n]*").findAll(text).lastOrNull() ?: return null
        val near = text.substring(failure.range.first, (failure.range.last + 3000).coerceAtMost(text.length))
        Regex("(?:for mod|from mod) ([a-z0-9_-]+)").find(near)?.let { modById(it.groupValues[1], mods) }?.let { return it }
        val config = Regex("([\\w./-]*mixins?[\\w./-]*\\.json|[\\w./-]+\\.mixins?\\.json)").find(near)?.value ?: return null
        val file = mods.firstOrNull { contains(it, listOf(config)) != null } ?: return null
        return blame(file)
    }

    /** Classes that somebody was looking for in vain */
    fun lostClasses(text: String): List<String> =
        Regex("(?:NoClassDefFoundError|ClassNotFoundException): ([\\w/.$]+)").findAll(text).map { it.groupValues[1].replace('.', '/') + ".class" }.distinct().toList()

    internal fun contains(file: File, names: List<String>): String? =
        runCatching { ZipFile(file).use { zip -> names.firstOrNull { zip.getEntry(it) != null } } }.getOrNull()

    private fun blame(file: File) = CrashFinding(CrashCause.MOD, listOf(ModFactsReader.read(file)?.name ?: file.name), listOf(file.name))

    private fun modById(id: String, mods: List<File>): CrashFinding? =
        mods.firstOrNull { ModFactsReader.read(it)?.id == id }?.let(::blame)

    /** From the last line that names an exception to the end of its stack */
    private fun lastException(log: String): String {
        val lines = log.lines()
        val last = lines.indexOfLast { it.trimStart().startsWith("at ") && '(' in it }.takeIf { it >= 0 && lines.size - it < 300 } ?: return ""
        var first = last
        while (first > 0 && last - first < 400 && lines[first - 1].let { it.trimStart().startsWith("at ") || "Caused by:" in it || it.trimStart().startsWith("...") }) first--
        return lines.subList((first - 1).coerceAtLeast(0), last + 1).joinToString("\n")
    }

    /** The mod whose own code was running when it happened */
    private fun suspects(text: String, mods: List<File>): CrashFinding? {
        if (mods.isEmpty() || text.isEmpty()) return null
        Regex("Suspected Mods?: ([^\\n]+)").find(text)?.groupValues?.get(1)?.let { names ->
            Regex("\\(([\\w-]+)\\)").find(names)?.let { modById(it.groupValues[1], mods) }?.let { return it }
        }
        //what comes after the stack describes the phone and lists every mod
        val stack = text.substringBefore("-- System Details --").lines().map { it.trim() }.filter { it.startsWith("at ") }
        //the innermost cause is at the end
        val chain = text.substringBefore("-- System Details --").lastIndexOf("Caused by:")
        val ordered = if (chain < 0) stack else text.substring(chain).lines().map { it.trim() }.filter { it.startsWith("at ") } + stack
        for (frame in ordered.take(120)) {
            //a mod that changed a method of the game leaves its id in the name
            Regex("\\$[a-z]{3}\\d{3}\\$([a-z0-9_-]+)\\$").find(frame)?.let { modById(it.groupValues[1], mods) }?.let { return it }
            val name = frame.removePrefix("at ").substringBefore('(').substringBeforeLast('.').substringAfterLast('/')
            if ('.' !in name || Platform.any(name::startsWith)) continue
            val entry = name.replace('.', '/') + ".class"
            mods.firstOrNull { contains(it, listOf(entry)) != null }?.let { return blame(it) }
        }
        return null
    }

    private fun renderer(text: String): CrashFinding? {
        val library = Regex("#\\s+C\\s+\\[(lib[^+\\]]*(?:gl|GL|OSMesa|zink|vulkan|ltw|angle|gallium)[^+\\]]*)").find(text)?.groupValues?.get(1)
        val signs = listOf(
            "GLFW error 6554", "Failed to create window", "Pixel format not accelerated", "GL_OUT_OF_MEMORY", "Failed to compile shader",
            "Shader compile error", "Couldn't compile", "Error linking program", "There is no OpenGL context", "does not appear to support OpenGL"
        )
        if (library == null && signs.none { it in text }) return null
        return CrashFinding(CrashCause.RENDERER, listOfNotNull(library))
    }

    private fun world(report: String?): CrashFinding? {
        if (report == null || !Regex("Description: (Exception ticking world|Ticking [\\w ]+)").containsMatchIn(report)) return null
        val what = Regex("(?:Entity Type|Name|Block): (?:Block\\{)?([a-z0-9_]+:[a-z0-9_/]+)").find(report)?.groupValues?.get(1)
        return CrashFinding(CrashCause.WORLD, listOfNotNull(what))
    }
}

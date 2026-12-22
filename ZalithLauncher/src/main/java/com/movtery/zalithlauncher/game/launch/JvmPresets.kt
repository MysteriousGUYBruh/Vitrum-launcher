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

package com.movtery.zalithlauncher.game.launch

import com.movtery.zalithlauncher.setting.enums.PerformanceProfile
import java.io.File

private val GC_SELECTION = Regex("""-XX:\+Use\w*GC""")

/**
 * Builds the JVM arguments of a performance [profile].
 *
 * Flags already present in [current] always win: a user or manifest that selects its own collector
 * gets no collector tuning at all, and single flags are never set twice.
 *
 * @param heapMb size of the Java heap
 * @param bigCores number of cores outside the slowest cluster
 */
internal fun buildJvmPreset(
    profile: PerformanceProfile,
    javaVersion: Int,
    is64Bit: Boolean,
    heapMb: Int,
    bigCores: Int,
    current: List<String>,
): List<String> {
    //the 32-bit runtimes ship a client VM without G1
    if (profile == PerformanceProfile.STOCK || !is64Bit || javaVersion < 8) return emptyList()

    val flags = buildList {
        add("-XX:+UnlockExperimentalVMOptions")
        add("-XX:+IgnoreUnrecognizedVMOptions")
        //hsperfdata is an mmapped file, flushing it can stall every thread
        add("-XX:+PerfDisableSharedMem")

        if (current.none { GC_SELECTION.matches(it) }) {
            add("-XX:+UseG1GC")
            add("-XX:+ParallelRefProcEnabled")
            //keeps System.gc() calls from mods from stopping the world, direct buffers are still freed
            add("-XX:+ExplicitGCInvokesConcurrent")
            //chunk and texture arrays must stay below half a region
            add("-XX:G1HeapRegionSize=${if (heapMb >= 2048) 8 else 4}M")
            //A small young generation with early marking. Larger ones collect less often, but on heaps
            //this small they end in full collections, which freeze Java 8 for up to a second.
            add("-XX:MaxGCPauseMillis=35")
            add("-XX:G1NewSizePercent=15")
            add("-XX:G1ReservePercent=20")
            add("-XX:InitiatingHeapOccupancyPercent=30")
            //a pause lasts as long as its slowest worker, so leave the little cores out
            val workers = bigCores.coerceIn(2, 8)
            add("-XX:ParallelGCThreads=$workers")
            add("-XX:ConcGCThreads=${(workers / 3).coerceAtLeast(1)}")
        }
        //4 bytes less per object
        if (profile == PerformanceProfile.PERFORMANCE && javaVersion >= 25) add("-XX:+UseCompactObjectHeaders")
    }

    val taken = current.mapNotNullTo(HashSet()) { it.vmFlagName() }
    return flags.filter { it.vmFlagName() !in taken }
}

/** `-XX:+Name`, `-XX:-Name` and `-XX:Name=value` all map to `Name` */
private fun String.vmFlagName(): String? =
    if (startsWith("-XX:")) removePrefix("-XX:").trimStart('+', '-').substringBefore('=') else null

/** Heap size from the last `-Xmx…M`, the only form the launcher itself writes */
internal fun List<String>.heapSizeMb(): Int =
    lastOrNull { it.startsWith("-Xmx") && it.endsWith("M") }
        ?.removePrefix("-Xmx")?.removeSuffix("M")?.toIntOrNull() ?: 0

/** Number of CPU cores that are faster than the slowest cluster; all cores if they are equal */
internal fun countBigCores(cpuRoot: File = File("/sys/devices/system/cpu")): Int {
    val total = Runtime.getRuntime().availableProcessors()
    val speeds = (0 until total).mapNotNull { core ->
        runCatching {
            File(cpuRoot, "cpu$core/cpufreq/cpuinfo_max_freq").readText().trim().toLong()
        }.getOrNull()
    }
    val slowest = speeds.minOrNull() ?: return total
    return speeds.count { it > slowest }.takeIf { it > 0 } ?: total
}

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

/**
 * A mod that makes the game faster without changing how it plays
 * @param slug its page on Modrinth
 * @param rivals ids of mods that do the same or do not get along with it
 */
internal class PerformanceMod(val slug: String, val rivals: Set<String>)

private val renderers = setOf(
    "sodium", "embeddium", "rubidium", "magnesium", "vintagium", "relictium", "celeritas", "nothirium",
    "vulkanmod", "optifine", "optifabric", "optifine-installed", "canvas"
)

/**
 * The launcher cannot change how many calls the game sends to the graphics chip, these mods can. The ones that
 * exist for the loader and the version of the game are taken, so there is one renderer for each of them.
 */
internal val performanceMods = listOf(
    //draws a whole region of chunks with one call instead of one for each chunk and layer
    PerformanceMod("sodium", renderers),
    PerformanceMod("embeddium", renderers),
    PerformanceMod("relictium", renderers),
    //collects the text, the items and the interface into a few calls
    PerformanceMod("immediatelyfast", setOf("immediatelyfast")),
    //leaves out what is hidden behind walls
    PerformanceMod("entityculling", setOf("entityculling")),
    //leaves out the faces between leaves, which are drawn over each other otherwise
    PerformanceMod("moreculling", setOf("moreculling")),
    //less memory, so it is tidied up less often
    PerformanceMod("ferrite-core", setOf("ferritecore", "ferrite-core")),
    //faster game logic, which shares the processor with the frames
    PerformanceMod("lithium", setOf("lithium", "radium", "canary"))
)

/** Those that are worth asking for, given the ids that are there already */
internal fun wantedPerformanceMods(present: Set<String>): List<PerformanceMod> =
    performanceMods.filter { mod -> mod.rivals.none { it in present } }

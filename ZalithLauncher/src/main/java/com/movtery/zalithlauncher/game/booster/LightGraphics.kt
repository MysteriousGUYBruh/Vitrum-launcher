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

package com.movtery.zalithlauncher.game.booster

import com.movtery.zalithlauncher.game.launch.MCOptions
import com.movtery.zalithlauncher.path.GLOBAL_JSON
import com.movtery.zalithlauncher.setting.GameSettings
import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.File
import kotlinx.serialization.Serializable

private const val TAG = "LightGraphics"

@Serializable
internal data class ChangedOption(val before: String, val after: String)

/**
 * What to turn down in Minecraft's options.txt, by option. Only options that the version of the game
 * has written itself, their names and values have changed a lot over the years.
 */
internal fun lightGraphics(get: (String) -> String?): Map<String, ChangedOption> = buildMap {
    fun change(key: String, to: (String) -> String?) {
        val before = get(key) ?: return
        val after = to(before) ?: return
        if (after != before) put(key, ChangedOption(before, after))
    }
    fun atMost(limit: Int): (String) -> String? = { value -> value.toIntOrNull()?.let { minOf(it, limit).toString() } }
    fun off(value: String): String? = if (value == "true") "false" else null

    change("renderDistance", atMost(6))
    //until 1.6: 0 far, 1 normal, 2 short, 3 tiny
    change("viewDistance") { value -> value.toIntOrNull()?.let { maxOf(it, 2).toString() } }
    change("simulationDistance", atMost(5))
    change("entityDistanceScaling") { value -> value.toDoubleOrNull()?.takeIf { it > 0.75 }?.let { "0.75" } }
    change("fancyGraphics", ::off)
    change("graphicsMode", atMost(0))
    change("ao") { value -> if (value.toIntOrNull() != null) "0" else off(value) }
    change("particles") { value -> value.toIntOrNull()?.let { "2" } }
    change("clouds", ::off)
    change("renderClouds") { value -> if (value.startsWith('"')) "\"false\"" else "false" }
    change("entityShadows", ::off)
    change("biomeBlendRadius", atMost(0))
    change("enableVsync", ::off)
}

/**
 * Turns the graphics down before a game starts, or gives back what the player had before.
 * Whatever the player changes in the game afterwards stays.
 */
fun MCOptions.applyLightGraphics(gameDir: File) {
    val store = File(gameDir, ".vitrum-graphics.json")
    val changed = runCatching {
        GLOBAL_JSON.decodeFromString<Map<String, ChangedOption>>(store.readText())
    }.getOrDefault(emptyMap())

    runCatching {
        if (GameSettings.boosterLightGraphics.getValue()) {
            val new = lightGraphics(::get).filterKeys { it !in changed }
            if (new.isEmpty()) return
            store.writeText(GLOBAL_JSON.encodeToString(changed + new))
            new.forEach { (key, option) -> set(key, option.after) }
        } else if (changed.isNotEmpty()) {
            changed.forEach { (key, option) -> if (get(key) == option.after) set(key, option.before) }
            store.delete()
        }
    }.onFailure { Logger.warning(TAG, "Failed to change the graphics", it) }
}

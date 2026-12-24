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

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.setting.GameSettings
import com.movtery.zalithlauncher.setting.RendererSettings
import com.movtery.zalithlauncher.setting.enums.PerformanceProfile
import com.movtery.zalithlauncher.setting.enums.ResolutionRule

/** Everything a mode decides. The same values can be edited one by one on the settings pages */
data class BoosterPreset(
    val profile: PerformanceProfile,
    val resolution: Int,
    val maxRefreshRate: Boolean,
    val sustained: Boolean,
    /** Frames per second, 0 for no limit */
    val frameLimit: Int
) {
    fun encode(): String = listOf(profile.name, resolution, maxRefreshRate, sustained, frameLimit).joinToString("|")

    companion object {
        fun decode(text: String): BoosterPreset? {
            val parts = text.split('|')
            if (parts.size != 5) return null
            return BoosterPreset(
                profile = PerformanceProfile.entries.firstOrNull { it.name == parts[0] } ?: return null,
                resolution = parts[1].toIntOrNull()?.takeIf { it in 25..300 } ?: return null,
                maxRefreshRate = parts[2].toBooleanStrictOrNull() ?: return null,
                sustained = parts[3].toBooleanStrictOrNull() ?: return null,
                frameLimit = parts[4].toIntOrNull()?.takeIf { it >= 0 } ?: return null
            )
        }
    }
}

enum class BoosterMode(
    @param:StringRes val textRes: Int,
    @param:StringRes val summaryRes: Int,
    @param:DrawableRes val iconRes: Int,
    /** null for whatever the player set up themselves */
    val preset: BoosterPreset?
) {
    POWER_SAVER(
        R.string.booster_power_saver, R.string.booster_power_saver_summary, R.drawable.ic_battery_saver_filled,
        BoosterPreset(PerformanceProfile.BALANCED, 70, maxRefreshRate = false, sustained = true, frameLimit = 60)
    ),
    /** Equals the defaults of a fresh installation */
    BALANCED(
        R.string.booster_balanced, R.string.booster_balanced_summary, R.drawable.ic_balance,
        BoosterPreset(PerformanceProfile.BALANCED, 100, maxRefreshRate = true, sustained = false, frameLimit = 0)
    ),
    PERFORMANCE(
        R.string.booster_performance, R.string.booster_performance_summary, R.drawable.ic_speed,
        BoosterPreset(PerformanceProfile.PERFORMANCE, 80, maxRefreshRate = true, sustained = false, frameLimit = 0)
    ),
    CUSTOM(R.string.generic_custom, R.string.booster_custom_summary, R.drawable.ic_tune, null)
}

/** Choices offered for the frame limit, 0 for no limit */
val FrameLimits = listOf(0, 30, 45, 60, 90, 120)

/**
 * The mode is not stored: it is whatever the settings currently add up to, so changing one of them
 * by hand simply turns it into [BoosterMode.CUSTOM].
 */
internal fun boosterModeOf(preset: BoosterPreset, rule: ResolutionRule): BoosterMode =
    if (rule != ResolutionRule.PERCENTAGE) BoosterMode.CUSTOM
    else BoosterMode.entries.firstOrNull { it.preset == preset } ?: BoosterMode.CUSTOM

@Composable
fun currentBoosterMode(): BoosterMode = boosterModeOf(
    preset = BoosterPreset(
        profile = GameSettings.performanceProfile.state,
        resolution = RendererSettings.resolutionRatio.state,
        maxRefreshRate = RendererSettings.requestMaxRefreshRate.state,
        sustained = RendererSettings.sustainedPerformance.state,
        frameLimit = RendererSettings.frameLimit.state
    ),
    rule = RendererSettings.resolutionRule.state
)

/** Everything that a mode decides about, as it is set now */
internal fun boosterSnapshot(): String {
    val preset = BoosterPreset(
        profile = GameSettings.performanceProfile.getValue(),
        resolution = RendererSettings.resolutionRatio.getValue(),
        maxRefreshRate = RendererSettings.requestMaxRefreshRate.getValue(),
        sustained = RendererSettings.sustainedPerformance.getValue(),
        frameLimit = RendererSettings.frameLimit.getValue()
    )
    return "${preset.encode()}#${RendererSettings.resolutionRule.getValue().name}"
}

internal fun modeOfSnapshot(text: String): BoosterMode? {
    val parts = text.split('#')
    val preset = BoosterPreset.decode(parts.first()) ?: return null
    return boosterModeOf(preset, ResolutionRule.entries.firstOrNull { it.name == parts.getOrNull(1) } ?: ResolutionRule.PERCENTAGE)
}

internal fun snapshotOf(preset: BoosterPreset): String = "${preset.encode()}#${ResolutionRule.PERCENTAGE.name}"

/** @return false if there is nothing usable in [text] */
internal fun applyBoosterSnapshot(text: String): Boolean {
    val parts = text.split('#')
    val preset = BoosterPreset.decode(parts.first()) ?: return false
    GameSettings.performanceProfile.save(preset.profile)
    RendererSettings.resolutionRatio.save(preset.resolution)
    RendererSettings.requestMaxRefreshRate.save(preset.maxRefreshRate)
    RendererSettings.sustainedPerformance.save(preset.sustained)
    RendererSettings.frameLimit.save(preset.frameLimit)
    RendererSettings.resolutionRule.save(ResolutionRule.entries.firstOrNull { it.name == parts.getOrNull(1) } ?: ResolutionRule.PERCENTAGE)
    return true
}

/** Applies a mode. The player's own values are kept and come back with [BoosterMode.CUSTOM] */
fun applyBoosterMode(mode: BoosterMode) {
    val current = BoosterPreset(
        profile = GameSettings.performanceProfile.getValue(),
        resolution = RendererSettings.resolutionRatio.getValue(),
        maxRefreshRate = RendererSettings.requestMaxRefreshRate.getValue(),
        sustained = RendererSettings.sustainedPerformance.getValue(),
        frameLimit = RendererSettings.frameLimit.getValue()
    )
    val rule = RendererSettings.resolutionRule.getValue()
    val currentMode = boosterModeOf(current, rule)
    if (currentMode == mode) return
    if (currentMode == BoosterMode.CUSTOM) GameSettings.boosterCustom.save("${current.encode()}#${rule.name}")

    val saved = GameSettings.boosterCustom.getValue().split('#')
    val preset = mode.preset ?: BoosterPreset.decode(saved.first()) ?: return
    GameSettings.performanceProfile.save(preset.profile)
    RendererSettings.resolutionRatio.save(preset.resolution)
    RendererSettings.requestMaxRefreshRate.save(preset.maxRefreshRate)
    RendererSettings.sustainedPerformance.save(preset.sustained)
    RendererSettings.frameLimit.save(preset.frameLimit)
    RendererSettings.resolutionRule.save(
        if (mode == BoosterMode.CUSTOM) {
            ResolutionRule.entries.firstOrNull { it.name == saved.getOrNull(1) } ?: ResolutionRule.PERCENTAGE
        } else ResolutionRule.PERCENTAGE
    )
}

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

package com.movtery.zalithlauncher.ui.theme.prism

import androidx.annotation.StringRes
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.setting.LauncherSettings

/** Text needs this much contrast to be readable at all */
private const val MIN_TEXT = 3f

/** Buttons and marks at least have to stand out from what is behind them */
private const val MIN_ACCENT = 1.5f

/** The parts of the window whose color can be chosen */
enum class PrismSlot(@StringRes val titleRes: Int, @StringRes val summaryRes: Int) {
    ACCENT(R.string.prism_color_accent, R.string.prism_color_accent_summary),
    WINDOW(R.string.prism_color_window, R.string.prism_color_window_summary),
    LIST(R.string.prism_color_list, R.string.prism_color_list_summary),
    TEXT(R.string.prism_color_text, R.string.prism_color_text_summary);

    val unit get() = when (this) {
        ACCENT -> LauncherSettings.prismAccentColor
        WINDOW -> LauncherSettings.prismWindowColor
        LIST -> LauncherSettings.prismListColor
        TEXT -> LauncherSettings.prismTextColor
    }
}

/** Colors chosen by the user as 0xAARRGGBB, 0 where the style decides */
data class PrismColors(
    val accent: Int = 0,
    val window: Int = 0,
    val list: Int = 0,
    val text: Int = 0
) {
    operator fun get(slot: PrismSlot): Int = when (slot) {
        PrismSlot.ACCENT -> accent
        PrismSlot.WINDOW -> window
        PrismSlot.LIST -> list
        PrismSlot.TEXT -> text
    }

    fun save() = PrismSlot.entries.forEach { it.unit.save(this[it]) }
}

/** The colors in use */
@Composable
fun currentPrismColors() = PrismColors(
    accent = LauncherSettings.prismAccentColor.state,
    window = LauncherSettings.prismWindowColor.state,
    list = LauncherSettings.prismListColor.state,
    text = LauncherSettings.prismTextColor.state
)

enum class PrismPreset(@StringRes val nameRes: Int, val colors: PrismColors) {
    DEFAULT(R.string.prism_preset_default, PrismColors()),
    MIDNIGHT(R.string.prism_preset_midnight, preset(0xFF7AA2FF, 0xFF141824, 0xFF0D1019)),
    BLACK(R.string.prism_preset_black, preset(0xFF4DB6EC, 0xFF000000, 0xFF000000)),
    OCEAN(R.string.prism_preset_ocean, preset(0xFF3DDAD7, 0xFF12303A, 0xFF0C222A)),
    FOREST(R.string.prism_preset_forest, preset(0xFF7CCB7A, 0xFF1E2A22, 0xFF141D17)),
    AMBER(R.string.prism_preset_amber, preset(0xFFFFB300, 0xFF2B2620, 0xFF1D1A15)),
    CRIMSON(R.string.prism_preset_crimson, preset(0xFFFF5C5C, 0xFF2A1D1F, 0xFF1D1315)),
    GRAPE(R.string.prism_preset_grape, preset(0xFFB388FF, 0xFF241E33, 0xFF181424)),
    SAKURA(R.string.prism_preset_sakura, preset(0xFFD6457A, 0xFFFBE9F0, 0xFFFFF6FA)),
    PAPER(R.string.prism_preset_paper, preset(0xFF8A5A2B, 0xFFF3EBDD, 0xFFFBF6EC))
}

private fun preset(accent: Long, window: Long, list: Long) =
    PrismColors(accent = accent.toInt(), window = window.toInt(), list = list.toInt())

internal fun contrast(first: Color, second: Color): Float {
    val a = first.luminance()
    val b = second.luminance()
    return (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
}

/** Whether white is easier to read on this color than black. The better one always reaches a contrast of 4.5 */
fun isDarkColor(color: Color): Boolean = contrast(Color.White, color) >= contrast(Color.Black, color)

/** This color, moved towards white or black only as far as it takes to stand out from [background] */
internal fun Color.legibleOn(background: Color, min: Float): Color {
    if (contrast(this, background) >= min) return this
    val target = if (isDarkColor(background)) Color.White else Color.Black
    for (step in 1..19) {
        val color = lerp(this, target, step / 20f)
        if (contrast(color, background) >= min) return color
    }
    return target
}

private fun textOn(color: Color) = if (contrast(Color.White, color) >= MIN_TEXT) Color.White else Color(0xFF101214)

/** @param adjusted parts whose chosen color would have made something unreadable */
internal class PrismScheme(val scheme: ColorScheme, val adjusted: Set<PrismSlot> = emptySet()) {
    fun colorOf(slot: PrismSlot): Color = when (slot) {
        PrismSlot.ACCENT -> scheme.primary
        PrismSlot.WINDOW -> scheme.surface
        PrismSlot.LIST -> scheme.surfaceContainerLowest
        PrismSlot.TEXT -> scheme.onSurface
    }
}

/**
 * Every color of the style, worked out from the few that were chosen.
 * @param darkTheme only counts as long as the window has no color of its own
 */
internal fun prismScheme(colors: PrismColors, darkTheme: Boolean): PrismScheme {
    val ownWindow = colors.window != 0
    val dark = if (ownWindow) isDarkColor(Color(colors.window)) else darkTheme
    val base = if (dark) PrismDark else PrismLight
    if (colors == PrismColors()) return PrismScheme(base)

    val adjusted = mutableSetOf<PrismSlot>()
    val extreme = if (dark) Color.White else Color.Black
    val window = if (ownWindow) Color(colors.window) else base.surface

    val autoText = base.onSurface.legibleOn(window, 4.5f)
    val text = if (colors.text == 0) autoText else Color(colors.text).let { chosen ->
        if (contrast(chosen, window) >= MIN_TEXT) chosen else {
            adjusted += PrismSlot.TEXT
            autoText
        }
    }

    //every other surface keeps away from the text, on the same side as the window
    val lightText = text.luminance() > window.luminance()
    fun fits(background: Color) =
        contrast(text, background) >= MIN_TEXT && (text.luminance() > background.luminance()) == lightText

    val list = when {
        colors.list != 0 -> {
            val chosen = Color(colors.list)
            //the same text is on the list and around it
            val fitting = (0..20).map { lerp(chosen, window, it / 20f) }.firstOrNull(::fits) ?: window
            if (fitting != chosen) adjusted += PrismSlot.LIST
            fitting
        }
        !ownWindow && fits(base.surfaceContainerLowest) -> base.surfaceContainerLowest
        lightText -> lerp(window, Color.Black, 0.35f)
        else -> lerp(window, Color.White, 0.7f)
    }

    val chosenAccent = if (colors.accent != 0) Color(colors.accent) else base.primary
    val accent = chosenAccent.legibleOn(window, MIN_ACCENT)
    if (colors.accent != 0 && accent != chosenAccent) adjusted += PrismSlot.ACCENT

    /** The window's color, part of the way to the text's */
    fun step(amount: Float) = lerp(window, text, amount)
    fun tint(color: Color, amount: Float) = color.copy(alpha = amount).compositeOver(window)

    var scheme = base
    if (ownWindow || lightText != dark) scheme = scheme.copy(
        background = window,
        surface = window,
        surfaceContainer = window,
        surfaceBright = if (lightText) step(0.057f) else lerp(window, Color.White, 0.75f),
        surfaceContainerHigh = step(if (lightText) 0.057f else 0.035f),
        surfaceContainerHighest = step(if (lightText) 0.113f else 0.064f),
        surfaceVariant = step(if (lightText) 0.113f else 0.064f),
        error = base.error.legibleOn(window, MIN_TEXT)
    )
    if (ownWindow || colors.text != 0) scheme = scheme.copy(
        onBackground = text,
        onSurface = text,
        onSurfaceVariant = step(if (dark) 0.85f else 0.88f),
        outline = step(0.51f),
        outlineVariant = step(if (dark) 0.165f else 0.2f),
        inverseSurface = text,
        inverseOnSurface = window
    )
    if (ownWindow || list != base.surfaceContainerLowest) scheme = scheme.copy(
        surfaceContainerLowest = list,
        surfaceContainerLow = lerp(list, window, 0.5f),
        surfaceDim = if (lightText) list else step(0.1f)
    )
    if (ownWindow || colors.accent != 0) {
        val primaryContainer = tint(accent, if (dark) 0.38f else 0.22f)
        val secondary = lerp(accent, text, 0.6f).legibleOn(window, MIN_TEXT)
        val secondaryContainer = tint(accent, if (dark) 0.2f else 0.16f)
        scheme = scheme.copy(
            primary = accent,
            onPrimary = textOn(accent),
            primaryContainer = primaryContainer,
            onPrimaryContainer = lerp(accent, extreme, 0.7f).legibleOn(primaryContainer, 4.5f),
            inversePrimary = accent.legibleOn(scheme.inverseSurface, MIN_TEXT),
            secondary = secondary,
            onSecondary = textOn(secondary),
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = text.legibleOn(secondaryContainer, 4.5f),
            surfaceTint = accent
        )
        //marks and tags are green in the original colors, which only suits those
        if (colors.accent != 0) {
            val tertiary = lerp(accent, extreme, 0.35f).legibleOn(window, MIN_TEXT)
            val tertiaryContainer = tint(tertiary, 0.3f)
            scheme = scheme.copy(
                tertiary = tertiary,
                onTertiary = textOn(tertiary),
                tertiaryContainer = tertiaryContainer,
                onTertiaryContainer = text.legibleOn(tertiaryContainer, 4.5f)
            )
        } else if (ownWindow) scheme = scheme.copy(tertiary = base.tertiary.legibleOn(window, MIN_TEXT))
    }
    return PrismScheme(scheme, adjusted)
}

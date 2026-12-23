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

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.setting.LauncherSettings
import com.movtery.zalithlauncher.setting.enums.UiStyle

/*
 * Fan-made desktop look inspired by the layout of Prism Launcher. It contains no code, icons, logos
 * or other artwork of that project, and neither project is affiliated with the other.
 */

@Composable
fun isPrismStyle(): Boolean = LauncherSettings.uiStyle.state == UiStyle.PRISM

/** Desktop controls have almost square corners */
internal val PrismShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(3.dp),
    medium = RoundedCornerShape(3.dp),
    large = RoundedCornerShape(4.dp),
    extraLarge = RoundedCornerShape(5.dp)
)

//neutral grays with one blue accent; the instance list is surfaceContainerLowest
internal val PrismLight = lightColorScheme(
    primary = Color(0xFF1976B0),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC9E6F8),
    onPrimaryContainer = Color(0xFF0B3752),
    inversePrimary = Color(0xFF6BC1EE),
    secondary = Color(0xFF4F6472),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5E7F2),
    onSecondaryContainer = Color(0xFF17303F),
    tertiary = Color(0xFF3F7D4A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFCFEAD3),
    onTertiaryContainer = Color(0xFF12361A),
    error = Color(0xFFC0392B),
    onError = Color.White,
    errorContainer = Color(0xFFF9DAD6),
    onErrorContainer = Color(0xFF5A130B),
    background = Color(0xFFEEF0F1),
    onBackground = Color(0xFF232629),
    surface = Color(0xFFEEF0F1),
    onSurface = Color(0xFF232629),
    surfaceVariant = Color(0xFFE1E5E8),
    onSurfaceVariant = Color(0xFF3B4247),
    surfaceTint = Color(0xFF1976B0),
    outline = Color(0xFF858D93),
    outlineVariant = Color(0xFFC6CBCF),
    surfaceBright = Color(0xFFFBFCFC),
    surfaceDim = Color(0xFFD9DDE0),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF5F6F7),
    surfaceContainer = Color(0xFFEEF0F1),
    surfaceContainerHigh = Color(0xFFE7EAEC),
    surfaceContainerHighest = Color(0xFFE1E5E8)
)

internal val PrismDark = darkColorScheme(
    primary = Color(0xFF4DB6EC),
    onPrimary = Color(0xFF06283A),
    primaryContainer = Color(0xFF17506E),
    onPrimaryContainer = Color(0xFFCDEAFA),
    inversePrimary = Color(0xFF1976B0),
    secondary = Color(0xFFB3C6D2),
    onSecondary = Color(0xFF1E313C),
    secondaryContainer = Color(0xFF334852),
    onSecondaryContainer = Color(0xFFD6E7F1),
    tertiary = Color(0xFF8CCB96),
    onTertiary = Color(0xFF12361A),
    tertiaryContainer = Color(0xFF2A4F32),
    onTertiaryContainer = Color(0xFFCFEAD3),
    error = Color(0xFFF08A7E),
    onError = Color(0xFF5A130B),
    errorContainer = Color(0xFF7A2A20),
    onErrorContainer = Color(0xFFF9DAD6),
    background = Color(0xFF2B2F33),
    onBackground = Color(0xFFEDEFF0),
    surface = Color(0xFF2B2F33),
    onSurface = Color(0xFFEDEFF0),
    surfaceVariant = Color(0xFF41474D),
    onSurfaceVariant = Color(0xFFD0D5D9),
    surfaceTint = Color(0xFF4DB6EC),
    outline = Color(0xFF8E969C),
    outlineVariant = Color(0xFF4B5258),
    surfaceBright = Color(0xFF363B40),
    surfaceDim = Color(0xFF1C1F21),
    surfaceContainerLowest = Color(0xFF1C1F21),
    surfaceContainerLow = Color(0xFF242729),
    surfaceContainer = Color(0xFF2B2F33),
    surfaceContainerHigh = Color(0xFF363B40),
    surfaceContainerHighest = Color(0xFF41474D)
)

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

package com.movtery.zalithlauncher.ui.theme.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.layer.GraphicsLayer
import com.movtery.zalithlauncher.viewmodel.BlurredBackgroundFrame
import com.movtery.zalithlauncher.viewmodel.LocalBackgroundViewModel

/** What glass surfaces look through: the launcher background or a running game */
interface GlassBackdrop {
    val isValid: Boolean

    /** Where the picture is shown on the screen */
    val backgroundBounds: Rect

    /** Small, already blurred picture; preferred over [glassLayer] */
    val blurredBackgroundFrame: BlurredBackgroundFrame?

    /** Blurred layer for animated launcher backgrounds */
    val glassLayer: GraphicsLayer?

    /** A surface starts showing the backdrop */
    fun onGlassAttached() {}

    fun onGlassDetached() {}
}

/** Set inside the game, where there is no launcher background */
val LocalGameBackdrop = staticCompositionLocalOf<GlassBackdrop?> { null }

@Composable
fun currentGlassBackdrop(): GlassBackdrop? =
    (LocalGameBackdrop.current ?: LocalBackgroundViewModel.current)?.takeIf { it.isValid }

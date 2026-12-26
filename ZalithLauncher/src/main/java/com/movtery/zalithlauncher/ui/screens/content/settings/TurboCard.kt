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

package com.movtery.zalithlauncher.ui.screens.content.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.booster.TurboMode
import com.movtery.zalithlauncher.setting.GameSettings
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.CardPosition
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SwitchSettingsCard
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.rememberSettingsCardShape

/** Switch for [com.movtery.zalithlauncher.game.booster.TurboMode]. It glows while it is on */
@Composable
internal fun TurboCard(modifier: Modifier = Modifier) {
    val on = GameSettings.turboMode.state
    val glow by animateFloatAsState(if (on) 1f else 0f)
    val colors = MaterialTheme.colorScheme
    val lit = Brush.horizontalGradient(listOf(colors.primary, colors.tertiary))
    val shape = rememberSettingsCardShape(CardPosition.Single)

    SwitchSettingsCard(
        modifier = modifier
            .drawBehind {
                if (glow == 0f) return@drawBehind
                val outline = shape.createOutline(size, layoutDirection, this)
                //wide and faint first
                for (width in listOf(14, 9, 5)) drawOutline(outline, lit, alpha = 0.12f * glow, style = Stroke(width.dp.toPx()))
            }
            .border(1.5.dp, if (on) lit else Brush.horizontalGradient(listOf(colors.outlineVariant, colors.outlineVariant)), shape),
        position = CardPosition.Single,
        unit = GameSettings.turboMode,
        onCheckedChange = { if (it) TurboMode.onTurnedOn() },
        title = stringResource(R.string.turbo_title),
        summary = stringResource(R.string.turbo_summary),
        trailingIcon = {
            Text(
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .padding(end = 12.dp)
                    .alpha(0.45f + 0.55f * glow)
                    .background(lit, CircleShape)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                text = "TURBO",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = colors.onPrimary
            )
        },
        columnLayout = {
            Text(
                modifier = Modifier
                    .padding(top = 10.dp)
                    .alpha(0.6f),
                text = stringResource(R.string.turbo_text),
                style = MaterialTheme.typography.labelSmall
            )
        }
    )
}

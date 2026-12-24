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

package com.movtery.zalithlauncher.game.control

import com.movtery.layer_controller.data.ButtonPosition
import com.movtery.layer_controller.data.NormalData
import com.movtery.layer_controller.data.cloneNew
import com.movtery.layer_controller.data.lang.TranslatableString
import com.movtery.layer_controller.event.ClickEvent
import com.movtery.layer_controller.layout.ControlLayer
import com.movtery.layer_controller.layout.ControlLayout
import com.movtery.zalithlauncher.setting.ControlSettings
import com.movtery.zalithlauncher.setting.enums.MouseControlMode
import com.movtery.zalithlauncher.ui.control.event.LAUNCHER_EVENT_SWITCH_IME
import com.movtery.zalithlauncher.ui.control.event.LAUNCHER_EVENT_SWITCH_MOUSE

/** Positions are given in hundredths of a percent */
private const val FULL = 10_000

private fun NormalData.does(event: String) =
    clickEvents.any { it.type == ClickEvent.Type.LauncherEvent && it.key == event }

fun ControlLayout.hasMouseKey(): Boolean = layers.any { layer -> layer.normalButtons.any { it.does(LAUNCHER_EVENT_SWITCH_MOUSE) } }

/**
 * Puts a mouse key next to the key for the keyboard, or to the last key of the first layer.
 * @return null if there is no key that it could look like
 */
fun ControlLayout.withMouseKey(): ControlLayout? {
    fun ControlLayer.model(): NormalData? = normalButtons.firstOrNull { it.does(LAUNCHER_EVENT_SWITCH_IME) }
    val layer = layers.firstOrNull { it.model() != null } ?: layers.firstOrNull { it.normalButtons.isNotEmpty() } ?: return null
    val model = layer.model() ?: layer.normalButtons.last()
    val taken = layers.flatMap { other -> other.normalButtons.map { it.position } }
    //beside it, then below it. A key that covers another one can still be moved in the editor
    val step = 1_160
    val places = (1..6).map { model.position.x + step * it to model.position.y } +
            (1..4).map { model.position.x to model.position.y + step * it }
    val (x, y) = places.firstOrNull { (x, y) ->
        x <= FULL && y <= FULL && taken.none { kotlin.math.abs(it.x - x) < step / 2 && kotlin.math.abs(it.y - y) < step }
    } ?: (FULL / 2 to 0)
    val key = model.cloneNew().copy(
        text = TranslatableString("Mouse", emptyList()),
        position = ButtonPosition(x, y),
        _clickEvents = listOf(ClickEvent(ClickEvent.Type.LauncherEvent, LAUNCHER_EVENT_SWITCH_MOUSE)),
        isSwipple = false,
        isToggleable = false
    )
    return copy(layers = layers.map { if (it === layer) it.copy(normalButtons = it.normalButtons + key) else it })
}

/** @return the mode from now on */
fun switchMouseMode(): MouseControlMode {
    val next = if (ControlSettings.mouseControlMode.getValue() == MouseControlMode.SLIDE) MouseControlMode.CLICK else MouseControlMode.SLIDE
    ControlSettings.mouseControlMode.save(next)
    return next
}

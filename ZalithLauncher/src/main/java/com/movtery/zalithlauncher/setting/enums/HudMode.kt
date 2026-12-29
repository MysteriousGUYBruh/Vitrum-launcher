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

package com.movtery.zalithlauncher.setting.enums

import com.movtery.zalithlauncher.R

/** What the game shows about itself and the phone */
enum class HudMode(val nameRes: Int) {
    /** FPS and memory in the floating menu button */
    NORMAL(R.string.hud_mode_normal),
    /** A bar with everything that is in [HudItem] */
    ADVANCED(R.string.hud_mode_advanced)
}

/** In the order in which they are shown */
enum class HudItem(val nameRes: Int) {
    GPU_MODEL(R.string.hud_gpu_model),
    ENGINE(R.string.hud_engine),
    CPU_USAGE(R.string.hud_cpu_usage),
    GPU_USAGE(R.string.hud_gpu_usage),
    POWER(R.string.hud_power),
    FRAME_RATE(R.string.hud_frame_rate),
    FRAME_GRAPH(R.string.hud_frame_graph),
    MEMORY(R.string.hud_memory),
    CPU_HEAT(R.string.hud_cpu_heat),
    BATTERY(R.string.hud_battery)
}

enum class HudPlace(val nameRes: Int) {
    LEFT(R.string.hud_place_left),
    CENTER(R.string.hud_place_center),
    RIGHT(R.string.hud_place_right)
}

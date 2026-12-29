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

/** Pictures between the frames of the game. The order is known to frame_gen.c */
enum class FrameGenMode(val nameRes: Int) {
    OFF(R.string.booster_frame_limit_none_short),
    /** Blends two frames */
    LIGHT(R.string.frame_gen_light),
    /** Follows the movement from one frame to the next */
    SMOOTH(R.string.frame_gen_smooth)
}

/**
 * Pictures for each frame of the game
 * @param percent 0 for as many as the screen can show
 */
enum class FrameGenFactor(val percent: Int) {
    AUTO(0),
    ONE_AND_A_HALF(150),
    DOUBLE(200),
    TRIPLE(300);

    /** What is left for the game to draw on a screen that shows [rate] pictures a second, see frame_limit.c */
    fun drawn(rate: Int): Int = rate * 100 / (if (percent > 0) percent else 200)
}

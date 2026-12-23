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

package com.movtery.zalithlauncher.setting

/** Music player */
object MusicSettings : SettingsRegistry() {
    val volume = intSetting("musicVolume", 70, 0..100)

    /** Keep playing while a game runs */
    val playInGame = boolSetting("musicPlayInGame", true)

    val shuffle = boolSetting("musicShuffle", false)

    /** One of the REPEAT_MODE_ constants of media3's Player */
    val repeatMode = intSetting("musicRepeatMode", 0, 0..2)

    /** Page of the music screen that was open last */
    val page = stringSetting("musicPage", "")

    /** The game menu lists radio stations instead of songs from YouTube */
    val radioInGame = boolSetting("musicRadioInGame", false)

    /** Key for the YouTube Data API entered by the user, preferred over the one of the build */
    val youTubeApiKey = stringSetting("musicYouTubeApiKey", "")
}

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

import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Offset
import com.movtery.zalithlauncher.R

/** Where the songs on a list come from */
enum class MusicSource(@StringRes val nameRes: Int, @StringRes val hintRes: Int) {
    AUDIUS(R.string.music_source_audius, R.string.music_audius_hint),
    YOUTUBE(R.string.music_source_youtube, R.string.music_search_hint),
    RADIO(R.string.music_tab_radio, R.string.music_radio_hint),
    PHONE(R.string.music_tab_phone, R.string.music_phone_hint)
}

/** Music player */
object MusicSettings : SettingsRegistry() {
    val volume = intSetting("musicVolume", 70, 0..100)

    /** Keep playing while a game runs */
    val playInGame = boolSetting("musicPlayInGame", true)

    /** Radio and songs of the phone go on after the launcher was swiped away */
    val playAfterClosing = boolSetting("musicPlayAfterClosing", true)

    val shuffle = boolSetting("musicShuffle", false)

    /** One of the REPEAT_MODE_ constants of media3's Player */
    val repeatMode = intSetting("musicRepeatMode", 0, 0..2)

    /** Page of the music screen that was open last */
    val page = stringSetting("musicPage", "")

    /** What the game menu lists */
    val sourceInGame = enumSetting("musicGameSource", MusicSource.AUDIUS)

    /** Package of the app that plays the songs from YouTube, empty for the window */
    val musicApp = stringSetting("musicHandoverApp", "")

    /** It was explained how the music app takes over */
    val appHintShown = boolSetting("musicAppHintShown", false)

    /** Place of the YouTube window above the game: share of the free space to the left and above it */
    val windowPlace = offsetSetting("musicWindowPlace", Offset(0f, 1f))

    /** Bar with the song above the game, for music that has no picture */
    val barInGame = boolSetting("musicBarInGame", true)
    val barPlace = offsetSetting("musicBarPlace", Offset(0.85f, 0f))

    /** It was explained that songs from YouTube pause when leaving */
    val leaveHintShown = boolSetting("musicLeaveHintShown", false)

    /** Key for the YouTube Data API entered by the user, preferred over the one of the build */
    val youTubeApiKey = stringSetting("musicYouTubeApiKey", "")
}

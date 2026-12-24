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

import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.setting.GameSettings

/**
 * A mode that belongs to one version. While that version is played it takes the place of the shared one,
 * which is kept aside and comes back afterwards.
 */
object VersionBoost {
    /** Before a version starts */
    fun enter(version: Version) {
        val own = version.getVersionConfig().boosterPreset
        if (own.isEmpty()) return leave()
        val shared = GameSettings.boosterShared.getValue().ifEmpty { boosterSnapshot() }
        if (applyBoosterSnapshot(own)) GameSettings.boosterShared.save(shared)
    }

    /** With no game running any more */
    fun leave() {
        val shared = GameSettings.boosterShared.getValue()
        if (shared.isEmpty()) return
        applyBoosterSnapshot(shared)
        GameSettings.boosterShared.save("")
    }

    /** From inside the game: what is set now belongs to this version only, or to all of them again */
    fun setOwn(version: Version, own: Boolean) {
        val config = version.getVersionConfig()
        if (own) {
            if (GameSettings.boosterShared.getValue().isEmpty()) GameSettings.boosterShared.save(boosterSnapshot())
            config.boosterPreset = boosterSnapshot()
        } else {
            config.boosterPreset = ""
            leave()
        }
        config.save()
    }

    /** Something has been changed inside the game */
    fun remember(version: Version) {
        val config = version.getVersionConfig()
        if (config.boosterPreset.isEmpty()) return
        val now = boosterSnapshot()
        if (now == config.boosterPreset) return
        config.boosterPreset = now
        config.save()
    }
}

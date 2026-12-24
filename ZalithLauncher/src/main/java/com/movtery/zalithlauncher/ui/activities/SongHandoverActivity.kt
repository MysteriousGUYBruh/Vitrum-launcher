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

package com.movtery.zalithlauncher.ui.activities

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.core.content.IntentCompat
import com.movtery.zalithlauncher.music.HiddenYouTube
import com.movtery.zalithlauncher.music.Track
import com.movtery.zalithlauncher.music.activity
import com.movtery.zalithlauncher.music.songIntents
import com.movtery.zalithlauncher.utils.logging.Logger

private const val TAG = "SongHandover"

/**
 * Opens the music app with a song and is gone again, nobody sees it. Android lets Vitrum return by itself
 * only if one of its screens was opened a moment ago, see [HiddenYouTube].
 */
open class SongHandoverActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val request = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
        if (savedInstanceState == null && request != null) {
            runCatching { startActivity(request) }
                .onFailure { Logger.warning(TAG, "${request.`package`} does not open", it) }
        }
        finish()
    }

    companion object {
        /** @return false if the app takes no songs any more */
        internal fun start(context: Context, packageName: String, track: Track): Boolean {
            val request = songIntents(packageName, track)
                .firstOrNull { it.resolveActivity(context.packageManager) != null } ?: return false
            //in the process that asks, starting the other one would take much longer
            val screen = if (context.activity() is VMActivity) SongHandoverActivity::class.java else LauncherSongHandoverActivity::class.java
            context.startActivity(
                Intent(context, screen)
                    .addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
                    .putExtra(Intent.EXTRA_INTENT, request)
            )
            return true
        }
    }
}

class LauncherSongHandoverActivity : SongHandoverActivity()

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

package com.movtery.zalithlauncher.music

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioManager
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.setting.MusicSettings
import com.movtery.zalithlauncher.ui.activities.SongHandoverActivity
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "HiddenYouTube"

/** Android lets an app come back by itself for ten seconds after it opened another one */
private const val WAIT_MS = 8_500L
private const val LOOK_MS = 250L

/** An app that has been playing for this long is not going to start anything else */
private const val SETTLED_MS = 3_500L

/** The other app needs a moment to turn its sound into something that goes on in the background */
private const val SETTLE_MS = 700L

/** Where a song from YouTube was when its window was hidden */
data class HiddenSong(val tracks: List<Track>, val index: Int, val positionMs: Long) {
    val track: Track get() = tracks[index]
}

/**
 * Lets the user's own music app play the songs, either all of them or the one whose window is in the way.
 * YouTube does not allow apps to play its songs without their picture (developer policies, III.I.9), so
 * [YouTubePlayer] never goes on without it. For the main thread only.
 */
object HiddenYouTube {
    private val scope = MainScope()
    private var work: Job? = null

    /** Looking for apps takes a moment, once is enough for the chosen one */
    private var known: MusicApp? = null

    /** The song that was handed over, null if nothing is hidden */
    var song by mutableStateOf<HiddenSong?>(null)
        private set

    /** Music apps to choose from, null while there is nothing to choose */
    var choice by mutableStateOf<List<MusicApp>?>(null)
        private set
    private var pausedByChoice = false

    /**
     * Every song goes to the music app once one was chosen
     * @return false if it belongs into the window
     */
    internal fun start(context: Context, wanted: HiddenSong): Boolean {
        val chosen = MusicSettings.musicApp.getValue()
        if (chosen.isEmpty() || context.activity() == null) return false
        known?.takeIf { it.packageName == chosen }?.let {
            handOver(context, it, wanted)
            return true
        }
        look(context) { apps ->
            val app = apps.find { it.packageName == chosen }
            if (app != null) handOver(context, app, wanted) else {
                //not installed any more
                MusicSettings.musicApp.save("")
                playInWindow(context, wanted)
            }
        }
        return true
    }

    /** One tap: the window goes away and the song starts in the music app */
    fun hide(context: Context) {
        if (!YouTubePlayer.isActive) return
        look(context) { apps ->
            val app = apps.find { it.packageName == MusicSettings.musicApp.getValue() }
                ?: apps.filterNot { it.needsPremium }.singleOrNull()
            when {
                app != null -> handOver(context, app)
                apps.isNotEmpty() -> ask(apps)
                else -> sayNone(context)
            }
        }
    }

    /** Lets the user choose what plays the songs */
    fun change(context: Context) = look(context) { if (it.isEmpty()) sayNone(context) else ask(it) }

    private fun sayNone(context: Context) =
        Toast.makeText(context, R.string.music_app_none, Toast.LENGTH_LONG).show()

    private fun look(context: Context, action: (List<MusicApp>) -> Unit) {
        work?.cancel()
        work = scope.launch { action(findMusicApps(context)) }
    }

    private fun ask(apps: List<MusicApp>) {
        //the question may cover the picture
        val state = MusicPlayer.state.value
        pausedByChoice = YouTubePlayer.isActive && (state.playing || state.loading)
        if (pausedByChoice) YouTubePlayer.pause()
        choice = apps
    }

    private fun answered(): Boolean = pausedByChoice.also {
        choice = null
        pausedByChoice = false
    }

    /** Leaves everything as it was */
    fun cancel(context: Context) {
        if (answered()) MusicPlayer.toggle(context)
    }

    fun choose(context: Context, app: MusicApp) {
        answered()
        known = app
        MusicSettings.musicApp.save(app.packageName)
        if (YouTubePlayer.isActive || song != null) handOver(context, app)
    }

    /** From now on the songs play here again */
    fun chooseWindow(context: Context) {
        val paused = answered()
        MusicSettings.musicApp.save("")
        if (song != null) show(context) else if (paused) MusicPlayer.toggle(context)
    }

    private fun handOver(context: Context, app: MusicApp, wanted: HiddenSong? = null) {
        val hidden = wanted ?: YouTubePlayer.putAway() ?: song ?: return
        known = app
        MusicSettings.musicApp.save(app.packageName)
        MusicPlayer.makeWay(context)
        song = hidden
        if (!SongHandoverActivity.start(context, app.packageName, hidden.track)) {
            known = null
            Toast.makeText(context, context.getString(R.string.music_app_failed, app.label), Toast.LENGTH_LONG).show()
            return playInWindow(context, hidden)
        }
        if (!MusicSettings.appHintShown.getValue()) {
            MusicSettings.appHintShown.save(true)
            Toast.makeText(context, context.getString(R.string.music_app_starting, app.label), Toast.LENGTH_LONG).show()
        }
        AppMusic.start(context, app)
        work?.cancel()
        work = scope.launch {
            if (!waitUntilItPlays(context, hidden.track)) return@launch
            delay(SETTLE_MS)
            context.activity()?.let(::comeBack)
        }
    }

    /** Shows what the music app plays, for as long as there are buttons for it on the screen */
    fun follow(context: Context) {
        val chosen = MusicSettings.musicApp.getValue()
        if (chosen.isEmpty() || song != null || YouTubePlayer.isActive) return
        known?.takeIf { it.packageName == chosen }?.let { return AppMusic.start(context, it) }
        look(context) { apps ->
            known = apps.find { it.packageName == chosen }?.also { AppMusic.start(context, it) }
        }
    }

    fun unfollow() {
        if (song != null) return
        work?.cancel()
        AppMusic.stop()
    }

    private suspend fun waitUntilItPlays(context: Context, wanted: Track): Boolean = withTimeoutOrNull(WAIT_MS) {
        val audio = context.getSystemService(AudioManager::class.java)
        val arrival = Arrival(wanted.title)
        var time = 0L
        do {
            delay(LOOK_MS)
            time += LOOK_MS
        } while (!arrival.look(MusicPlayer.state.value, audio.activePlaybackConfigurations.size, time))
        true
    } ?: false

    /** Android may refuse, then the user has to switch back */
    private fun comeBack(from: Activity) {
        runCatching {
            val tasks = from.getSystemService(ActivityManager::class.java).appTasks
            @Suppress("DEPRECATION")
            tasks.first { it.taskInfo?.id == from.taskId }.moveToFront()
        }.onFailure { Logger.warning(TAG, "Cannot come back by itself", it) }
    }

    /** Plays the handed over song in the window after all */
    fun show(context: Context) {
        val hidden = song ?: return
        AppMusic.pause()
        playInWindow(context, hidden)
    }

    private fun playInWindow(context: Context, wanted: HiddenSong) =
        MusicPlayer.play(context, wanted.tracks, wanted.index, wanted.positionMs, inWindow = true)

    /** This app plays something itself again */
    internal fun onPlay() {
        work?.cancel()
        AppMusic.stop()
        song = null
        choice = null
        pausedByChoice = false
    }
}

internal fun Context.activity(): Activity? =
    generateSequence(this) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()

/** Finds out when the other app has begun with the song that it was asked for */
internal class Arrival(private val wanted: String) {
    private var first: MusicState? = null
    private var firstAt = 0L
    private var fewestPlayers = Int.MAX_VALUE

    /** @param players that make a sound on this phone, for apps that do not tell anything */
    fun look(state: MusicState, players: Int, time: Long): Boolean {
        fewestPlayers = minOf(fewestPlayers, players)
        if (state.app?.songs != PlayingApp.Songs.SHOWN) return players > fewestPlayers
        val before = first ?: state.also {
            first = it
            firstAt = time
        }
        if (!state.playing) {
            first = state
            return false
        }
        val title = state.track?.title.orEmpty()
        return !before.playing || title != before.track?.title || time - firstAt >= SETTLED_MS ||
                wanted.contains(title, ignoreCase = true) || title.contains(wanted, ignoreCase = true)
    }
}

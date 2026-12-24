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

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.movtery.zalithlauncher.setting.MusicSettings
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "MusicPlayer"

data class MusicState(
    val track: Track? = null,
    val playing: Boolean = false,
    val loading: Boolean = false,
    val failed: Boolean = false,
    val durationMs: Long = 0L,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    /** Set if another app on the phone plays this */
    val app: PlayingApp? = null
)

private val Track.kind: Int get() = when {
    youTubeId != null -> 1
    isRadio -> 2
    else -> 0
}

/** Song first, station below, as long as the station tells what it plays */
internal fun Track.withCurrentTitle(current: String?): Track {
    val song = current?.replace("\uFEFF", "")?.trim()?.takeIf { it.isNotEmpty() && it.any(Char::isLetterOrDigit) && it != title } ?: return this
    return copy(title = song, artist = title)
}

/**
 * Remote control of whatever plays: [MusicService] for files and radio, [YouTubePlayer] for songs from YouTube,
 * [AppMusic] for those that were handed to another app.
 * For the main thread only. Works the same in the launcher and in the process of a running game.
 */
object MusicPlayer {
    private val _state = MutableStateFlow(MusicState())
    val state = _state.asStateFlow()

    /** What this app plays itself, and what the other one does */
    private var own = MusicState()
    private var other: MusicState? = null
    private val showsOther get() = _state.value.app != null

    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null

    /** Position in the current track in milliseconds */
    val positionMs: Long get() =
        when {
            showsOther -> AppMusic.positionMs
            YouTubePlayer.isActive -> YouTubePlayer.positionMs
            else -> controller?.currentPosition ?: 0L
        }

    private fun setOwn(state: MusicState) {
        own = state
        update()
    }

    private fun update() {
        val shown = other?.takeIf {
            it.app?.songs != PlayingApp.Songs.NONE &&
                    (own.track == null || !own.playing && !own.loading && (it.playing || it.loading))
        }
        _state.value = shown ?: own
    }

    /** @param state null if no other app is connected */
    internal fun onAppState(state: MusicState?) {
        other = state
        update()
    }

    /**
     * Another app is going to play. A paused player would only get in the way: Android would send the media
     * buttons here, because the sounds of the game come from this app as well.
     */
    internal fun makeWay(context: Context) {
        YouTubePlayer.close()
        letGo()
        setOwn(MusicState())
        val app = context.applicationContext
        app.stopService(Intent(app, MusicService::class.java))
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = publish(player)

        override fun onPlayerError(error: PlaybackException) {
            Logger.warning(TAG, "Playback failed: ${error.errorCodeName}", error)
        }
    }

    /** The service was stopped, for example in the notification */
    private val ended = object : MediaController.Listener {
        override fun onDisconnected(controller: MediaController) {
            if (MusicPlayer.controller === controller) disconnect()
        }
    }

    /** @param state null once the player has closed */
    internal fun onYouTubeState(state: MusicState?) {
        setOwn(state ?: MusicState())
        if (state == null) controller?.let(::publish)
    }

    private fun publish(player: Player) {
        if (YouTubePlayer.isActive) return
        val track = player.currentMediaItem?.toTrack()?.let { track ->
            if (track.isRadio) track.withCurrentTitle(player.mediaMetadata.title?.toString()) else track
        }
        val state = MusicState(
            track = track,
            playing = player.isPlaying,
            loading = player.playWhenReady && player.playbackState == Player.STATE_BUFFERING,
            failed = player.playerError != null,
            durationMs = player.duration.takeIf { it > 0 } ?: track?.durationMs ?: 0L,
            shuffle = player.shuffleModeEnabled,
            repeatMode = player.repeatMode
        )
        setOwn(state)
    }

    /** Connects if necessary, then runs [action]. The service starts on the first call */
    fun connect(context: Context, action: (Player) -> Unit = {}) {
        controller?.takeIf { it.isConnected }?.let { return action(it) }

        val app = context.applicationContext
        val pending = future?.takeIf { !it.isDone } ?: MediaController.Builder(
            app, SessionToken(app, ComponentName(app, MusicService::class.java))
        ).setListener(ended).buildAsync().also { future = it }
        pending.addListener({
            val connected = runCatching { pending.get() }
                .onFailure { Logger.warning(TAG, "Cannot reach the music service", it) }
                .getOrNull() ?: return@addListener
            if (controller !== connected) {
                controller = connected
                connected.addListener(listener)
                publish(connected)
            }
            action(connected)
        }, ContextCompat.getMainExecutor(app))
    }

    /** Lets go of the service, music goes on */
    fun disconnect() {
        letGo()
        if (!YouTubePlayer.isActive) setOwn(MusicState())
    }

    private fun letGo() {
        val released = future
        //first, letting go counts as an end as well
        future = null
        controller = null
        released?.let(MediaController::releaseFuture)
    }

    /**
     * Files, songs from YouTube and stations do not share a queue, the chosen one decides
     * @param inWindow plays a song from YouTube here, even if another app is chosen for that
     */
    fun play(context: Context, tracks: List<Track>, index: Int, fromMs: Long = 0L, inWindow: Boolean = false) {
        val chosen = tracks.getOrNull(index) ?: return
        val queue = tracks.filter { it.kind == chosen.kind }
        val start = queue.indexOf(chosen)
        if (chosen.youTubeId != null && !inWindow && HiddenYouTube.start(context, HiddenSong(queue, start, fromMs))) return
        HiddenYouTube.onPlay()
        if (chosen.youTubeId != null) {
            controller?.pause()
            YouTubePlayer.play(queue, start, fromMs)
            return
        }
        YouTubePlayer.close()
        RadioApi.countPlay(chosen)
        connect(context) { player ->
            //both may have changed while YouTube was playing
            player.shuffleModeEnabled = MusicSettings.shuffle.getValue()
            player.repeatMode = MusicSettings.repeatMode.getValue()
            player.setMediaItems(queue.map(Track::toMediaItem), start, 0L)
            player.prepare()
            player.play()
        }
    }

    fun toggle(context: Context) = if (showsOther) AppMusic.toggle() else if (YouTubePlayer.isActive) YouTubePlayer.toggle() else connect(context) { player ->
        when {
            player.isPlaying -> player.pause()
            player.playbackState == Player.STATE_ENDED -> {
                player.seekToDefaultPosition()
                player.play()
            }
            else -> {
                //radio goes on with what is on air now, not with what was when it was paused
                if (player.currentMediaItem?.toTrack()?.isRadio == true) player.stop()
                //also retries after an error
                player.prepare()
                player.play()
            }
        }
    }

    /** Pauses without starting the service */
    fun pause() {
        if (YouTubePlayer.isActive) YouTubePlayer.pause()
        controller?.pause()
    }

    fun next(context: Context) = if (showsOther) AppMusic.next() else if (YouTubePlayer.isActive) YouTubePlayer.next() else connect(context) { it.seekToNext(); it.prepare() }

    fun previous(context: Context) = if (showsOther) AppMusic.previous() else if (YouTubePlayer.isActive) YouTubePlayer.previous() else connect(context) { it.seekToPrevious(); it.prepare() }

    fun seekTo(positionMs: Long) {
        when {
            showsOther -> AppMusic.seekTo(positionMs)
            YouTubePlayer.isActive -> YouTubePlayer.seekTo(positionMs)
            else -> controller?.seekTo(positionMs)
        }
    }

    fun setShuffle(context: Context, enabled: Boolean) {
        if (showsOther) return AppMusic.setShuffle(enabled)
        MusicSettings.shuffle.save(enabled)
        if (YouTubePlayer.isActive) YouTubePlayer.onModeChange() else connect(context) { it.shuffleModeEnabled = enabled }
    }

    fun nextRepeatMode(context: Context) {
        if (showsOther) return AppMusic.nextRepeatMode()
        val mode = repeatModeAfter(MusicSettings.repeatMode.getValue())
        MusicSettings.repeatMode.save(mode)
        if (YouTubePlayer.isActive) YouTubePlayer.onModeChange() else connect(context) { it.repeatMode = mode }
    }

    /** @param volume 0..100, takes effect at once if music is playing */
    fun setVolume(volume: Int) {
        controller?.volume = volume / 100f
        YouTubePlayer.setVolume(volume)
    }

    /** Drops a deleted track from the queue */
    fun remove(trackId: String) {
        YouTubePlayer.remove(trackId)
        val player = controller ?: return
        for (index in player.mediaItemCount - 1 downTo 0) {
            if (player.getMediaItemAt(index).mediaId == trackId) player.removeMediaItem(index)
        }
    }
}

internal fun repeatModeAfter(mode: Int): Int = when (mode) {
    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
    else -> Player.REPEAT_MODE_OFF
}

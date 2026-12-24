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

import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.core.net.toUri
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "AppMusic"

/** How long the app may take to follow a button before the player shows the truth again */
private const val PATIENCE_MS = 1500L

/** Longer than the time in which an app takes two presses of play/pause for one of next */
private const val DOUBLE_PRESS_MS = 700L

/** The app behind a [MusicState], if it is not this one */
data class PlayingApp(
    val packageName: String,
    val label: String,
    val songs: Songs = Songs.SHOWN,
    val canSeek: Boolean = false,
    val canShuffle: Boolean = false,
    val canRepeat: Boolean = false
) {
    enum class Songs {
        SHOWN,

        /** The app has not played anything yet */
        NONE,

        /** The app keeps what it plays to itself */
        HIDDEN
    }
}

/** An installed app that plays songs on request */
class MusicApp(
    val service: ComponentName,
    val label: String,
    val icon: Bitmap?
) {
    val packageName: String get() = service.packageName

    /** YouTube's own apps pause in the background for everyone without a subscription */
    val needsPremium: Boolean get() = packageName.startsWith("com.google.android.")
}

/**
 * Shows and controls the music app that a song was handed to, see [HiddenYouTube], by the service that
 * music apps offer to cars, watches and other apps. That takes no permission, and the app decides what to tell.
 *
 * Seeing every app at once would take notification access, but Play Protect refuses to install
 * apps from outside the store that could ask for it.
 *
 * For the main thread only.
 */
object AppMusic {
    private var context: Context? = null
    private var service: ComponentName? = null
    private var label = ""
    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var refused = false

    /** Shown again until the connection stands, coming back would flicker otherwise */
    private var last: MusicState? = null
    private var lastService: ComponentName? = null
    private var lastPositionMs = 0L

    private val mainThread = Handler(Looper.getMainLooper())

    /** What the last press should lead to, null once the app has followed */
    private var asked: Boolean? = null
    private var blindPressAt = -DOUBLE_PRESS_MS
    private val giveUp = Runnable {
        asked = null
        publish()
    }

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = publish()

        override fun onPlayerError(error: PlaybackException) = publish()
    }

    /** Connects to [music]. The app starts if necessary, but plays nothing by itself */
    fun start(context: Context, music: MusicApp) {
        if (music.service == service && (controller != null || future?.isDone == false)) return
        val app = context.applicationContext
        val token = runCatching { SessionToken(app, music.service) }
            .onFailure { Logger.warning(TAG, "${music.service} offers no controls", it) }
            .getOrNull()
        connect(app, music.service, music.label, token)
    }

    internal fun connect(context: Context, service: ComponentName, label: String, token: SessionToken?) {
        stop()
        this.context = context
        this.service = service
        this.label = label
        if (token == null) {
            refused = true
            return publish()
        }
        last?.takeIf { service == lastService }?.let(MusicPlayer::onAppState)
        val pending = MediaController.Builder(context, token)
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) {
                    //the app has closed
                    if (AppMusic.controller !== controller) return
                    AppMusic.controller = null
                    publish()
                }
            })
            .buildAsync()
        future = pending
        pending.addListener({
            if (future !== pending) return@addListener
            val connected = runCatching { pending.get() }
                .onFailure { Logger.warning(TAG, "$service does not let this app in", it) }
                .getOrNull()
            refused = connected == null
            controller = connected
            connected?.addListener(playerListener)
            publish()
        }, ContextCompat.getMainExecutor(context))
    }

    /** Lets go of the app, its music goes on */
    fun stop() {
        controller?.let { lastPositionMs = it.currentPosition }
        forget()
        val released = future
        //first, so that the end of this connection does not count as the end of the app
        future = null
        controller = null
        service = null
        released?.let(MediaController::releaseFuture)
        refused = false
        MusicPlayer.onAppState(null)
    }

    private fun forget() {
        mainThread.removeCallbacks(giveUp)
        asked = null
    }

    private fun publish() {
        val service = service ?: return
        val player = controller
        if (asked != null && player?.playWhenReady == asked) forget()
        val state = stateOf(service, player)
        last = state
        lastService = service
        MusicPlayer.onAppState(state)
    }

    private fun stateOf(service: ComponentName, player: Player?): MusicState {
        val metadata = player?.mediaMetadata
        val title = (metadata?.title ?: metadata?.displayTitle)?.toString()?.trim().orEmpty()
        if (player == null || metadata == null || title.isEmpty()) {
            val hidden = refused || player?.isCommandAvailable(Player.COMMAND_GET_METADATA) == false
            return MusicState(
                track = Track("app:${service.packageName}", label, "", 0L, ""),
                app = PlayingApp(
                    packageName = service.packageName,
                    label = label,
                    songs = if (hidden) PlayingApp.Songs.HIDDEN else PlayingApp.Songs.NONE
                )
            )
        }
        val artist = (metadata.artist ?: metadata.albumArtist ?: metadata.subtitle)?.toString()?.trim().orEmpty()
        val durationMs = player.duration.coerceAtLeast(0L)
        return MusicState(
            track = Track(
                id = "app:${service.packageName}:$title:$artist",
                title = title,
                artist = artist,
                durationMs = durationMs,
                uri = "",
                coverUri = metadata.artworkUri?.toString()
            ),
            playing = asked ?: player.isPlaying,
            loading = asked == null && player.playWhenReady && player.playbackState == Player.STATE_BUFFERING,
            failed = player.playerError != null,
            durationMs = durationMs,
            shuffle = player.shuffleModeEnabled,
            repeatMode = player.repeatMode,
            app = PlayingApp(
                packageName = service.packageName,
                label = label,
                canSeek = player.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM),
                canShuffle = player.isCommandAvailable(Player.COMMAND_SET_SHUFFLE_MODE),
                canRepeat = player.isCommandAvailable(Player.COMMAND_SET_REPEAT_MODE)
            )
        )
    }

    internal val positionMs: Long get() = controller?.currentPosition ?: lastPositionMs

    /**
     * Most apps let others only watch. The buttons then take the way of those on a headset,
     * which Android leads to the app that played last.
     */
    private fun press(command: Int, keyCode: Int, action: (Player) -> Unit) {
        val player = controller
        if (player != null && player.isCommandAvailable(command)) action(player)
        else context?.let { pressMediaKey(it, keyCode) }
    }

    internal fun toggle() {
        val player = controller
        val context = context ?: return
        if (player == null || last?.app?.songs != PlayingApp.Songs.SHOWN) {
            //no way to know whether it plays, and a second press in a row would skip the song
            val now = SystemClock.uptimeMillis()
            if (now - blindPressAt in 0 until DOUBLE_PRESS_MS) return
            blindPressAt = now
            return pressMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        }
        val active = player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING
        val play = !(asked ?: (player.playWhenReady && active))
        if (player.isCommandAvailable(Player.COMMAND_PLAY_PAUSE)) {
            if (play) {
                player.prepare()
                player.play()
            } else {
                player.pause()
            }
            return
        }
        //never the button for both: apps wait whether a second press follows, which means the next song to them
        pressMediaKey(context, if (play) KeyEvent.KEYCODE_MEDIA_PLAY else KeyEvent.KEYCODE_MEDIA_PAUSE)
        mainThread.removeCallbacks(giveUp)
        mainThread.postDelayed(giveUp, PATIENCE_MS)
        asked = play
        publish()
    }

    internal fun pause() {
        if (service != null) press(Player.COMMAND_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PAUSE, Player::pause)
    }

    internal fun next() = press(Player.COMMAND_SEEK_TO_NEXT, KeyEvent.KEYCODE_MEDIA_NEXT, Player::seekToNext)

    internal fun previous() = press(Player.COMMAND_SEEK_TO_PREVIOUS, KeyEvent.KEYCODE_MEDIA_PREVIOUS, Player::seekToPrevious)

    internal fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs)
    }

    internal fun setShuffle(enabled: Boolean) {
        controller?.shuffleModeEnabled = enabled
    }

    internal fun nextRepeatMode() {
        controller?.let { it.repeatMode = repeatModeAfter(it.repeatMode) }
    }
}

/** Presses a media button, which reaches whatever app plays music on this phone */
private fun pressMediaKey(context: Context, keyCode: Int) {
    val audio = context.getSystemService(AudioManager::class.java) ?: return
    audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
    audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
}

/** What an app may want to know to find a song: its page, or its name */
internal fun songIntents(packageName: String, track: Track): List<Intent> = listOfNotNull(
    track.youTubeId?.let { Intent(Intent.ACTION_VIEW, "https://music.youtube.com/watch?v=$it".toUri()) },
    //the way voice assistants do it
    Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
        .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
        .putExtra(SearchManager.QUERY, track.searchText())
).map { it.setPackage(packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

/** Without what a video adds to the name of a song */
internal fun Track.searchText(): String {
    val song = title
        .replace(Regex("""[(\[][^()\[\]]*(official|video|lyric|audio|visuali[sz]er|\bmv\b|\bhd\b|\b4k\b)[^()\[\]]*[)\]]""", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .ifEmpty { title }
    //most videos name the artist themselves
    if (Regex("\\s[-–—]\\s").containsMatchIn(song)) return song
    return "$song ${artist.removeSuffix("VEVO")}".trim()
}

private val AnySong = youTubeTrack("dQw4w9WgXcQ", "Song", "Artist")

/** All apps that play a song on request and can be controlled while they do */
suspend fun findMusicApps(context: Context): List<MusicApp> = withContext(Dispatchers.IO) {
    val packages = context.packageManager
    listOf(
        "androidx.media3.session.MediaLibraryService",
        "androidx.media3.session.MediaSessionService",
        "android.media.browse.MediaBrowserService"
    ).flatMap { packages.queryIntentServices(Intent(it), 0) }
        .map { it.serviceInfo }
        .filter { it.exported && it.permission == null && it.packageName != context.packageName }
        .distinctBy { it.packageName }
        .filter { service -> songIntents(service.packageName, AnySong).any { it.resolveActivity(packages) != null } }
        .map { service ->
            val app = service.applicationInfo
            MusicApp(
                service = ComponentName(service.packageName, service.name),
                label = app.loadLabel(packages).toString(),
                icon = runCatching { app.loadIcon(packages).toBitmap(96, 96) }.getOrNull()
            )
        }
        .sortedBy { it.label.lowercase() }
}

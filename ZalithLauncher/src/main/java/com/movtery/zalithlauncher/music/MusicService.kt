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

import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.setting.MusicSettings

/** Small buffers: a game wants the memory more than the player does */
private const val BUFFER_BYTES = 3 * 1024 * 1024

/**
 * Owns the player. As a media service it keeps playing behind a running game, with controls in the
 * notification and on the lock screen.
 */
@OptIn(UnstableApi::class)
class MusicService : MediaSessionService() {
    private var session: MediaSession? = null
    private val handler = Handler(Looper.getMainLooper())

    /** Nothing keeps the phone awake between two attempts to reach a station */
    private val wakeLock by lazy {
        getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$packageName:radio")
            .apply { setReferenceCounted(false) }
    }

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                //pauses for calls and other players; the game itself never asks for the focus
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setLoadControl(DefaultLoadControl.Builder().setTargetBufferBytes(BUFFER_BYTES).build())
            .build()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
            .build()
        player.volume = MusicSettings.volume.getValue() / 100f
        player.shuffleModeEnabled = MusicSettings.shuffle.getValue()
        player.repeatMode = MusicSettings.repeatMode.getValue()
        player.addListener(RadioReconnect(player, ::runLater))
        player.addListener(SkipUnavailable(player))

        setMediaNotificationProvider(
            object : DefaultMediaNotificationProvider(this) {
                //stations without a current title at least have a name
                override fun getNotificationContentTitle(metadata: MediaMetadata): CharSequence? =
                    metadata.title ?: metadata.station
            }.apply { setSmallIcon(R.drawable.ic_music_note) }
        )
        //no session activity on purpose: opening the launcher from the notification would close a running game
        session = MediaSession.Builder(this, player)
            .setCallback(ResolveUris)
            .build()
    }

    private fun runLater(delay: Long, action: () -> Unit) {
        wakeLock.acquire(delay + 5_000L)
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed(action, delay)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /** The app was swiped away. By default whatever plays goes on, the notification still stops it */
    override fun onTaskRemoved(rootIntent: Intent?) {
        if (MusicSettings.playAfterClosing.getValue()) super.onTaskRemoved(rootIntent) else pauseAllPlayersAndStopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (wakeLock.isHeld) wakeLock.release()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    private object ResolveUris : MediaSession.Callback {
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>
        ): ListenableFuture<List<MediaItem>> = Futures.immediateFuture(
            mediaItems.map { item ->
                item.buildUpon()
                    .setUri(item.requestMetadata.mediaUri)
                    //the address alone often does not tell
                    .setMimeType(if (item.isHls) MimeTypes.APPLICATION_M3U8 else null)
                    .build()
            }
        )
    }
}

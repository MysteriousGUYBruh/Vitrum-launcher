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

import androidx.media3.common.PlaybackException
import androidx.media3.common.Player

/** After this many attempts in a row the station is given up, about ten minutes */
private const val MAX_ATTEMPTS = 23
private const val MAX_WAIT_MS = 30_000L

/** Decides when a station that dropped out is tried again: soon at first, then less and less often */
internal class ReconnectPlan {
    private var attempts = 0

    fun onPlaying() {
        attempts = 0
    }

    /** @return how long to wait, or null if trying again is of no use */
    fun waitAfter(errorCode: Int): Long? {
        val temporary = when (errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW,
            PlaybackException.ERROR_CODE_TIMEOUT -> true
            //also what a station answers that is just being restarted
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> attempts < 3
            else -> false
        }
        if (!temporary || attempts >= MAX_ATTEMPTS) return null
        return (1000L shl attempts++.coerceAtMost(5)).coerceAtMost(MAX_WAIT_MS)
    }
}

/**
 * Keeps a station on: brings it back after a tunnel or a change from wifi to mobile data, and does not go
 * on to the next one on the list just because the connection was closed.
 * @param schedule runs the last action it was given after a time in milliseconds
 */
internal class RadioReconnect(
    private val player: Player,
    private val schedule: (Long, () -> Unit) -> Unit
) : Player.Listener {
    private val plan = ReconnectPlan()

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) plan.onPlaying()
    }

    override fun onPlayerError(error: PlaybackException) = tryAgain(error.errorCode)

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED) tryAgain(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)
    }

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int
    ) {
        //radio has no end, so this was the connection
        if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION && oldPosition.mediaItem?.toTrack()?.isRadio == true) {
            player.seekToDefaultPosition(oldPosition.mediaItemIndex)
        }
    }

    private fun tryAgain(errorCode: Int) {
        val station = player.currentMediaItem?.takeIf { it.toTrack().isRadio } ?: return
        if (!player.playWhenReady) return
        val wait = plan.waitAfter(errorCode) ?: return
        schedule(wait) {
            //paused, retried by hand, or something else was chosen in the meantime
            val dropped = player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED
            if (dropped && player.playWhenReady && player.currentMediaItem == station) {
                player.seekToDefaultPosition()
                player.prepare()
            }
        }
    }
}

/** Goes on with the next song if one from Audius is gone, instead of falling silent */
internal class SkipUnavailable(private val player: Player) : Player.Listener {
    private var skipped = 0

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) skipped = 0
    }

    override fun onPlayerError(error: PlaybackException) {
        //without a connection the next one would not play either
        val gone = error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ||
                error.errorCode in PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED..PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED
        if (!gone || player.currentMediaItem?.toTrack()?.audiusId == null) return
        if (!player.playWhenReady || !player.hasNextMediaItem() || skipped++ >= MAX_SKIPS) return
        player.seekToNextMediaItem()
        player.prepare()
    }

    private companion object {
        const val MAX_SKIPS = 5
    }
}

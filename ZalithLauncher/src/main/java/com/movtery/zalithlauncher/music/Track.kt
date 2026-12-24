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

import android.net.Uri
import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata

private const val EXTRA_PAGE = "page"
private const val EXTRA_DURATION = "duration"
private const val EXTRA_HLS = "hls"

private const val YOUTUBE_PREFIX = "youtube:"
internal const val RADIO_PREFIX = "radio:"
internal const val AUDIUS_PREFIX = "audius:"

/** A song from the library, Audius or YouTube, or a radio station */
data class Track(
    /** The file name in the library, or the id of a video or station, see [youTubeId] and [stationId] */
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val uri: String,
    val coverUri: String? = null,
    /** Page of the track at its source */
    val pageUrl: String? = null,
    /** The stream is a list of short pieces instead of one endless file */
    val hls: Boolean = false
) {
    fun toMediaItem(): MediaItem = MediaItem.Builder()
        .setMediaId(id)
        //the service resolves this one, a plain uri does not reach it
        .setRequestMetadata(
            MediaItem.RequestMetadata.Builder()
                .setMediaUri(uri.toUri())
                .setExtras(Bundle().apply { putBoolean(EXTRA_HLS, hls) })
                .build()
        )
        .setMediaMetadata(
            MediaMetadata.Builder()
                //a station tells the title of its current song, which must not be hidden by its own name
                .setTitle(title.takeIf { !isRadio })
                .setStation(title.takeIf { isRadio })
                .setArtist(artist)
                .setArtworkUri(coverUri?.toUri())
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .setIsPlayable(true)
                .setExtras(Bundle().apply {
                    putString(EXTRA_PAGE, pageUrl)
                    putLong(EXTRA_DURATION, durationMs)
                })
                .build()
        )
        .build()
}

internal fun MediaItem.toTrack(): Track = Track(
    id = mediaId,
    title = (mediaMetadata.title ?: mediaMetadata.station)?.toString().orEmpty(),
    artist = mediaMetadata.artist?.toString().orEmpty(),
    durationMs = mediaMetadata.extras?.getLong(EXTRA_DURATION) ?: 0L,
    uri = (requestMetadata.mediaUri ?: Uri.EMPTY).toString(),
    coverUri = mediaMetadata.artworkUri?.toString(),
    pageUrl = mediaMetadata.extras?.getString(EXTRA_PAGE),
    hls = isHls
)

internal val MediaItem.isHls: Boolean get() = requestMetadata.extras?.getBoolean(EXTRA_HLS) == true

/** Set if this is a video, which only YouTube's own player may play */
val Track.youTubeId: String? get() = id.takeIf { it.startsWith(YOUTUBE_PREFIX) }?.removePrefix(YOUTUBE_PREFIX)

/** Set if this is a radio station */
val Track.stationId: String? get() = id.takeIf { it.startsWith(RADIO_PREFIX) }?.removePrefix(RADIO_PREFIX)
val Track.isRadio: Boolean get() = stationId != null

/** Set if this song is streamed by Audius */
val Track.audiusId: String? get() = id.takeIf { it.startsWith(AUDIUS_PREFIX) }?.removePrefix(AUDIUS_PREFIX)

fun youTubeTrack(
    videoId: String,
    title: String,
    channel: String,
    durationMs: Long = 0L,
    coverUri: String? = "https://i.ytimg.com/vi/$videoId/mqdefault.jpg"
) = Track(
    id = YOUTUBE_PREFIX + videoId,
    title = title,
    //channels that YouTube itself fills with the songs of an artist
    artist = channel.removeSuffix(" - Topic"),
    durationMs = durationMs,
    uri = "https://www.youtube.com/watch?v=$videoId",
    coverUri = coverUri,
    pageUrl = "https://music.youtube.com/watch?v=$videoId"
)

/** 83000 -> 1:23 */
fun formatTrackTime(millis: Long): String {
    val seconds = millis.coerceAtLeast(0L) / 1000
    val hours = seconds / 3600
    return if (hours > 0) "%d:%02d:%02d".format(hours, seconds / 60 % 60, seconds % 60)
    else "%d:%02d".format(seconds / 60, seconds % 60)
}

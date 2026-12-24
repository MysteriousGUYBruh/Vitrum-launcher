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

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.movtery.zalithlauncher.context.GlobalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val PHONE_PREFIX = "phone:"

/** Ringtones and voice messages are shorter than this */
private const val MIN_DURATION_MS = 30_000

private val AlbumArt: Uri = "content://media/external/audio/albumart".toUri()

/** The songs that are stored on this phone. They are played from where they are, nothing is copied */
object PhoneMusic {
    val permission: String get() =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE

    fun isAllowed(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED ||
                //granted for game folders outside the launcher, covers music as well. Fails without any storage
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)

    /** @param query words of the title, artist or album, empty for every song */
    suspend fun load(query: String): List<Track> = withContext(Dispatchers.IO) {
        readSongs(GlobalContext).filter { it.matches(query) }.map { it.toTrack() }
    }

    private fun readSongs(context: Context): List<PhoneSong> {
        val columns = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION
        )
        val cursor = context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            columns,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            null
        ) ?: return emptyList()
        return cursor.use {
            buildList {
                while (it.moveToNext()) add(
                    PhoneSong(
                        id = it.getLong(0),
                        title = it.getString(1).orEmpty(),
                        artist = known(it.getString(2)),
                        album = known(it.getString(3)),
                        albumId = it.getLong(4),
                        durationMs = it.getLong(5)
                    )
                )
            }
        }.filter { it.durationMs == 0L || it.durationMs >= MIN_DURATION_MS }.sortedBy { it.title.lowercase() }
    }

    /** Android's own word for a missing name is <unknown> */
    private fun known(name: String?): String = name?.takeIf { it != MediaStore.UNKNOWN_STRING }.orEmpty()
}

internal data class PhoneSong(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long
) {
    fun matches(query: String): Boolean = query.trim().split(Regex("\\s+")).all { word ->
        listOf(title, artist, album).any { it.contains(word, ignoreCase = true) }
    }

    fun toTrack() = Track(
        id = PHONE_PREFIX + id,
        title = title,
        artist = artist.ifEmpty { album },
        durationMs = durationMs,
        uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString(),
        coverUri = ContentUris.withAppendedId(AlbumArt, albumId).toString()
    )
}

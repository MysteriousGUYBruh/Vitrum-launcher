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

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.movtery.zalithlauncher.path.GLOBAL_JSON
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

private const val TAG = "MusicLibrary"
private const val COVER_SIZE = 512

private val AudioExtensions = setOf("mp3", "m4a", "aac", "ogg", "oga", "opus", "flac", "wav")

@Serializable
private data class StoredTrack(
    val file: String,
    val modified: Long,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val pageUrl: String? = null
)

/** Texts and pictures of YouTube may be kept for 30 days, then they have to be asked for again */
private const val YOUTUBE_FRESH_MS = 29L * 24 * 60 * 60 * 1000

@Serializable
internal data class SavedVideo(
    val id: String,
    val title: String,
    val channel: String,
    val durationMs: Long,
    val fetched: Long
) {
    fun isFresh(now: Long) = now - fetched in 0..YOUTUBE_FRESH_MS

    fun toTrack(now: Long): Track =
        if (isFresh(now)) youTubeTrack(id, title, channel, durationMs) else youTubeTrack(id, "youtu.be/$id", "")
}

@Serializable
internal data class SavedStation(
    val id: String,
    val name: String,
    val tags: String,
    val stream: String,
    val icon: String? = null,
    val page: String? = null,
    val hls: Boolean = false
) {
    fun toTrack() = Track(
        id = RADIO_PREFIX + id, title = name, artist = tags, durationMs = 0L,
        uri = stream, coverUri = icon, pageUrl = page, hls = hls
    )
}

/** Everything about a song from Audius except the music, which is always streamed */
@Serializable
internal data class SavedSong(
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val stream: String,
    val cover: String? = null,
    val page: String? = null
) {
    fun toTrack() = Track(
        id = AUDIUS_PREFIX + id, title = title, artist = artist, durationMs = durationMs,
        uri = stream, coverUri = cover, pageUrl = page
    )
}

/**
 * Songs in the launcher's own music folder: imported, or simply copied there. And links to songs on
 * Audius, radio stations and videos on YouTube
 */
object MusicLibrary {
    private val directory: File get() = File(PathManager.DIR_FILES_EXTERNAL, "music")
    private val index: File get() = File(directory, ".library.json")
    private val videoIndex: File get() = File(directory, ".youtube.json")
    private val stationIndex: File get() = File(directory, ".radio.json")
    private val songIndex: File get() = File(directory, ".audius.json")

    private val mutex = Mutex()
    private val _tracks = MutableStateFlow<List<Track>>(emptyList())
    val tracks = _tracks.asStateFlow()

    private val _videos = MutableStateFlow<List<Track>>(emptyList())

    /** Saved videos from YouTube, the newest first */
    val videos = _videos.asStateFlow()

    /** Reads the folder. Only new and changed files are opened */
    suspend fun refresh() = mutex.withLock {
        withContext(Dispatchers.IO) {
            scan()
            refreshVideos()
        }
    }

    private suspend fun refreshVideos() {
        val now = System.currentTimeMillis()
        val videos = readVideos()
        if (videos.all { it.isFresh(now) }) return
        writeVideos(
            videos.map { video ->
                if (video.isFresh(now)) return@map video
                runCatching { YouTubeApi.video(video.id).toSavedVideo(now) }
                    .onFailure { Logger.warning(TAG, "Failed to refresh ${video.id}", it) }
                    .getOrNull() ?: video
            }
        )
        scan()
    }

    private fun Track.toSavedVideo(now: Long) = SavedVideo(checkNotNull(youTubeId), title, artist, durationMs, now)

    private fun readVideos(): List<SavedVideo> = runCatching {
        GLOBAL_JSON.decodeFromString<List<SavedVideo>>(videoIndex.readText())
    }.getOrDefault(emptyList())

    private fun writeVideos(videos: List<SavedVideo>) {
        runCatching { videoIndex.writeText(GLOBAL_JSON.encodeToString(videos)) }
            .onFailure { Logger.warning(TAG, "Failed to save the videos", it) }
    }

    private fun Track.toSavedStation() = SavedStation(checkNotNull(stationId), title, artist, uri, coverUri, pageUrl, hls)

    private fun readStations(): List<SavedStation> = runCatching {
        GLOBAL_JSON.decodeFromString<List<SavedStation>>(stationIndex.readText())
    }.getOrDefault(emptyList())

    private fun writeStations(stations: List<SavedStation>) {
        runCatching { stationIndex.writeText(GLOBAL_JSON.encodeToString(stations)) }
            .onFailure { Logger.warning(TAG, "Failed to save the stations", it) }
    }

    private fun Track.toSavedSong() = SavedSong(checkNotNull(audiusId), title, artist, durationMs, uri, coverUri, pageUrl)

    private fun readSongs(): List<SavedSong> = runCatching {
        GLOBAL_JSON.decodeFromString<List<SavedSong>>(songIndex.readText())
    }.getOrDefault(emptyList())

    private fun writeSongs(songs: List<SavedSong>) {
        runCatching { songIndex.writeText(GLOBAL_JSON.encodeToString(songs)) }
            .onFailure { Logger.warning(TAG, "Failed to save the songs from Audius", it) }
    }

    /** Remembers songs from Audius, stations and videos. Only the links are kept, never the music */
    suspend fun save(tracks: List<Track>) = mutex.withLock {
        withContext(Dispatchers.IO) {
            directory.mkdirs()
            val now = System.currentTimeMillis()
            val added = tracks.filter { it.youTubeId != null }.map { it.toSavedVideo(now) }.distinctBy { it.id }
            val ids = added.map { it.id }.toSet()
            if (added.isNotEmpty()) writeVideos(readVideos().filter { it.id !in ids } + added)
            val stations = tracks.filter { it.isRadio }.map { it.toSavedStation() }
            if (stations.isNotEmpty()) writeStations((stations + readStations()).distinctBy { it.id })
            val songs = tracks.filter { it.audiusId != null }.map { it.toSavedSong() }
            if (songs.isNotEmpty()) writeSongs((songs + readSongs()).distinctBy { it.id })
            scan()
        }
    }

    private fun scan() {
        directory.mkdirs()
        //keeps the songs out of the phone's gallery and music apps
        File(directory, ".nomedia").createNewFile()

        val known = readIndex().associateBy { it.file }
        val stored = directory.listFiles().orEmpty()
            .filter { it.isFile && it.extension.lowercase() in AudioExtensions }
            .map { file -> known[file.name]?.takeIf { it.modified == file.lastModified() } ?: readFile(file) }
            .sortedBy { it.title.lowercase() }
        if (stored.toSet() != known.values.toSet()) writeIndex(stored)
        val now = System.currentTimeMillis()
        _tracks.value = (
            stored.map { it.toTrack() } + readStations().map { it.toTrack() } + readSongs().map { it.toTrack() }
        ).sortedBy { it.title.lowercase() }
        _videos.value = readVideos().map { it.toTrack(now) }.asReversed()
    }

    private fun StoredTrack.toTrack() = Track(
        id = file,
        title = title,
        artist = artist,
        durationMs = durationMs,
        uri = Uri.fromFile(File(directory, file)).toString(),
        coverUri = coverOf(file).takeIf { it.isFile }?.let { Uri.fromFile(it).toString() },
        pageUrl = pageUrl
    )

    private fun coverOf(fileName: String) = File(directory, ".covers/$fileName.jpg")

    private fun readIndex(): List<StoredTrack> = runCatching {
        GLOBAL_JSON.decodeFromString<List<StoredTrack>>(index.readText())
    }.getOrDefault(emptyList())

    private fun writeIndex(tracks: List<StoredTrack>) {
        runCatching { index.writeText(GLOBAL_JSON.encodeToString(tracks)) }
            .onFailure { Logger.warning(TAG, "Failed to save the index", it) }
    }

    private fun readFile(file: File): StoredTrack {
        var title: String? = null
        var artist: String? = null
        var duration = 0L
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            retriever.embeddedPicture?.let { saveCover(file.name, it) }
        } catch (e: Exception) {
            Logger.warning(TAG, "Failed to read ${file.name}", e)
        } finally {
            runCatching { retriever.release() }
        }
        return StoredTrack(
            file = file.name,
            modified = file.lastModified(),
            title = title?.trim()?.takeIf { it.isNotEmpty() } ?: file.nameWithoutExtension,
            artist = artist?.trim().orEmpty(),
            durationMs = duration
        )
    }

    private fun saveCover(fileName: String, image: ByteArray) {
        runCatching {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(image, 0, image.size, options)
            options.inSampleSize = (maxOf(options.outWidth, options.outHeight) / COVER_SIZE).coerceAtLeast(1)
            options.inJustDecodeBounds = false
            val bitmap = BitmapFactory.decodeByteArray(image, 0, image.size, options) ?: return
            val target = coverOf(fileName)
            target.parentFile?.mkdirs()
            target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            bitmap.recycle()
        }.onFailure { Logger.warning(TAG, "Failed to save the cover of $fileName", it) }
    }

    /** Copies songs into the library. @return how many of them were audio files */
    suspend fun import(context: Context, uris: List<Uri>): Int = mutex.withLock {
        withContext(Dispatchers.IO) {
            directory.mkdirs()
            val count = uris.count { uri ->
                ensureActive()
                val name = displayName(context, uri) ?: return@count false
                if (File(name).extension.lowercase() !in AudioExtensions) return@count false
                val target = freeFile(File(name).nameWithoutExtension, File(name).extension.lowercase())
                runCatching {
                    checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                        target.outputStream().use { input.copyTo(it) }
                    }
                }.onFailure {
                    Logger.warning(TAG, "Failed to import $name", it)
                    target.delete()
                }.isSuccess
            }
            scan()
            count
        }
    }

    private fun displayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment

    suspend fun delete(track: Track) = mutex.withLock {
        withContext(Dispatchers.IO) {
            val video = track.youTubeId
            val station = track.stationId
            val song = track.audiusId
            when {
                video != null -> writeVideos(readVideos().filter { it.id != video })
                station != null -> writeStations(readStations().filter { it.id != station })
                song != null -> writeSongs(readSongs().filter { it.id != song })
                else -> {
                    File(directory, track.id).delete()
                    coverOf(track.id).delete()
                }
            }
            scan()
        }
    }

    private fun freeFile(name: String, extension: String): File {
        val base = safeFileName(name)
        return generateSequence(1) { it + 1 }
            .map { File(directory, if (it == 1) "$base.$extension" else "$base ($it).$extension") }
            .first { !it.exists() }
    }
}

internal fun safeFileName(name: String): String =
    name.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_").trim().trimStart('.').take(100).trim().ifEmpty { "track" }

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

import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.movtery.zalithlauncher.BuildConfig
import com.movtery.zalithlauncher.BuildKeys
import com.movtery.zalithlauncher.context.GlobalContext
import com.movtery.zalithlauncher.path.GLOBAL_JSON
import com.movtery.zalithlauncher.path.createOkHttpClientBuilder
import com.movtery.zalithlauncher.path.createRequestBuilder
import com.movtery.zalithlauncher.setting.MusicSettings
import com.movtery.zalithlauncher.utils.network.ApiKeyCheck
import com.movtery.zalithlauncher.utils.network.cleanApiKey
import java.io.IOException
import java.net.URI
import java.security.MessageDigest
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

private const val API = "https://www.googleapis.com/youtube/v3"
private const val VIDEO_PARTS = "part=snippet,contentDetails,status"
private const val CACHED_ANSWERS = 30

/** Shorts, teasers and announcements are nothing to sit down for */
private const val SHORTEST_MS = 4 * 60_000L

/** Which videos a search prefers. The same for everyone, wherever the phone is */
private const val REGION = "regionCode=US"
private const val LANGUAGE = "relevanceLanguage=en"

/** Where a key for the API is made */
const val URL_YOUTUBE_KEY = "https://console.cloud.google.com/apis/library/youtube.googleapis.com"

class YouTubeException(val reason: Reason, message: String) : IOException(message) {
    enum class Reason { NO_KEY, KEY_REFUSED, LIMIT_REACHED, NOT_AVAILABLE, OTHER }
}

/** The user's own key, else the one of this build. Empty if there is none */
fun youTubeApiKey(): String =
    cleanApiKey(MusicSettings.youTubeApiKey.getValue()).ifEmpty { cleanApiKey(BuildKeys.YOUTUBE_API) }

/** Whether searches count for everyone who uses this build */
internal fun usesSharedYouTubeKey(): Boolean =
    cleanApiKey(MusicSettings.youTubeApiKey.getValue()).isEmpty() && BuildKeys.YOUTUBE_API.isNotBlank()

/**
 * Videos on YouTube, by its official Data API: https://developers.google.com/youtube/v3
 *
 * Google allows a key 100 searches a day, everything else is nearly free. Answers are kept until the
 * launcher closes so that going back to a search does not cost another one.
 */
object YouTubeApi {
    private val client by lazy { createOkHttpClientBuilder().build() }
    private val answers = object : LinkedHashMap<String, List<Track>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, List<Track>>) = size > CACHED_ANSWERS
    }

    /** What to show for the text of the search field: the chosen topic for none, the video or playlist for a link */
    suspend fun load(text: String): List<Track> = withContext(Dispatchers.IO) {
        val query = text.trim()
        if (query.isEmpty()) return@withContext topic(MusicSettings.videoTopic.getValue())
        synchronized(answers) { answers[query.lowercase()] }?.let { return@withContext it }
        val link = youTubeLink(query)
        val tracks = when {
            link is YouTubeLink.Video -> listOf(video(link.id))
            link is YouTubeLink.Playlist -> playlist(link.id)
            else -> search(query)
        }
        if (tracks.isNotEmpty()) synchronized(answers) { answers[query.lowercase()] = tracks }
        tracks
    }

    /** Title and channel of a video. Works without a key as well */
    suspend fun video(id: String): Track = withContext(Dispatchers.IO) {
        if (youTubeApiKey().isEmpty()) {
            val page = Uri.encode("https://www.youtube.com/watch?v=$id")
            val answer = client.newCall(createRequestBuilder("https://www.youtube.com/oembed?format=json&url=$page").build())
                .execute().use { response ->
                    //private, deleted, or not allowed to be shown outside of YouTube
                    if (response.code in 400..404) throw notAvailable()
                    if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                    GLOBAL_JSON.decodeFromString<EmbedAnswer>(checkNotNull(response.body).string())
                }
            youTubeTrack(id, answer.title, answer.author)
        } else {
            videos(listOf(id)).firstOrNull() ?: throw notAvailable()
        }
    }

    /** The latest videos about [topic]. An older list is better than none */
    internal suspend fun topic(topic: VideoTopic): List<Track> = withContext(Dispatchers.IO) {
        val stored = VideoTopicStore.read(topic)
        if (stored?.isFresh == true && stored.videos.isNotEmpty()) return@withContext stored.videos
        try {
            loadTopic(topic).also { if (it.isNotEmpty()) VideoTopicStore.write(topic, it) }
        } catch (e: IOException) {
            stored?.videos?.ifEmpty { null } ?: throw e
        }
    }

    private suspend fun loadTopic(topic: VideoTopic): List<Track> = coroutineScope {
        var failure: IOException? = null
        val uploads = topic.sources.map { source ->
            async {
                try {
                    source to uploads(source.channel, topic.perSource)
                } catch (e: IOException) {
                    //channels come and go
                    failure = e
                    null
                }
            }
        }.awaitAll().filterNotNull()
        if (uploads.isEmpty()) throw failure ?: notAvailable()

        val found = uploads.flatMap { it.second }.distinct().chunked(50)
            .map { ids -> async { get("videos?$VIDEO_PARTS&id=${ids.joinToString(",")}") } }
            .awaitAll()
        takeTurns(uploads.map { (source, ids) -> found.flatMap { topicVideos(it, ids.toSet(), source.title) } })
            .distinctBy { it.id }
    }

    /** Every channel has a list with all of its videos, the newest first */
    private fun uploads(channel: String, count: Int): List<String> =
        GLOBAL_JSON.decodeFromString<PlaylistAnswer>(
            get("playlistItems?part=contentDetails&maxResults=$count&playlistId=UU${channel.removePrefix("UC")}")
        ).items.mapNotNull { it.contentDetails?.videoId }

    private fun search(query: String): List<Track> {
        val found = GLOBAL_JSON.decodeFromString<SearchAnswer>(
            get(
                "search?part=id&type=video&videoEmbeddable=true" +
                        "&maxResults=30&$REGION&$LANGUAGE&q=${Uri.encode(query)}"
            )
        )
        return videos(found.items.mapNotNull { it.id?.videoId })
    }

    private fun playlist(id: String): List<Track> {
        val found = GLOBAL_JSON.decodeFromString<PlaylistAnswer>(
            get("playlistItems?part=contentDetails&maxResults=50&playlistId=${Uri.encode(id)}")
        )
        return videos(found.items.mapNotNull { it.contentDetails?.videoId })
    }

    private fun videos(ids: List<String>): List<Track> {
        if (ids.isEmpty()) return emptyList()
        val byId = parseVideos(get("videos?$VIDEO_PARTS&id=${ids.joinToString(",")}")).associateBy { it.youTubeId }
        return ids.distinct().mapNotNull(byId::get)
    }

    private fun get(path: String, key: String = youTubeApiKey()): String {
        if (key.isEmpty()) throw YouTubeException(YouTubeException.Reason.NO_KEY, "No API key")
        val request = createRequestBuilder("$API/$path")
            .header("X-Goog-Api-Key", key)
            //lets the owner of a key limit it to this app
            .header("X-Android-Package", BuildConfig.APPLICATION_ID)
            .apply { signature?.let { header("X-Android-Cert", it) } }
            .build()
        return client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw YouTubeException(errorReason(response.code, body), "HTTP ${response.code}")
            body
        }
    }

    /** Asks for a single video of the charts, which hardly counts against the daily limit */
    suspend fun check(key: String): ApiKeyCheck = withContext(Dispatchers.IO) {
        try {
            get("videos?part=id&chart=mostPopular&maxResults=1", key)
            ApiKeyCheck.VALID
        } catch (e: YouTubeException) {
            when (e.reason) {
                YouTubeException.Reason.KEY_REFUSED -> ApiKeyCheck.REJECTED
                //the key itself is fine
                YouTubeException.Reason.LIMIT_REACHED -> ApiKeyCheck.VALID
                else -> ApiKeyCheck.UNREACHABLE
            }
        } catch (_: IOException) {
            ApiKeyCheck.UNREACHABLE
        }
    }

    private fun notAvailable() = YouTubeException(YouTubeException.Reason.NOT_AVAILABLE, "Not available")

    /** SHA-1 of the certificate this app is signed with, as the API wants it */
    private val signature: String? by lazy {
        runCatching {
            val manager = GlobalContext.packageManager
            val name = GlobalContext.packageName
            val certificate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                manager.getPackageInfo(name, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners?.first()
            } else {
                @SuppressLint("PackageManagerGetSignatures")
                @Suppress("DEPRECATION")
                manager.getPackageInfo(name, PackageManager.GET_SIGNATURES).signatures?.first()
            }
            MessageDigest.getInstance("SHA-1").digest(checkNotNull(certificate).toByteArray())
                .joinToString("") { "%02X".format(it) }
        }.getOrNull()
    }
}

@Serializable
private class EmbedAnswer(val title: String, @SerialName("author_name") val author: String = "")

@Serializable
private class SearchAnswer(val items: List<SearchItem> = emptyList())

@Serializable
private class SearchItem(val id: SearchId? = null)

@Serializable
private class SearchId(val videoId: String? = null)

@Serializable
private class PlaylistAnswer(val items: List<PlaylistItem> = emptyList())

@Serializable
private class PlaylistItem(val contentDetails: PlaylistDetails? = null)

@Serializable
private class PlaylistDetails(val videoId: String? = null)

@Serializable
private class VideosAnswer(val items: List<VideoItem> = emptyList())

@Serializable
private class VideoItem(
    val id: String,
    val snippet: VideoSnippet? = null,
    val contentDetails: VideoDetails? = null,
    val status: VideoStatus? = null
)

@Serializable
private class VideoSnippet(
    val title: String = "",
    val channelTitle: String = "",
    val description: String = "",
    val tags: List<String> = emptyList(),
    val liveBroadcastContent: String = "none",
    val thumbnails: Map<String, VideoThumbnail> = emptyMap()
)

@Serializable
private class VideoThumbnail(val url: String = "")

@Serializable
private class VideoDetails(val duration: String? = null)

@Serializable
private class VideoStatus(val embeddable: Boolean = true)

/** Leaves out what the embedded player refuses to play */
internal fun parseVideos(json: String): List<Track> = GLOBAL_JSON.decodeFromString<VideosAnswer>(json).items.toTracks()

/**
 * The videos of a channel that belong to a topic: long enough, about Minecraft, and with a fitting title
 * @param ids those of the channel, in its order
 */
internal fun topicVideos(json: String, ids: Set<String>, title: Regex?): List<Track> {
    val byId = GLOBAL_JSON.decodeFromString<VideosAnswer>(json).items
        .filter { video ->
            val snippet = video.snippet ?: return@filter false
            video.id in ids && snippet.liveBroadcastContent == "none" &&
                    title?.containsMatchIn(snippet.title) != false &&
                    (snippet.tags + snippet.title + snippet.description).any { it.contains("minecraft", ignoreCase = true) }
        }
        .toTracks()
        .filter { it.durationMs >= SHORTEST_MS }
        .associateBy { it.youTubeId }
    return ids.mapNotNull(byId::get)
}

private fun List<VideoItem>.toTracks(): List<Track> =
    this
        .filter { it.status?.embeddable != false && it.snippet != null && it.snippet.liveBroadcastContent != "upcoming" }
        .map { video ->
            val snippet = checkNotNull(video.snippet)
            youTubeTrack(
                videoId = video.id,
                title = unescape(snippet.title).trim(),
                channel = unescape(snippet.channelTitle).trim(),
                durationMs = runCatching { Duration.parse(video.contentDetails?.duration).toMillis() }.getOrDefault(0L),
                coverUri = snippet.thumbnails.let { it["medium"] ?: it["default"] }?.url
            )
        }
        //lists show a video only once
        .distinctBy { it.id }

/** The API escapes some texts as if they went straight into a web page */
private fun unescape(text: String): String = text
    .replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")

internal fun errorReason(code: Int, body: String): YouTubeException.Reason = when {
    code == 429 || "quotaExceeded" in body || "rateLimitExceeded" in body || "dailyLimitExceeded" in body ->
        YouTubeException.Reason.LIMIT_REACHED
    code == 401 || code == 403 || "API_KEY_INVALID" in body || "keyInvalid" in body -> YouTubeException.Reason.KEY_REFUSED
    code == 404 -> YouTubeException.Reason.NOT_AVAILABLE
    else -> YouTubeException.Reason.OTHER
}

internal sealed interface YouTubeLink {
    data class Video(val id: String) : YouTubeLink
    data class Playlist(val id: String) : YouTubeLink
}

private val VideoId = Regex("[A-Za-z0-9_-]{11}")
private val PlaylistId = Regex("[A-Za-z0-9_-]{12,}")

/** Understands the links that YouTube and YouTube Music share */
internal fun youTubeLink(text: String): YouTubeLink? {
    if (text.any { it.isWhitespace() }) return null
    val uri = runCatching { URI(if ("://" in text) text else "https://$text") }.getOrNull() ?: return null
    val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.")?.removePrefix("music.") ?: return null
    val path = uri.path.orEmpty().trim('/').split('/')
    val parameters = uri.rawQuery.orEmpty().split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
    val video = when {
        host == "youtu.be" -> path.first()
        host != "youtube.com" -> return null
        path.first() == "watch" -> parameters["v"]
        path.first() in setOf("shorts", "embed", "live") -> path.getOrNull(1)
        else -> null
    }
    video?.takeIf(VideoId::matches)?.let { return YouTubeLink.Video(it) }
    return parameters["list"]?.takeIf(PlaylistId::matches)?.let { YouTubeLink.Playlist(it) }
}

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
import com.movtery.zalithlauncher.BuildKeys
import com.movtery.zalithlauncher.path.GLOBAL_CLIENT
import com.movtery.zalithlauncher.path.GLOBAL_JSON
import com.movtery.zalithlauncher.utils.network.safeBodyAsText
import io.ktor.client.request.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

private const val API = "https://api.audius.co/v1"
private const val RESULT_LIMIT = 60

/**
 * Search in Audius, an open platform where artists publish their own music for free streaming.
 * Its API may be used by any app without a key: https://docs.audius.org/api
 */
object AudiusApi {
    /** Audius asks apps to say who they are */
    private val appName = "app_name=${Uri.encode(BuildKeys.LAUNCHER_SHORT_NAME)}"

    suspend fun search(query: String): List<Track> =
        request("$API/tracks/search?query=${Uri.encode(query)}&limit=$RESULT_LIMIT&$appName")

    /** The most played songs there are. Those of the week have few listeners and make a poor first impression */
    suspend fun popular(): List<Track> = request("$API/tracks/trending?time=allTime&limit=$RESULT_LIMIT&$appName")

    /** Songs by title, artist or genre, or the popular ones if [text] is empty */
    suspend fun load(text: String): List<Track> = text.trim().let { if (it.isEmpty()) popular() else search(it) }

    private suspend fun request(url: String): List<Track> = withContext(Dispatchers.IO) {
        parseAudiusTracks(GLOBAL_CLIENT.get(url).safeBodyAsText(), appName)
    }
}

@Serializable
private class TracksResponse(val data: List<AudiusTrack>? = null)

@Serializable
private class AudiusTrack(
    val id: String,
    val title: String,
    val duration: Long? = null,
    val permalink: String? = null,
    val artwork: Map<String, JsonElement>? = null,
    val user: AudiusUser? = null,
    val access: AudiusAccess? = null,
    @SerialName("is_streamable") val isStreamable: Boolean? = null,
    @SerialName("is_delete") val isDeleted: Boolean? = null,
    @SerialName("is_unlisted") val isUnlisted: Boolean? = null,
    @SerialName("is_stream_gated") val isGated: Boolean? = null,
    /** The artist wants the song to be played by these apps only */
    @SerialName("allowed_api_keys") val allowedApps: List<String>? = null
)

@Serializable
private class AudiusUser(val name: String? = null, val handle: String? = null)

@Serializable
private class AudiusAccess(val stream: Boolean? = null)

/** Keeps what anyone may play in any app */
internal fun parseAudiusTracks(json: String, appName: String): List<Track> =
    GLOBAL_JSON.decodeFromString<TracksResponse>(json).data.orEmpty()
        .filter { it.access?.stream != false && it.isStreamable != false && it.isDeleted != true && it.isUnlisted != true }
        .filter { it.isGated != true && it.allowedApps.isNullOrEmpty() }
        .map { track ->
            Track(
                id = AUDIUS_PREFIX + track.id,
                title = track.title.trim(),
                artist = track.user?.let { it.name?.takeIf(String::isNotBlank) ?: it.handle }.orEmpty().trim(),
                durationMs = (track.duration ?: 0L) * 1000L,
                uri = audiusStream(track.id, appName),
                coverUri = track.artwork?.get("480x480")?.let { (it as? JsonPrimitive)?.content },
                pageUrl = track.permalink?.let { "https://audius.co$it" }
            )
        }

private fun audiusStream(id: String, appName: String) = "$API/tracks/$id/stream?$appName"

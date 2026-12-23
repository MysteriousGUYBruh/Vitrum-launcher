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
import android.net.Uri
import android.telephony.TelephonyManager
import com.movtery.zalithlauncher.context.GlobalContext
import com.movtery.zalithlauncher.path.GLOBAL_JSON
import com.movtery.zalithlauncher.path.createOkHttpClientBuilder
import com.movtery.zalithlauncher.path.createRequestBuilder
import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

private const val TAG = "RadioApi"
private const val RESULTS = 60
private const val CACHED_ANSWERS = 20

/** Fewer stations than this in a country are filled up with those of the whole world */
private const val FEW_STATIONS = 15

/** The first name leads to whichever server is up, the others are for when it does not */
private val Servers = listOf("all", "de1", "fi1", "de2", "at1")

/**
 * Internet radio by the Radio Browser directory: https://api.radio-browser.info
 *
 * Free for every app, without a key or a limit. The stations offer their streams for listening
 * anywhere, so unlike [YouTubePlayer] they play without a picture and behind other apps.
 */
object RadioApi {
    private val client by lazy { createOkHttpClientBuilder().build() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var server = Servers.first()
    private val answers = object : LinkedHashMap<String, List<Track>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, List<Track>>) = size > CACHED_ANSWERS
    }

    /** Stations by name or kind of music, or the popular ones of the country if [text] is empty */
    suspend fun load(text: String): List<Track> = withContext(Dispatchers.IO) {
        val query = text.trim().lowercase()
        synchronized(answers) { answers[query] }?.let { return@withContext it }
        val found = if (query.isEmpty()) popular() else coroutineScope {
            val name = async { search("name=${Uri.encode(query)}") }
            val tag = async { search("tag=${Uri.encode(query)}") }
            name.await() + tag.await()
        }
        found.distinctBy { it.id }.also { if (it.isNotEmpty()) synchronized(answers) { answers[query] = it } }
    }

    private fun popular(): List<Track> {
        val local = userCountry()?.let { search("countrycode=$it") }.orEmpty()
        return if (local.size < FEW_STATIONS) local + search("") else local
    }

    private fun search(filter: String): List<Track> = parseStations(
        get("stations/search?hidebroken=true&is_https=true&order=clickcount&reverse=true&limit=$RESULTS&$filter")
    )

    /** The directory asks to be told when a station is chosen, its popular stations come from that */
    internal fun countPlay(track: Track) {
        val id = track.stationId ?: return
        scope.launch {
            runCatching { get("url/$id") }.onFailure { Logger.warning(TAG, "Failed to count a play", it) }
        }
    }

    private fun get(path: String): String {
        var failure: IOException? = null
        for (name in listOf(server) + (Servers - server)) {
            try {
                val request = createRequestBuilder("https://$name.api.radio-browser.info/json/$path").build()
                return client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                    checkNotNull(response.body).string()
                }.also { server = name }
            } catch (e: IOException) {
                Logger.warning(TAG, "$name does not answer: ${e.message}")
                failure = e
            }
        }
        throw checkNotNull(failure)
    }
}

/**
 * Two letters, like ID. By the mobile network or the SIM card, because the language of a phone says
 * little about where it is
 */
internal fun userCountry(): String? {
    val telephony = runCatching {
        GlobalContext.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    }.getOrNull()
    return sequenceOf(
        { telephony?.networkCountryIso },
        { telephony?.simCountryIso },
        { Locale.getDefault().country }
    ).mapNotNull { runCatching(it).getOrNull() }
        .map { it.uppercase(Locale.ROOT) }
        .firstOrNull { it.length == 2 && it.all { char -> char in 'A'..'Z' } }
}

@Serializable
private class Station(
    val stationuuid: String,
    val name: String = "",
    val url: String = "",
    val url_resolved: String = "",
    val homepage: String = "",
    val favicon: String = "",
    val tags: String = "",
    val hls: Int = 0,
    val lastcheckok: Int = 1
)

internal fun parseStations(json: String): List<Track> =
    GLOBAL_JSON.decodeFromString<List<Station>>(json)
        .filter { it.lastcheckok == 1 && it.name.isNotBlank() }
        .mapNotNull { station ->
            val stream = station.url_resolved.ifBlank { station.url }.takeIf(::isWebAddress) ?: return@mapNotNull null
            Track(
                id = RADIO_PREFIX + station.stationuuid,
                title = station.name.trim().replace(Regex("\\s+"), " "),
                artist = station.tags.split(',').map(String::trim).filter(String::isNotEmpty).take(3).joinToString(", "),
                durationMs = 0L,
                uri = stream,
                coverUri = station.favicon.takeIf(::isWebAddress),
                pageUrl = station.homepage.takeIf(::isWebAddress),
                hls = station.hls == 1
            )
        }

private fun isWebAddress(text: String) = text.startsWith("https://") || text.startsWith("http://")

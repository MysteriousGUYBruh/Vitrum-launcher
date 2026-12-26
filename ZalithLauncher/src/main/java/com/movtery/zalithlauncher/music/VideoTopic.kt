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

import androidx.annotation.StringRes
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.path.GLOBAL_JSON
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.File
import kotlinx.serialization.Serializable

private const val TAG = "VideoTopic"

/** Loading a topic costs a few of the requests that everyone with the built-in key shares */
private const val FRESH_MS = 12 * 60 * 60_000L

/**
 * What the videos are about as long as nobody searches for something else. All of it is Minecraft, by
 * channels that make this kind of video all the time, because a search for each visit would use up the
 * hundred searches a day at once.
 *
 * @param channels ids of the channels
 * @param title what a title has to contain, for channels that make other videos as well
 */
enum class VideoTopic(
    @param:StringRes val nameRes: Int,
    private val channels: List<String> = emptyList(),
    private val title: Regex? = null
) {
    /** A bit of everything */
    ALL(R.string.video_topic_all),
    HORROR(
        R.string.video_topic_horror,
        listOf(
            "UCS3Iac7JbyHzuXmYj34weRw", //Swayle
            "UCAb5fqk2815yU_6q-xS80Pw", //ShadowMech
            "UC6Wl77tvLJCAZDlzq2CWJhg", //Vivilly
            "UCsWwltHud8jAo7txdIOqMSg", //Chiefxd
            "UC-gegyNdtUkHX7L4shXAFcA", //Vrumpo
            "UCb4GRC2hfjGY19Yq8KMB46Q" //Evident
        ),
        Regex("horror|scar[yie]|terrif|creep(?!er)|dweller|nightmare|haunt|disturb|curse|fog|fear|evil|parasite", RegexOption.IGNORE_CASE)
    ),
    SMP(
        R.string.video_topic_smp,
        listOf(
            "UCPLMPHT-d8GZOqL_AHJFdQQ", //Parrot
            "UChsvwjv3ApZNAz3oeiUAWWQ", //JoofyLooby
            "UCkzzNLnuM-VsATWC53ehwOQ", //Wemmbu
            "UCJlOlrSThvTXZjVh_QvR61w", //Zapz
            "UCzTlXb7ivVzuFlugVCv3Kvg" //LDShadowLady
        ),
        Regex("""smp|server|\bwar\b|movie|civili|players|kingdom|empire|lifesteal""", RegexOption.IGNORE_CASE)
    ),
    HARDCORE(
        R.string.video_topic_hardcore,
        listOf(
            "UCiSVf-UpLC9rRjAT1qRTW0g", //Forge Labs
            "UCeZLY7nvNGAwIw56Swpgccg", //Mozi
            "UC9FkeEFIGd9FXRfxpTltXYA", //Luke TheNotable
            "UCdm0k5XKwd_a29xT0nEJpNA", //Waffles
            "UCdYVFYG2TqcSLfBgCtu1f2A", //Suev
            "UCSOhRA9nE6wNLHlYF2XdsvA" //WelcominTV
        ),
        Regex("""hardcore|\bdays\b|surviv""", RegexOption.IGNORE_CASE)
    ),
    MODS(
        R.string.video_topic_mods,
        listOf(
            "UC0E_vIe1e1lVeojYOgVg_5Q", //AsianHalfSquat
            "UCnnkTXnyn0uZzmArZO99Klg", //EnderVerse
            "UC6zw0qIg552BKWnWBIbmb6g" //Lupin
        ),
        Regex("""\bmods?\b|modpack|data ?pack|add-?on""", RegexOption.IGNORE_CASE)
    ),
    BUILDS(
        R.string.video_topic_builds,
        listOf(
            "UCR9Gcq0CMm6YgTzsDxAxjOQ", //Grian
            "UChFur_NwVSbUozOcF_F2kMg", //Mumbo Jumbo
            "UClu2e7S8atp6tG2galK9hgg", //BdoubleO100
            "UCwqJYTxm3FAZXeV58EdFcRQ", //fWhip
            "UCUBsjvdHcwZd3ztdY1Zadcw", //GeminiTay
            "UCgVWsL9Do0tKUPBD5GpIKZw" //Eyecraftmc
        )
    );

    internal class Source(val channel: String, val title: Regex?)

    /** Where the videos come from, and how many of each channel are looked at */
    internal val sources: List<Source>
        get() = if (this == ALL) (entries - ALL).flatMap { it.sources.take(2) } else channels.map { Source(it, title) }
    internal val perSource: Int get() = if (this == ALL) 5 else 16
}

/** One of each channel in turn, so that the busiest one does not fill the list */
internal fun <T> takeTurns(lists: List<List<T>>): List<T> = buildList {
    for (index in 0 until (lists.maxOfOrNull { it.size } ?: 0)) lists.forEach { list -> list.getOrNull(index)?.let(::add) }
}

/** The lists as they were loaded last. Launcher and game share them */
internal object VideoTopicStore {
    @Serializable
    private class Video(val id: String, val title: String, val channel: String, val durationMs: Long, val cover: String? = null)

    class Stored(val videos: List<Track>, val isFresh: Boolean)

    private fun file(topic: VideoTopic) = File(PathManager.DIR_CACHE, "videos_${topic.name.lowercase()}.json")

    fun read(topic: VideoTopic, now: Long = System.currentTimeMillis()): Stored? = runCatching {
        val file = file(topic).takeIf { it.isFile } ?: return null
        val videos = GLOBAL_JSON.decodeFromString<List<Video>>(file.readText())
            .map { youTubeTrack(it.id, it.title, it.channel, it.durationMs, it.cover) }
        //a clock that was set back must not keep a list forever
        Stored(videos, now - file.lastModified() in 0..FRESH_MS)
    }.onFailure { Logger.warning(TAG, "Failed to read the stored list", it) }.getOrNull()

    fun write(topic: VideoTopic, videos: List<Track>) {
        runCatching {
            val stored = videos.map { Video(checkNotNull(it.youTubeId), it.title, it.artist, it.durationMs, it.coverUri) }
            val part = File.createTempFile("videos", null, PathManager.DIR_CACHE)
            part.writeText(GLOBAL_JSON.encodeToString(stored))
            check(part.renameTo(file(topic)))
        }.onFailure { Logger.warning(TAG, "Failed to store the list", it) }
    }
}

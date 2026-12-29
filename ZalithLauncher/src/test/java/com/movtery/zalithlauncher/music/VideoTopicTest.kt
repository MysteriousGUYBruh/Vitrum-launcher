package com.movtery.zalithlauncher.music

import android.app.Application
import com.movtery.zalithlauncher.context.GlobalContext
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.ui.ShadowMMKV
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, shadows = [ShadowMMKV::class])
class VideoTopicTest {
    private fun video(id: String, title: String, duration: String = "PT25M", more: String = "", live: String = "none") =
        """{"id":"$id","snippet":{"title":"$title","channelTitle":"Somebody","liveBroadcastContent":"$live"$more},"contentDetails":{"duration":"$duration"}}"""

    @Test
    fun keepsWhatBelongsToTheTopic() {
        val json = """{"items":[${listOf(
            video("a", "The Longest Minecraft War"),
            video("b", "This Minecraft War #shorts", duration = "PT45S"),
            video("c", "I watched a war movie"),
            video("d", "A cute Minecraft house"),
            video("e", "The Kingdom is back", more = ""","tags":["Minecraft","mods"]"""),
            video("f", "Lifesteal", more = ""","description":"A story on a MINECRAFT server""""),
            video("g", "Minecraft SMP live", live = "live"),
            video("h", "Minecraft SMP by another channel")
        ).joinToString(",")}]}"""
        val movies = VideoTopic.SMP.sources.first().title
        assertEquals(listOf("f", "e", "a"), topicVideos(json, linkedSetOf("f", "g", "e", "d", "c", "b", "a"), movies).map { it.youTubeId })
        assertEquals("some channels only make what fits", listOf("a", "d"), topicVideos(json, linkedSetOf("a", "d"), null).map { it.youTubeId })
    }

    @Test
    fun channelsTakeTurns() {
        assertEquals(listOf(1, 4, 5, 2, 6, 3), takeTurns(listOf(listOf(1, 2, 3), listOf(4), listOf(5, 6))))
        assertTrue(takeTurns(emptyList<List<Int>>()).isEmpty())
    }

    @Test
    fun everyTopicHasItsOwnChannels() {
        val channels = (VideoTopic.entries - VideoTopic.ALL).flatMap { topic -> topic.sources.map { it.channel } }
        assertTrue(channels.all { Regex("UC[A-Za-z0-9_-]{22}").matches(it) })
        assertEquals("none twice", channels.size, channels.distinct().size)
        assertEquals("something of each", 8, VideoTopic.ALL.sources.size)
        assertTrue("one request for all of them", VideoTopic.ALL.sources.size * VideoTopic.ALL.perSource <= 50)
    }

    @Test
    fun remembersAListForHalfADay() {
        GlobalContext = RuntimeEnvironment.getApplication()
        GlobalContext.applicationInfo.nativeLibraryDir = GlobalContext.filesDir.absolutePath
        PathManager.refreshPaths(GlobalContext)
        assertNull(VideoTopicStore.read(VideoTopic.SMP))
        val videos = listOf(youTubeTrack("aaaaaaaaaaa", "The \"Movie\"", "Somebody", 1_800_000L))
        VideoTopicStore.write(VideoTopic.SMP, videos)
        val hour = 60 * 60_000L
        val now = System.currentTimeMillis()
        assertEquals(videos, VideoTopicStore.read(VideoTopic.SMP, now + hour)!!.videos)
        assertTrue(VideoTopicStore.read(VideoTopic.SMP, now + hour)!!.isFresh)
        assertFalse(VideoTopicStore.read(VideoTopic.SMP, now + 13 * hour)!!.isFresh)
        assertNull(VideoTopicStore.read(VideoTopic.MODS))
    }
}

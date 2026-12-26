package com.movtery.zalithlauncher.music

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeTest {
    @Test
    fun understandsSharedLinks() {
        val song = YouTubeLink.Video("dQw4w9WgXcQ")
        listOf(
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ&si=abc",
            "https://youtu.be/dQw4w9WgXcQ?si=abc", "youtu.be/dQw4w9WgXcQ",
            "https://www.youtube.com/watch?list=PL1234567890abc&v=dQw4w9WgXcQ",
            "https://m.youtube.com/shorts/dQw4w9WgXcQ"
        ).forEach { assertEquals(it, song, youTubeLink(it)) }
        assertEquals(YouTubeLink.Playlist("OLAK5uy_abcdefghij"), youTubeLink("https://music.youtube.com/playlist?list=OLAK5uy_abcdefghij"))
        listOf(
            "", "daft punk", "around", "https://example.org/watch?v=dQw4w9WgXcQ", "https://youtube.com.example.org/watch?v=dQw4w9WgXcQ",
            "https://youtu.be/x'});alert(1)", "https://music.youtube.com/"
        ).forEach { assertNull(it, youTubeLink(it)) }
    }

    @Test
    fun readsVideos() {
        val tracks = parseVideos(
            """{"items":[
            {"id":"aaaaaaaaaaa","snippet":{"title":"Rock &amp; Roll &#39;24","channelTitle":"Some Band - Topic","liveBroadcastContent":"none",
              "thumbnails":{"default":{"url":"https://i/d.jpg","width":120},"medium":{"url":"https://i/m.jpg"}}},
              "contentDetails":{"duration":"PT1H2M3S"},"status":{"embeddable":true}},
            {"id":"bbbbbbbbbbb","snippet":{"title":"Blocked","channelTitle":"X"},"status":{"embeddable":false}},
            {"id":"ccccccccccc","snippet":{"title":"Live","channelTitle":"X","liveBroadcastContent":"live"},"contentDetails":{"duration":"P0D"}},
            {"id":"eeeeeeeeeee","snippet":{"title":"Soon","channelTitle":"X","liveBroadcastContent":"upcoming"}},
            {"id":"ddddddddddd","snippet":{"title":"No length","channelTitle":"X"}}
            ],"pageInfo":{"totalResults":4}}"""
        )
        assertEquals("live ones can be watched, announced ones not yet", listOf("aaaaaaaaaaa", "ccccccccccc", "ddddddddddd"), tracks.map { it.youTubeId })
        with(tracks.first()) {
            assertEquals("Rock & Roll '24", title)
            assertEquals("Some Band", artist)
            assertEquals(3_723_000L, durationMs)
            assertEquals("https://i/m.jpg", coverUri)
        }
        assertEquals(0L, tracks.last().durationMs)
        assertNull(Track("song.mp3", "a", "b", 0, "file:///song.mp3").youTubeId)
    }

    @Test
    fun tellsErrorsApart() {
        assertEquals(YouTubeException.Reason.LIMIT_REACHED, errorReason(403, """{"error":{"errors":[{"reason":"quotaExceeded"}]}}"""))
        assertEquals(YouTubeException.Reason.LIMIT_REACHED, errorReason(429, ""))
        assertEquals(YouTubeException.Reason.KEY_REFUSED, errorReason(400, """{"error":{"details":[{"reason":"API_KEY_INVALID"}]}}"""))
        assertEquals(YouTubeException.Reason.KEY_REFUSED, errorReason(403, """{"error":{"errors":[{"reason":"accessNotConfigured"}]}}"""))
        assertEquals(YouTubeException.Reason.OTHER, errorReason(400, """{"error":{"errors":[{"reason":"invalidRegionCode"}]}}"""))
        assertTrue(failure(YouTubeException(YouTubeException.Reason.NO_KEY, "")).needsKey)
        assertFalse(failure(java.io.IOException()).needsKey)
        val limit = YouTubeException(YouTubeException.Reason.LIMIT_REACHED, "")
        assertTrue(failure(limit) { true }.needsKey)
        assertFalse(failure(limit) { false }.needsKey)
    }

    @Test
    fun savedSongsForgetTheirTextsInTime() {
        val day = 24L * 60 * 60 * 1000
        val saved = SavedVideo("aaaaaaaaaaa", "Title", "Channel", 1000, fetched = 0)
        assertEquals("Title", saved.toTrack(20 * day).title)
        assertEquals("youtu.be/aaaaaaaaaaa", saved.toTrack(31 * day).title)
        assertEquals("youtube:aaaaaaaaaaa", saved.toTrack(31 * day).id)
    }

    private val songs = ('a'..'e').map { Track("$it", "$it", "", 0, "") }

    @Test
    fun queuePlaysInOrder() {
        val queue = PlayQueue()
        queue.set(songs, 3, shuffle = false)
        assertEquals("d", queue.current?.id)
        assertEquals("e", queue.next(wrap = false)?.id)
        assertNull(queue.next(wrap = false))
        assertEquals("e", queue.current?.id)
        assertEquals("a", queue.next(wrap = true)?.id)
        assertEquals("a", queue.previous()?.id)
    }

    @Test
    fun shuffleKeepsTheCurrentSong() {
        val queue = PlayQueue(Random(4))
        queue.set(songs, 2, shuffle = true)
        assertEquals("c", queue.current?.id)
        val rest = generateSequence { queue.next(wrap = false)?.id }.toList()
        assertEquals(setOf("a", "b", "d", "e"), rest.toSet())
        queue.setShuffle(false)
        assertEquals(rest.last(), queue.current?.id)
        assertEquals(songs[(songs.indexOfFirst { it.id == rest.last() } + 1) % 5].id, queue.next(wrap = true)?.id)
    }

    @Test
    fun removingSongsKeepsTheQueueUsable() {
        val queue = PlayQueue()
        queue.set(songs, 1, shuffle = false)
        assertFalse(queue.remove("a"))
        assertEquals("b", queue.current?.id)
        assertTrue(queue.remove("b"))
        assertEquals("c", queue.current?.id)
        listOf("e", "d", "c").forEach(queue::remove)
        assertNull(queue.current)
        assertNull(queue.next(wrap = true))
        assertNull(queue.previous())
    }
}

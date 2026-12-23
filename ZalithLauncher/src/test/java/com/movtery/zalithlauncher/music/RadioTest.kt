package com.movtery.zalithlauncher.music

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class RadioTest {
    private val station = Track(
        RADIO_PREFIX + "183223f7", "Prambors FM", "pop, hits", 0L, "https://example.org/live.m3u8",
        "https://example.org/logo.png", "https://example.org", hls = true
    )

    @Test
    fun readsStations() {
        val stations = parseStations(
            """[
            {"stationuuid":"a","name":" Some\t FM ","url":"https://e.org/x","url_resolved":"https://e.org/live","homepage":"","favicon":"null",
             "tags":"pop, hits,,rock,indie","countrycode":"ID","hls":0,"lastcheckok":1,"clickcount":3,"geo_lat":null},
            {"stationuuid":"b","name":"Only the first address","url":"https://e.org/b","url_resolved":null,"tags":null,"hls":1},
            {"stationuuid":"c","name":"Broken","url":"https://e.org/c","lastcheckok":0},
            {"stationuuid":"d","name":"No stream","url":"","url_resolved":""}
            ]"""
        )
        assertEquals(listOf("radio:a", "radio:b"), stations.map { it.id })
        with(stations.first()) {
            assertEquals("Some FM", title)
            assertEquals("pop, hits, rock", artist)
            assertEquals("https://e.org/live", uri)
            assertNull(coverUri)
            assertNull(pageUrl)
            assertTrue(isRadio)
            assertNull(youTubeId)
            assertFalse(hls)
        }
        assertTrue(stations.last().hls)
        assertEquals("https://e.org/b", stations.last().uri)
    }

    @Test
    fun stationSurvivesTheTripThroughTheSession() {
        val item = station.toMediaItem()
        assertEquals(station, item.toTrack())
        assertNull("else the current song could not be shown", item.mediaMetadata.title)
        assertTrue(item.isHls)
    }

    @Test
    fun showsTheSongThatIsOnAir() {
        assertEquals("Prambors FM", station.withCurrentTitle(null).title)
        assertEquals("Prambors FM", station.withCurrentTitle(" - ").title)
        val current = station.withCurrentTitle("Band - Song ")
        assertEquals("Band - Song", current.title)
        assertEquals("Prambors FM", current.artist)
        assertEquals(station.id, current.id)
    }
}

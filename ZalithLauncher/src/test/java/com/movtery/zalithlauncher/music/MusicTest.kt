package com.movtery.zalithlauncher.music

import com.movtery.zalithlauncher.ui.screens.prism.groupInstances
import org.junit.Assert.assertEquals
import org.junit.Test

class MusicTest {
    @Test
    fun makesSafeFileNames() {
        assertEquals("AC_DC - Back _ Black_", safeFileName("AC/DC - Back : Black?"))
        assertEquals("track", safeFileName("..."))
    }

    @Test
    fun formatsTimes() {
        assertEquals("1:23", formatTrackTime(83_000))
        assertEquals("1:00:05", formatTrackTime(3_605_000))
        assertEquals("0:00", formatTrackTime(-5))
    }

    @Test
    fun groupsInstances() {
        val groups = groupInstances(listOf("a", "b:Z", "c:mods", "d", "e:mods ")) { it.substringAfter(':', "") }
        assertEquals(listOf("" to listOf("a", "d"), "mods" to listOf("c:mods", "e:mods "), "Z" to listOf("b:Z")), groups)
    }
}

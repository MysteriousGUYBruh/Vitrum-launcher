package com.movtery.zalithlauncher.music

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.movtery.zalithlauncher.ui.screens.game.elements.WindowSizes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeWindowTest {
    private val sizes = WindowSizes(Size(830f, 385f), picture = Size(200f, 200f), bar = 38f, margin = 8f, gap = 6f)

    @Test
    fun staysOnTheScreenAndNextToItsButtons() {
        for (x in 0..10) for (y in 0..10) {
            val at = sizes.positionOf(Offset(x / 10f, y / 10f))
            assertTrue(at.x >= 8f && at.x + 200f <= 822.01f && at.y >= 8f && at.y + 200f <= 377.01f)
            val bar = sizes.barTop(at)
            assertTrue("on the screen at $at", bar >= 0f && bar + 38f <= 385f)
            assertTrue("nothing may cover the picture", bar >= at.y + 200f || bar + 38f <= at.y)
        }
    }

    @Test
    fun theBigOneHasTheShapeOfAVideo() {
        val big = WindowSizes(Size(830f, 385f), picture = Size(356f, 200f), bar = 38f, margin = 8f, gap = 6f)
        for (x in 0..10) for (y in 0..10) {
            val at = big.positionOf(Offset(x / 10f, y / 10f))
            assertTrue(at.x >= 8f && at.x + 356f <= 822.01f)
            val bar = big.barTop(at)
            assertTrue(bar >= 0f && bar + 38f <= 385f && (bar >= at.y + 200f || bar + 38f <= at.y))
        }
    }

    @Test
    fun startsBottomLeftAndFollowsTheFinger() {
        val start = Offset(0f, 1f)
        assertEquals(Offset(8f, 177f), sizes.positionOf(start))
        val moved = sizes.positionOf(sizes.moved(start, Offset(100f, -50f)))
        assertEquals(108f, moved.x, 0.01f)
        assertEquals(127f, moved.y, 0.01f)
        assertEquals(Offset(1f, 1f), sizes.moved(start, Offset(5000f, 5000f)))
    }

    @Test
    fun aScreenThatIsTooSmall() {
        val tiny = WindowSizes(Size(210f, 205f), Size(200f, 200f), 38f, 8f, 6f)
        assertEquals(Offset(8f, 8f), tiny.positionOf(tiny.moved(Offset(0f, 1f), Offset(3f, 3f))))
    }
}

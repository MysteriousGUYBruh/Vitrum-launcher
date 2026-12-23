package com.movtery.zalithlauncher.utils.image

import android.app.Application
import android.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.unit.IntSize
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AnimatedFramesTest {
    private fun file(name: String) = File(checkNotNull(javaClass.classLoader).getResource(name).toURI())

    @Test
    fun knowsWhatMoves() {
        assertTrue(file("three.gif").isAnimatedImageFile())
        assertTrue(file("three.webp").isAnimatedImageFile())
        assertFalse(file("still.png").isAnimatedImageFile())
        assertNull(openAnimatedFrames(file("still.png"), IntSize(64, 36)))
        assertNull(openAnimatedFrames(File("missing"), IntSize(64, 36)))
    }

    @Test
    fun decodesNoMorePixelsThanTheScreenShows() {
        assertEquals(IntSize(1920, 1080), coverSize(IntSize(1920, 1080), IntSize(2400, 1080)))
        assertEquals(IntSize(1280, 720), coverSize(IntSize(1920, 1080), IntSize(1280, 500)))
        assertEquals(IntSize(100, 400), coverSize(IntSize(100, 400), IntSize(2400, 1080)))
        val frames = checkNotNull(openAnimatedFrames(file("three.gif"), IntSize(32, 10)))
        assertEquals(IntSize(32, 18), frames.size)
        frames.close()
    }

    private fun colors(name: String, count: Int): List<Int> {
        val seen = mutableListOf<Int>()
        val images = mutableListOf<ImageBitmap>()
        val frames = checkNotNull(openAnimatedFrames(file(name), IntSize(64, 36)))
        runCatching {
            runBlocking {
                play(frames) { image ->
                    images += image
                    val color = image.asAndroidBitmap().getPixel(30, 20)
                    //waking up a moment too early shows the same frame twice
                    if (color != seen.lastOrNull()) seen += color
                    if (seen.size == count) throw CancellationException()
                }
            }
        }
        assertNotSame("the shown one is not drawn over", images[0], images[1])
        return seen.map { color ->
            maxOf(Color.RED, Color.GREEN, Color.BLUE, compareBy { candidate: Int -> closeness(color, candidate) })
        }
    }

    private fun closeness(a: Int, b: Int) = -listOf(Color::red, Color::green, Color::blue)
        .sumOf { channel -> kotlin.math.abs(channel(a) - channel(b)) }

    @Test
    fun playsAllFramesOverAndOver() {
        val expected = listOf(Color.RED, Color.GREEN, Color.BLUE, Color.RED, Color.GREEN)
        assertEquals(expected, colors("three.gif", 5))
        assertEquals(expected, colors("three.webp", 5))
    }
}

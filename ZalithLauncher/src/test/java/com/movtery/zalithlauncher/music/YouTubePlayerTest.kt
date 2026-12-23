package com.movtery.zalithlauncher.music

import android.app.Application
import android.webkit.WebView
import androidx.media3.common.Player
import com.movtery.zalithlauncher.setting.MusicSettings
import com.movtery.zalithlauncher.ui.ShadowMMKV
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** Plays the part of the page and checks what the launcher makes of it */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, shadows = [ShadowMMKV::class])
class YouTubePlayerTest {
    private val context = RuntimeEnvironment.getApplication()
    private val songs = ('a'..'d').map { youTubeTrack("$it".repeat(11), "Song $it", "Artist", 100_000L) }
    private val file = Track("song.mp3", "File", "", 0, "file:///song.mp3")
    private lateinit var view: WebView
    private val state get() = MusicPlayer.state.value
    private val lastCall get() = shadowOf(view).lastEvaluatedJavascript

    private fun tell(json: String, target: WebView = view) {
        val bridge = shadowOf(target).getJavascriptInterface("Vitrum")
        bridge.javaClass.getMethod("post", String::class.java).apply { isAccessible = true }.invoke(bridge, json)
        ShadowLooper.idleMainLooper()
    }
    private fun state(value: Int) = tell("""{"type":"state","state":$value}""")

    @Before
    fun setUp() {
        MusicSettings.shuffle.save(false)
        MusicSettings.repeatMode.save(Player.REPEAT_MODE_OFF)
        MusicSettings.volume.save(60)
        MusicPlayer.play(context, listOf(file) + songs, 2)
        view = YouTubePlayer.createView(context)!!
    }

    @After
    fun tearDown() {
        YouTubePlayer.close()
        YouTubePlayer.releaseView(view)
    }

    @Test
    fun playsTheChosenSongAndThenTheRest() {
        assertEquals("Song b", state.track?.title)
        assertTrue(state.loading)
        assertEquals("https://release.vitrum.launcher", shadowOf(view).lastLoadDataWithBaseURL.baseUrl.removeSuffix(".debug"))
        tell("""{"type":"ready"}""")
        assertEquals("player.loadVideoById({videoId:'bbbbbbbbbbb',startSeconds:0.0})", lastCall)
        state(1)
        assertTrue(state.playing)
        tell("""{"type":"time","position":12.5,"duration":99.5}""")
        assertEquals(12_500L, MusicPlayer.positionMs)
        assertEquals(99_500L, state.durationMs)
        state(0)
        assertEquals("Song c", state.track?.title)
        assertEquals("player.loadVideoById({videoId:'ccccccccccc',startSeconds:0.0})", lastCall)
        MusicPlayer.next(context)
        state(1)
        state(0)
        assertEquals("the end of the list", "Song d", state.track?.title)
        assertFalse(state.playing)
    }

    @Test
    fun repeatsOneSong() {
        MusicSettings.repeatMode.save(Player.REPEAT_MODE_ONE)
        tell("""{"type":"ready"}""")
        state(1)
        state(0)
        assertEquals("Song b", state.track?.title)
        assertEquals("player.loadVideoById({videoId:'bbbbbbbbbbb',startSeconds:0.0})", lastCall)
    }

    @Test
    fun buttonsReachThePlayer() {
        tell("""{"type":"ready"}""")
        state(1)
        MusicPlayer.toggle(context)
        assertEquals("player.pauseVideo()", lastCall)
        assertFalse(state.playing)
        MusicPlayer.toggle(context)
        assertEquals("player.playVideo()", lastCall)
        MusicPlayer.seekTo(30_000)
        assertEquals("player.seekTo(30.0,true)", lastCall)
        assertEquals(30_000L, MusicPlayer.positionMs)
        MusicPlayer.previous(context)
        assertEquals("Song b", state.track?.title)
        MusicPlayer.previous(context)
        assertEquals("Song a", state.track?.title)
    }

    @Test
    fun skipsSongsThatMayNotBePlayedHere() {
        tell("""{"type":"ready"}""")
        tell("""{"type":"error","code":150}""")
        assertEquals("Song c", state.track?.title)
        assertFalse(state.failed)
        tell("""{"type":"error","code":150}""")
        tell("""{"type":"error","code":150}""")
        assertEquals("Song d", state.track?.title)
        assertTrue(state.failed)
        assertFalse(state.loading)
    }

    @Test
    fun stopsWithThePictureAndGoesOnWhereItWas() {
        tell("""{"type":"ready"}""")
        state(1)
        tell("""{"type":"time","position":40.0,"duration":100.0}""")
        val old = view
        YouTubePlayer.releaseView(old)
        assertFalse(state.playing)
        assertEquals("Song b", state.track?.title)
        view = YouTubePlayer.createView(context)!!
        tell("""{"type":"state","state":1}""", old)
        assertFalse("the old page has no say any more", state.playing)
        tell("""{"type":"ready"}""")
        assertEquals("player.cueVideoById({videoId:'bbbbbbbbbbb',startSeconds:40.0})", lastCall)
    }

    @Test
    fun noConnectionIsShownAndTriedAgain() {
        tell("""{"type":"offline"}""")
        assertTrue(state.failed)
        val before = YouTubePlayer.generation
        MusicPlayer.toggle(context)
        assertEquals("a new page", before + 1, YouTubePlayer.generation)
        assertTrue(state.loading)
    }

    @Test
    fun givesThePageTheWholeHeight() {
        assertEquals(android.view.ViewGroup.LayoutParams.MATCH_PARENT, view.layoutParams.height)
        assertEquals(android.view.ViewGroup.LayoutParams.MATCH_PARENT, view.layoutParams.width)
    }

    @Test
    fun aLongPauseLetsThePageGoAndKeepsThePosition() {
        tell("""{"type":"ready"}""")
        state(1)
        tell("""{"type":"time","position":40.0,"duration":100.0}""")
        MusicPlayer.toggle(context)
        YouTubePlayer.releaseView(view)
        MusicPlayer.toggle(context)
        assertTrue(state.loading)
        view = YouTubePlayer.createView(context)!!
        tell("""{"type":"ready"}""")
        assertEquals("player.loadVideoById({videoId:'bbbbbbbbbbb',startSeconds:40.0})", lastCall)
    }

    @Test
    fun goesOnAfterTheAppWasLeft() {
        tell("""{"type":"ready"}""")
        state(1)
        YouTubePlayer.onLeave()
        assertFalse(state.playing)
        YouTubePlayer.onReturn()
        assertEquals("player.playVideo()", lastCall)
        assertTrue(state.loading)
        MusicPlayer.toggle(context)
        YouTubePlayer.onLeave()
        YouTubePlayer.onReturn()
        assertFalse("was paused before", state.loading)
    }

    @Test
    fun survivesTheEndOfThePage() {
        tell("""{"type":"ready"}""")
        state(1)
        val gone = object : android.webkit.RenderProcessGoneDetail() {
            override fun didCrash() = false
            override fun rendererPriorityAtExit() = 0
        }
        assertTrue("else the system ends the game as well", shadowOf(view).webViewClient.onRenderProcessGone(view, gone))
        assertTrue(state.failed)
        assertTrue(YouTubePlayer.isGone)
        MusicPlayer.toggle(context)
        assertFalse(YouTubePlayer.isGone)
        assertTrue(state.loading)
    }

    @Test
    fun closingEndsEverything() {
        tell("""{"type":"ready"}""")
        YouTubePlayer.close()
        assertEquals("player.stopVideo()", lastCall)
        assertNull(state.track)
        assertFalse(YouTubePlayer.isActive)
        state(2)
        assertNull(state.track)
    }
}

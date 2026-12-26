package com.movtery.zalithlauncher.music

import android.app.Application
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.ComponentActivity
import com.movtery.zalithlauncher.setting.MusicSettings
import com.movtery.zalithlauncher.ui.ShadowMMKV
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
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
    fun playsWhatWasChosenAndNothingElse() {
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
        assertEquals("the next one waits for a tap", "Song b", state.track?.title)
        assertFalse(state.playing)
        MusicPlayer.next(context)
        assertEquals("Song c", state.track?.title)
        assertEquals("player.loadVideoById({videoId:'ccccccccccc',startSeconds:0.0})", lastCall)
    }

    @Test
    fun ownControlsOnlyWhereTheyAreWanted() {
        fun page(view: WebView) = shadowOf(view).lastLoadDataWithBaseURL.data
        assertTrue("controls: 0, fs: 0" in page(view))
        assertNull(view.webChromeClient)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        YouTubePlayer.releaseView(view)
        view = YouTubePlayer.createView(ContextThemeWrapper(activity, 0), controls = true)!!
        assertTrue("controls: 1, fs: 1" in page(view))

        val decor = activity.window.decorView as ViewGroup
        val before = decor.childCount
        var hidden = 0
        val picture = View(activity)
        val whole = checkNotNull(view.webChromeClient)
        whole.onShowCustomView(picture) { hidden++ }
        assertSame(decor, picture.parent)
        activity.onBackPressedDispatcher.onBackPressed()
        assertEquals("back only leaves the whole screen", before, decor.childCount)
        assertEquals(1, hidden)
        assertFalse(activity.isFinishing)
        whole.onHideCustomView()
        assertEquals("told once", 1, hidden)

        whole.onShowCustomView(picture) { hidden++ }
        YouTubePlayer.releaseView(view)
        assertNull("nothing stays on top of the launcher", picture.parent)
        controller.pause().stop().destroy()
        view = YouTubePlayer.createView(context)!!
    }

    @Test
    fun comesBackToTheVideoWithoutStartingIt() {
        tell("""{"type":"ready"}""")
        state(1)
        tell("""{"type":"time","position":40.0,"duration":100.0}""")
        YouTubePlayer.leavePage()
        assertNull("music has its buttons back", state.track)
        YouTubePlayer.releaseView(view)
        YouTubePlayer.comeBack()
        assertEquals("Song b", state.track?.title)
        assertFalse(state.loading)
        view = YouTubePlayer.createView(context)!!
        tell("""{"type":"ready"}""")
        assertEquals("player.cueVideoById({videoId:'bbbbbbbbbbb',startSeconds:40.0})", lastCall)
        YouTubePlayer.leavePage()
        YouTubePlayer.play(songs, 0)
        YouTubePlayer.comeBack()
        assertEquals("not over another one", "Song a", state.track?.title)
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
    fun saysWhenAVideoMayNotBeShownHere() {
        tell("""{"type":"ready"}""")
        tell("""{"type":"error","code":150}""")
        assertEquals("Song b", state.track?.title)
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

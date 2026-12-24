package com.movtery.zalithlauncher.music

import android.app.Activity
import android.app.Application
import android.app.SearchManager
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.net.Uri
import android.view.KeyEvent
import androidx.core.content.IntentCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.session.MediaSession
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.movtery.zalithlauncher.setting.MusicSettings
import com.movtery.zalithlauncher.ui.ShadowMMKV
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
import org.robolectric.shadows.ShadowToast

/** Connects to a stand-in for another music app */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, shadows = [ShadowMMKV::class])
class AppMusicTest {
    private class FakePlayer : SimpleBasePlayer(android.os.Looper.getMainLooper()) {
        private var title: String? = null
        private var playing = false
        private var position = 0L

        fun show(title: String?, playing: Boolean, position: Long = 0L) {
            this.title = title
            this.playing = playing
            this.position = position
            invalidateState()
            ShadowLooper.idleMainLooper()
        }

        override fun getState(): State {
            val builder = State.Builder()
                .setAvailableCommands(Player.Commands.Builder().addAllCommands().build())
                .setPlayWhenReady(playing, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            val title = title ?: return builder.build()
            val metadata = MediaMetadata.Builder().setTitle(title).setArtist("Artist").build()
            return builder
                .setPlaybackState(Player.STATE_READY)
                .setContentPositionMs(position)
                .setPlaylist(
                    listOf(
                        MediaItemData.Builder(title)
                            .setMediaItem(MediaItem.Builder().setMediaId(title).setMediaMetadata(metadata).build())
                            .setMediaMetadata(metadata)
                            .setDurationUs(200_000_000L)
                            .setIsSeekable(true)
                            .build()
                    )
                )
                .build()
        }

        override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
            playing = playWhenReady
            return Futures.immediateVoidFuture()
        }

        override fun handlePrepare(): ListenableFuture<*> = Futures.immediateVoidFuture()

        override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
            position = positionMs
            return Futures.immediateVoidFuture()
        }
    }

    private enum class Access { ALL, WATCH, NONE }

    private val context = RuntimeEnvironment.getApplication()
    private val service = ComponentName("some.player", "some.player.MusicService")
    private val player = FakePlayer()
    private var session: MediaSession? = null
    private val state get() = MusicPlayer.state.value
    private val keys get() = shadowOf(context.getSystemService(AudioManager::class.java)).dispatchedMediaKeyEvents

    private val pressed get() = keys.filter { it.action == KeyEvent.ACTION_DOWN }.map { it.keyCode }

    private fun connect(access: Access) {
        val created = MediaSession.Builder(context, player)
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo) = when (access) {
                    Access.ALL -> MediaSession.ConnectionResult.AcceptedResultBuilder(session).build()
                    //what media3 gives to every app without special rights
                    Access.WATCH -> MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailablePlayerCommands(MediaSession.ConnectionResult.DEFAULT_UNTRUSTED_PLAYER_COMMANDS)
                        .setAvailableSessionCommands(MediaSession.ConnectionResult.DEFAULT_UNTRUSTED_SESSION_COMMANDS)
                        .build()
                    Access.NONE -> MediaSession.ConnectionResult.reject()
                }
            })
            .build()
        session = created
        AppMusic.connect(context, service, "Some Player", created.token)
        ShadowLooper.idleMainLooper()
    }

    @Before
    fun setUp() {
        MusicSettings.shuffle.save(false)
        MusicSettings.repeatMode.save(Player.REPEAT_MODE_OFF)
        MusicSettings.musicApp.save("")
    }

    @After
    fun tearDown() {
        YouTubePlayer.close()
        HiddenYouTube.onPlay()
        session?.release()
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun watchesAnAppAndPressesTheHeadsetButtons() {
        player.show("One", playing = true, position = 12_000L)
        connect(Access.WATCH)
        assertEquals("One", state.track?.title)
        assertEquals("Artist", state.track?.artist)
        assertEquals("Some Player", state.app?.label)
        assertTrue(state.playing)
        assertEquals(200_000L, state.durationMs)
        assertEquals(12_000L, MusicPlayer.positionMs)
        with(checkNotNull(state.app)) {
            assertEquals(PlayingApp.Songs.SHOWN, songs)
            assertFalse(canSeek)
            assertFalse(canShuffle)
            assertFalse(canRepeat)
        }
        MusicPlayer.next(context)
        MusicPlayer.previous(context)
        assertEquals(listOf(KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS), pressed)
        player.show("Two", playing = false)
        assertEquals("Two", state.track?.title)
        assertFalse(state.playing)
    }

    /** Two quick presses of the button for both play and pause mean "next song" to an app */
    @Test
    fun aHastyPauseNeverSkipsTheSong() {
        player.show("One", playing = true)
        connect(Access.WATCH)
        MusicPlayer.toggle(context)
        assertFalse("shown at once", state.playing)
        MusicPlayer.toggle(context)
        assertTrue(state.playing)
        MusicPlayer.toggle(context)
        assertEquals(
            listOf(KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE), pressed
        )
        player.show("One", playing = false)
        assertFalse(state.playing)
        ShadowLooper.idleMainLooper(3, TimeUnit.SECONDS)
        assertFalse(state.playing)
        MusicPlayer.toggle(context)
        assertTrue(state.playing)
        ShadowLooper.idleMainLooper(3, TimeUnit.SECONDS)
        assertFalse("the app did not follow", state.playing)
    }

    @Test
    fun comesBackWithoutFlicker() {
        player.show("One", playing = true, position = 30_000L)
        connect(Access.WATCH)
        AppMusic.stop()
        assertNull(state.track)
        AppMusic.connect(context, service, "Some Player", checkNotNull(session).token)
        assertEquals("before the app has answered", "One", state.track?.title)
        assertTrue(MusicPlayer.positionMs >= 30_000L)
        player.show("Two", playing = true)
        assertEquals("Two", state.track?.title)
        AppMusic.connect(context, ComponentName("other.player", "other.player.Service"), "Other", null)
        assertEquals("Other", state.track?.title)
    }

    @Test
    fun controlsAnAppThatAllowsIt() {
        player.show("One", playing = false)
        connect(Access.ALL)
        assertTrue(checkNotNull(state.app).canSeek)
        MusicPlayer.toggle(context)
        ShadowLooper.idleMainLooper()
        assertTrue(state.playing)
        MusicPlayer.seekTo(50_000L)
        ShadowLooper.idleMainLooper()
        assertEquals(50_000L, player.currentPosition)
        assertTrue("no detour", keys.isEmpty())
    }

    @Test
    fun saysWhenThereIsNothingToShow() {
        connect(Access.WATCH)
        assertNull("nothing plays", state.track)
        player.show("One", playing = true)
        assertEquals(PlayingApp.Songs.SHOWN, state.app?.songs)
        session?.release()
        ShadowLooper.idleMainLooper()
        assertNull("the app has closed", state.track)
    }

    @Test
    fun anAppMayRefuse() {
        player.show("One", playing = true)
        connect(Access.NONE)
        assertEquals("Some Player", state.track?.title)
        assertEquals(PlayingApp.Songs.HIDDEN, state.app?.songs)
        MusicPlayer.toggle(context)
        MusicPlayer.toggle(context)
        assertEquals("no double press", listOf(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE), pressed)
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
        MusicPlayer.toggle(context)
        assertEquals(2, pressed.size)
    }

    @Test
    fun ownMusicTakesOver() {
        player.show("Theirs", playing = true)
        connect(Access.WATCH)
        assertEquals("Theirs", state.track?.title)
        MusicPlayer.play(context, listOf(youTubeTrack("a".repeat(11), "Ours", "Artist")), 0)
        assertEquals("Ours", state.track?.title)
        assertNull(state.app)
        YouTubePlayer.close()
        assertNull("let go of the other app", state.track)
    }

    private fun install(packageName: String, label: String, vararg actions: Intent) {
        val packages = shadowOf(context.packageManager)
        val app = ApplicationInfo().apply { this.packageName = packageName; nonLocalizedLabel = label; name = label }
        val player = ServiceInfo().apply { this.packageName = packageName; name = "$packageName.Player"; exported = true; applicationInfo = app }
        packages.addOrUpdateService(player)
        packages.addIntentFilterForService(ComponentName(packageName, player.name), IntentFilter("android.media.browse.MediaBrowserService"))
        shadowOf(context).declareComponentUnbindable(ComponentName(packageName, player.name))
        val screen = ActivityInfo().apply { this.packageName = packageName; name = "$packageName.Main"; exported = true; applicationInfo = app }
        packages.addOrUpdateActivity(screen)
        actions.forEach {
            val filter = IntentFilter(it.action).apply { addCategory(Intent.CATEGORY_DEFAULT) }
            it.data?.let { link -> filter.addDataScheme(link.scheme); filter.addDataAuthority(link.host, null) }
            packages.addIntentFilterForActivity(ComponentName(packageName, screen.name), filter)
        }
    }
    private val byLink = Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/watch"))
    private val byName = Intent("android.media.action.MEDIA_PLAY_FROM_SEARCH")
    private val songs = listOf("One", "Two").map { youTubeTrack(it.padEnd(11, 'x'), "$it (Official Video)", "Artist") }
    private val request get() = shadowOf(context).nextStartedActivity?.let { IntentCompat.getParcelableExtra(it, Intent.EXTRA_INTENT, Intent::class.java) }

    private val game by lazy { Robolectric.buildActivity(Activity::class.java).setup().get() }

    /** The apps are looked up on another thread */
    private fun settle() = repeat(40) { Thread.sleep(10); ShadowLooper.idleMainLooper() }

    @Test
    fun oneTapHandsTheSongOver() {
        install("some.player", "Some Player", byLink, byName)
        install("com.google.android.apps.youtube.music", "YouTube Music", byLink, byName)
        install("some.podcasts", "Podcasts")
        MusicPlayer.play(context, songs, 1, 42_000L)
        HiddenYouTube.hide(game)
        settle()
        assertNull("no question with one app that works for everyone", HiddenYouTube.choice)
        assertFalse("YouTube must not play without its picture", YouTubePlayer.isActive)
        val sent = checkNotNull(request)
        assertEquals("some.player", sent.`package`)
        assertEquals("https://music.youtube.com/watch?v=Twoxxxxxxxx", sent.dataString)
        assertEquals("some.player", MusicSettings.musicApp.getValue())
        assertEquals("Two (Official Video)", HiddenYouTube.song?.track?.title)
        assertEquals("tells nothing, but the buttons work", PlayingApp.Songs.HIDDEN, state.app?.songs)
        MusicPlayer.next(context)
        assertEquals(listOf(KeyEvent.KEYCODE_MEDIA_NEXT), pressed)

        HiddenYouTube.show(game)
        assertEquals("Two (Official Video)", state.track?.title)
        assertEquals(42_000L, MusicPlayer.positionMs)
        assertNull(HiddenYouTube.song)
        assertTrue("stops the other app", KeyEvent.KEYCODE_MEDIA_PAUSE in pressed)
    }

    @Test
    fun severalAppsAreAskedForOnce() {
        install("some.player", "Some Player", byLink, byName)
        install("green.player", "Green", byName)
        MusicPlayer.play(context, songs, 0)
        HiddenYouTube.hide(game)
        settle()
        assertEquals(listOf("Green", "Some Player"), HiddenYouTube.choice?.map { it.label })
        assertNull(request)
        assertFalse("the question may cover the picture", state.loading || state.playing)

        HiddenYouTube.cancel(game)
        assertTrue("goes on as before", state.loading)
        assertNull(HiddenYouTube.song)

        HiddenYouTube.hide(game)
        settle()
        HiddenYouTube.choose(game, checkNotNull(HiddenYouTube.choice).first())
        val sent = checkNotNull(request)
        assertEquals("green.player", sent.`package`)
        assertEquals("One Artist", sent.getStringExtra(SearchManager.QUERY))
        MusicPlayer.play(game, songs, 1)
        assertEquals("the chosen app is the main player now", "green.player", request?.`package`)
        assertFalse(YouTubePlayer.isActive)
        assertEquals("Two (Official Video)", HiddenYouTube.song?.track?.title)

        HiddenYouTube.change(game)
        settle()
        assertEquals(2, HiddenYouTube.choice?.size)
        HiddenYouTube.chooseWindow(game)
        assertEquals("Two (Official Video)", state.track?.title)
        assertTrue(YouTubePlayer.isActive)
        MusicPlayer.play(game, songs, 0)
        assertEquals("One (Official Video)", state.track?.title)
        assertNull(request)
    }

    @Test
    fun songsGoStraightToTheChosenApp() {
        install("some.player", "Some Player", byLink, byName)
        MusicSettings.musicApp.save("some.player")
        MusicPlayer.play(game, songs, 1)
        settle()
        assertEquals("https://music.youtube.com/watch?v=Twoxxxxxxxx", request?.dataString)
        assertFalse("no window at all", YouTubePlayer.isActive)
        HiddenYouTube.show(game)
        assertTrue("only this one", YouTubePlayer.isActive)
        assertEquals("some.player", MusicSettings.musicApp.getValue())
        assertNull(request)
        MusicPlayer.play(game, songs, 0)
        assertEquals("https://music.youtube.com/watch?v=Onexxxxxxxx", request?.dataString)
        assertFalse(YouTubePlayer.isActive)
    }

    @Test
    fun anAppThatIsGoneLeavesTheWindow() {
        MusicSettings.musicApp.save("not.installed")
        MusicPlayer.play(game, songs, 0)
        settle()
        assertEquals("One (Official Video)", state.track?.title)
        assertTrue(YouTubePlayer.isActive)
        assertEquals("", MusicSettings.musicApp.getValue())
        assertNull(request)
    }

    @Test
    fun withoutAMusicAppNothingChanges() {
        MusicPlayer.play(context, songs, 0)
        HiddenYouTube.hide(game)
        settle()
        assertEquals("One (Official Video)", state.track?.title)
        assertNull(HiddenYouTube.song)
        assertNull(request)
        assertTrue(checkNotNull(ShadowToast.getTextOfLatestToast()).startsWith("No music app"))
    }

    @Test
    fun knowsWhenTheSongHasBegun() {
        fun playing(title: String, playing: Boolean) = MusicState(track = Track("", title, "", 0L, ""), playing = playing, app = PlayingApp("a", "A"))
        val quiet = playing("Old", false).let { it.copy(app = it.app?.copy(songs = PlayingApp.Songs.HIDDEN)) }
        with(Arrival("New song")) {
            assertFalse(look(MusicState(), 2, 250))
            assertFalse(look(playing("Old", false), 2, 500))
            assertFalse(look(playing("New", false), 2, 750))
            assertTrue(look(playing("New", true), 3, 1000))
        }
        with(Arrival("New song")) {
            assertFalse("still the one from before", look(playing("Old", true), 1, 250))
            assertFalse(look(playing("Old", true), 1, 500))
            assertTrue(look(playing("Another name", true), 1, 750))
        }
        with(Arrival("New song")) { assertTrue("started before this app could see it", look(playing("New Song", true), 1, 2000)) }
        with(Arrival("New song")) {
            assertFalse(look(quiet, 2, 250))
            assertFalse("the game went silent", look(quiet, 1, 500))
            assertTrue("something makes a sound again", look(quiet, 2, 750))
        }
    }

    @Test
    fun namesForTheSearch() {
        fun text(title: String, artist: String = "Someone") = youTubeTrack("", title, artist).searchText()
        assertEquals("Song Someone", text("Song (Official Music Video)", "SomeoneVEVO"))
        assertEquals("Artist - Song", text("Artist - Song [Lyrics] (4K)"))
        assertEquals("Song (Live in Jakarta) Someone", text("Song (Live in Jakarta)"))
        assertEquals("(Audio) Someone", text("(Audio)"))
    }

    /** Play Protect refuses to install apps from outside the store that could ask for one of these */
    @Test
    fun theAppStaysInstallable() {
        val info = context.packageManager.getPackageInfo(
            context.packageName, PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES
        )
        val names = info.requestedPermissions.orEmpty().toList() + info.services.orEmpty().mapNotNull { it.permission }
        assertTrue(names.isNotEmpty())
        val blocked = listOf("READ_SMS", "RECEIVE_SMS", "BIND_NOTIFICATION_LISTENER_SERVICE", "BIND_ACCESSIBILITY_SERVICE")
        assertEquals(emptyList<String>(), names.filter { it.removePrefix("android.permission.") in blocked })
    }
}

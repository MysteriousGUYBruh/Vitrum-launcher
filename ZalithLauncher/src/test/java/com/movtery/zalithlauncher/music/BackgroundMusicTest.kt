package com.movtery.zalithlauncher.music

import android.Manifest
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.MediaStore
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import com.movtery.zalithlauncher.context.GlobalContext
import java.lang.reflect.Proxy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class BackgroundMusicTest {
    class Songs : ContentProvider() {
        override fun onCreate() = true
        override fun query(uri: Uri, columns: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor {
            assertEquals("is_music != 0", selection)
            return MatrixCursor(columns).apply {
                addRow(arrayOf<Any?>(7L, "zebra", "Example Artist", "First Album", 70L, 200_000L))
                addRow(arrayOf<Any?>(8L, "Ringtone", "<unknown>", "Sounds", 80L, 4_000L))
                addRow(arrayOf<Any?>(9L, "Anthem", "<unknown>", "Downloads", 90L, 61_000L))
                addRow(arrayOf<Any?>(10L, "Not scanned yet", null, null, 0L, null))
            }
        }
        override fun getType(uri: Uri) = null
        override fun insert(uri: Uri, values: ContentValues?) = null
        override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
    }

    @Test
    fun songsOfThePhone() = runBlocking {
        GlobalContext = RuntimeEnvironment.getApplication()
        Robolectric.setupContentProvider(Songs::class.java, MediaStore.AUTHORITY)

        val all = PhoneMusic.load("")
        assertEquals(listOf("Anthem", "Not scanned yet", "zebra"), all.map { it.title })
        assertEquals(listOf("Downloads", "", "Example Artist"), all.map { it.artist })
        assertEquals("content://media/external/audio/media/7", all[2].uri)
        assertEquals("phone:7", all[2].id)
        assertFalse(all.any { it.isRadio || it.youTubeId != null })
        assertEquals(all[2], all[2].toMediaItem().toTrack())

        assertEquals(listOf("zebra"), PhoneMusic.load(" example ZEB ").map { it.title })
        assertEquals(listOf("zebra"), PhoneMusic.load("first album").map { it.title })
        assertTrue(PhoneMusic.load("example anthem").isEmpty())
    }

    @Test
    fun permission() {
        val app = RuntimeEnvironment.getApplication()
        assertFalse(PhoneMusic.isAllowed(app))
        shadowOf(app).grantPermissions(PhoneMusic.permission)
        assertTrue(PhoneMusic.isAllowed(app))
        assertTrue(PhoneMusic.permission in setOf(Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.READ_EXTERNAL_STORAGE))
    }

    @Test
    fun waitsLongerEachTime() {
        val plan = ReconnectPlan()
        val lost = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
        val waits = generateSequence { plan.waitAfter(lost) }.toList()
        assertEquals(listOf(1000L, 2000L, 4000L, 8000L, 16000L, 30000L, 30000L), waits.take(7))
        //the service stays alive for ten minutes without a sound
        assertTrue(waits.sum() in 9 * 60_000L..10 * 60_000L)
        plan.onPlaying()
        assertEquals(1000L, plan.waitAfter(lost))
    }

    @Test
    fun givesUpOnBrokenStations() {
        val plan = ReconnectPlan()
        assertNull(plan.waitAfter(PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED))
        assertEquals(3, generateSequence { plan.waitAfter(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS) }.count())
    }

    private class FakePlayer(var track: Track) {
        var playWhenReady = true
        var state = Player.STATE_IDLE
        val calls = mutableListOf<String>()
        val player = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Player::class.java)) { _, method, args ->
            when (method.name) {
                "getCurrentMediaItem" -> track.toMediaItem()
                "getPlayWhenReady" -> playWhenReady
                "getPlaybackState" -> state
                else -> { calls += method.name + args.orEmpty().joinToString(prefix = "(", postfix = ")"); null }
            }
        } as Player
    }

    private fun station(id: String) = Track(RADIO_PREFIX + id, id, "", 0L, "https://example.org/$id")
    private val lost = PlaybackException("", null, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)

    @Test
    fun stationComesBack() {
        val fake = FakePlayer(station("a"))
        var later: (() -> Unit)? = null
        val reconnect = RadioReconnect(fake.player) { _, action -> later = action }

        reconnect.onPlayerError(lost)
        assertTrue(fake.calls.isEmpty())
        checkNotNull(later)()
        assertEquals(listOf("seekToDefaultPosition()", "prepare()"), fake.calls)

        //paused, or another station, while waiting
        fake.calls.clear()
        reconnect.onPlayerError(lost)
        fake.playWhenReady = false
        checkNotNull(later)()
        fake.playWhenReady = true
        fake.track = station("b")
        checkNotNull(later)()
        assertTrue(fake.calls.isEmpty())

        //songs are left alone
        later = null
        fake.track = Track("song.mp3", "Song", "", 1000L, "file:///song.mp3")
        reconnect.onPlayerError(lost)
        fake.state = Player.STATE_ENDED
        reconnect.onPlaybackStateChanged(Player.STATE_ENDED)
        assertNull(later)
    }

    @Test
    fun staysOnTheStation() {
        val fake = FakePlayer(station("b"))
        val reconnect = RadioReconnect(fake.player) { _, _ -> }
        fun position(index: Int, track: Track) = Player.PositionInfo(null, index, track.toMediaItem(), null, index, 0L, 0L, -1, -1)
        reconnect.onPositionDiscontinuity(position(4, station("a")), position(5, station("b")), Player.DISCONTINUITY_REASON_AUTO_TRANSITION)
        assertEquals(listOf("seekToDefaultPosition(4)"), fake.calls)
        //chosen by hand
        reconnect.onPositionDiscontinuity(position(4, station("a")), position(5, station("b")), Player.DISCONTINUITY_REASON_SEEK)
        assertEquals(1, fake.calls.size)
    }
}

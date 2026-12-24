package com.movtery.zalithlauncher.music

import android.app.Application
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import com.movtery.zalithlauncher.context.GlobalContext
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.ui.ShadowMMKV
import java.lang.reflect.Proxy
import kotlinx.coroutines.runBlocking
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
class AudiusTest {
    private val json = checkNotNull(javaClass.getResource("/audius_tracks.json")).readText()
    private val songs = parseAudiusTracks(json, "app_name=Vitrum")

    @Test
    fun keepsWhatEveryAppMayPlay() {
        assertEquals(listOf("audius:aaa", "audius:bbb"), songs.map { it.id })
        with(songs[0]) {
            assertEquals("First Song", title)
            assertEquals("Example Artist", artist)
            assertEquals(190_000L, durationMs)
            assertEquals("https://api.audius.co/v1/tracks/aaa/stream?app_name=Vitrum", uri)
            assertEquals("https://example.org/480.jpg", coverUri)
            assertEquals("https://audius.co/example/aaa", pageUrl)
            assertNull("no window is needed", youTubeId)
            assertFalse(isRadio)
            assertEquals(this, toMediaItem().toTrack())
        }
        assertEquals("the artist gets credit either way", "example", songs[1].artist)
        assertTrue(parseAudiusTracks("""{"data":[]}""", "").isEmpty())
    }

    @Test
    fun staysInTheLibrary() = runBlocking {
        GlobalContext = RuntimeEnvironment.getApplication()
        GlobalContext.applicationInfo.nativeLibraryDir = GlobalContext.filesDir.absolutePath
        PathManager.refreshPaths(GlobalContext)
        MusicLibrary.save(songs)
        MusicLibrary.save(songs.take(1))
        assertEquals(songs.toSet(), MusicLibrary.tracks.value.toSet())
        assertEquals(2, MusicLibrary.tracks.value.size)
        MusicLibrary.delete(songs[0])
        assertEquals(songs.drop(1), MusicLibrary.tracks.value)
        MusicLibrary.delete(songs[1])
    }

    private class FakePlayer(val track: Track, val hasNext: Boolean = true) {
        val calls = mutableListOf<String>()
        val player = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Player::class.java)) { _, method, _ ->
            when (method.name) {
                "getCurrentMediaItem" -> track.toMediaItem()
                "getPlayWhenReady" -> true
                "hasNextMediaItem" -> hasNext
                else -> { calls += method.name; null }
            }
        } as Player
    }
    private val gone = PlaybackException("", null, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)

    @Test
    fun skipsSongsThatAreGone() {
        val fake = FakePlayer(songs[0])
        val skip = SkipUnavailable(fake.player)
        skip.onPlayerError(gone)
        assertEquals(listOf("seekToNextMediaItem", "prepare"), fake.calls)
        repeat(20) { skip.onPlayerError(gone) }
        assertEquals("gives up at some point", 10, fake.calls.size)
        skip.onIsPlayingChanged(true)
        skip.onPlayerError(gone)
        assertEquals(12, fake.calls.size)

        for (other in listOf(
            FakePlayer(songs[0], hasNext = false), FakePlayer(Track(RADIO_PREFIX + "1", "FM", "", 0L, "https://example.org"))
        )) {
            SkipUnavailable(other.player).onPlayerError(gone)
            assertTrue(other.calls.isEmpty())
        }
        val offline = FakePlayer(songs[0])
        SkipUnavailable(offline.player).onPlayerError(PlaybackException("", null, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED))
        assertTrue("the next one would not play either", offline.calls.isEmpty())
    }
}

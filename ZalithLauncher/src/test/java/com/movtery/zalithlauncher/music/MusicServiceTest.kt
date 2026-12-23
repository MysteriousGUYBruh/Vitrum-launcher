package com.movtery.zalithlauncher.music

import android.app.Application
import androidx.media3.common.Player
import androidx.media3.session.MediaSession
import com.movtery.zalithlauncher.setting.MusicSettings
import com.movtery.zalithlauncher.ui.ShadowMMKV
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, shadows = [ShadowMMKV::class])
class MusicServiceTest {
    @Test
    fun startsWithTheSavedSettings() {
        MusicSettings.volume.save(40)
        MusicSettings.repeatMode.save(Player.REPEAT_MODE_ALL)
        val service = Robolectric.buildService(MusicService::class.java).create()
        val session = MusicService::class.java.getDeclaredField("session")
            .apply { isAccessible = true }.get(service.get()) as MediaSession
        assertEquals(0.4f, session.player.volume, 0.001f)
        assertEquals(Player.REPEAT_MODE_ALL, session.player.repeatMode)
        assertTrue(session.player.isCommandAvailable(Player.COMMAND_SET_MEDIA_ITEM))
        service.destroy()
    }

    @Test
    fun trackSurvivesTheTripThroughTheSession() {
        val track = Track("id", "Title", "Artist", 1234L, "https://example.org/a.mp3", "https://example.org/a.jpg", "https://example.org")
        assertEquals(track, track.toMediaItem().toTrack())
    }
}

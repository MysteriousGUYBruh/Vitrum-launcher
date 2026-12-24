/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.ui.screens.game.elements

import android.widget.Toast
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.music.MusicPlayer
import com.movtery.zalithlauncher.music.MusicState
import com.movtery.zalithlauncher.music.youTubeId
import com.movtery.zalithlauncher.setting.MusicSettings
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.ui.screens.content.settings.TrackCover
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private val Width = 232.dp
private val Height = 36.dp

/** How long the bar stays after a pause */
private const val BREAK_MS = 20_000L

/**
 * The whole window of music that has no picture: songs of the phone, own files and radio. In place of the
 * square that [YouTubePlayerWindow] needs. Closing it does not stop the music.
 */
@Composable
fun GameMusicBar(
    menuOpen: Boolean,
    modifier: Modifier = Modifier,
    player: MusicState = MusicPlayer.state.collectAsStateWithLifecycle().value
) {
    val context = LocalContext.current
    val wanted = MusicSettings.barInGame.state
    LaunchedEffect(wanted) {
        //started in the launcher, before the game
        if (wanted && isMusicServiceRunning(context)) MusicPlayer.connect(context)
    }
    val track = player.track?.takeIf { it.youTubeId == null && player.app == null }
    val active = player.playing || player.loading
    LaunchedEffect(active, menuOpen, track == null) {
        if (active || menuOpen || track == null) return@LaunchedEffect
        delay(BREAK_MS)
        MusicPlayer.disconnect()
    }
    //the menu has buttons of its own
    if (!wanted || menuOpen || track == null) return

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val area = with(LocalDensity.current) {
            FloatingArea(
                screen = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()),
                item = Size(Width.toPx(), Height.toPx()),
                margin = FloatingMargin.toPx()
            )
        }
        val currentArea by rememberUpdatedState(area)
        var place by remember { mutableStateOf(MusicSettings.barPlace.getValue()) }
        val at = area.positionOf(place)
        val save = { MusicSettings.barPlace.save(place) }
        ButtonPill(
            modifier = Modifier
                .offset { IntOffset(at.x.roundToInt(), at.y.roundToInt()) }
                .size(width = Width, height = Height)
                .pointerInput(Unit) {
                    detectDragGestures(onDragEnd = save, onDragCancel = save) { change, amount ->
                        change.consume()
                        place = currentArea.moved(place, amount)
                    }
                },
            start = 5.dp
        ) {
            TrackCover(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape),
                coverUri = track.coverUri,
                iconSize = 16.dp
            )
            MarqueeText(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp),
                text = if (player.failed) stringResource(R.string.music_playback_failed) else track.title,
                style = MaterialTheme.typography.labelMedium
            )
            BarButton(R.drawable.ic_skip_previous_filled, stringResource(R.string.music_previous)) { MusicPlayer.previous(context) }
            if (player.loading) Box(modifier = Modifier.size(BarButtonSize), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = LocalContentColor.current
                )
            } else BarButton(
                icon = if (player.playing) R.drawable.ic_pause_filled else R.drawable.ic_play_arrow_filled,
                description = stringResource(if (player.playing) R.string.music_pause else R.string.music_play)
            ) { MusicPlayer.toggle(context) }
            BarButton(R.drawable.ic_skip_next_filled, stringResource(R.string.music_next)) { MusicPlayer.next(context) }
            BarButton(R.drawable.ic_close, stringResource(R.string.music_bar_hide)) {
                MusicSettings.barInGame.save(false)
                MusicPlayer.disconnect()
                Toast.makeText(context, R.string.music_bar_hidden, Toast.LENGTH_LONG).show()
            }
        }
    }
}

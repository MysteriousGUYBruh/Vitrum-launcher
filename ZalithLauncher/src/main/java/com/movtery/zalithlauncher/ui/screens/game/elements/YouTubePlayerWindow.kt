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

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.music.MusicPlayer
import com.movtery.zalithlauncher.music.MusicState
import com.movtery.zalithlauncher.music.YouTubePlayer
import com.movtery.zalithlauncher.music.youTubeId
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.ui.components.PauseYouTubeWhenLeaving
import com.movtery.zalithlauncher.ui.components.YouTubePlayerMinSize
import com.movtery.zalithlauncher.ui.components.YouTubePlayerView
import com.movtery.zalithlauncher.ui.screens.content.settings.NextButton
import com.movtery.zalithlauncher.ui.screens.content.settings.PlayButton
import com.movtery.zalithlauncher.ui.screens.content.settings.PreviousButton
import com.movtery.zalithlauncher.ui.theme.cardColor
import com.movtery.zalithlauncher.ui.theme.onCardColor
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private val BarHeight = 38.dp

/** How long a paused song keeps its page */
private const val BREAK_MS = 20_000L

/**
 * The picture of the playing song from YouTube. YouTube wants it to be visible and uncovered while
 * it plays, so it lies above everything else and moves to the free middle while the menu is open.
 * As soon as the music pauses it gives the screen back to the game. The menu lets it go on.
 */
@Composable
fun YouTubePlayerWindow(
    menuOpen: Boolean,
    modifier: Modifier = Modifier,
    player: MusicState = MusicPlayer.state.collectAsStateWithLifecycle().value
) {
    val track = player.track?.takeIf { it.youTubeId != null } ?: return
    PauseYouTubeWhenLeaving()
    val showing = player.playing || player.loading || player.failed
    //a browser takes a lot of memory from the game, it is only kept for a short break
    var keep by remember { mutableStateOf(true) }
    LaunchedEffect(showing) {
        if (!showing) delay(BREAK_MS)
        keep = showing
    }
    if (!showing && !keep) return
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        //has to fit between the two sides of the menu
        val extraWidth = if (maxWidth < 840.dp) 0.dp else 32.dp
        FloatingWindow(
            size = if (showing) DpSize(YouTubePlayerMinSize + extraWidth, YouTubePlayerMinSize + BarHeight) else DpSize.Zero,
            centered = menuOpen
        ) { drag ->
            YouTubePlayerView(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
            WindowBar(modifier = drag) {
                MarqueeText(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                    text = if (player.failed) stringResource(R.string.music_playback_failed) else track.title,
                    style = MaterialTheme.typography.labelMedium
                )
                val button = Modifier.size(32.dp)
                PreviousButton(button)
                PlayButton(player, button)
                NextButton(button)
                BarButton(R.drawable.ic_close, stringResource(R.string.generic_close), onClick = YouTubePlayer::close)
            }
        }
    }
}

/** @param content gets the modifier for the part that moves the window */
@Composable
private fun BoxWithConstraintsScope.FloatingWindow(
    size: DpSize,
    centered: Boolean = false,
    content: @Composable ColumnScope.(drag: Modifier) -> Unit
) {
    var position by remember { mutableStateOf<Offset?>(null) }
    val density = LocalDensity.current
    val margin = with(density) { 8.dp.toPx() }
    val free = with(density) {
        Offset(
            (constraints.maxWidth - size.width.toPx() - margin).coerceAtLeast(margin),
            (constraints.maxHeight - size.height.toPx() - margin).coerceAtLeast(margin)
        )
    }
    val corner = Offset(free.x, margin)
    fun place(offset: Offset) = Offset(offset.x.coerceIn(margin, free.x), offset.y.coerceIn(margin, free.y))
    val drag = Modifier.pointerInput(free, centered) {
        if (centered) return@pointerInput
        detectDragGestures { change, amount ->
            change.consume()
            position = place((position ?: corner) + amount)
        }
    }
    Surface(
        modifier = Modifier
            .offset {
                val at = if (centered) Offset((free.x + margin) / 2, free.y / 2) else place(position ?: corner)
                IntOffset(at.x.roundToInt(), at.y.roundToInt())
            }
            .size(size),
        shape = MaterialTheme.shapes.medium,
        color = Color.Transparent,
        contentColor = onCardColor(),
        shadowElevation = if (size == DpSize.Zero) 0.dp else 4.dp
    ) {
        Column { content(drag) }
    }
}

/** Not made of glass: that keeps copying the game behind it, which costs too much for a window that stays open */
@Composable
private fun WindowBar(
    modifier: Modifier,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(BarHeight)
            .background(cardColor(false).copy(alpha = 1f))
            .then(modifier)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
private fun BarButton(
    @DrawableRes icon: Int,
    description: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    IconButton(
        modifier = Modifier.size(34.dp),
        enabled = enabled,
        onClick = onClick
    ) {
        Icon(
            modifier = Modifier.size(20.dp),
            painter = painterResource(icon),
            contentDescription = description
        )
    }
}

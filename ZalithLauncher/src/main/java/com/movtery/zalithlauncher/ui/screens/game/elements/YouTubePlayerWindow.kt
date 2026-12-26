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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.music.MusicPlayer
import com.movtery.zalithlauncher.music.MusicState
import com.movtery.zalithlauncher.music.YouTubePlayer
import com.movtery.zalithlauncher.music.youTubeId
import com.movtery.zalithlauncher.setting.MusicSettings
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.ui.components.PauseYouTubeWhenLeaving
import com.movtery.zalithlauncher.ui.components.YouTubePlayerMinSize
import com.movtery.zalithlauncher.ui.components.YouTubePlayerView
import com.movtery.zalithlauncher.ui.screens.content.settings.NextButton
import com.movtery.zalithlauncher.ui.screens.content.settings.PlayButton
import com.movtery.zalithlauncher.ui.screens.content.settings.PreviousButton
import com.movtery.zalithlauncher.ui.theme.glass.LocalOnGlassOverlay
import com.movtery.zalithlauncher.ui.theme.glass.glassTileRim
import com.movtery.zalithlauncher.ui.theme.glass.isGlassEnabled
import com.movtery.zalithlauncher.ui.theme.onCardColor
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** The smallest that YouTube allows, and the shape of a video in the same height */
private val SmallPicture = DpSize(YouTubePlayerMinSize, YouTubePlayerMinSize)
private val BigPicture = DpSize(YouTubePlayerMinSize * 16 / 9, YouTubePlayerMinSize)

private val BarWidth = 160.dp
private val BarHeight = 32.dp
internal val BarButtonSize = 28.dp
internal val FloatingMargin = 8.dp
private val Gap = 6.dp

/** The bar goes away completely after this time. Opening the game menu brings it back */
private const val BAR_MS = 4_000L

/** How long a paused video keeps its page */
private const val BREAK_MS = 20_000L

/**
 * The video that plays above the game. YouTube wants it to be visible and uncovered, so it lies above
 * everything else and moves to the free middle while the menu is open.
 * The buttons float next to it on a pill of their own, which goes away after a moment.
 * As soon as the video pauses it gives the screen back to the game. The menu lets it go on.
 */
@Composable
fun YouTubePlayerWindow(
    menuOpen: Boolean,
    modifier: Modifier = Modifier,
    player: MusicState = MusicPlayer.state.collectAsStateWithLifecycle().value
) {
    player.track?.takeIf { it.youTubeId != null } ?: return
    PauseYouTubeWhenLeaving()
    val showing = player.playing || player.loading || player.failed
    //a browser takes a lot of memory from the game, it is only kept for a short break
    var keep by remember { mutableStateOf(true) }
    LaunchedEffect(showing) {
        if (!showing) delay(BREAK_MS)
        keep = showing
    }
    if (!showing && !keep) return

    var barWanted by remember { mutableStateOf(true) }
    var touches by remember { mutableIntStateOf(0) }
    LaunchedEffect(touches, showing, menuOpen) {
        barWanted = true
        delay(BAR_MS)
        barWanted = false
    }
    val barOpen = barWanted || menuOpen || player.failed
    val barAlpha by animateFloatAsState(if (barOpen && showing) 1f else 0f)
    val big = MusicSettings.windowBig.state
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val shape = if (big && !menuOpen) BigPicture else SmallPicture
        val sizes = with(LocalDensity.current) {
            WindowSizes(
                screen = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()),
                picture = shape.toSize(),
                bar = BarHeight.toPx(),
                margin = FloatingMargin.toPx(),
                gap = Gap.toPx()
            )
        }
        var place by remember { mutableStateOf(MusicSettings.windowPlace.getValue()) }
        val at = if (menuOpen) sizes.middle else sizes.positionOf(place)
        Surface(
            modifier = Modifier
                .offset { IntOffset(at.x.roundToInt(), at.y.roundToInt()) }
                .size(if (showing) shape else DpSize.Zero),
            shape = MaterialTheme.shapes.medium,
            color = Color.Transparent,
            shadowElevation = if (showing) 4.dp else 0.dp
        ) {
            YouTubePlayerView(modifier = Modifier.fillMaxSize())
        }
        if (barAlpha > 0f) {
            val currentSizes by rememberUpdatedState(sizes)
            val save = { MusicSettings.windowPlace.save(place) }
            ButtonPill(
                modifier = Modifier
                    .offset { IntOffset((at.x + (shape.width - BarWidth).toPx() / 2).roundToInt(), sizes.barTop(at).roundToInt()) }
                    .size(width = BarWidth, height = BarHeight)
                    .alpha(barAlpha)
                    .pointerInput(menuOpen) {
                        if (menuOpen) return@pointerInput
                        detectDragGestures(onDragEnd = save, onDragCancel = save) { change, amount ->
                            change.consume()
                            place = currentSizes.moved(place, amount)
                        }
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            touches++
                        }
                    }
            ) {
                BarButtons(player, big)
            }
        }
    }
}

/** Room in which something of [item] size can be moved, in pixels */
internal open class FloatingArea(screen: Size, item: Size, private val margin: Float) {
    private val free = Offset(
        (screen.width - item.width - 2 * margin).coerceAtLeast(0f),
        (screen.height - item.height - 2 * margin).coerceAtLeast(0f)
    )

    /** @param place share of the free space to the left and above, the same on every screen */
    fun positionOf(place: Offset) = Offset(margin + free.x * place.x, margin + free.y * place.y)

    fun moved(place: Offset, by: Offset) = Offset(
        (if (free.x > 0f) place.x + by.x / free.x else 0f).coerceIn(0f, 1f),
        (if (free.y > 0f) place.y + by.y / free.y else 0f).coerceIn(0f, 1f)
    )
}

/** Where the picture and its buttons go */
internal class WindowSizes(
    private val screen: Size,
    private val picture: Size,
    private val bar: Float,
    margin: Float,
    private val gap: Float
) : FloatingArea(screen, picture, margin) {
    /** Between the two sides of the menu, together with the buttons */
    val middle = Offset((screen.width - picture.width) / 2, ((screen.height - picture.height - gap - bar) / 2).coerceAtLeast(0f))

    /** Below the picture, or above it where there is no room. Never on it, YouTube does not allow that */
    fun barTop(picture: Offset): Float {
        val below = picture.y + this.picture.height + gap
        return if (below + bar <= screen.height) below else picture.y - gap - bar
    }
}

@Composable
private fun RowScope.BarButtons(player: MusicState, big: Boolean) {
    val button = Modifier.size(BarButtonSize)
    if (player.failed) {
        MarqueeText(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp),
            text = stringResource(R.string.video_failed),
            style = MaterialTheme.typography.labelMedium
        )
    } else {
        PreviousButton(button)
        PlayButton(player, button)
    }
    NextButton(button)
    if (!player.failed) BarButton(
        icon = if (big) R.drawable.ic_page_shrink else R.drawable.ic_page_expand,
        description = stringResource(if (big) R.string.video_window_smaller else R.string.video_window_bigger)
    ) { MusicSettings.windowBig.save(!big) }
    BarButton(R.drawable.ic_close, stringResource(R.string.generic_close), onClick = YouTubePlayer::close)
}

/** Looks like glass, but does not blur the game: that costs too much for something above a running game */
@Composable
internal fun ButtonPill(
    modifier: Modifier,
    start: Dp = 8.dp,
    content: @Composable RowScope.() -> Unit
) {
    val glass = isGlassEnabled()
    val shape = if (glass) CircleShape else MaterialTheme.shapes.medium
    CompositionLocalProvider(LocalOnGlassOverlay provides glass) {
        Surface(
            modifier = modifier.glassTileRim(shape),
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (glass) 0.62f else 1f),
            contentColor = onCardColor()
        ) {
            Row(
                modifier = Modifier.padding(start = start, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                content = content
            )
        }
    }
}

@Composable
internal fun BarButton(
    @DrawableRes icon: Int,
    description: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    IconButton(
        modifier = Modifier.size(BarButtonSize),
        enabled = enabled,
        onClick = onClick
    ) {
        Icon(
            modifier = Modifier.size(18.dp),
            painter = painterResource(icon),
            contentDescription = description
        )
    }
}

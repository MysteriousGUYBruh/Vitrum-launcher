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

package com.movtery.zalithlauncher.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.ui.screens.content.elements.DisabledAlpha
import com.movtery.zalithlauncher.ui.theme.glass.GlassRail
import com.movtery.zalithlauncher.ui.theme.glass.drawLensRim
import com.movtery.zalithlauncher.ui.theme.glass.drawWithLens
import com.movtery.zalithlauncher.ui.theme.glass.isGlassActive
import com.movtery.zalithlauncher.ui.theme.glass.rememberLensLayers
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Swells under the finger and wobbles a little when it is let go */
private val HoldSpring = spring<Float>(dampingRatio = 0.55f, stiffness = 420f)

//the side in front hurries after the finger and the other one follows, like a drop that is pulled
private val FrontSpring = spring<Float>(dampingRatio = 0.72f, stiffness = 1100f)
private val BackSpring = spring<Float>(dampingRatio = 0.8f, stiffness = 320f)

/** The further it is pulled the harder it gets */
internal fun rubber(distance: Float, most: Float): Float =
    if (most <= 0f) 0f else sign(distance) * most * (1f - 1f / (abs(distance) / most * 0.55f + 1f))

/**
 * Behaves like a piece of jelly: grows under the finger, stretches where the finger pulls it, and
 * springs back. Only moves the finished picture, so nothing is laid out or drawn again.
 */
fun Modifier.gel(enabled: Boolean = true, pull: Dp = 9.dp): Modifier = if (!enabled) this else composed {
    val press = remember { Animatable(0f) }
    val stretch = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    pointerInput(pull) {
        val most = pull.toPx()
        coroutineScope {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                launch { press.animateTo(1f, HoldSpring) }
                try {
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull { it.id == down.id } ?: break
                        //somebody else moves with this finger now, for example a list
                        if (!change.pressed || change.isConsumed) break
                        val away = change.position - down.position
                        val target = Offset(rubber(away.x, most), rubber(away.y, most))
                        launch { stretch.snapTo(target) }
                    }
                } finally {
                    launch { press.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 380f)) }
                    launch { stretch.animateTo(Offset.Zero, spring(dampingRatio = 0.42f, stiffness = 420f)) }
                }
            }
        }
    }.graphicsLayer {
        if (size.width <= 0f || size.height <= 0f) return@graphicsLayer
        //a big card must not grow over its neighbours
        val grow = minOf(0.05f, 7.dp.toPx() / size.maxDimension) * press.value
        val x = stretch.value.x
        val y = stretch.value.y
        val alongX = abs(x) / size.width
        val alongY = abs(y) / size.height
        scaleX = (1f + grow + alongX * 0.8f - alongY * 0.25f).coerceIn(0.7f, 1.35f)
        scaleY = (1f + grow + alongY * 0.8f - alongX * 0.25f).coerceIn(0.7f, 1.35f)
        translationX = x * 0.7f
        translationY = y * 0.7f
    }
}

/** [gel] wherever the interface is made of glass */
@Composable
fun Modifier.glassGel(enabled: Boolean = true): Modifier = gel(enabled = enabled && isGlassActive())

private class DropColors(val on: Color, val off: Color, val thumb: Color)

@Composable
private fun dropColors(): DropColors {
    val colors = MaterialTheme.colorScheme
    return DropColors(colors.primary, colors.onSurface.copy(alpha = 0.22f), Color.White)
}

/** The knob: a white pill at rest, a clear drop over the track while it is held */
private fun DrawScope.drawDrop(rect: Rect, held: Float, color: Color, path: Path, below: DrawScope.() -> Unit) {
    val strength = held.coerceIn(0f, 1f)
    val radius = CornerRadius(minOf(rect.width, rect.height) / 2f)
    val shadow = rect.translate(0f, 1.dp.toPx()).inflate(0.6.dp.toPx())
    drawRoundRect(Color.Black.copy(alpha = 0.16f), shadow.topLeft, shadow.size, CornerRadius(shadow.height / 2f))
    if (strength > 0.01f) {
        path.reset()
        path.addRoundRect(RoundRect(rect, radius))
        clipPath(path) {
            //what is below shows through a second time, so it has to be lightened first
            drawRect(Color.White.copy(alpha = 0.5f * strength), rect.topLeft, rect.size)
            scale(1f + 0.35f * strength, pivot = rect.center) { below() }
        }
    }
    drawRoundRect(color.copy(alpha = (1f - 0.86f * strength).coerceIn(0f, 1f)), rect.topLeft, rect.size, radius)
    drawLensRim(rect, strength)
}

/** Switch with a knob of glass that can be pulled */
@Composable
internal fun GlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    var dragAt by remember { mutableStateOf<Float?>(null) }
    val state by rememberUpdatedState(checked)
    val change by rememberUpdatedState(onCheckedChange)
    val target = dragAt ?: if (checked) 1f else 0f
    val front by animateFloatAsState(target, FrontSpring, label = "SwitchFront")
    val back by animateFloatAsState(target, BackSpring, label = "SwitchBack")
    val held by animateFloatAsState(if (pressed || dragAt != null) 1f else 0f, HoldSpring, label = "SwitchHeld")
    val colors = dropColors()
    val path = remember { Path() }

    Canvas(
        modifier = modifier
            .size(width = 52.dp, height = 32.dp)
            .alpha(if (enabled) 1f else DisabledAlpha)
            .toggleable(
                value = checked,
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val way = size.width - 32.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val from = if (state) 1f else 0f
                    var moved = 0f
                    val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                        change.consume()
                        moved = over
                    } ?: return@awaitEachGesture
                    dragAt = (from + moved / way).coerceIn(0f, 1f)
                    try {
                        val done = horizontalDrag(drag.id) { pointer ->
                            moved += pointer.position.x - pointer.previousPosition.x
                            pointer.consume()
                            dragAt = (from + moved / way).coerceIn(0f, 1f)
                        }
                        val on = (dragAt ?: from) > 0.5f
                        if (done && on != state) change(on)
                    } finally {
                        dragAt = null
                    }
                }
            }
    ) {
        val height = 28.dp.toPx()
        val track = Rect(Offset(0f, (size.height - height) / 2f), Size(size.width, height))
        val fill = lerp(colors.off, colors.on, back.coerceIn(0f, 1f))
        fun DrawScope.track() {
            drawRoundRect(fill, track.topLeft, track.size, CornerRadius(height / 2f))
        }
        track()
        val rest = Size(26.dp.toPx(), 22.dp.toPx())
        val gap = (height - rest.height) / 2f
        val way = size.width - gap * 2 - rest.width
        val begin = minOf(front, back).coerceIn(-0.1f, 1.1f) * way + gap
        val end = maxOf(front, back).coerceIn(-0.1f, 1.1f) * way + gap + rest.width
        val grow = held.coerceIn(0f, 1.15f)
        val drop = Rect(begin, (size.height - rest.height) / 2f, end, (size.height + rest.height) / 2f).let {
            Rect(it.left - 6.dp.toPx() * grow, it.top - 6.dp.toPx() * grow, it.right + 6.dp.toPx() * grow, it.bottom + 6.dp.toPx() * grow)
        }
        drawDrop(drop, held, colors.thumb, path) { track() }
    }
}

/** Track of a slider without the gap that a Material thumb needs */
@Composable
internal fun GlassSliderTrack(fraction: Float, enabled: Boolean, modifier: Modifier = Modifier) {
    val colors = dropColors()
    Canvas(modifier = modifier.alpha(if (enabled) 1f else DisabledAlpha)) { drawSliderTrack(fraction, 0f, size.width, center.y, colors) }
}

private fun DrawScope.drawSliderTrack(fraction: Float, start: Float, width: Float, y: Float, colors: DropColors) {
    val height = 6.dp.toPx()
    val radius = CornerRadius(height / 2f)
    drawRoundRect(colors.off, Offset(start, y - height / 2f), Size(width, height), radius)
    drawRoundRect(colors.on, Offset(start, y - height / 2f), Size(width * fraction.coerceIn(0f, 1f), height), radius)
}

/**
 * Knob of a slider
 * @param trackWidth of the whole slider in pixels, for what can be seen through the glass
 */
@Composable
internal fun GlassSliderThumb(
    fraction: Float,
    trackWidth: () -> Float,
    interactionSource: MutableInteractionSource,
    enabled: Boolean,
    size: DpSize = DpSize(30.dp, 20.dp)
) {
    val dragged by interactionSource.collectIsDraggedAsState()
    val pressed by interactionSource.collectIsPressedAsState()
    val held by animateFloatAsState(if (dragged || pressed) 1f else 0f, HoldSpring, label = "ThumbHeld")
    val behind by animateFloatAsState(fraction, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 500f), label = "ThumbBehind")
    val colors = dropColors()
    val path = remember { Path() }
    Canvas(modifier = Modifier.size(size).alpha(if (enabled) 1f else DisabledAlpha)) {
        val way = trackWidth()
        val lag = ((behind - fraction) * way).coerceIn(-14.dp.toPx(), 14.dp.toPx())
        val grow = held.coerceIn(0f, 1.15f)
        val drop = Rect(
            left = minOf(0f, lag) - 7.dp.toPx() * grow,
            top = -6.dp.toPx() * grow + abs(lag) * 0.08f,
            right = this.size.width + maxOf(0f, lag) + 7.dp.toPx() * grow,
            bottom = this.size.height + 6.dp.toPx() * grow - abs(lag) * 0.08f
        )
        val start = -fraction * (way - this.size.width)
        drawDrop(drop, held, colors.thumb, path) { drawSliderTrack(fraction, start, way, center.y, colors) }
    }
}

/** The pill of a row of tabs, which can be pulled over all of them */
@Composable
internal fun Modifier.tabLens(
    count: Int,
    selected: Int,
    onSelect: (Int) -> Unit,
    pillColor: Color,
    glass: Boolean
): Modifier {
    val haptic = LocalHapticFeedback.current
    var dragAt by remember { mutableStateOf<Float?>(null) }
    var touched by remember { mutableStateOf(false) }
    val now by rememberUpdatedState(selected)
    val select by rememberUpdatedState(onSelect)
    val target = dragAt ?: selected.toFloat()
    val front by animateFloatAsState(target, FrontSpring, label = "TabFront")
    val back by animateFloatAsState(target, BackSpring, label = "TabBack")
    val held by animateFloatAsState(if (dragAt != null || touched) 1f else 0f, HoldSpring, label = "TabHeld")
    val layers = rememberLensLayers()

    return pointerInput(count) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val cell = size.width.toFloat() / count
            fun at(x: Float) = (x / cell - 0.5f).coerceIn(0f, count - 1f)
            touched = (down.position.x / cell).toInt() == now
            try {
                val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture
                var crossed = at(drag.position.x).let { Math.round(it) }
                dragAt = at(drag.position.x)
                val done = horizontalDrag(drag.id) { pointer ->
                    pointer.consume()
                    dragAt = at(pointer.position.x)
                    val over = Math.round(at(pointer.position.x))
                    if (over != crossed) {
                        crossed = over
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                }
                if (done && crossed != now) select(crossed)
            } finally {
                touched = false
                dragAt = null
            }
        }
    }.drawWithContent {
        val cell = size.width / count
        val last = count - 1f
        val from = minOf(front, back).coerceIn(-0.05f, last) * cell
        val to = (maxOf(front, back).coerceIn(0f, last + 0.05f) + 1f) * cell
        val swell = held.coerceIn(0f, 1.2f)
        val rest = Rect(from, 0f, to, size.height)
        val lens = Rect(from + 2.dp.toPx() * swell, -5.dp.toPx() * swell, to - 2.dp.toPx() * swell, size.height + 5.dp.toPx() * swell)
        val pill: DrawScope.(Float) -> Unit = { alpha ->
            if (glass) drawGlassPill(pillColor, rest.topLeft, rest.size, alpha)
            else drawRoundRect(pillColor.copy(alpha = pillColor.alpha * alpha), rest.topLeft, rest.size, CornerRadius(size.height / 2f))
        }
        if (glass) drawWithLens(layers, lens, held, pill) else {
            pill(1f)
            drawContent()
        }
    }
}

@Composable
fun rememberGlassRail(): GlassRail = remember { GlassRail() }

/** To be put on what holds the entries of a [GlassRail], inside of its scrolling */
@Composable
fun Modifier.glassRail(rail: GlassRail): Modifier {
    if (!isGlassActive()) return this
    val haptic = LocalHapticFeedback.current
    val middle = rail.dragAt ?: rail.selected?.bounds?.center?.y ?: 0f
    val front by animateFloatAsState(middle, FrontSpring, label = "RailFront")
    val back by animateFloatAsState(middle, BackSpring, label = "RailBack")
    val held by animateFloatAsState(if (rail.touched) 1f else 0f, HoldSpring, label = "RailHeld")
    val layers = rememberLensLayers()
    return onPlaced { rail.coordinates = it }.pointerInput(rail) {
        with(rail) { followFinger { haptic.performHapticFeedback(HapticFeedbackType.SegmentTick) } }
    }.drawWithContent {
        val spot = rail.selected
        if (held < 0.01f || spot == null) return@drawWithContent drawContent()
        val width = 56.dp.toPx() + 12.dp.toPx() * held
        val height = 32.dp.toPx() + 12.dp.toPx() * held
        val lens = Rect(
            left = spot.bounds.center.x - width / 2f,
            top = minOf(front, back) - height / 2f,
            right = spot.bounds.center.x + width / 2f,
            bottom = maxOf(front, back) + height / 2f
        )
        drawWithLens(layers, lens, held) {}
    }
}

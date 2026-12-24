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

package com.movtery.zalithlauncher.ui.theme.glass

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.draw
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlin.math.abs
import org.intellij.lang.annotations.Language

private const val TAG = "GlassLens"

/** Things look this much bigger through a lens that is held */
private const val ZOOM = 0.18f

/** What a lens needs to be drawn: the picture below it, and the one that has been bent */
@Stable
class LensLayers internal constructor(internal val flat: GraphicsLayer, internal val bent: GraphicsLayer) {
    internal val path = Path()
    internal val pill = CanvasDrawScope()
    internal var shader: RuntimeShader? = null
    internal var failed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
}

@Composable
fun rememberLensLayers(): LensLayers {
    val flat = rememberGraphicsLayer()
    val bent = rememberGraphicsLayer()
    return remember(flat, bent) { LensLayers(flat, bent) }
}

/**
 * Draws the content with a drop of clear glass on it, which magnifies and bends what is below
 * @param lens where the drop is, may reach over the edges
 * @param held 0 for a flat pill, 1 for a lens that is held in the air
 * @param pill draws the pill that lies below the content while nobody touches it
 */
internal fun ContentDrawScope.drawWithLens(
    layers: LensLayers,
    lens: Rect,
    held: Float,
    pill: DrawScope.(alpha: Float) -> Unit
) {
    val strength = held.coerceIn(0f, 1f)
    if (strength < 0.01f || lens.width <= 1f || lens.height <= 1f) {
        pill(1f)
        drawContent()
        return
    }
    //a layer takes over the density of the scope that records it, which would then ask itself for it forever
    val density = Density(density, fontScale)
    layers.flat.record {
        layers.pill.draw(density, layoutDirection, drawContext.canvas, drawContext.size) { pill(1f - strength * 0.75f) }
        this@drawWithLens.drawContent()
    }
    val radius = CornerRadius(minOf(lens.width, lens.height) / 2f)
    val path = layers.path.apply {
        reset()
        addRoundRect(RoundRect(lens, radius))
    }
    clipPath(path, ClipOp.Difference) { drawLayer(layers.flat) }
    //a soft shadow, the drop floats above everything else
    repeat(3) { ring ->
        val grow = (ring + 1) * 1.5.dp.toPx() * strength
        val shade = lens.inflate(grow).translate(0f, grow)
        clipPath(path, ClipOp.Difference) {
            drawRoundRect(Color.Black.copy(alpha = 0.07f * strength), shade.topLeft, shade.size, CornerRadius(shade.height / 2f))
        }
    }
    clipPath(path) {
        val drawn = !layers.failed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && drawBent(layers, lens, strength)
        if (!drawn) scale(1f + ZOOM * strength, pivot = lens.center) { drawLayer(layers.flat) }
    }
    drawLensRim(lens, strength)
}

/** @return false if this phone cannot do it */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun DrawScope.drawBent(layers: LensLayers, lens: Rect, strength: Float): Boolean {
    val shader = layers.shader ?: runCatching { RuntimeShader(LENS_AGSL) }
        .onFailure {
            layers.failed = true
            Logger.warning(TAG, "The lens shader is unavailable, magnifying only", it)
        }
        .getOrNull()
        ?.also { layers.shader = it }
        ?: return false
    //the layer begins at the top left of the content, but the lens can reach beyond it
    val margin = 24.dp.toPx()
    shader.setFloatUniform("rect", lens.left + margin, lens.top + margin, lens.right + margin, lens.bottom + margin)
    shader.setFloatUniform("band", minOf(lens.width, lens.height) * 0.42f)
    shader.setFloatUniform("bend", minOf(lens.width, lens.height) * 0.34f * strength)
    shader.setFloatUniform("zoom", 1f + ZOOM * strength)
    layers.bent.renderEffect = AndroidRenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
    val whole = Size(size.width + margin * 2, size.height + margin * 2)
    layers.bent.record(size = androidx.compose.ui.unit.IntSize(whole.width.toInt(), whole.height.toInt())) {
        drawContext.transform.translate(margin, margin)
        drawLayer(layers.flat)
    }
    drawContext.transform.translate(-margin, -margin)
    drawLayer(layers.bent)
    drawContext.transform.translate(margin, margin)
    return true
}

/** Edge of the glass: bright where the light comes from, with a second glint across from it */
internal fun DrawScope.drawLensRim(lens: Rect, strength: Float) {
    val stroke = 1.2.dp.toPx()
    val inner = lens.deflate(stroke / 2f)
    val radius = CornerRadius(minOf(inner.width, inner.height) / 2f)
    drawRoundRect(
        brush = Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.22f * strength),
            0.45f to Color.White.copy(alpha = 0.02f * strength),
            1f to Color.White.copy(alpha = 0.12f * strength),
            startY = lens.top,
            endY = lens.bottom
        ),
        topLeft = lens.topLeft,
        size = lens.size,
        cornerRadius = CornerRadius(minOf(lens.width, lens.height) / 2f)
    )
    drawRoundRect(
        brush = Brush.linearGradient(
            0f to Color.White.copy(alpha = 0.95f * strength),
            0.4f to Color.White.copy(alpha = 0.18f * strength),
            0.65f to Color.White.copy(alpha = 0.14f * strength),
            1f to Color.White.copy(alpha = 0.75f * strength),
            start = lens.topLeft,
            end = lens.bottomRight
        ),
        topLeft = inner.topLeft,
        size = inner.size,
        cornerRadius = radius,
        style = Stroke(stroke)
    )
}

@Language("AGSL")
private const val LENS_AGSL = """
    uniform shader content;
    uniform float4 rect;
    uniform float band;
    uniform float bend;
    uniform float zoom;

    half4 main(float2 p) {
        float2 c = (rect.xy + rect.zw) * 0.5;
        float2 h = (rect.zw - rect.xy) * 0.5;
        float r = min(h.x, h.y);
        float2 d = p - c;
        float2 q = abs(d) - (h - r);
        float2 o = max(q, 0.0);
        float len = max(length(o), 0.001);
        float depth = r - (len + min(max(q.x, q.y), 0.0));
        if (depth < 0.0) return half4(0.0);
        float2 n = float2(d.x < 0.0 ? -1.0 : 1.0, d.y < 0.0 ? -1.0 : 1.0);
        n *= (q.x > 0.0 || q.y > 0.0) ? o / len : (q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0));

        // Clear and enlarged in the middle, bent inwards towards the edge like a drop of water.
        float t = 1.0 - clamp(depth / band, 0.0, 1.0);
        float slope = 1.0 - sqrt(max(1.0 - t * t, 0.0));
        float2 src = c + d / zoom;
        float2 shift = n * (bend * slope);
        half4 m = content.eval(src - shift);
        half red = content.eval(src - shift * 0.88).r;
        half blue = content.eval(src - shift * 1.12).b;
        return half4(red, m.g, blue, m.a);
    }
"""

/** An entry of a vertical list of pages */
internal class RailSpot(val bounds: Rect, val selected: Boolean, val onSelect: () -> Unit)

/** Lets the pill of a list of pages be pulled from one entry to the next */
@Stable
class GlassRail internal constructor() {
    internal val spots = mutableStateMapOf<Any, RailSpot>()

    /** Of the list itself, the entries are measured against it */
    internal var coordinates: LayoutCoordinates? = null

    /** Height at which the finger holds the lens */
    internal var dragAt by mutableStateOf<Float?>(null)

    /** Finger on the pill, moved or not */
    internal var touched by mutableStateOf(false)

    internal val selected: RailSpot? get() = spots.values.firstOrNull { it.selected }

    internal fun nearest(y: Float): RailSpot? = spots.values.minByOrNull { abs(it.bounds.center.y - y) }

    internal suspend fun PointerInputScope.followFinger(onCross: () -> Unit) = awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val start = selected ?: return@awaitEachGesture
        if (!start.bounds.inflate(6.dp.toPx()).contains(down.position)) return@awaitEachGesture
        touched = true
        var crossed = start
        try {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) {
                    if (dragAt != null) {
                        change.consume()
                        nearest(change.position.y)?.takeIf { !it.selected }?.onSelect?.invoke()
                    }
                    break
                }
                if (dragAt == null && abs(change.position.y - down.position.y) < viewConfiguration.touchSlop) continue
                //from here on the list must not scroll
                change.consume()
                val top = spots.values.minOf { it.bounds.center.y }
                val bottom = spots.values.maxOf { it.bounds.center.y }
                dragAt = change.position.y.coerceIn(top, bottom)
                nearest(change.position.y)?.let {
                    if (it.bounds != crossed.bounds) {
                        crossed = it
                        onCross()
                    }
                }
            }
        } finally {
            touched = false
            dragAt = null
        }
    }
}

val LocalGlassRail = compositionLocalOf<GlassRail?> { null }

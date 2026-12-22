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

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.luminance
import com.movtery.zalithlauncher.setting.LauncherSettings
import com.movtery.zalithlauncher.setting.enums.GlassMode
import com.movtery.zalithlauncher.utils.logging.Logger
import com.movtery.zalithlauncher.viewmodel.LocalBackgroundViewModel
import org.intellij.lang.annotations.Language

private const val TAG = "LiquidGlass"

/** Share of the user's opacity kept by glass tints, so the backdrop stays visible */
private const val CARD_TINT_FACTOR = 0.6f
private const val SCRIM_TINT_FACTOR = 0.35f

/** Whether glass is currently drawn instead of plain translucent surfaces */
@Composable
fun isGlassActive(influencedByBackground: Boolean = true): Boolean =
    influencedByBackground &&
            LauncherSettings.glassMode.state != GlassMode.OFF &&
            LauncherSettings.backgroundBlur.state > 0 &&
            LauncherSettings.launcherBackgroundOpacity.state < 100 &&
            LocalBackgroundViewModel.current?.isValid == true

/** Opacity of cards and items above the launcher background */
@Composable
fun surfaceTintAlpha(): Float = tintAlpha(CARD_TINT_FACTOR)

/** Opacity of the full-screen scrim between the background and the UI */
@Composable
fun scrimTintAlpha(): Float = tintAlpha(SCRIM_TINT_FACTOR)

@Composable
private fun tintAlpha(factor: Float): Float {
    val opacity = LauncherSettings.launcherBackgroundOpacity.state / 100f
    val glass = LauncherSettings.glassMode.state != GlassMode.OFF
    return if (glass && opacity < 1f) opacity * factor else opacity
}

/** The rim is additive, so light surfaces need less of it */
internal fun rimStrength(tint: Color): Float = if (tint.luminance() > 0.5f) 0.55f else 1f

/**
 * Draws the whole glass surface (backdrop, refraction, tint, rim) in a single pass.
 *
 * One shader instance is shared by every surface: drawing happens on the UI thread and the
 * recording canvas copies the paint, so nothing is allocated or compiled per card.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal object LiquidGlassRenderer {
    private var failed = false
    private val shader: RuntimeShader? by lazy(LazyThreadSafetyMode.NONE) {
        runCatching { RuntimeShader(GLASS_AGSL) }
            .onFailure {
                failed = true
                Logger.warning(TAG, "Glass shader is unavailable, using the lite look", it)
            }
            .getOrNull()
    }
    private val paint = Paint()
    private val bitmapMatrix = Matrix()
    private var backdrop: Bitmap? = null
    private var backdropShader: BitmapShader? = null

    /**
     * @param screenToLocal maps screen pixels to the surface's own coordinates
     * @param backdropBounds where [image] is shown on screen
     * @param radii corner radii: top left, top right, bottom right, bottom left
     * @return false if the caller has to fall back to the lite look
     */
    fun draw(
        canvas: android.graphics.Canvas,
        image: Bitmap,
        screenToLocal: Matrix,
        backdropBounds: Rect,
        width: Float,
        height: Float,
        radii: FloatArray,
        density: Float,
        tint: Color,
    ): Boolean {
        if (failed || !canvas.isHardwareAccelerated) return false
        val glass = shader ?: return false

        val source = backdropShader?.takeIf { backdrop === image }
            ?: BitmapShader(image, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also {
                it.filterMode = BitmapShader.FILTER_MODE_LINEAR
                backdrop = image
                backdropShader = it
            }
        bitmapMatrix.set(screenToLocal)
        bitmapMatrix.preTranslate(backdropBounds.left, backdropBounds.top)
        bitmapMatrix.preScale(
            backdropBounds.width / image.width,
            backdropBounds.height / image.height
        )
        source.setLocalMatrix(bitmapMatrix)

        val band = minOf(18f * density, minOf(width, height) / 3f)
        val color = tint.convert(ColorSpaces.Srgb)
        with(glass) {
            setInputShader("backdrop", source)
            setFloatUniform("size", width, height)
            setFloatUniform("radii", radii)
            setFloatUniform("band", band)
            setFloatUniform("bend", band * 1.45f)
            setFloatUniform("rim", 1.6f * density)
            setFloatUniform("rimAlpha", rimStrength(tint))
            setFloatUniform("tint", color.red, color.green, color.blue, color.alpha)
        }
        paint.shader = glass
        canvas.drawRect(0f, 0f, width, height, paint)
        return true
    }
}

@Language("AGSL")
private const val GLASS_AGSL = """
    uniform shader backdrop;
    uniform float2 size;
    uniform float4 radii;
    uniform float band;
    uniform float bend;
    uniform float rim;
    uniform float rimAlpha;
    uniform float4 tint;

    half4 main(float2 p) {
        float2 far = size - p;
        // Straight edges: distance to, and outward normal of, the nearest side.
        float depth = p.x;
        float2 n = float2(-1.0, 0.0);
        if (far.x < depth) { depth = far.x; n = float2(1.0, 0.0); }
        if (p.y < depth) { depth = p.y; n = float2(0.0, -1.0); }
        if (far.y < depth) { depth = far.y; n = float2(0.0, 1.0); }
        // Rounded corners override the edges inside their own box, so mixed radii never seam.
        float r = 0.0;
        float2 v = float2(0.0);
        if (p.x < radii.x && p.y < radii.x) { r = radii.x; v = p - float2(r, r); }
        else if (far.x < radii.y && p.y < radii.y) { r = radii.y; v = p - float2(size.x - r, r); }
        else if (far.x < radii.z && far.y < radii.z) { r = radii.z; v = p - size + float2(r, r); }
        else if (p.x < radii.w && far.y < radii.w) { r = radii.w; v = p - float2(r, size.y - r); }
        if (r > 0.0) {
            float len = max(length(v), 0.001);
            depth = r - len;
            n = v / len;
        }

        float2 src = p;
        float light = 0.0;
        if (depth < band) {
            float t = 1.0 - clamp(depth / band, 0.0, 1.0);
            src = p - n * (bend * t * t * t);
            float facing = dot(n, float2(-0.6, -0.8));
            float edge = 1.0 - smoothstep(0.0, rim, depth);
            light = edge * (0.22 + 0.60 * max(facing, 0.0) + 0.28 * max(-facing, 0.0)) + t * t * 0.05;
        }
        half3 c = backdrop.eval(src).rgb;
        half luma = dot(c, half3(0.299, 0.587, 0.114));
        c = mix(half3(luma), c, 1.25);
        c = mix(c, half3(tint.rgb), half(tint.a));
        c += half3(light * rimAlpha);
        return half4(clamp(c, 0.0, 1.0), 1.0);
    }
"""

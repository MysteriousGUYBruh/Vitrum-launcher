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
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.setting.LauncherSettings
import com.movtery.zalithlauncher.setting.enums.GlassMode
import com.movtery.zalithlauncher.ui.theme.prism.isPrismStyle
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlin.math.ceil
import org.intellij.lang.annotations.Language

private const val TAG = "LiquidGlass"

/** Share of the user's opacity kept by glass tints, so the backdrop stays visible */
private const val CARD_TINT_FACTOR = 0.6f
private const val SCRIM_TINT_FACTOR = 0.35f

/** Whether the settings ask for glass, no matter if there is anything behind it */
@Composable
fun isGlassEnabled(): Boolean =
    LauncherSettings.glassMode.state != GlassMode.OFF &&
            LauncherSettings.backgroundBlur.state > 0 &&
            LauncherSettings.launcherBackgroundOpacity.state < 100 &&
            !isPrismStyle()

/** Whether glass is currently drawn instead of plain translucent surfaces */
@Composable
fun isGlassActive(influencedByBackground: Boolean = true): Boolean =
    influencedByBackground && isGlassEnabled() && currentGlassBackdrop() != null

/** Whether the content lies on a glass dialog, where its tiles are translucent as well */
val LocalOnGlassOverlay = compositionLocalOf { false }

/** Lit hairline around a tile on a glass dialog */
@Composable
fun Modifier.glassTileRim(shape: Shape): Modifier =
    if (!LocalOnGlassOverlay.current) this else border(
        width = 1.dp,
        brush = Brush.linearGradient(
            0f to Color.White.copy(alpha = 0.34f),
            0.5f to Color.White.copy(alpha = 0.06f),
            1f to Color.White.copy(alpha = 0.18f)
        ),
        shape = shape
    )

/** Opacity of cards and items above the launcher background */
@Composable
fun surfaceTintAlpha(): Float =
    if (LocalGameBackdrop.current != null) GAME_TINT_ALPHA else tintAlpha(CARD_TINT_FACTOR)

/** Opacity of the full-screen scrim between the background and the UI */
@Composable
fun scrimTintAlpha(): Float = tintAlpha(SCRIM_TINT_FACTOR)

@Composable
private fun tintAlpha(factor: Float): Float {
    val opacity = LauncherSettings.launcherBackgroundOpacity.state / 100f
    val glass = LauncherSettings.glassMode.state != GlassMode.OFF
    return if (glass && opacity < 1f) opacity * factor else opacity
}

/** Opacity of dialogs and menus: they need more contrast than cards */
internal const val OVERLAY_TINT_ALPHA = 0.74f

/** Opacity of the panels above a running game: clear enough to see it, opaque enough to read on snow */
internal const val GAME_TINT_ALPHA = 0.62f

/** The rim is additive, so light surfaces need less of it */
internal fun rimStrength(tint: Color): Float = if (tint.luminance() > 0.5f) 0.55f else 1f

/**
 * Draws glass surfaces from the shared, blurred backdrop.
 *
 * Only the edge of a surface bends light, so only the edge runs the lens shader. Everything inside is
 * one filtered bitmap, tinted by a color matrix: about as cheap as a plain translucent card.
 * Shader and paints are shared by every surface: drawing happens on the UI thread and the recording
 * canvas copies the paint, so nothing is allocated or compiled per card.
 */
internal object LiquidGlassRenderer {
    /** Glass looks richer than what is behind it */
    private const val SATURATION = 1.3f

    private var failed = false
    private var shader: RuntimeShader? = null

    //dithering hides the banding of the small, stretched backdrop
    private val edgePaint = Paint().apply { isDither = true }
    private val flatPaint = Paint().apply {
        isDither = true
        isFilterBitmap = true
    }
    private val bitmapMatrix = Matrix()
    private val light = FloatArray(2)
    private var backdrop: Bitmap? = null
    private var backdropShader: BitmapShader? = null
    private val filters = HashMap<Long, ColorMatrixColorFilter>()

    /**
     * Backdrop and tint without any lens
     * @param screenToLocal maps screen pixels to the surface's own coordinates
     * @param backdropBounds where [image] is shown on screen
     */
    fun drawFlat(
        canvas: android.graphics.Canvas,
        image: Bitmap,
        screenToLocal: Matrix,
        backdropBounds: Rect,
        width: Float,
        height: Float,
        tint: Color,
        saturation: Float = 1f,
    ) {
        flatPaint.shader = place(image, screenToLocal, backdropBounds)
        flatPaint.colorFilter = tintFilter(tint, saturation)
        canvas.drawRect(0f, 0f, width, height, flatPaint)
    }

    /**
     * The full look: refraction, dispersion and a lit rim along the edge
     * @param radii corner radii: top left, top right, bottom right, bottom left
     * @param touch where the surface is pressed, in its own coordinates
     * @param press strength of the press effect, 0 when idle
     * @return false if the caller has to fall back to the lite look
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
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
        touch: Offset,
        press: Float,
    ): Boolean {
        if (failed || !canvas.isHardwareAccelerated) return false
        val glass = shader ?: runCatching { RuntimeShader(GLASS_AGSL) }
            .onFailure {
                failed = true
                Logger.warning(TAG, "Glass shader is unavailable, using the lite look", it)
            }
            .getOrNull()
            ?.also { shader = it }
            ?: return false

        val source = place(image, screenToLocal, backdropBounds)

        //One lamp above the screen lights every surface, so highlights differ with position and move while scrolling
        light[0] = backdropBounds.left + backdropBounds.width * 0.22f
        light[1] = backdropBounds.top - backdropBounds.height * 0.45f
        screenToLocal.mapPoints(light)

        val band = minOf(20f * density, minOf(width, height) / 2.6f)
        val color = tint.convert(ColorSpaces.Srgb)
        with(glass) {
            setInputShader("backdrop", source)
            setFloatUniform("size", width, height)
            setFloatUniform("radii", radii)
            setFloatUniform("band", band)
            setFloatUniform("bend", band * 1.9f)
            setFloatUniform("rim", 1.5f * density)
            setFloatUniform("rimAlpha", rimStrength(tint))
            setFloatUniform("light", light[0], light[1])
            setFloatUniform("touch", touch.x, touch.y, press)
            setFloatUniform("touchSize", 56f * density)
            setFloatUniform("tint", color.red, color.green, color.blue, color.alpha)
        }
        edgePaint.shader = glass

        val inset = lensInset(band, radii)
        if (press > 0f || width <= inset * 2 || height <= inset * 2) {
            canvas.drawRect(0f, 0f, width, height, edgePaint)
            return true
        }
        canvas.drawRect(0f, 0f, width, inset, edgePaint)
        canvas.drawRect(0f, height - inset, width, height, edgePaint)
        canvas.drawRect(0f, inset, inset, height - inset, edgePaint)
        canvas.drawRect(width - inset, inset, width, height - inset, edgePaint)

        flatPaint.shader = source
        flatPaint.colorFilter = tintFilter(tint, SATURATION)
        canvas.drawRect(inset, inset, width - inset, height - inset, flatPaint)
        return true
    }

    /** Depth from which on nothing bends any more. Round corners reach further in than straight sides */
    internal fun lensInset(band: Float, radii: FloatArray): Float {
        val radius = radii.max()
        val depth = if (radius > band) radius - (radius - band) * 0.7071f else band
        return ceil(depth) + 1f
    }

    private fun place(image: Bitmap, screenToLocal: Matrix, bounds: Rect): BitmapShader {
        val source = backdropShader?.takeIf { backdrop === image }
            ?: BitmapShader(image, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    it.filterMode = BitmapShader.FILTER_MODE_LINEAR
                }
                backdrop = image
                backdropShader = it
            }
        bitmapMatrix.set(screenToLocal)
        bitmapMatrix.preTranslate(bounds.left, bounds.top)
        bitmapMatrix.preScale(bounds.width / image.width, bounds.height / image.height)
        source.setLocalMatrix(bitmapMatrix)
        return source
    }

    /** Saturates the backdrop and lays the tint over it, the same math as in the shader */
    private fun tintFilter(tint: Color, saturation: Float): ColorMatrixColorFilter {
        val key = tint.toArgb().toLong() shl 32 or saturation.toRawBits().toLong()
        filters[key]?.let { return it }
        if (filters.size > 32) filters.clear()
        val color = tint.convert(ColorSpaces.Srgb)
        val keep = 1f - color.alpha
        fun row(channel: Int, offset: Float) = FloatArray(5).also { row ->
            row[0] = (1f - saturation) * 0.299f * keep
            row[1] = (1f - saturation) * 0.587f * keep
            row[2] = (1f - saturation) * 0.114f * keep
            row[channel] += saturation * keep
            row[4] = offset * color.alpha * 255f
        }
        val matrix = row(0, color.red) + row(1, color.green) + row(2, color.blue) + floatArrayOf(0f, 0f, 0f, 1f, 0f)
        return ColorMatrixColorFilter(matrix).also { filters[key] = it }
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
    uniform float2 light;
    uniform float3 touch;
    uniform float touchSize;
    uniform float4 tint;

    half3 look(float2 p, float2 dir, float amount) {
        // Glass splits colors slightly: red bends least, blue most. Invisible while it hardly bends.
        if (amount < band * 0.2) return backdrop.eval(p + dir * amount).rgb;
        return half3(
            backdrop.eval(p + dir * (amount * 0.86)).r,
            backdrop.eval(p + dir * amount).g,
            backdrop.eval(p + dir * (amount * 1.14)).b);
    }

    half4 main(float2 p) {
        float2 far = size - p;
        // Distance to, and outward normal of, the nearest straight side.
        float depth = p.x;
        float2 n = float2(-1.0, 0.0);
        if (far.x < depth) { depth = far.x; n = float2(1.0, 0.0); }
        if (p.y < depth) { depth = p.y; n = float2(0.0, -1.0); }
        if (far.y < depth) { depth = far.y; n = float2(0.0, 1.0); }

        // Rounded corners override the sides inside their own box, so mixed radii never seam.
        float r = 0.0;
        float2 k = float2(0.0);
        float2 o = float2(0.0);
        if (p.x < radii.x && p.y < radii.x) { r = radii.x; k = p; o = float2(-1.0, -1.0); }
        else if (far.x < radii.y && p.y < radii.y) { r = radii.y; k = float2(far.x, p.y); o = float2(1.0, -1.0); }
        else if (far.x < radii.z && far.y < radii.z) { r = radii.z; k = far; o = float2(1.0, 1.0); }
        else if (p.x < radii.w && far.y < radii.w) { r = radii.w; k = float2(p.x, far.y); o = float2(-1.0, 1.0); }
        float lens = depth;
        if (r > 0.0) depth = r - length(r - k);

        // The lens needs corners at least as wide as its band, tighter ones crease along the diagonal.
        if (r < band) {
            r = min(band, min(size.x, size.y) * 0.5);
            k = min(p, far);
            o = float2(p.x < far.x ? -1.0 : 1.0, p.y < far.y ? -1.0 : 1.0);
            if (max(k.x, k.y) >= r) r = 0.0;
        }
        if (r > 0.0) {
            float2 v = r - k;
            float len = max(length(v), 0.001);
            lens = r - len;
            n = v / len * o;
        }

        // A finger pushes a soft lens and a glow into the surface.
        float press = 0.0;
        float2 src = p;
        if (touch.z > 0.0) {
            float2 q = (p - touch.xy) / touchSize;
            press = touch.z * exp(-dot(q, q));
            src -= (p - touch.xy) * (press * 0.25);
        }

        half3 c;
        float glow = press * 0.10;
        float shade = 0.0;
        if (lens < band) {
            // Rounded bezel: flat inside, dropping off like a quarter circle towards the edge.
            float t = 1.0 - clamp(lens / band, 0.0, 1.0);
            float slope = 1.0 - sqrt(max(1.0 - t * t, 0.0));
            c = look(src, -n, bend * slope);

            float facing = dot(n, normalize(light - p));
            float lit = max(facing, 0.0);
            float back = max(-facing, 0.0);
            float edge = 1.0 - smoothstep(0.0, rim, depth);
            glow += edge * (0.16 + 0.74 * lit * lit + 0.34 * back * back);
            glow += t * t * t * (0.10 * lit + 0.05 * back);
            shade = t * t * (1.0 - edge) * 0.16 * (1.0 - lit);
        } else {
            c = backdrop.eval(src).rgb;
        }
        half luma = dot(c, half3(0.299, 0.587, 0.114));
        c = mix(half3(luma), c, 1.30);
        c = mix(c, half3(tint.rgb), half(tint.a * (1.0 - 0.35 * press)));
        c *= half(1.0 - shade * rimAlpha * rimAlpha);
        c += half3(glow * rimAlpha);
        return half4(clamp(c, 0.0, 1.0), 1.0);
    }
"""

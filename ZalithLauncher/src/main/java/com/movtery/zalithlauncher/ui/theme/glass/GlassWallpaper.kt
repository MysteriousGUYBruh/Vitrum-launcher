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
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.foundation.Image
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import com.movtery.zalithlauncher.setting.LauncherSettings
import com.movtery.zalithlauncher.setting.enums.GlassMode
import com.movtery.zalithlauncher.setting.enums.isLauncherInDarkTheme
import com.movtery.zalithlauncher.ui.theme.prism.isPrismStyle
import com.movtery.zalithlauncher.viewmodel.BackgroundViewModel
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val WALLPAPER_WIDTH = 1280
private const val WALLPAPER_HEIGHT = 640

/** Bump when the drawing below changes, so old files are replaced */
private const val WALLPAPER_REVISION = 2
private const val WALLPAPER_PREFIX = "glass_"

internal data class GlassWallpaperSpec(
    val base: Int,
    val colorA: Int,
    val colorB: Int,
    val colorC: Int,
    val dark: Boolean,
) {
    val fileName = "$WALLPAPER_PREFIX${WALLPAPER_REVISION}_${Integer.toHexString(hashCode())}.jpg"
}

/** The most recent generated wallpaper in [dir] */
internal fun findGlassWallpaper(dir: File?): File? =
    dir?.listFiles { file -> file.isFile && file.name.startsWith(WALLPAPER_PREFIX) && file.name.endsWith(".jpg") }
        ?.maxByOrNull { it.lastModified() }

/**
 * Glass needs something to refract. While the user has no background of their own, keep a still
 * one that matches the current colors. It is drawn once per theme change and then only read.
 */
@Composable
fun SyncGlassWallpaper(viewModel: BackgroundViewModel) {
    if (LauncherSettings.glassMode.state == GlassMode.OFF || isPrismStyle()) return
    val scheme = MaterialTheme.colorScheme
    val spec = GlassWallpaperSpec(
        base = scheme.surface.toArgb(),
        colorA = scheme.primary.toArgb(),
        colorB = scheme.tertiary.toArgb(),
        colorC = scheme.secondary.toArgb(),
        dark = isLauncherInDarkTheme()
    )
    LaunchedEffect(spec) {
        //theme switches may animate, wait until the colors settle
        delay(300)
        viewModel.useGlassWallpaper(spec)
    }
}

/** Shows a generated wallpaper from a single GPU-side bitmap */
@Composable
internal fun GlassWallpaperImage(file: File, modifier: Modifier = Modifier) {
    val image by produceState<ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) {
            fun decode(config: Bitmap.Config) = BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply { inPreferredConfig = config }
            )
            (decode(Bitmap.Config.HARDWARE) ?: decode(Bitmap.Config.ARGB_8888))?.asImageBitmap()
        }
    }
    image?.let {
        Image(
            bitmap = it,
            contentDescription = null,
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    }
}

internal fun drawGlassWallpaper(spec: GlassWallpaperSpec): Bitmap {
    val width = WALLPAPER_WIDTH.toFloat()
    val height = WALLPAPER_HEIGHT.toFloat()
    val bitmap = createBitmap(WALLPAPER_WIDTH, WALLPAPER_HEIGHT)
    val canvas = Canvas(bitmap)
    canvas.drawColor(ColorUtils.setAlphaComponent(spec.base, 255))

    val a = vivid(spec.colorA, spec.dark, 0f)
    val b = vivid(spec.colorB, spec.dark, 0f)
    val c = vivid(spec.colorC, spec.dark, -35f)

    val glow = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    fun blob(x: Float, y: Float, radius: Float, color: Int) {
        glow.shader = RadialGradient(
            x * width, y * height, radius * width,
            color, ColorUtils.setAlphaComponent(color, 0), Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width, height, glow)
    }
    blob(0.12f, 0.10f, 0.50f, a)
    blob(0.90f, 0.15f, 0.42f, b)
    blob(0.62f, 1.05f, 0.50f, c)

    val ribbon = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
        style = Paint.Style.STROKE
        maskFilter = BlurMaskFilter(3f, BlurMaskFilter.Blur.NORMAL)
    }
    val path = Path()
    fun ribbon(y: Float, color: Int, thickness: Float, alpha: Int) {
        path.rewind()
        path.moveTo(-0.05f * width, height * (y + 0.18f))
        path.cubicTo(
            0.30f * width, height * (y - 0.35f),
            0.60f * width, height * (y + 0.45f),
            1.05f * width, height * (y - 0.12f)
        )
        ribbon.color = ColorUtils.setAlphaComponent(color, alpha)
        ribbon.strokeWidth = height * thickness
        canvas.drawPath(path, ribbon)
    }
    //wide and narrow ones, the glass needs edges to bend
    ribbon(0.18f, c, 0.05f, 105)
    ribbon(0.30f, b, 0.11f, 125)
    ribbon(0.46f, c, 0.035f, 95)
    ribbon(0.56f, a, 0.12f, 125)
    ribbon(0.70f, b, 0.05f, 105)
    ribbon(0.82f, c, 0.12f, 125)
    return bitmap
}

private fun vivid(color: Int, dark: Boolean, hueShift: Float): Int {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color, hsl)
    hsl[0] = (hsl[0] + hueShift + 360f) % 360f
    //leave neutral palettes neutral
    if (hsl[1] > 0.08f) hsl[1] = hsl[1].coerceIn(0.40f, 0.60f)
    hsl[2] = if (dark) 0.42f else 0.80f
    return ColorUtils.HSLToColor(hsl)
}

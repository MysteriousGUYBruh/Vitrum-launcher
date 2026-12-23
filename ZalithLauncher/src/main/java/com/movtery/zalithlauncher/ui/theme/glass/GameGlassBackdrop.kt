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
import android.graphics.Color
import android.os.SystemClock
import android.view.TextureView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.core.graphics.createBitmap
import com.movtery.zalithlauncher.setting.LauncherSettings
import com.movtery.zalithlauncher.setting.enums.GlassMode
import com.movtery.zalithlauncher.viewmodel.BlurredBackgroundFrame
import com.movtery.zalithlauncher.viewmodel.TripleBoxBlur
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Longer side of a sample. Everything behind glass is blurred, more pixels would not be visible */
private const val SAMPLE_SIZE = 256
private const val FULL_INTERVAL_MS = 100L
private const val LITE_INTERVAL_MS = 300L

/** Copying a frame stalls the UI for a moment, so the menu may finish sliding in first */
private const val OPENING_MS = 400L

/** Share of time a sample may take, so a slow device gets fewer of them instead of a slower game */
private const val COST_FACTOR = 8L

/**
 * Live picture of the running game for glass surfaces above it.
 *
 * The game is copied in thumbnail size and only while something made of glass is on screen, so
 * playing with the menu closed costs nothing. Main thread only.
 */
class GameGlassBackdrop(
    private val scope: CoroutineScope,
    private val textureView: () -> TextureView?
) : GlassBackdrop {
    override val isValid: Boolean get() = true
    override val glassLayer: GraphicsLayer? get() = null

    override var backgroundBounds by mutableStateOf(Rect.Zero)
        private set
    override var blurredBackgroundFrame by mutableStateOf<BlurredBackgroundFrame?>(null)
        private set

    private var surfaces = 0
    private var job: Job? = null
    private var newFrame = false
    private var sample: Bitmap? = null
    private val location = IntArray(2)

    /** The game has presented a frame */
    fun onGameFrame() {
        newFrame = true
    }

    override fun onGlassAttached() {
        surfaces++
        if (job != null) return
        //the first picture has to be there before the surface is drawn
        blurredBackgroundFrame = blur(grab())
        job = scope.launch(Dispatchers.Main) {
            var pause = OPENING_MS
            while (true) {
                delay(pause)
                pause = interval()
                if (!newFrame) continue
                newFrame = false
                val began = SystemClock.uptimeMillis()
                val picture = grab()
                pause = maxOf(pause, (SystemClock.uptimeMillis() - began) * COST_FACTOR)
                blurredBackgroundFrame = withContext(Dispatchers.Default) { blur(picture) }
            }
        }
    }

    override fun onGlassDetached() {
        surfaces--
        if (surfaces > 0) return
        job?.cancel()
        job = null
        blurredBackgroundFrame = null
        sample = null
    }

    private fun interval() = if (currentGlassMode() == GlassMode.FULL) FULL_INTERVAL_MS else LITE_INTERVAL_MS

    private fun grab(): Bitmap {
        val view = textureView()
        if (view == null || view.width <= 0 || view.height <= 0) return blackSample(2, 1)
        view.getLocationOnScreen(location)
        val left = location[0].toFloat()
        val top = location[1].toFloat()
        val bounds = Rect(left, top, left + view.width, top + view.height)
        if (bounds != backgroundBounds) backgroundBounds = bounds

        val scale = SAMPLE_SIZE.toFloat() / maxOf(view.width, view.height)
        val width = (view.width * scale).roundToInt().coerceAtLeast(1)
        val height = (view.height * scale).roundToInt().coerceAtLeast(1)
        if (!view.isAvailable) return blackSample(width, height)
        val target = sample?.takeIf { it.width == width && it.height == height } ?: createBitmap(width, height)
        sample = target
        return runCatching { view.getBitmap(target) }.getOrNull() ?: blackSample(width, height)
    }

    /** Before the game shows anything its view is black */
    private fun blackSample(width: Int, height: Int): Bitmap =
        createBitmap(width, height).apply { eraseColor(Color.BLACK) }

    private fun blur(picture: Bitmap): BlurredBackgroundFrame {
        val view = textureView()
        val density = view?.resources?.displayMetrics?.density ?: 1f
        val scale = picture.width.toFloat() / (view?.width?.takeIf { it > 0 } ?: picture.width)
        return blurGameSample(picture, LauncherSettings.backgroundBlur.getValue() * density * scale)
    }
}

/** @param radius blur radius in pixels of [picture] */
internal fun blurGameSample(picture: Bitmap, radius: Float): BlurredBackgroundFrame {
    val pixels = IntArray(picture.width * picture.height)
    picture.getPixels(pixels, 0, picture.width, 0, 0, picture.width, picture.height)
    //the game's alpha channel means nothing
    for (index in pixels.indices) pixels[index] = pixels[index] or Color.BLACK
    //at least one step: the thumbnail is made without averaging and would flicker
    TripleBoxBlur.blurInPlace(pixels, IntArray(pixels.size), picture.width, picture.height, radius.coerceAtLeast(1.5f))
    //a new immutable bitmap per frame, the one before may still be drawing
    val image = Bitmap.createBitmap(pixels, picture.width, picture.height, Bitmap.Config.ARGB_8888)
    return BlurredBackgroundFrame(image.asImageBitmap(), whiteOverlayApplied = true)
}

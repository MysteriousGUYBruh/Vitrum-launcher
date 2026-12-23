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

package com.movtery.zalithlauncher.utils.image

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.SystemClock
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private const val TAG = "AnimatedFrames"

/** Some files ask for no time at all between two frames */
private const val MIN_WAIT_MS = 4L

/** The one on the screen, the one the GPU may still read, and the one that is drawn next */
private const val BUFFERS = 3

/** A running GIF or animated WebP. For one thread at a time, which does not have to be the main thread */
internal interface AnimatedFrames {
    val size: IntSize

    /** Draws the frame that is due now. @return milliseconds until the next one, 0 if there is none */
    fun draw(canvas: Canvas): Long

    fun close()
}

/** Size that covers [target] with no more pixels than the file has */
internal fun coverSize(source: IntSize, target: IntSize): IntSize {
    if (source.width <= 0 || source.height <= 0) return source
    val scale = max(target.width / source.width.toFloat(), target.height / source.height.toFloat())
    if (scale >= 1f || scale <= 0f) return source
    return IntSize(
        (source.width * scale).roundToInt().coerceAtLeast(1),
        (source.height * scale).roundToInt().coerceAtLeast(1)
    )
}

/** @return null if this file cannot be animated */
internal fun openAnimatedFrames(file: File, target: IntSize): AnimatedFrames? = try {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val size = coverSize(IntSize(info.size.width, info.size.height), target)
            decoder.setTargetSize(size.width, size.height)
        }
        (drawable as? AnimatedImageDrawable)?.let(::DecodedFrames)
    } else {
        @Suppress("DEPRECATION")
        android.graphics.Movie.decodeFile(file.absolutePath)
            ?.takeIf { it.duration() > 0 }
            ?.let { MovieFrames(it, target) }
    }
} catch (e: Exception) {
    Logger.warning(TAG, "Cannot animate $file", e)
    null
}

/** On an ordinary canvas the drawable decodes right away and tells when it wants to be drawn again */
@RequiresApi(Build.VERSION_CODES.P)
private class DecodedFrames(private val drawable: AnimatedImageDrawable) : AnimatedFrames, Drawable.Callback {
    override val size = IntSize(drawable.intrinsicWidth, drawable.intrinsicHeight)
    private var nextAt = 0L

    init {
        drawable.setBounds(0, 0, size.width, size.height)
        drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
        drawable.callback = this
        drawable.start()
    }

    override fun draw(canvas: Canvas): Long {
        nextAt = 0L
        drawable.draw(canvas)
        return when {
            //rounded up, drawing too early only shows the same frame again
            nextAt != 0L -> (nextAt - SystemClock.uptimeMillis()).coerceAtLeast(0L) + 1L
            //less than a millisecond to go, for which the drawable schedules nothing
            drawable.isRunning -> 1L
            else -> 0L
        }
    }

    override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) {
        nextAt = `when`
    }

    override fun invalidateDrawable(who: Drawable) = Unit
    override fun unscheduleDrawable(who: Drawable, what: Runnable) = Unit

    override fun close() {
        drawable.stop()
        drawable.callback = null
    }
}

/** For Android 8, which does not tell how long a frame lasts */
@Suppress("DEPRECATION")
private class MovieFrames(private val movie: android.graphics.Movie, target: IntSize) : AnimatedFrames {
    override val size = coverSize(IntSize(movie.width(), movie.height()), target)
    private val startedAt = SystemClock.uptimeMillis()

    override fun draw(canvas: Canvas): Long {
        movie.setTime(((SystemClock.uptimeMillis() - startedAt) % movie.duration()).toInt())
        canvas.save()
        canvas.scale(size.width / movie.width().toFloat(), size.height / movie.height().toFloat())
        movie.draw(canvas, 0f, 0f)
        canvas.restore()
        return 40L
    }

    override fun close() = Unit
}

/**
 * Plays [frames] until the coroutine is cancelled, each one for as long as the file says
 * @param show gets a finished frame. It is drawn over again two frames later
 */
internal suspend fun play(frames: AnimatedFrames, show: suspend (ImageBitmap) -> Unit) {
    try {
        val bitmaps = List(BUFFERS) {
            Bitmap.createBitmap(frames.size.width, frames.size.height, Bitmap.Config.ARGB_8888)
        }
        val images = bitmaps.map { it.asImageBitmap() }
        val canvases = bitmaps.map(::Canvas)
        var index = 0
        while (true) {
            bitmaps[index].eraseColor(Color.TRANSPARENT)
            val wait = frames.draw(canvases[index])
            bitmaps[index].prepareToDraw()
            show(images[index])
            if (wait <= 0L) return
            delay(wait.coerceAtLeast(MIN_WAIT_MS))
            index = (index + 1) % BUFFERS
        }
    } finally {
        frames.close()
    }
}

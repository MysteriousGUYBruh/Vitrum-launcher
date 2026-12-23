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

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.movtery.zalithlauncher.utils.image.openAnimatedFrames
import com.movtery.zalithlauncher.utils.image.play
import com.movtery.zalithlauncher.viewmodel.calculateCenterCrop
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val FrameDispatcher = Dispatchers.Default.limitedParallelism(2, "Animated pictures")

/** Decoding starts over when the size changes, small steps are not worth that */
private const val SIZE_STEP = 128

/**
 * A picture from a file that fills its area, moving or not.
 *
 * Frames are decoded on a thread of their own, and the screen is drawn again only when there is a
 * new one. A typical GIF has 10 to 30 of them a second, a screen up to 120.
 *
 * @param revision has to change together with the content of [file]
 */
@Composable
fun LocalPicture(
    file: File,
    animated: Boolean,
    modifier: Modifier = Modifier,
    revision: Any? = null
) {
    var still by remember(file, revision, animated) { mutableStateOf(!animated) }
    if (still) {
        LocalImage(
            model = rememberLocalImageModel(file),
            modifier = modifier,
            contentScale = ContentScale.Crop,
            crossfade = false,
            // 背景会被捕获并模糊，硬件位图无法参与软件层处理
            allowHardware = false
        )
        return
    }

    var size by remember { mutableStateOf(IntSize.Zero) }
    var frame by remember(file, revision) { mutableStateOf<ImageBitmap?>(null) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(file, revision, size, owner) {
        if (size == IntSize.Zero) return@LaunchedEffect
        //nothing moves while the launcher is not on the screen
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            withContext(FrameDispatcher) {
                val frames = openAnimatedFrames(file, size)
                if (frames == null) {
                    still = true
                } else {
                    play(frames) { withContext(Dispatchers.Main) { frame = it } }
                }
            }
        }
    }
    Box(
        modifier = modifier
            .onSizeChanged { size = IntSize(it.width.stepUp(), it.height.stepUp()) }
            //only read while drawing, so a new frame never recomposes anything
            .drawBehind { frame?.let { drawCropped(it) } }
    )
}

private fun Int.stepUp() = (this + SIZE_STEP - 1) / SIZE_STEP * SIZE_STEP

private fun DrawScope.drawCropped(image: ImageBitmap) {
    val target = IntSize(size.width.roundToInt(), size.height.roundToInt())
    if (target.width <= 0 || target.height <= 0) return
    val crop = calculateCenterCrop(image.width, image.height, target.width, target.height)
    drawImage(
        image = image,
        srcOffset = IntOffset(crop.left, crop.top),
        srcSize = IntSize(crop.width, crop.height),
        dstSize = target,
        filterQuality = FilterQuality.Low
    )
}

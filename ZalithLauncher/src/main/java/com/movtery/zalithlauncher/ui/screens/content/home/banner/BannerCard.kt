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

package com.movtery.zalithlauncher.ui.screens.content.home.banner

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.context.copyLocalFile
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.ui.components.LocalFileRevisions
import com.movtery.zalithlauncher.ui.components.LocalPicture
import com.movtery.zalithlauncher.utils.image.isAnimatedImageFile
import com.movtery.zalithlauncher.utils.image.isImageFile
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.apache.commons.io.FileUtils

/** @param revision changes with every new picture */
data class Banner(val file: File, val animated: Boolean, val revision: Long)

/** The picture that the user has put on the home page */
object BannerCardManager {
    /** There is only one, so its card always has the same id */
    const val CARD_ID = "home_banner"

    private val file get() = File(PathManager.DIR_BACKGROUND, "banner01.file")
    private val _banner by lazy { MutableStateFlow(load()) }
    val banner by lazy { _banner.asStateFlow() }

    private fun load(): Banner? = file.takeIf { it.isImageFile() }
        ?.let { Banner(it, it.isAnimatedImageFile(), it.lastModified() xor it.length()) }

    suspend fun import(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        val incoming = File(file.path + ".new")
        try {
            context.copyLocalFile(uri, incoming)
            check(incoming.isImageFile()) { "The selected file is not an image!" }
            FileUtils.deleteQuietly(file)
            FileUtils.moveFile(incoming, file)
        } finally {
            FileUtils.deleteQuietly(incoming)
        }
        LocalFileRevisions.notifyChanged(file)
        _banner.value = load()
    }

    fun delete() {
        FileUtils.deleteQuietly(file)
        _banner.value = null
    }
}

@Composable
fun BannerCardContent() {
    val banner by BannerCardManager.banner.collectAsStateWithLifecycle()
    banner?.let { picture ->
        LocalPicture(
            modifier = Modifier
                .fillMaxSize()
                .clip(MaterialTheme.shapes.extraLarge),
            file = picture.file,
            animated = picture.animated,
            revision = picture.revision
        )
    }
}

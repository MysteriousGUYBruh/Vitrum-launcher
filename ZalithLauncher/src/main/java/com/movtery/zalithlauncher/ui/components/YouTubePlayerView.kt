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

import android.view.View
import android.webkit.WebView
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.music.YouTubePlayer
import com.movtery.zalithlauncher.music.isWebViewAvailable
import com.movtery.zalithlauncher.setting.MusicSettings

/** Smallest player that YouTube allows. Nothing may cover it either */
val YouTubePlayerMinSize = 200.dp

/**
 * The picture of [YouTubePlayer]. The video pauses when it leaves the screen
 * @param controls YouTube's own controls, with the button for the whole screen
 */
@Composable
fun YouTubePlayerView(modifier: Modifier = Modifier, controls: Boolean = false) {
    Box(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        if (!remember { isWebViewAvailable() }) {
            Text(
                modifier = Modifier.padding(all = 12.dp),
                text = stringResource(R.string.youtube_no_web_view),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            return@Box
        }
        if (!YouTubePlayer.isGone) key(YouTubePlayer.generation) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { YouTubePlayer.createView(it, controls) ?: View(it) },
                onRelease = { (it as? WebView)?.let(YouTubePlayer::releaseView) }
            )
        }
    }
}

/** Stops the video while the app is not on the screen, and goes on when it is back */
@Composable
fun PauseYouTubeWhenLeaving() {
    val owner = LocalLifecycleOwner.current
    val context = LocalContext.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> if (YouTubePlayer.onLeave() && !MusicSettings.leaveHintShown.getValue()) {
                    MusicSettings.leaveHintShown.save(true)
                    Toast.makeText(context, R.string.music_leave_hint, Toast.LENGTH_LONG).show()
                }
                Lifecycle.Event.ON_RESUME -> YouTubePlayer.onReturn()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}

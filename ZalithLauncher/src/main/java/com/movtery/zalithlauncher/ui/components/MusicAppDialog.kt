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

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.music.HiddenYouTube
import com.movtery.zalithlauncher.music.MusicApp
import com.movtery.zalithlauncher.setting.MusicSettings
import com.movtery.zalithlauncher.ui.theme.cardColor
import com.movtery.zalithlauncher.ui.theme.onCardColor

/** Asks what plays the songs from YouTube, if [HiddenYouTube] wants to know */
@Composable
fun MusicAppQuestion() {
    val context = LocalContext.current
    HiddenYouTube.choice?.let { apps ->
        MusicAppDialog(
            apps = apps,
            onChoose = { HiddenYouTube.choose(context, it) },
            onChooseWindow = { HiddenYouTube.chooseWindow(context) },
            onCancel = { HiddenYouTube.cancel(context) }
        )
    }
}

/** Connects to the chosen music app while this is on the screen */
@Composable
fun FollowMusicApp() {
    val context = LocalContext.current
    LifecycleStartEffect(Unit) {
        HiddenYouTube.follow(context)
        onStopOrDispose { HiddenYouTube.unfollow() }
    }
}

/** What plays the songs from YouTube */
@Composable
fun musicAppName(): String {
    val context = LocalContext.current
    val chosen = MusicSettings.musicApp.state
    val name = remember(chosen) {
        if (chosen.isEmpty()) null else runCatching {
            context.packageManager.run { getApplicationInfo(chosen, 0).loadLabel(this).toString() }
        }.getOrNull()
    }
    return name ?: stringResource(R.string.music_app_window)
}

@Composable
internal fun MusicAppDialog(
    apps: List<MusicApp>,
    onChoose: (MusicApp) -> Unit,
    onChooseWindow: () -> Unit,
    onCancel: () -> Unit
) {
    AppAlertDialog(
        onDismissRequest = onCancel,
        title = {
            Text(
                text = stringResource(R.string.music_app_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            val scroll = rememberScrollState()
            Column(
                modifier = Modifier
                    .fadeEdge(state = scroll)
                    .verticalScrollWithBar(state = scroll),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(text = stringResource(R.string.music_app_text))
                val chosen = MusicSettings.musicApp.state
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    apps.forEach { app ->
                        AppTile(app.label, app.icon, app.packageName == chosen, app.needsPremium) { onChoose(app) }
                    }
                    AppTile(stringResource(R.string.music_app_window), null, chosen.isEmpty(), onClick = onChooseWindow)
                }
            }
        },
        confirmButton = {
            FilledTonalButton(onClick = onCancel) {
                MarqueeText(text = stringResource(R.string.generic_cancel))
            }
        }
    )
}

@Composable
private fun AppTile(
    label: String,
    icon: Bitmap?,
    selected: Boolean,
    needsPremium: Boolean = false,
    onClick: () -> Unit
) {
    val shape = MaterialTheme.shapes.large
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .width(112.dp)
            .border(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant, shape),
        shape = shape,
        color = cardColor(false),
        contentColor = onCardColor(),
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AppIcon(icon, Modifier.size(32.dp))
            MarqueeText(
                text = label,
                style = MaterialTheme.typography.labelLarge
            )
            if (needsPremium) MarqueeText(
                modifier = Modifier.alpha(0.75f),
                text = stringResource(R.string.music_app_premium),
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

@Composable
private fun AppIcon(icon: Bitmap?, modifier: Modifier) {
    val image = remember(icon) { icon?.asImageBitmap() }
    if (image != null) Image(modifier = modifier, bitmap = image, contentDescription = null)
    else Icon(modifier = modifier, painter = painterResource(R.drawable.ic_visibility_outlined), contentDescription = null)
}

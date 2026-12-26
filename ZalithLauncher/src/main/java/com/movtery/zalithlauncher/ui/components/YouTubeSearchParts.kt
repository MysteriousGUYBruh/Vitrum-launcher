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

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.BuildKeys
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.music.MusicSearchViewModel
import com.movtery.zalithlauncher.music.SearchState
import com.movtery.zalithlauncher.music.URL_YOUTUBE_KEY
import com.movtery.zalithlauncher.music.VideoTopic
import com.movtery.zalithlauncher.music.YouTubeApi
import com.movtery.zalithlauncher.setting.MusicSettings
import com.movtery.zalithlauncher.ui.screens.game.elements.LimitChip
import com.movtery.zalithlauncher.utils.network.ApiKeyCheck
import com.movtery.zalithlauncher.utils.network.cleanApiKey

@Composable
fun MusicSearchField(
    search: MusicSearchViewModel,
    modifier: Modifier = Modifier,
    @StringRes hint: Int = R.string.video_search_hint
) {
    val focusManager = LocalFocusManager.current
    val submit = {
        focusManager.clearFocus()
        search.search()
    }
    OwnOutlinedTextField(
        modifier = modifier,
        value = search.query,
        onValueChange = { search.query = it },
        singleLine = true,
        placeholder = { MarqueeText(text = stringResource(hint)) },
        trailingIcon = {
            IconButton(onClick = submit) {
                Icon(
                    painter = painterResource(R.drawable.ic_search),
                    contentDescription = stringResource(R.string.music_tab_search)
                )
            }
        },
        keyboardOptions = KeyboardOptions.Default.copy(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { submit() }),
        shape = MaterialTheme.shapes.large
    )
}

/** What the videos are about while nothing is searched for */
@Composable
fun VideoTopicChips(
    search: MusicSearchViewModel,
    modifier: Modifier = Modifier
) {
    val topic = MusicSettings.videoTopic.state
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VideoTopic.entries.forEach {
            LimitChip(
                text = stringResource(it.nameRes),
                selected = it == topic && search.query.isBlank(),
                onClick = {
                    MusicSettings.videoTopic.save(it)
                    search.query = ""
                    search.search()
                },
                sidePadding = 12.dp
            )
        }
    }
}

/** In place of the results: what went wrong and what can be done about it */
@Composable
fun MusicSearchFailure(
    failure: SearchState.Failed,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showDialog by remember { mutableStateOf(false) }
    if (showDialog) YouTubeKeyDialog(onDismissRequest = { showDialog = false }, onSaved = onRetry)
    Column(
        modifier = modifier.padding(all = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(failure.messageRes),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
        Button(onClick = { if (failure.needsKey) showDialog = true else onRetry() }) {
            Text(text = stringResource(if (failure.needsKey) R.string.api_key_enter else R.string.generic_retry))
        }
    }
}

/** Which key is in use, never the whole key */
@Composable
fun youTubeKeySummary(): String {
    val own = cleanApiKey(MusicSettings.youTubeApiKey.state)
    return when {
        own.isNotEmpty() -> stringResource(R.string.api_key_summary_own, own.takeLast(4))
        BuildKeys.YOUTUBE_API.isNotBlank() -> stringResource(R.string.api_key_summary_built_in)
        else -> stringResource(R.string.youtube_key_summary_none)
    }
}

/** The key stays on the device and is only sent to Google */
@Composable
fun YouTubeKeyDialog(
    onDismissRequest: () -> Unit,
    onSaved: () -> Unit = {}
) {
    val context = LocalContext.current
    ApiKeyDialog(
        title = stringResource(R.string.youtube_key_title),
        text = stringResource(R.string.youtube_key_text),
        rejectedText = stringResource(R.string.youtube_key_rejected),
        helpUrl = URL_YOUTUBE_KEY,
        initialKey = MusicSettings.youTubeApiKey.getValue(),
        check = YouTubeApi::check,
        onSave = { key, result ->
            MusicSettings.youTubeApiKey.save(key)
            val message = when (result) {
                null -> R.string.api_key_removed
                ApiKeyCheck.VALID -> R.string.youtube_key_valid
                else -> R.string.youtube_key_unchecked
            }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            onSaved()
        },
        onDismissRequest = onDismissRequest
    )
}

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

package com.movtery.zalithlauncher.ui.screens.content.download.addon.elements

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.BuildKeys
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.download.addon.platform.curseforge.URL_CURSEFORGE_KEY
import com.movtery.zalithlauncher.game.download.addon.platform.curseforge.checkCurseForgeKey
import com.movtery.zalithlauncher.setting.LauncherSettings
import com.movtery.zalithlauncher.ui.AndroidStringText
import com.movtery.zalithlauncher.ui.components.ApiKeyDialog
import com.movtery.zalithlauncher.ui.components.BackgroundCard
import com.movtery.zalithlauncher.utils.network.ApiKeyCheck
import com.movtery.zalithlauncher.utils.network.cleanApiKey

/** Which key is in use, never the whole key */
@Composable
fun curseForgeKeySummary(): String {
    val own = cleanApiKey(LauncherSettings.curseForgeApiKey.state)
    return when {
        own.isNotEmpty() -> stringResource(R.string.api_key_summary_own, own.takeLast(4))
        BuildKeys.CURSEFORGE_API.isNotBlank() -> stringResource(R.string.api_key_summary_built_in)
        else -> stringResource(R.string.curseforge_key_summary_none)
    }
}

/** Shown in place of search results */
@Composable
internal fun CurseForgeKeyNotice(
    message: AndroidStringText,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
    /** Search page of the website, null where it is of no help */
    websiteUrl: String? = null,
    isModpack: Boolean = false
) {
    var showDialog by remember { mutableStateOf(false) }
    if (showDialog) {
        CurseForgeKeyDialog(onDismissRequest = { showDialog = false }, onSaved = onSaved)
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(all = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        BackgroundCard(
            modifier = Modifier.widthIn(max = 440.dp),
            shape = MaterialTheme.shapes.extraLarge
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(all = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                //works for everyone, a key of one's own is the exception
                if (websiteUrl != null) {
                    Text(
                        text = stringResource(R.string.website_text),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    CurseForgeWebsite(url = websiteUrl)
                    HorizontalDivider()
                }
                AndroidStringText(
                    text = message,
                    textAlign = TextAlign.Center,
                    style = if (websiteUrl != null) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium
                )
                if (isModpack) Text(
                    text = stringResource(R.string.website_modpack_text),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (websiteUrl != null) {
                        TextButton(onClick = onSaved) {
                            Text(text = stringResource(R.string.generic_refresh))
                        }
                        TextButton(onClick = { showDialog = true }) {
                            Text(text = stringResource(R.string.api_key_enter))
                        }
                    } else {
                        FilledTonalButton(onClick = onSaved) {
                            Text(text = stringResource(R.string.generic_refresh))
                        }
                        Button(onClick = { showDialog = true }) {
                            Text(text = stringResource(R.string.api_key_enter))
                        }
                    }
                }
            }
        }
    }
}

/** The key stays on the device and is only sent to CurseForge */
@Composable
fun CurseForgeKeyDialog(
    onDismissRequest: () -> Unit,
    onSaved: () -> Unit = {}
) {
    val context = LocalContext.current
    ApiKeyDialog(
        title = stringResource(R.string.curseforge_key_title),
        text = stringResource(R.string.curseforge_key_text),
        rejectedText = stringResource(R.string.curseforge_key_rejected),
        helpUrl = URL_CURSEFORGE_KEY,
        initialKey = LauncherSettings.curseForgeApiKey.getValue(),
        check = { checkCurseForgeKey(it) },
        onSave = { key, result ->
            LauncherSettings.curseForgeApiKey.save(key)
            val message = when (result) {
                null -> R.string.api_key_removed
                ApiKeyCheck.VALID -> R.string.curseforge_key_valid
                else -> R.string.curseforge_key_unchecked
            }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            onSaved()
        },
        onDismissRequest = onDismissRequest
    )
}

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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.download.addon.platform.curseforge.BlockedFile
import com.movtery.zalithlauncher.ui.components.AppAlertDialog

/** Lists files the launcher may not download, with a way to their CurseForge pages */
@Composable
fun BlockedFilesDialog(
    files: List<BlockedFile>,
    onOpen: (BlockedFile) -> Unit,
    onDismiss: () -> Unit
) {
    val downloads = rememberWebsiteDownloads()
    AppAlertDialog(
        //only closes through the button, the list is not shown again
        onDismissRequest = {},
        title = { Text(stringResource(R.string.download_blocked_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.download_blocked_text))
                LazyColumn(modifier = Modifier.heightIn(max = 220.dp)) {
                    items(files) { file ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(modifier = Modifier.weight(1f), text = file.name)
                            TextButton(onClick = { onOpen(file) }) {
                                Text(stringResource(R.string.download_blocked_open))
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = downloads::look) { Text(stringResource(R.string.website_add)) }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.generic_close)) }
        }
    )
}

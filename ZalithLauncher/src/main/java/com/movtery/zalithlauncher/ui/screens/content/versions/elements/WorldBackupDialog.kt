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

package com.movtery.zalithlauncher.ui.screens.content.versions.elements

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.version.saves.WorldBackup
import com.movtery.zalithlauncher.ui.components.AppDialog
import com.movtery.zalithlauncher.ui.components.DialogSurface
import com.movtery.zalithlauncher.ui.components.SimpleAlertDialog
import com.movtery.zalithlauncher.ui.components.lazyScrollWithBar
import com.movtery.zalithlauncher.ui.theme.cardColor
import com.movtery.zalithlauncher.ui.theme.onCardColor
import com.movtery.zalithlauncher.utils.formatDate

/** @param backups null while they are being looked for */
@Composable
fun WorldBackupsDialog(
    backups: List<WorldBackup>?,
    onRestore: (WorldBackup) -> Unit,
    onDelete: (WorldBackup) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var deleting by remember { mutableStateOf<WorldBackup?>(null) }
    AppDialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        DialogSurface(
            modifier = Modifier
                .padding(12.dp)
                .widthIn(max = 520.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = cardColor(false),
            contentColor = onCardColor(),
            shadowElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(text = stringResource(R.string.world_backups), style = MaterialTheme.typography.titleLarge)
                Text(
                    text = stringResource(if (backups?.isEmpty() == true) R.string.world_backups_none else R.string.world_backups_text),
                    style = MaterialTheme.typography.bodyMedium
                )
                val state = rememberLazyListState()
                LazyColumn(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .lazyScrollWithBar(state),
                    state = state,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(backups.orEmpty(), key = { it.file.name }) { backup ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = backup.world, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = formatDate(backup.date, stringResource(R.string.date_format)) + " · " + Formatter.formatShortFileSize(context, backup.size),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            FilledTonalButton(onClick = { onRestore(backup) }) { Text(stringResource(R.string.world_backup_restore)) }
                            IconButton(onClick = { deleting = backup }) {
                                Icon(painter = painterResource(R.drawable.ic_delete_outlined), contentDescription = stringResource(R.string.generic_delete))
                            }
                        }
                    }
                }
                TextButton(modifier = Modifier.align(Alignment.End), onClick = onDismiss) { Text(stringResource(R.string.generic_close)) }
            }
        }
    }
    deleting?.let { backup ->
        SimpleAlertDialog(
            title = stringResource(R.string.generic_warning),
            text = stringResource(R.string.world_backup_delete, backup.world, formatDate(backup.date, stringResource(R.string.date_format))),
            onConfirm = {
                deleting = null
                onDelete(backup)
            },
            onDismiss = { deleting = null }
        )
    }
}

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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.ui.theme.cardColor
import com.movtery.zalithlauncher.ui.theme.onCardColor
import com.movtery.zalithlauncher.utils.network.ApiKeyCheck
import com.movtery.zalithlauncher.utils.network.cleanApiKey
import kotlinx.coroutines.launch

/**
 * Asks for a key to some online service and tries it out before it is saved
 * @param rejectedText shown if the service refuses the key
 * @param check asks the service whether it accepts a key
 * @param onSave called with the key, or with an empty text to remove it. The check is null in that case
 */
@Composable
fun ApiKeyDialog(
    title: String,
    text: String,
    rejectedText: String,
    helpUrl: String,
    initialKey: String,
    check: suspend (key: String) -> ApiKeyCheck,
    onSave: (key: String, result: ApiKeyCheck?) -> Unit,
    onDismissRequest: () -> Unit
) {
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()

    var input by remember { mutableStateOf(initialKey) }
    var visible by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var rejected by remember { mutableStateOf(false) }

    fun save() {
        val key = cleanApiKey(input)
        if (key.isEmpty()) {
            onSave(key, null)
            onDismissRequest()
            return
        }
        checking = true
        scope.launch {
            val result = check(key)
            checking = false
            if (result == ApiKeyCheck.REJECTED) {
                rejected = true
            } else {
                onSave(key, result)
                onDismissRequest()
            }
        }
    }

    AppDialog(
        onDismissRequest = { if (!checking) onDismissRequest() },
        properties = DialogProperties(decorFitsSystemWindows = false)
    ) {
        ImePanContainer(
            modifier = Modifier
                .heightIn(max = rememberDialogMaxHeight())
                .fillMaxHeight(),
            contentAlignment = Alignment.Center
        ) {
            DialogSurface(
                modifier = Modifier
                    .padding(all = 6.dp)
                    .widthIn(max = 520.dp)
                    .heightIn(max = (maxHeight - 12.dp).coerceAtMost(rememberDialogMaxHeight()))
                    .wrapContentHeight(),
                shape = MaterialTheme.shapes.extraLarge,
                color = cardColor(false),
                contentColor = onCardColor(),
                shadowElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier.padding(all = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = text,
                            style = MaterialTheme.typography.bodySmall
                        )
                        OwnOutlinedTextField(
                            modifier = Modifier.fillMaxWidth(),
                            value = input,
                            onValueChange = {
                                input = it
                                rejected = false
                            },
                            enabled = !checking,
                            isError = rejected,
                            label = { Text(text = stringResource(R.string.api_key_label)) },
                            supportingText = if (rejected) {
                                { Text(text = rejectedText) }
                            } else null,
                            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { visible = !visible }) {
                                    Icon(
                                        painter = painterResource(
                                            if (visible) R.drawable.ic_visibility_outlined
                                            else R.drawable.ic_visibility_off_outlined
                                        ),
                                        contentDescription = stringResource(R.string.api_key_label)
                                    )
                                }
                            },
                            keyboardOptions = KeyboardOptions.Default.copy(
                                imeAction = ImeAction.Done,
                                keyboardType = KeyboardType.Password
                            ),
                            singleLine = true,
                            shape = MaterialTheme.shapes.large
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            modifier = Modifier.weight(1f),
                            onClick = { runCatching { uriHandler.openUri(helpUrl) } }
                        ) {
                            MarqueeText(text = stringResource(R.string.api_key_get))
                        }
                        FilledTonalButton(
                            modifier = Modifier.weight(1f),
                            enabled = !checking,
                            onClick = onDismissRequest
                        ) {
                            MarqueeText(text = stringResource(R.string.generic_cancel))
                        }
                        Button(
                            modifier = Modifier.weight(1f),
                            enabled = !checking,
                            onClick = ::save
                        ) {
                            MarqueeText(
                                text = stringResource(
                                    if (checking) R.string.api_key_checking else R.string.generic_save
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

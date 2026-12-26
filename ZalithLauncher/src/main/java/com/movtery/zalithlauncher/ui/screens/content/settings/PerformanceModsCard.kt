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

package com.movtery.zalithlauncher.ui.screens.content.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.modcheck.GameSetup
import com.movtery.zalithlauncher.game.modcheck.ModCheck
import com.movtery.zalithlauncher.game.modcheck.ModFixer
import com.movtery.zalithlauncher.game.version.installed.VersionsManager
import com.movtery.zalithlauncher.ui.components.SimpleAlertDialog
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.CardPosition
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SettingsCard
import com.movtery.zalithlauncher.ui.components.TitleAndSummary
import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "PerformanceModsCard"

private sealed interface AddState {
    data object Idle : AddState
    data object Asking : AddState
    data object Working : AddState
    data class Done(val names: List<String>) : AddState
    data object Failed : AddState
}

/** Adds the mods that draw the same world with less work, to the version that is chosen on the main page */
@Composable
internal fun PerformanceModsCard(modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val version by VersionsManager.currentVersion.collectAsStateWithLifecycle()
    val setup by produceState<GameSetup?>(null, version) {
        value = withContext(Dispatchers.IO) { version?.let(ModCheck::setupOf)?.takeIf { it.accepts.isNotEmpty() } }
    }
    var state by remember(version) { mutableStateOf<AddState>(AddState.Idle) }
    val name = version?.getVersionName().orEmpty()

    if (state == AddState.Asking) SimpleAlertDialog(
        title = stringResource(R.string.performance_mods_title),
        text = stringResource(R.string.performance_mods_ask, name),
        confirmText = stringResource(R.string.performance_mods_add),
        onConfirm = {
            state = AddState.Working
            val target = checkNotNull(version)
            val fixer = ModFixer(checkNotNull(setup), ModCheck.modsDirOf(target))
            scope.launch {
                state = try {
                    AddState.Done(fixer.addPerformanceMods())
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IOException) {
                    Logger.warning(TAG, "Failed to add the mods", e)
                    AddState.Failed
                }
            }
        },
        onDismiss = { state = AddState.Idle }
    )

    SettingsCard(modifier = modifier, position = CardPosition.Single) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(all = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TitleAndSummary(
                modifier = Modifier.weight(1f),
                title = stringResource(R.string.performance_mods_title),
                summary = when (val now = state) {
                    is AddState.Done ->
                        if (now.names.isEmpty()) stringResource(R.string.performance_mods_nothing, name)
                        else stringResource(R.string.performance_mods_done, now.names.joinToString())
                    AddState.Failed -> stringResource(R.string.performance_mods_failed)
                    else ->
                        if (setup == null) stringResource(R.string.performance_mods_no_loader)
                        else stringResource(R.string.performance_mods_summary, name)
                }
            )
            Button(
                enabled = setup != null && state != AddState.Working,
                onClick = { state = AddState.Asking }
            ) {
                if (state == AddState.Working) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text(text = stringResource(R.string.performance_mods_add))
            }
        }
    }
}

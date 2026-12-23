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

package com.movtery.zalithlauncher.ui.screens.prism

import android.os.SystemClock
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.VersionComparator
import com.movtery.zalithlauncher.game.version.installed.VersionsManager
import com.movtery.zalithlauncher.setting.LauncherSettings
import com.movtery.zalithlauncher.ui.base.BaseScreen
import com.movtery.zalithlauncher.ui.components.CheckChip
import com.movtery.zalithlauncher.ui.components.SimpleAlertDialog
import com.movtery.zalithlauncher.ui.components.SimpleEditDialog
import com.movtery.zalithlauncher.launcherName
import com.movtery.zalithlauncher.ui.screens.NormalNavKey
import com.movtery.zalithlauncher.ui.screens.TitledNavKey
import com.movtery.zalithlauncher.ui.screens.content.elements.DisabledAlpha
import com.movtery.zalithlauncher.ui.screens.content.elements.VersionIconImage
import com.movtery.zalithlauncher.ui.screens.content.elements.VersionsOperation
import com.movtery.zalithlauncher.viewmodel.ErrorViewModel
import kotlinx.coroutines.delay

private const val DOUBLE_TAP_MS = 400L

/** Versions of one group; the name is empty for versions without one */
internal data class InstanceGroup(val name: String, val versions: List<Version>)

/** Groups by name, versions without a group come first */
internal fun <T> groupInstances(items: List<T>, groupOf: (T) -> String): List<Pair<String, List<T>>> =
    items.groupBy { groupOf(it).trim() }
        .toList()
        .sortedWith(compareBy({ it.first.isNotEmpty() }, { it.first.lowercase() }))

@Composable
fun PrismHomeScreen(
    mainScreenKey: TitledNavKey?,
    onAddInstance: () -> Unit,
    onLaunch: (Version) -> Unit,
    onEdit: (Version) -> Unit,
    onExport: (Version) -> Unit,
    onOpenFolder: (Version) -> Unit,
    submitError: (ErrorViewModel.ThrowableMessage) -> Unit
) {
    BaseScreen(
        screenKey = NormalNavKey.LauncherMain,
        currentKey = mainScreenKey
    ) { _ ->
        val versions by VersionsManager.versions.collectAsStateWithLifecycle()
        val current by VersionsManager.currentVersion.collectAsStateWithLifecycle()
        val refreshing by VersionsManager.isRefreshing.collectAsStateWithLifecycle()

        PrismHomeContent(
            versions = versions,
            current = current,
            refreshing = refreshing,
            onAddInstance = onAddInstance,
            onLaunch = onLaunch,
            onEdit = onEdit,
            onExport = onExport,
            onOpenFolder = onOpenFolder,
            submitError = submitError
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PrismHomeContent(
    versions: List<Version>,
    current: Version?,
    refreshing: Boolean,
    onAddInstance: () -> Unit,
    onLaunch: (Version) -> Unit,
    onEdit: (Version) -> Unit,
    onExport: (Version) -> Unit,
    onOpenFolder: (Version) -> Unit,
    submitError: (ErrorViewModel.ThrowableMessage) -> Unit
) {
    val context = LocalContext.current
    var operation by remember { mutableStateOf<VersionsOperation>(VersionsOperation.None) }
    VersionsOperation(
        versionsOperation = operation,
        updateVersionsOperation = { operation = it },
        submitError = submitError
    )

    var changingGroup by remember { mutableStateOf<Version?>(null) }
    changingGroup?.let { version ->
        ChangeGroupDialog(
            version = version,
            groups = versions.map { it.groupState }.filter { it.isNotEmpty() }.distinct().sorted(),
            onDismiss = { changingGroup = null }
        )
    }

    var confirmKill by remember { mutableStateOf(false) }
    if (confirmKill) {
        SimpleAlertDialog(
            title = stringResource(R.string.prism_kill),
            text = stringResource(R.string.prism_kill_text),
            onConfirm = {
                confirmKill = false
                killGame(context)
            },
            onDismiss = { confirmKill = false }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                contentAlignment = Alignment.Center
            ) {
                when {
                    refreshing -> LoadingIndicator()
                    versions.isEmpty() -> EmptyList(onAddInstance)
                    else -> InstanceGrid(
                        versions = versions,
                        current = current,
                        onSelect = { version ->
                            if (version != current && !VersionsManager.saveVersion(version)) {
                                //broken versions can only be removed
                                operation = VersionsOperation.InvalidDelete(version)
                            }
                        },
                        onLaunch = onLaunch
                    )
                }
            }
            VerticalDivider()
            Sidebar(
                version = current,
                onLaunch = onLaunch,
                onKill = { confirmKill = true },
                onEdit = onEdit,
                onChangeGroup = { changingGroup = it },
                onOpenFolder = onOpenFolder,
                onExport = onExport,
                onRename = { operation = VersionsOperation.Rename(it) },
                onCopy = { operation = VersionsOperation.Copy(it) },
                onDelete = { operation = VersionsOperation.Delete(it) }
            )
        }
        PrismStatusBar(
            left = current?.takeIf { it.isValid() }?.getVersionInfo()?.getInfoString()
                ?: stringResource(R.string.versions_manage_no_versions),
            //required by the additional terms of the upstream license
            right = stringResource(R.string.unofficial_notice, launcherName())
        )
    }
}

@Composable
private fun EmptyList(onAddInstance: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.versions_manage_no_versions),
            style = MaterialTheme.typography.bodyMedium
        )
        Button(
            onClick = onAddInstance,
            shape = MaterialTheme.shapes.small
        ) {
            Text(stringResource(R.string.prism_add_instance))
        }
    }
}

@Composable
private fun InstanceGrid(
    versions: List<Version>,
    current: Version?,
    onSelect: (Version) -> Unit,
    onLaunch: (Version) -> Unit
) {
    //read the groups here, changing one regroups the grid
    val groups = groupInstances(versions.sortedWith(VersionComparator)) { it.groupState }
        .map { (name, items) -> InstanceGroup(name, items) }
    val collapsed = LauncherSettings.prismCollapsedGroups.state

    LazyVerticalGrid(
        modifier = Modifier.fillMaxSize(),
        columns = GridCells.Adaptive(minSize = 96.dp),
        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        groups.forEach { group ->
            val expanded = group.name !in collapsed
            item(key = "group:${group.name}", span = { GridItemSpan(maxLineSpan) }) {
                GroupHeader(
                    name = group.name.ifEmpty { stringResource(R.string.prism_ungrouped) },
                    expanded = expanded,
                    onToggle = {
                        LauncherSettings.prismCollapsedGroups.save(
                            if (expanded) collapsed + group.name else collapsed - group.name
                        )
                    }
                )
            }
            if (expanded) {
                items(group.versions, key = { it.getVersionPath().absolutePath }) { version ->
                    InstanceItem(
                        version = version,
                        selected = version == current,
                        onSelect = { onSelect(version) },
                        onLaunch = { onLaunch(version) }
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupHeader(
    name: String,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onToggle)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            modifier = Modifier
                .size(18.dp)
                .rotate(if (expanded) 0f else -90f),
            painter = painterResource(R.drawable.ic_keyboard_arrow_down),
            contentDescription = null
        )
        Text(
            modifier = Modifier.alpha(0.75f),
            text = name,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        HorizontalDivider(modifier = Modifier.weight(1f))
    }
}

@Composable
private fun InstanceItem(
    version: Version,
    selected: Boolean,
    onSelect: () -> Unit,
    onLaunch: () -> Unit
) {
    var lastTap by remember { mutableStateOf(0L) }

    Column(
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                //selects at once; waiting to rule out a double tap would feel slow
                val now = SystemClock.uptimeMillis()
                if (selected && now - lastTap < DOUBLE_TAP_MS) onLaunch() else onSelect()
                lastTap = now
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        VersionIconImage(
            modifier = Modifier
                .padding(top = 6.dp)
                .size(46.dp)
                .alpha(if (version.isValid()) 1f else DisabledAlpha),
            version = version
        )
        Text(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.extraSmall)
                .background(
                    if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceContainerLow
                )
                .padding(horizontal = 4.dp, vertical = 3.dp),
            text = version.getVersionName(),
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun Sidebar(
    version: Version?,
    onLaunch: (Version) -> Unit,
    onKill: () -> Unit,
    onEdit: (Version) -> Unit,
    onChangeGroup: (Version) -> Unit,
    onOpenFolder: (Version) -> Unit,
    onExport: (Version) -> Unit,
    onRename: (Version) -> Unit,
    onCopy: (Version) -> Unit,
    onDelete: (Version) -> Unit
) {
    val context = LocalContext.current
    val running by produceState(false) {
        while (true) {
            value = isGameRunning(context)
            delay(3000)
        }
    }

    Column(
        modifier = Modifier
            .width(156.dp)
            .fillMaxHeight()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VersionIconImage(
            modifier = Modifier.size(56.dp),
            version = version
        )
        Text(
            modifier = Modifier.padding(vertical = 6.dp),
            text = version?.getVersionName() ?: stringResource(R.string.prism_no_instance),
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        @Composable
        fun action(@DrawableRes icon: Int, label: String, enabled: Boolean = version != null, onClick: (Version) -> Unit) =
            SidebarItem(icon, label, enabled) { version?.let(onClick) }

        HorizontalDivider(modifier = Modifier.padding(vertical = 3.dp))
        action(R.drawable.ic_play_arrow_filled, stringResource(R.string.prism_launch), onClick = onLaunch)
        SidebarItem(R.drawable.ic_close, stringResource(R.string.prism_kill), enabled = running, onClick = onKill)
        HorizontalDivider(modifier = Modifier.padding(vertical = 3.dp))
        action(R.drawable.ic_edit_outlined, stringResource(R.string.generic_edit), onClick = onEdit)
        action(R.drawable.ic_style_outlined, stringResource(R.string.prism_change_group), onClick = onChangeGroup)
        action(R.drawable.ic_folder_outlined, stringResource(R.string.prism_folder), onClick = onOpenFolder)
        action(R.drawable.ic_file_export_outlined, stringResource(R.string.prism_export), onClick = onExport)
        action(R.drawable.ic_text_format, stringResource(R.string.generic_rename), onClick = onRename)
        action(R.drawable.ic_copy_all_outlined, stringResource(R.string.generic_copy), onClick = onCopy)
        action(R.drawable.ic_delete_outlined, stringResource(R.string.generic_delete), onClick = onDelete)
    }
}

@Composable
private fun SidebarItem(
    @DrawableRes icon: Int,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else DisabledAlpha)
            .heightIn(min = 34.dp)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            modifier = Modifier.size(18.dp),
            painter = painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ChangeGroupDialog(
    version: Version,
    groups: List<String>,
    onDismiss: () -> Unit
) {
    var name by remember(version) { mutableStateOf(version.groupState) }

    SimpleEditDialog(
        title = stringResource(R.string.prism_change_group),
        value = name,
        onValueChange = { name = it.take(40) },
        label = { Text(stringResource(R.string.prism_group_name)) },
        singleLine = true,
        extraContent = {
            if (groups.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    groups.forEach { group ->
                        CheckChip(
                            selected = group == name,
                            onClick = { name = group },
                            label = { Text(group) }
                        )
                    }
                }
            }
        },
        onDismissRequest = onDismiss,
        onConfirm = {
            version.setGroupAndSave(name.trim())
            onDismiss()
        }
    )
}

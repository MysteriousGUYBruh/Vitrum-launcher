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

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.game.account.AccountsManager
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.VersionsManager
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.path.URL_SOURCE
import com.movtery.zalithlauncher.ui.AndroidStringText
import com.movtery.zalithlauncher.ui.components.DropdownMenu
import com.movtery.zalithlauncher.ui.screens.content.elements.PlayerFace
import java.io.File

internal val PrismToolbarHeight = 44.dp

/** What the toolbar can do, filled in by the main screen */
class PrismToolbarActions(
    val back: () -> Unit,
    val home: () -> Unit,
    val addInstance: () -> Unit,
    val settings: () -> Unit,
    val music: () -> Unit,
    val multiplayer: () -> Unit,
    val about: () -> Unit,
    val accounts: () -> Unit,
    val openFolder: (File) -> Unit,
    val openLink: (String) -> Unit,
    val showTasks: () -> Unit
)

/**
 * @param title page name, null on the home screen
 * @param showTasks whether downloads are running while their list is hidden
 */
@Composable
fun PrismToolbar(
    title: AndroidStringText?,
    showTasks: Boolean,
    actions: PrismToolbarActions,
    modifier: Modifier = Modifier
) {
    val home = title == null
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(PrismToolbarHeight)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (home) {
                    ToolButton(R.drawable.ic_add_box_outlined, stringResource(R.string.prism_add_instance), actions.addInstance)
                    ToolDivider()
                    FoldersMenu(actions)
                    ToolButton(R.drawable.ic_settings_filled, stringResource(R.string.generic_setting), actions.settings)
                    ToolButton(R.drawable.ic_music_note, stringResource(R.string.settings_tab_music), actions.music)
                    ToolButton(R.drawable.ic_group_filled, stringResource(R.string.terracotta), actions.multiplayer)
                    HelpMenu(actions)
                } else {
                    ToolButton(R.drawable.ic_arrow_back, stringResource(R.string.generic_back), actions.back, showLabel = false)
                    ToolButton(R.drawable.ic_home_filled, stringResource(R.string.generic_main_menu), actions.home, showLabel = false)
                    ToolDivider()
                    AndroidStringText(
                        modifier = Modifier.padding(start = 6.dp),
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        softWrap = false,
                        maxLines = 1
                    )
                }
            }

            if (showTasks) {
                Row(
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.small)
                        .clickable(onClick = actions.showTasks)
                        .padding(all = 8.dp)
                        .width(110.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LinearProgressIndicator(modifier = Modifier.weight(1f))
                    Icon(
                        modifier = Modifier.size(20.dp),
                        painter = painterResource(R.drawable.ic_assignment_filled),
                        contentDescription = stringResource(R.string.main_task_menu)
                    )
                }
            }
            if (!home) {
                ToolButton(R.drawable.ic_download_2_filled, stringResource(R.string.generic_download), actions.addInstance, showLabel = false)
                ToolButton(R.drawable.ic_settings_filled, stringResource(R.string.generic_setting), actions.settings, showLabel = false)
            }
            AccountsMenu(actions)
        }
        HorizontalDivider()
    }
}

@Composable
private fun ToolDivider() {
    VerticalDivider(
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .height(26.dp)
    )
}

@Composable
private fun ToolButton(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    showLabel: Boolean = true,
    menu: Boolean = false
) {
    ToolButtonLayout(onClick = onClick, menu = menu) {
        Icon(
            modifier = Modifier.size(20.dp),
            painter = painterResource(icon),
            contentDescription = if (showLabel) null else label,
            tint = MaterialTheme.colorScheme.primary
        )
        if (showLabel) ToolLabel(label)
    }
}

@Composable
private fun ToolLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
        softWrap = false,
        maxLines = 1
    )
}

@Composable
private fun ToolButtonLayout(
    onClick: () -> Unit,
    menu: Boolean,
    content: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .height(36.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        content()
        if (menu) {
            Icon(
                modifier = Modifier.size(16.dp),
                painter = painterResource(R.drawable.ic_keyboard_arrow_down),
                contentDescription = null
            )
        }
    }
}

@Composable
internal fun PrismMenuItem(
    @DrawableRes icon: Int,
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    DropdownMenuItem(
        text = { Text(text = text, style = MaterialTheme.typography.bodyMedium) },
        leadingIcon = {
            Icon(
                modifier = Modifier.size(18.dp),
                painter = painterResource(icon),
                contentDescription = null
            )
        },
        onClick = onClick,
        enabled = enabled
    )
}

@Composable
private fun FoldersMenu(actions: PrismToolbarActions) {
    var expanded by remember { mutableStateOf(false) }
    val version by VersionsManager.currentVersion.collectAsStateWithLifecycle()

    Box {
        ToolButton(R.drawable.ic_folder_outlined, stringResource(R.string.prism_folders), { expanded = true }, menu = true)
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            fun open(folder: File) {
                expanded = false
                actions.openFolder(folder)
            }

            val current: Version? = version
            PrismMenuItem(
                icon = R.drawable.ic_box,
                text = stringResource(R.string.prism_folder_instance),
                enabled = current != null,
                onClick = { current?.let { open(it.getGameDir()) } }
            )
            PrismMenuItem(
                icon = R.drawable.ic_extension_outlined,
                text = stringResource(R.string.prism_folder_mods),
                enabled = current != null,
                onClick = { current?.let { open(File(it.getGameDir(), "mods").apply { mkdirs() }) } }
            )
            HorizontalDivider()
            PrismMenuItem(
                icon = R.drawable.ic_folder_filled,
                text = stringResource(R.string.prism_folder_launcher),
                onClick = { open(PathManager.DIR_FILES_EXTERNAL) }
            )
        }
    }
}

@Composable
private fun HelpMenu(actions: PrismToolbarActions) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        ToolButton(R.drawable.ic_help_outlined, stringResource(R.string.prism_help), { expanded = true }, menu = true)
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            PrismMenuItem(R.drawable.ic_github, stringResource(R.string.about_source_code), {
                expanded = false
                actions.openLink(URL_SOURCE)
            })
            PrismMenuItem(R.drawable.ic_chat_info, stringResource(R.string.prism_report_problem), {
                expanded = false
                actions.openLink("$URL_SOURCE/issues")
            })
            HorizontalDivider()
            PrismMenuItem(R.drawable.ic_info_outlined, stringResource(R.string.settings_tab_info_about), {
                expanded = false
                actions.about()
            })
        }
    }
}

@Composable
private fun AccountsMenu(actions: PrismToolbarActions) {
    var expanded by remember { mutableStateOf(false) }
    val accounts by AccountsManager.accountsFlow.collectAsStateWithLifecycle()
    val current by AccountsManager.currentAccountFlow.collectAsStateWithLifecycle()

    Box {
        ToolButtonLayout(
            onClick = { if (accounts.isEmpty()) actions.accounts() else expanded = true },
            menu = accounts.isNotEmpty()
        ) {
            AccountIcon(current)
            ToolLabel(current?.username ?: stringResource(R.string.account_add_new_account))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            accounts.forEach { account ->
                val selected = account.uniqueUUID == current?.uniqueUUID
                DropdownMenuItem(
                    text = {
                        Text(
                            text = account.username,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (selected) FontWeight.Bold else null
                        )
                    },
                    leadingIcon = { AccountIcon(account) },
                    trailingIcon = {
                        if (selected) {
                            Icon(
                                modifier = Modifier.size(18.dp),
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = null
                            )
                        }
                    },
                    onClick = {
                        expanded = false
                        AccountsManager.setCurrentAccount(account)
                    }
                )
            }
            HorizontalDivider()
            PrismMenuItem(R.drawable.ic_person_outlined, stringResource(R.string.prism_manage_accounts), {
                expanded = false
                actions.accounts()
            })
        }
    }
}

@Composable
private fun AccountIcon(account: Account?) {
    if (account != null) {
        PlayerFace(account = account, avatarSize = 20.dp)
    } else {
        Icon(
            modifier = Modifier.size(20.dp),
            painter = painterResource(R.drawable.ic_person_outlined),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )
    }
}

/** Bottom line of the home screen */
@Composable
internal fun PrismStatusBar(
    left: String,
    right: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        HorizontalDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                modifier = Modifier.weight(1f),
                text = left,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = right,
                style = MaterialTheme.typography.labelSmall,
                softWrap = false,
                maxLines = 1
            )
        }
    }
}

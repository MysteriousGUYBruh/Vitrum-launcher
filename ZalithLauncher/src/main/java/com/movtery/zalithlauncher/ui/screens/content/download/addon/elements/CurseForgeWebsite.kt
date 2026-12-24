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

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.addons.modloader.ModLoader
import com.movtery.zalithlauncher.game.download.website.WebsiteDownload
import com.movtery.zalithlauncher.game.download.website.WebsiteDownloads
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.VersionsManager
import com.movtery.zalithlauncher.ui.components.AppDialog
import com.movtery.zalithlauncher.ui.components.DialogSurface
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.ui.components.SimpleAlertDialog
import com.movtery.zalithlauncher.ui.components.fadeEdge
import com.movtery.zalithlauncher.ui.components.rememberDialogMaxHeight
import com.movtery.zalithlauncher.ui.theme.cardColor
import com.movtery.zalithlauncher.ui.theme.onCardColor
import com.movtery.zalithlauncher.utils.getPermissionSettingsAndroid11AndAbove
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val TAG = "WebsiteDownloads"

/** How far back “Add downloads” looks when the website was not opened from here */
private const val RECENT_MS = 24 * 60 * 60 * 1000L

/**
 * Opens a page in a browser tab on top of the launcher. It is the user's own browser with its sign-in,
 * downloads and ads, going back leads to the launcher again. Browsers without tabs open it as usual.
 */
internal fun Activity.openWebsiteTab(url: String, toolbarColor: Int) {
    val intent = Intent(Intent.ACTION_VIEW, url.toUri())
        .putExtras(Bundle().apply { putBinder("android.support.customtabs.extra.SESSION", null) })
        .putExtra("android.support.customtabs.extra.TOOLBAR_COLOR", toolbarColor)
        .putExtra("android.support.customtabs.extra.TITLE_VISIBILITY", 1)
    runCatching { startActivity(intent) }
        .onFailure { Logger.warning(TAG, "Failed to open $url", it) }
}

/** The system's file picker, beginning in the downloads folder */
private object PickDownloads : ActivityResultContracts.OpenMultipleDocuments() {
    override fun createIntent(context: Context, input: Array<String>): Intent = super.createIntent(context, input).apply {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) putExtra(
            DocumentsContract.EXTRA_INITIAL_URI,
            DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download")
        )
    }
}

@Stable
internal class WebsiteDownloadsState(
    private val context: Context,
    private val scope: CoroutineScope,
    private val openedAt: () -> Long,
    private val setOpenedAt: (Long) -> Unit,
    private val pick: () -> Unit
) {
    /** Shown in the dialog, null while it is closed */
    var files by mutableStateOf<List<WebsiteDownload>?>(null)
    var canLook by mutableStateOf(WebsiteDownloads.canLook(context))
        private set

    /** The user has been to the website, so there may be something to add */
    val isWaiting: Boolean get() = openedAt() > 0L

    fun open(activity: Activity, url: String, toolbarColor: Int) {
        setOpenedAt(System.currentTimeMillis())
        activity.openWebsiteTab(url, toolbarColor)
    }

    /** Back from the browser or the settings */
    fun onReturn() {
        canLook = WebsiteDownloads.canLook(context)
        if (openedAt() > 0L && canLook && files == null) scope.launch {
            files = WebsiteDownloads.find(openedAt()).ifEmpty { null }
        }
    }

    /** The user asks for it, so there is always something to see */
    fun look() {
        if (!canLook) return pick()
        scope.launch {
            val recent = WebsiteDownloads.find(System.currentTimeMillis() - RECENT_MS)
            if (recent.isEmpty()) pick() else files = recent
        }
    }

    fun onPicked(uris: List<Uri>) {
        if (uris.isNotEmpty()) scope.launch { files = WebsiteDownloads.open(context, uris).ifEmpty { null } }
    }

    fun close() {
        files = null
        //what was offered once is not offered again on the next return
        if (openedAt() > 0L) setOpenedAt(System.currentTimeMillis())
    }

    fun add(chosen: List<WebsiteDownload>, version: Version) {
        close()
        scope.launch {
            val failed = WebsiteDownloads.add(chosen, version.getGameDir())
            val message = if (failed.isEmpty()) {
                context.getString(R.string.website_added, chosen.size, version.getVersionName())
            } else {
                context.getString(R.string.website_add_failed, failed.joinToString { it.name })
            }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    fun pickFiles() = pick()
}

@Composable
internal fun rememberWebsiteDownloads(): WebsiteDownloadsState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var openedAt by rememberSaveable { mutableLongStateOf(0L) }
    val holder = remember { arrayOfNulls<WebsiteDownloadsState>(1) }
    val picker = rememberLauncherForActivityResult(PickDownloads) { holder[0]?.onPicked(it) }
    val state = remember {
        WebsiteDownloadsState(
            context = context.applicationContext,
            scope = scope,
            openedAt = { openedAt },
            setOpenedAt = { openedAt = it },
            pick = { runCatching { picker.launch(arrayOf("*/*")) } }
        ).also { holder[0] = it }
    }
    LifecycleResumeEffect(state) {
        state.onReturn()
        onPauseOrDispose {}
    }
    state.files?.let { files ->
        AddDownloadsDialog(
            files = files,
            onPick = state::pickFiles,
            onAdd = state::add,
            onDismiss = state::close
        )
    }
    return state
}

/** The way around a missing key: the website itself, and whatever was downloaded there */
@Composable
internal fun CurseForgeWebsite(
    url: String,
    modifier: Modifier = Modifier
) {
    val state = rememberWebsiteDownloads()
    val activity = LocalActivity.current
    val toolbarColor = MaterialTheme.colorScheme.surface.toArgb()
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = state::look) {
                Text(text = stringResource(R.string.website_add))
            }
            Button(onClick = { activity?.let { state.open(it, url, toolbarColor) } }) {
                Text(text = stringResource(R.string.website_open))
            }
        }
        if (!state.canLook && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            TextButton(
                onClick = {
                    activity?.let { runCatching { it.startActivity(getPermissionSettingsAndroid11AndAbove(it)) } }
                }
            ) {
                Text(text = stringResource(R.string.website_find))
            }
        }
    }
}

/** Which downloads to add, and to which instance */
@Composable
internal fun AddDownloadsDialog(
    files: List<WebsiteDownload>,
    onPick: () -> Unit,
    onAdd: (List<WebsiteDownload>, Version) -> Unit,
    onDismiss: () -> Unit
) {
    val versions by rememberValidVersions()
    val current by VersionsManager.currentVersion.collectAsStateWithLifecycle()
    if (versions.isEmpty()) {
        SimpleAlertDialog(
            title = stringResource(R.string.generic_warning),
            text = stringResource(R.string.website_no_instance),
            confirmText = stringResource(R.string.generic_got_it),
            onDismiss = onDismiss
        )
        return
    }

    var version by remember { mutableStateOf(current?.takeIf { it in versions } ?: versions.first()) }
    val loaders = remember(version) { version.getVersionInfo()?.loaderInfos.orEmpty().map { it.loader } }
    //what the user did not decide follows from the instance
    var decided by remember(files) { mutableStateOf(emptyMap<WebsiteDownload, Boolean>()) }
    val chosen = files.filter { it.kind.canBeAdded && (decided[it] ?: it.fits(loaders)) }

    AppDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth(0.8f)
                .heightIn(max = rememberDialogMaxHeight())
                .fillMaxHeight(),
            contentAlignment = Alignment.Center
        ) {
            DialogSurface(
                modifier = Modifier
                    .padding(all = 6.dp)
                    .heightIn(max = (maxHeight - 12.dp).coerceAtMost(rememberDialogMaxHeight()))
                    .wrapContentHeight(),
                shape = MaterialTheme.shapes.extraLarge,
                color = cardColor(false),
                contentColor = onCardColor(),
                shadowElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier.padding(all = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                        text = stringResource(R.string.website_add_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.website_add_files),
                                style = MaterialTheme.typography.labelLarge
                            )
                            val list = rememberLazyListState()
                            LazyColumn(
                                modifier = Modifier.fadeEdge(state = list),
                                state = list,
                                contentPadding = PaddingValues(vertical = 4.dp)
                            ) {
                                items(files) { file ->
                                    DownloadItem(
                                        file = file,
                                        loaders = loaders,
                                        checked = file in chosen,
                                        onChange = { decided = decided + (file to it) }
                                    )
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.website_add_instance),
                                style = MaterialTheme.typography.labelLarge
                            )
                            val list = rememberLazyListState()
                            LaunchedEffect(Unit) { list.scrollToItem(versions.indexOf(version).coerceAtLeast(0)) }
                            LazyColumn(
                                modifier = Modifier.fadeEdge(state = list),
                                state = list,
                                contentPadding = PaddingValues(vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(versions) { item ->
                                    SelectVersionListItem(
                                        modifier = Modifier.fillMaxWidth(),
                                        version = item,
                                        checked = item == version,
                                        onChose = { version = item },
                                        onCancel = {}
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FilledTonalButton(modifier = Modifier.weight(1f), onClick = onDismiss) {
                            MarqueeText(text = stringResource(R.string.generic_cancel))
                        }
                        FilledTonalButton(modifier = Modifier.weight(1f), onClick = onPick) {
                            MarqueeText(text = stringResource(R.string.website_add_pick))
                        }
                        Button(
                            modifier = Modifier.weight(1f),
                            enabled = chosen.isNotEmpty(),
                            onClick = { onAdd(chosen, version) }
                        ) {
                            MarqueeText(text = stringResource(R.string.website_add_confirm))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadItem(
    file: WebsiteDownload,
    loaders: List<ModLoader>,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    val enabled = file.kind.canBeAdded
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(enabled = enabled) { onChange(!checked) }
            .alpha(if (enabled) 1f else 0.6f)
            .padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, enabled = enabled, onCheckedChange = onChange)
        Column(modifier = Modifier.weight(1f)) {
            MarqueeText(text = file.name, style = MaterialTheme.typography.labelLarge)
            val fits = file.fits(loaders)
            Text(
                text = when {
                    fits -> stringResource(file.kind.nameRes)
                    loaders.none { it.isLoader || it == ModLoader.OPTIFINE } -> stringResource(R.string.website_no_loader)
                    else -> stringResource(R.string.website_wrong_loader, file.loaders.joinToString(" / ") { it.displayName })
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (fits) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
            )
        }
    }
}

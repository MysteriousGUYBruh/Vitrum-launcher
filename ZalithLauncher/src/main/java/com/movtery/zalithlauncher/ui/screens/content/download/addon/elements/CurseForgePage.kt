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

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.addons.modloader.ModLoader
import com.movtery.zalithlauncher.game.download.addon.platform.PlatformSearchFilter
import com.movtery.zalithlauncher.game.download.addon.platform.curseforge.models.CurseForgeModLoader
import com.movtery.zalithlauncher.game.download.website.WebsiteStep
import com.movtery.zalithlauncher.game.download.website.curseForgeFilesUrl
import com.movtery.zalithlauncher.game.download.website.websiteStep
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.VersionsManager
import com.movtery.zalithlauncher.music.chooseWebDataDirectory
import com.movtery.zalithlauncher.ui.components.BackgroundCard
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.utils.getPermissionSettingsAndroid11AndAbove
import com.movtery.zalithlauncher.utils.logging.Logger

private const val TAG = "CurseForgePage"

/** The page starts a download by itself after a countdown, even when the browser has long taken over */
private const val SAME_DOWNLOAD_MS = 8_000L

/** The website's own background, so that nothing flashes white while it loads */
private const val PAGE_COLOR = 0xFF0D0D0D.toInt()

/** @param number tells apart two searches for the same thing */
data class WebsiteRequest(val url: String, val number: Int)

@Stable
internal class CurseForgePageState(start: String) {
    var url by mutableStateOf(start)
        private set
    var title by mutableStateOf("")
        private set
    var canGoBack by mutableStateOf(false)
        private set
    var canGoForward by mutableStateOf(false)
        private set

    /** 0..1 while loading, else null */
    var progress by mutableStateOf<Float?>(null)
        private set

    /** The website answered with an error, though the page may still show something useful */
    var hasTrouble by mutableStateOf(false)
        private set
    var isOffline by mutableStateOf(false)
        private set

    /** Changes when the system has stopped the page and it needs a new view */
    var generation by mutableIntStateOf(0)
        private set

    private var view: WebView? = null
    private var handedOverAt = 0L

    /** Set by the page around it */
    var onDownload: (url: String) -> Unit = {}
    var onOutside: (url: String) -> Unit = {}
    var onOtherApp: () -> Unit = {}

    fun load(address: String) {
        url = address
        isOffline = false
        view?.loadUrl(address)
    }

    fun reload() = if (isOffline) load(url) else view?.reload() ?: Unit
    fun back() = view?.goBack() ?: Unit
    fun forward() = view?.goForward() ?: Unit

    /** Advertisements and countdowns have to rest while the page cannot be seen */
    fun setActive(active: Boolean) {
        if (active) view?.onResume() else view?.onPause()
    }

    private fun update(from: WebView) {
        canGoBack = from.canGoBack()
        canGoForward = from.canGoForward()
    }

    private fun download(from: WebView, address: String) {
        val now = SystemClock.elapsedRealtime()
        val again = handedOverAt != 0L && now - handedOverAt < SAME_DOWNLOAD_MS
        handedOverAt = now
        from.stopLoading()
        if (!again) onDownload(address)
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun createView(context: Context): View = runCatching {
        chooseWebDataDirectory()
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundColor(PAGE_COLOR)
            //the game needs the memory more
            setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, true)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            webViewClient = Client()
            webChromeClient = Chrome()
            //never taken by the launcher itself, see WebsiteStep.DOWNLOAD
            setDownloadListener { _, _, _, _, _ -> download(this, this@CurseForgePageState.url) }
            view = this
            loadUrl(this@CurseForgePageState.url)
        }
    }.onFailure {
        Logger.warning(TAG, "Failed to open the page", it)
        hasTrouble = true
    }.getOrElse { View(context) }

    fun releaseView(released: View) {
        if (released !is WebView) return
        if (view === released) view = null
        released.stopLoading()
        released.destroy()
    }

    private inner class Chrome : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            progress = (newProgress / 100f).takeIf { newProgress < 100 }
        }

        override fun onReceivedTitle(view: WebView, title: String?) {
            this@CurseForgePageState.title = title.orEmpty().removeSuffix(" - CurseForge")
        }
    }

    private inner class Client : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val address = request.url.toString()
            val step = websiteStep(address)
            //frames inside the page may show what they like, but a file is a file
            if (!request.isForMainFrame && step != WebsiteStep.DOWNLOAD) return false
            when (step) {
                WebsiteStep.STAY -> return false
                WebsiteStep.DOWNLOAD -> download(view, address)
                WebsiteStep.OTHER_APP -> onOtherApp()
                //advertisements must not take over the phone without being touched
                WebsiteStep.OUTSIDE -> if (request.hasGesture() && request.url.scheme in setOf("https", "http")) onOutside(address)
            }
            return true
        }

        /** Also called when the website changes the page without loading a new one, which it mostly does */
        override fun doUpdateVisitedHistory(view: WebView, address: String?, isReload: Boolean) {
            update(view)
            if (address == null) return
            if (websiteStep(address) == WebsiteStep.DOWNLOAD) {
                download(view, address)
                //back to the list of files, where the next one can be chosen
                if (view.canGoBack()) view.goBack()
            } else url = address
        }

        override fun onPageStarted(view: WebView, address: String?, favicon: Bitmap?) {
            hasTrouble = false
            isOffline = false
            update(view)
        }

        override fun onPageFinished(view: WebView, address: String?) = update(view)

        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
            if (request.isForMainFrame) hasTrouble = true
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame) isOffline = true
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            Logger.warning(TAG, "The page was stopped, crashed: ${detail.didCrash()}")
            if (this@CurseForgePageState.view === view) {
                this@CurseForgePageState.view = null
                generation++
            }
            //otherwise the system ends the whole launcher
            return true
        }
    }
}

/** Game version and loader to look for: from the filters, else those of the current instance */
private fun wantedVersion(filter: PlatformSearchFilter, instance: Version?): Pair<String, CurseForgeModLoader?> {
    val chosen = filter.modloader as? CurseForgeModLoader
    if (filter.gameVersion.isNotBlank()) return filter.gameVersion.trim() to chosen
    val info = instance?.getVersionInfo() ?: return "" to chosen
    val installed = info.loaderInfos.firstNotNullOfOrNull {
        when (it.loader) {
            ModLoader.FORGE -> CurseForgeModLoader.FORGE
            ModLoader.NEOFORGE -> CurseForgeModLoader.NEOFORGE
            ModLoader.FABRIC, ModLoader.LEGACY_FABRIC, ModLoader.BABRIC -> CurseForgeModLoader.FABRIC
            ModLoader.QUILT -> CurseForgeModLoader.QUILT
            else -> null
        }
    }
    return info.minecraftVersion to (chosen ?: installed)
}

/**
 * The CurseForge website in place of the launcher's own list, as long as there is no key. The filters beside
 * it search the website, and what the user downloads there is added to an instance.
 */
@Composable
internal fun CurseForgePage(
    request: WebsiteRequest,
    filter: PlatformSearchFilter,
    isVisible: Boolean,
    onKeySaved: () -> Unit,
    /** The page has the whole width, without the filters */
    expanded: Boolean,
    onExpand: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var shown by remember { mutableStateOf(request) }
    val state = remember { CurseForgePageState(request.url) }
    val downloads = rememberWebsiteDownloads()
    val activity = LocalActivity.current
    val toolbarColor = MaterialTheme.colorScheme.surface.toArgb()
    val instance by VersionsManager.currentVersion.collectAsStateWithLifecycle()
    val (gameVersion, loader) = wantedVersion(filter, instance)

    fun toast(activity: Activity, @StringRes text: Int) = Toast.makeText(activity, text, Toast.LENGTH_LONG).show()
    state.onDownload = { url ->
        activity?.let {
            toast(it, R.string.website_download_hint)
            downloads.open(it, url, toolbarColor)
        }
    }
    state.onOutside = { url -> activity?.openWebsiteTab(url, toolbarColor) }
    state.onOtherApp = { activity?.let { toast(it, R.string.website_other_app) } }

    LaunchedEffect(request) {
        if (request == shown) return@LaunchedEffect
        shown = request
        state.load(request.url)
    }
    LifecycleResumeEffect(state) {
        state.setActive(true)
        onPauseOrDispose { state.setActive(false) }
    }
    BackHandler(enabled = isVisible && state.canGoBack) { state.back() }

    CurseForgePageLayout(
        modifier = modifier,
        state = state,
        filesUrl = curseForgeFilesUrl(state.url, gameVersion, loader),
        gameVersion = gameVersion,
        hasDownloads = downloads.isWaiting,
        onAllowFinding = if (downloads.isWaiting && !downloads.canLook && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            { activity?.let { runCatching { it.startActivity(getPermissionSettingsAndroid11AndAbove(it)) } } }
        } else null,
        onAddDownloads = downloads::look,
        onOpenBrowser = { activity?.let { downloads.open(it, state.url, toolbarColor) } },
        onKeySaved = onKeySaved,
        expanded = expanded,
        onExpand = onExpand
    ) {
        key(state.generation) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = state::createView,
                onRelease = state::releaseView
            )
        }
    }
}

@Composable
internal fun CurseForgePageLayout(
    state: CurseForgePageState,
    filesUrl: String?,
    gameVersion: String,
    hasDownloads: Boolean,
    onAddDownloads: () -> Unit,
    onOpenBrowser: () -> Unit,
    onKeySaved: () -> Unit,
    modifier: Modifier = Modifier,
    /** Offers to let the launcher look into the downloads folder, null if it may already */
    onAllowFinding: (() -> Unit)? = null,
    expanded: Boolean = false,
    onExpand: (Boolean) -> Unit = {},
    page: @Composable () -> Unit
) {
    var showKeyDialog by remember { mutableStateOf(false) }
    if (showKeyDialog) CurseForgeKeyDialog(onDismissRequest = { showKeyDialog = false }, onSaved = onKeySaved)

    Column(
        modifier = modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        BackgroundCard(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PageButton(R.drawable.ic_keyboard_arrow_left, R.string.website_back, state.canGoBack, state::back)
                PageButton(R.drawable.ic_keyboard_arrow_right, R.string.website_forward, state.canGoForward, state::forward)
                PageButton(R.drawable.ic_refresh, R.string.generic_refresh, onClick = state::reload)
                MarqueeText(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp),
                    text = state.title.ifEmpty { "CurseForge" },
                    style = MaterialTheme.typography.labelLarge
                )
                filesUrl?.let { url ->
                    Button(onClick = { state.load(url) }) {
                        Text(text = stringResource(R.string.website_files, gameVersion), maxLines = 1)
                    }
                }
                //stands out once there should be something to add
                if (hasDownloads && filesUrl == null) {
                    Button(onClick = onAddDownloads) {
                        Text(text = stringResource(R.string.website_add), maxLines = 1)
                    }
                } else PageButton(R.drawable.ic_download_2_filled, R.string.website_add, onClick = onAddDownloads)
                PageButton(R.drawable.ic_public, R.string.website_browser, onClick = onOpenBrowser)
                PageButton(
                    icon = if (expanded) R.drawable.ic_page_shrink else R.drawable.ic_page_expand,
                    text = if (expanded) R.string.website_shrink else R.string.website_expand,
                    onClick = { onExpand(!expanded) }
                )
                //there is no room for it beside the other two
                if (expanded || filesUrl == null && !hasDownloads) TextButton(onClick = { showKeyDialog = true }) {
                    Text(text = stringResource(R.string.api_key_enter), maxLines = 1)
                }
            }
        }
        if (state.hasTrouble) PageNote(R.string.website_trouble, R.string.website_browser, onOpenBrowser)
        else onAllowFinding?.let { PageNote(R.string.website_find_text, R.string.generic_authorization, it) }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(MaterialTheme.shapes.extraLarge),
            contentAlignment = Alignment.Center
        ) {
            if (state.isOffline) {
                BackgroundCard(shape = MaterialTheme.shapes.extraLarge) {
                    Column(
                        modifier = Modifier.padding(all = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.website_no_connection),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                        Button(onClick = state::reload) { Text(text = stringResource(R.string.generic_retry)) }
                    }
                }
            } else page()
            state.progress?.let { progress ->
                LinearProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(3.dp),
                    progress = { progress }
                )
            }
        }
    }
}

@Composable
private fun PageNote(
    @StringRes text: Int,
    @StringRes button: Int,
    onClick: () -> Unit
) {
    BackgroundCard(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                modifier = Modifier.weight(1f),
                text = stringResource(text),
                style = MaterialTheme.typography.bodySmall
            )
            FilledTonalButton(onClick = onClick) { Text(text = stringResource(button)) }
        }
    }
}

@Composable
private fun PageButton(
    @DrawableRes icon: Int,
    @StringRes text: Int,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    IconButton(modifier = Modifier.size(38.dp), enabled = enabled, onClick = onClick) {
        Icon(
            modifier = Modifier.size(22.dp),
            painter = painterResource(icon),
            contentDescription = stringResource(text)
        )
    }
}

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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.music.MusicLibrary
import com.movtery.zalithlauncher.music.MusicPlayer
import com.movtery.zalithlauncher.music.MusicSearchViewModel
import com.movtery.zalithlauncher.music.MusicState
import com.movtery.zalithlauncher.music.SearchState
import com.movtery.zalithlauncher.music.Track
import com.movtery.zalithlauncher.music.YouTubePlayer
import com.movtery.zalithlauncher.music.formatTrackTime
import com.movtery.zalithlauncher.music.youTubeId
import com.movtery.zalithlauncher.ui.base.BaseScreen
import com.movtery.zalithlauncher.ui.components.AnimatedDirection
import com.movtery.zalithlauncher.ui.components.BackgroundCard
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.ui.components.MusicSearchFailure
import com.movtery.zalithlauncher.ui.components.MusicSearchField
import com.movtery.zalithlauncher.ui.components.PauseYouTubeWhenLeaving
import com.movtery.zalithlauncher.ui.components.YouTubeKeyDialog
import com.movtery.zalithlauncher.ui.components.YouTubePlayerMinSize
import com.movtery.zalithlauncher.ui.components.YouTubePlayerView
import com.movtery.zalithlauncher.ui.components.VideoTopicChips
import com.movtery.zalithlauncher.ui.components.animated
import com.movtery.zalithlauncher.ui.components.rememberAnimatedContext
import com.movtery.zalithlauncher.ui.components.youTubeKeySummary
import com.movtery.zalithlauncher.ui.screens.NestedNavKey
import com.movtery.zalithlauncher.ui.screens.NormalNavKey
import com.movtery.zalithlauncher.ui.screens.TitledNavKey
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.CardPosition
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SettingsCard
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SettingsCardColumn
import com.movtery.zalithlauncher.viewmodel.EventViewModel
import kotlinx.coroutines.launch

private enum class VideoTab(val textRes: Int) {
    BROWSE(R.string.music_source_youtube),
    SAVED(R.string.video_tab_saved),
    SETTINGS(R.string.generic_setting)
}

/** Room below the picture for the title and its buttons */
private val TitleHeight = 60.dp

/** Videos from YouTube, to be watched here. Music has a page of its own, see [MusicScreen] */
@Composable
fun VideoScreen(
    key: NestedNavKey.Settings,
    settingsScreenKey: TitledNavKey?,
    mainScreenKey: TitledNavKey?,
    eventViewModel: EventViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val search = viewModel(key = "VideoSearch") { MusicSearchViewModel() }
    val player by MusicPlayer.state.collectAsStateWithLifecycle()
    val saved by MusicLibrary.videos.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { MusicLibrary.refresh() }
    DisposableEffect(Unit) {
        //would take the buttons away from a song that is playing
        if (!MusicPlayer.state.value.playing) YouTubePlayer.comeBack()
        onDispose { YouTubePlayer.leavePage() }
    }

    BaseScreen(
        Triple(key, mainScreenKey, false),
        Triple(NormalNavKey.Settings.Videos, settingsScreenKey, false)
    ) { isVisible ->
        VideoContent(
            isVisible = isVisible,
            search = search,
            player = player,
            saved = saved,
            onPlay = { video -> MusicPlayer.play(context, listOf(video), 0) },
            onSave = { video, keep ->
                scope.launch { if (keep) MusicLibrary.save(listOf(video)) else MusicLibrary.delete(video) }
            },
            openLink = { eventViewModel.sendEvent(EventViewModel.Event.OpenLink(it)) }
        )
    }
}

@Composable
internal fun VideoContent(
    isVisible: Boolean,
    search: MusicSearchViewModel,
    player: MusicState,
    saved: List<Track>,
    onPlay: (Track) -> Unit,
    onSave: (Track, keep: Boolean) -> Unit,
    openLink: (String) -> Unit,
    page: Int = 0
) {
    var tab by rememberSaveable { mutableStateOf(VideoTab.entries[page]) }
    //songs belong to the other page
    val video = player.track?.takeIf { it.youTubeId != null }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(all = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val listContext = rememberAnimatedContext(isVisible = isVisible)
        Column(
            modifier = Modifier
                .weight(4.4f)
                .fillMaxHeight()
                .animated(listContext),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ListTabs(
                tabs = VideoTab.entries,
                current = tab,
                onChange = { tab = it },
                textRes = { it.textRes },
                iconOf = { if (it == VideoTab.SETTINGS) R.drawable.ic_settings_filled else null }
            )
            when (tab) {
                VideoTab.BROWSE -> BrowsePage(search, video, onPlay)
                VideoTab.SAVED ->
                    if (saved.isEmpty()) CenteredBox { Hint(R.string.video_saved_empty) } else VideoList(saved, video, onPlay)
                VideoTab.SETTINGS -> VideoSettings(openLink)
            }
        }

        val playerContext = rememberAnimatedContext(isVisible = isVisible)
        BackgroundCard(
            modifier = Modifier
                .weight(5.6f)
                .fillMaxHeight()
                .animated(playerContext, from = AnimatedDirection.Right),
            shape = MaterialTheme.shapes.extraLarge
        ) {
            if (video == null) NothingToWatch() else Watching(
                player = player,
                video = video,
                isSaved = saved.any { it.id == video.id },
                onSave = { onSave(video, it) },
                openLink = openLink
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BrowsePage(
    search: MusicSearchViewModel,
    current: Track?,
    onPlay: (Track) -> Unit
) {
    LaunchedEffect(search) {
        //a key may have been entered on the settings tab in the meantime
        val state = search.state
        if (state == null || (state as? SearchState.Failed)?.needsKey == true) search.search()
    }

    BackgroundCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge
    ) {
        MusicSearchField(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            search = search,
            hint = R.string.video_search_hint
        )
    }
    val topics = @Composable {
        //there is no card behind them that would set it
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            VideoTopicChips(search = search, modifier = Modifier.fillMaxWidth())
        }
    }
    when (val state = search.state) {
        is SearchState.Results if state.tracks.isNotEmpty() -> VideoList(state.tracks, current, onPlay, header = topics)
        else -> {
            topics()
            CenteredBox {
                when (state) {
                    null, SearchState.Loading -> LoadingIndicator()
                    is SearchState.Failed -> BackgroundCard(shape = MaterialTheme.shapes.extraLarge) {
                        MusicSearchFailure(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                            failure = state,
                            onRetry = search::search
                        )
                    }
                    is SearchState.Results -> Hint(R.string.music_search_empty)
                }
            }
        }
    }
}

@Composable
private fun Hint(textRes: Int) {
    Text(
        modifier = Modifier.padding(horizontal = 24.dp),
        text = stringResource(textRes),
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun VideoList(
    videos: List<Track>,
    current: Track?,
    onPlay: (Track) -> Unit,
    header: (@Composable () -> Unit)? = null
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .clip(MaterialTheme.shapes.extraLarge),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        //scrolls away, there is little room on a phone that lies on its side
        if (header != null) item(key = "header") { Box(modifier = Modifier.padding(bottom = 8.dp)) { header() } }
        itemsIndexed(videos, key = { _, video -> video.id }) { index, video ->
            SettingsCard(
                modifier = Modifier.fillMaxWidth(),
                position = when {
                    videos.size == 1 -> CardPosition.Single
                    index == 0 -> CardPosition.Top
                    index == videos.lastIndex -> CardPosition.Bottom
                    else -> CardPosition.Middle
                },
                onClick = { onPlay(video) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(all = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    VideoPreview(video, DpSize(104.dp, 58.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = video.title,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (video.id == current?.id) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (video.artist.isNotEmpty()) Text(
                            modifier = Modifier.alpha(0.75f),
                            text = video.artist,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/** YouTube wants its previews to be at least 120 pixels wide */
@Composable
internal fun VideoPreview(video: Track, size: DpSize, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(MaterialTheme.shapes.medium)
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            modifier = Modifier.size(24.dp),
            painter = painterResource(R.drawable.ic_movie_filled),
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.5f)
        )
        if (video.coverUri != null) AsyncImage(
            modifier = Modifier.fillMaxSize(),
            model = video.coverUri,
            contentDescription = null,
            contentScale = ContentScale.Crop
        )
        if (video.durationMs > 0) Text(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(all = 4.dp)
                .background(Color.Black.copy(alpha = 0.75f), MaterialTheme.shapes.extraSmall)
                .padding(horizontal = 4.dp),
            text = formatTrackTime(video.durationMs),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White
        )
    }
}

@Composable
private fun NothingToWatch() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(all = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
    ) {
        Icon(
            modifier = Modifier
                .size(48.dp)
                .alpha(0.6f),
            painter = painterResource(R.drawable.ic_movie_filled),
            contentDescription = null
        )
        Text(
            text = stringResource(R.string.video_nothing),
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            modifier = Modifier.alpha(0.75f),
            text = stringResource(R.string.video_nothing_hint),
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun Watching(
    player: MusicState,
    video: Track,
    isSaved: Boolean,
    onSave: (Boolean) -> Unit,
    openLink: (String) -> Unit
) {
    val context = LocalContext.current
    PauseYouTubeWhenLeaving()
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(all = 12.dp)
    ) {
        val picture = minOf(maxWidth * 9 / 16, maxHeight - TitleHeight).coerceAtLeast(YouTubePlayerMinSize)
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            YouTubePlayerView(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(picture)
                    .clip(MaterialTheme.shapes.medium),
                controls = true
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(TitleHeight)
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    MarqueeText(text = video.title, style = MaterialTheme.typography.titleSmall)
                    MarqueeText(
                        modifier = Modifier.alpha(0.75f),
                        text = if (player.failed) stringResource(R.string.video_failed) else video.artist,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                if (player.failed) Button(onClick = { MusicPlayer.toggle(context) }) {
                    Text(text = stringResource(R.string.generic_retry))
                }
                IconButton(onClick = { onSave(!isSaved) }) {
                    Icon(
                        modifier = Modifier.size(20.dp),
                        painter = painterResource(if (isSaved) R.drawable.ic_favorite_filled else R.drawable.ic_favorite_outlined),
                        contentDescription = stringResource(if (isSaved) R.string.video_unsave else R.string.video_save),
                        tint = if (isSaved) MaterialTheme.colorScheme.primary else LocalContentColor.current
                    )
                }
                video.pageUrl?.let { page ->
                    IconButton(onClick = { openLink(page) }) {
                        Icon(
                            modifier = Modifier.size(20.dp),
                            painter = painterResource(R.drawable.ic_link),
                            contentDescription = stringResource(R.string.video_open)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoSettings(openLink: (String) -> Unit) {
    var showKeyDialog by remember { mutableStateOf(false) }
    if (showKeyDialog) YouTubeKeyDialog(onDismissRequest = { showKeyDialog = false })
    SettingsCardColumn(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
    ) {
        SettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Top,
            title = stringResource(R.string.youtube_key_title),
            summary = youTubeKeySummary(),
            onClick = { showKeyDialog = true }
        )
        SettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            title = stringResource(R.string.youtube_terms),
            summary = stringResource(R.string.youtube_terms_summary),
            onClick = { openLink("https://www.youtube.com/t/terms") }
        )
        SettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Bottom,
            title = stringResource(R.string.google_privacy),
            onClick = { openLink("https://policies.google.com/privacy") }
        )
    }
}

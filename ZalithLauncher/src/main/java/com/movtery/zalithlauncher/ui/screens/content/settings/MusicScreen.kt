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

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.music.AudiusApi
import com.movtery.zalithlauncher.music.HiddenYouTube
import com.movtery.zalithlauncher.music.MusicLibrary
import com.movtery.zalithlauncher.music.MusicPlayer
import com.movtery.zalithlauncher.music.MusicSearchViewModel
import com.movtery.zalithlauncher.music.MusicState
import com.movtery.zalithlauncher.music.PhoneMusic
import com.movtery.zalithlauncher.music.RadioApi
import com.movtery.zalithlauncher.music.SearchState
import com.movtery.zalithlauncher.music.Track
import com.movtery.zalithlauncher.music.formatTrackTime
import com.movtery.zalithlauncher.music.isRadio
import com.movtery.zalithlauncher.music.youTubeId
import com.movtery.zalithlauncher.note_weaver.ui.WavyMusicSlider
import com.movtery.zalithlauncher.setting.LauncherSettings
import com.movtery.zalithlauncher.setting.MusicSettings
import com.movtery.zalithlauncher.setting.unit.floatRange
import com.movtery.zalithlauncher.ui.androidText
import com.movtery.zalithlauncher.ui.base.BaseScreen
import com.movtery.zalithlauncher.ui.components.AnimatedDirection
import com.movtery.zalithlauncher.ui.components.BackgroundCard
import com.movtery.zalithlauncher.ui.components.FollowMusicApp
import com.movtery.zalithlauncher.ui.components.IconTextButton
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.ui.components.MusicAppQuestion
import com.movtery.zalithlauncher.ui.components.MusicSearchFailure
import com.movtery.zalithlauncher.ui.components.MusicSearchField
import com.movtery.zalithlauncher.ui.components.PauseYouTubeWhenLeaving
import com.movtery.zalithlauncher.ui.components.SimpleAlertDialog
import com.movtery.zalithlauncher.ui.components.TextRailItem
import com.movtery.zalithlauncher.ui.components.YouTubeKeyDialog
import com.movtery.zalithlauncher.ui.components.YouTubePlayerMinSize
import com.movtery.zalithlauncher.ui.components.YouTubePlayerView
import com.movtery.zalithlauncher.ui.components.animated
import com.movtery.zalithlauncher.ui.components.musicAppName
import com.movtery.zalithlauncher.ui.components.rememberAnimatedContext
import com.movtery.zalithlauncher.ui.components.youTubeKeySummary
import com.movtery.zalithlauncher.ui.screens.NestedNavKey
import com.movtery.zalithlauncher.ui.screens.NormalNavKey
import com.movtery.zalithlauncher.ui.screens.TitledNavKey
import com.movtery.zalithlauncher.ui.screens.content.elements.backgroundGlass
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.CardPosition
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.IntSliderSettingsCard
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SettingsCard
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SettingsCardColumn
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SwitchSettingsCard
import com.movtery.zalithlauncher.ui.theme.cardColor
import com.movtery.zalithlauncher.ui.theme.onCardColor
import com.movtery.zalithlauncher.viewmodel.EventViewModel
import com.movtery.zalithlauncher.viewmodel.sendToast
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class MusicTab(val textRes: Int) {
    AUDIUS(R.string.music_source_audius),
    YOUTUBE(R.string.music_source_youtube),
    RADIO(R.string.music_tab_radio),
    PHONE(R.string.music_tab_phone),
    LIBRARY(R.string.music_tab_library),
    SETTINGS(R.string.generic_setting)
}

@Composable
fun MusicScreen(
    key: NestedNavKey.Settings,
    settingsScreenKey: TitledNavKey?,
    mainScreenKey: TitledNavKey?,
    eventViewModel: EventViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val songs = viewModel(key = "AudiusSearch") { MusicSearchViewModel(AudiusApi::load) }
    val search = viewModel(key = "MusicSearch") { MusicSearchViewModel() }
    val radio = viewModel(key = "RadioSearch") { MusicSearchViewModel(RadioApi::load) }
    val phone = viewModel(key = "PhoneSearch") { MusicSearchViewModel(PhoneMusic::load) }
    val player by MusicPlayer.state.collectAsStateWithLifecycle()
    val library by MusicLibrary.tracks.collectAsStateWithLifecycle()


    LaunchedEffect(Unit) {
        MusicLibrary.refresh()
    }
    FollowMusicApp()
    MusicAppQuestion()

    BaseScreen(
        Triple(key, mainScreenKey, false),
        Triple(NormalNavKey.Settings.Music, settingsScreenKey, false)
    ) { isVisible ->
        MusicContent(
            isVisible = isVisible,
            songs = songs,
            search = search,
            radio = radio,
            phone = phone,
            player = player,
            library = library,
            onPlay = { tracks, index -> MusicPlayer.play(context, tracks, index) },
            onSave = { track -> scope.launch { MusicLibrary.save(listOf(track)) } },
            onImported = { count ->
                eventViewModel.sendToast(
                    if (count > 0) androidText(R.string.music_imported, count) else androidText(R.string.music_imported_none)
                )
            },
            openLink = { eventViewModel.sendEvent(EventViewModel.Event.OpenLink(it)) }
        )
    }
}

@Composable
internal fun MusicContent(
    isVisible: Boolean,
    songs: MusicSearchViewModel,
    search: MusicSearchViewModel,
    radio: MusicSearchViewModel,
    phone: MusicSearchViewModel,
    player: MusicState,
    library: List<Track>,
    onPlay: (List<Track>, Int) -> Unit,
    onSave: (Track) -> Unit,
    onImported: (Int) -> Unit,
    openLink: (String) -> Unit
) {
    var tab by remember {
        val last = MusicSettings.page.getValue()
        mutableStateOf(MusicTab.entries.find { it.name == last } ?: MusicTab.AUDIUS)
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(all = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val listContext = rememberAnimatedContext(isVisible = isVisible)
        Column(
            modifier = Modifier
                .weight(5.8f)
                .fillMaxHeight()
                .animated(listContext),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MusicTabs(current = tab, onChange = {
                tab = it
                MusicSettings.page.save(it.name)
            })
            when (tab) {
                MusicTab.AUDIUS -> SearchPage(songs, R.string.music_audius_hint, library, player, onPlay, onSave)
                MusicTab.YOUTUBE -> SearchPage(search, R.string.music_search_hint, library, player, onPlay, onSave)
                MusicTab.RADIO -> SearchPage(radio, R.string.music_radio_hint, library, player, onPlay, onSave)
                MusicTab.PHONE -> PhonePage(phone, library, player, onPlay)
                MusicTab.LIBRARY -> LibraryPage(library, player, onPlay, onImported)
                MusicTab.SETTINGS -> PlayerSettings(openLink)
            }
        }

        val playerContext = rememberAnimatedContext(isVisible = isVisible)
        NowPlaying(
            modifier = Modifier
                .weight(4.2f)
                .fillMaxHeight()
                .animated(playerContext, from = AnimatedDirection.Right),
            player = player,
            openLink = openLink
        )
    }
}

@Composable
private fun MusicTabs(
    current: MusicTab,
    onChange: (MusicTab) -> Unit
) {
    val color = cardColor()
    Surface(
        color = color,
        contentColor = onCardColor(),
        shape = MaterialTheme.shapes.large
    ) {
        Row(
            modifier = Modifier
                .backgroundGlass(LauncherSettings.backgroundBlur.state, color, shape = MaterialTheme.shapes.large)
                .horizontalScroll(rememberScrollState())
                .padding(all = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MusicTab.entries.forEach { tab ->
                TextRailItem(
                    selected = tab == current,
                    onClick = { onChange(tab) },
                    shape = MaterialTheme.shapes.large,
                    selectedPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    icon = {
                        //names alone, so that all of them fit
                        if (tab == MusicTab.SETTINGS) Icon(
                            modifier = Modifier.size(18.dp),
                            painter = painterResource(R.drawable.ic_settings_filled),
                            contentDescription = stringResource(tab.textRes)
                        )
                    },
                    text = {
                        if (tab != MusicTab.SETTINGS) Text(
                            text = stringResource(tab.textRes),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SearchPage(
    search: MusicSearchViewModel,
    @StringRes hint: Int,
    library: List<Track>,
    player: MusicState,
    onPlay: (List<Track>, Int) -> Unit,
    /** Null for songs that need no saving */
    onSave: ((Track) -> Unit)?,
    @StringRes nothing: Int = R.string.music_search_empty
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
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MusicSearchField(modifier = Modifier.weight(1f), search = search, hint = hint)
        }
    }

    when (val state = search.state) {
        null, SearchState.Loading -> CenteredBox { LoadingIndicator() }
        is SearchState.Failed -> CenteredBox {
            BackgroundCard(shape = MaterialTheme.shapes.extraLarge) {
                MusicSearchFailure(
                    failure = state,
                    onRetry = search::search
                )
            }
        }
        is SearchState.Results -> if (state.tracks.isEmpty()) {
            CenteredBox {
                Text(
                    modifier = Modifier.padding(horizontal = 24.dp),
                    text = stringResource(nothing),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            val saved = remember(library) { library.map { it.id }.toSet() }
            TrackList(
                tracks = state.tracks,
                player = player,
                onPlay = onPlay,
                action = onSave?.let { save -> { track ->
                    val known = track.id in saved
                    IconButton(enabled = !known, onClick = { save(track) }) {
                        Icon(
                            modifier = Modifier.size(20.dp),
                            painter = painterResource(if (known) R.drawable.ic_check else R.drawable.ic_add),
                            contentDescription = stringResource(R.string.music_save)
                        )
                    }
                } }
            )
        }
    }
}

/** Songs stored on the phone, which play on with the screen off and behind other apps */
@Composable
private fun PhonePage(
    songs: MusicSearchViewModel,
    library: List<Track>,
    player: MusicState,
    onPlay: (List<Track>, Int) -> Unit
) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(PhoneMusic.isAllowed(context)) }
    LifecycleResumeEffect(Unit) {
        allowed = PhoneMusic.isAllowed(context)
        onPauseOrDispose {}
    }

    if (allowed) {
        //there may be new ones since the last visit
        LaunchedEffect(songs) { songs.search() }
        SearchPage(
            search = songs,
            hint = R.string.music_phone_hint,
            library = library,
            player = player,
            onPlay = onPlay,
            onSave = null,
            nothing = if (songs.query.isBlank()) R.string.music_phone_empty else R.string.music_search_empty
        )
        return
    }

    val activity = LocalActivity.current
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = granted
        //after two refusals Android does not ask any more, only its settings can change that
        if (!granted && activity != null && !activity.shouldShowRequestPermissionRationale(PhoneMusic.permission)) runCatching {
            activity.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())
            )
        }
    }
    CenteredBox {
        BackgroundCard(shape = MaterialTheme.shapes.extraLarge) {
            Column(
                modifier = Modifier.padding(all = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.music_phone_access),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
                Button(onClick = { request.launch(PhoneMusic.permission) }) {
                    Text(text = stringResource(R.string.generic_authorization))
                }
            }
        }
    }
}

@Composable
private fun LibraryPage(
    library: List<Track>,
    player: MusicState,
    onPlay: (List<Track>, Int) -> Unit,
    onImported: (Int) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var importing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Track?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        importing = true
        scope.launch {
            onImported(MusicLibrary.import(context, uris))
            importing = false
        }
    }

    deleting?.let { track ->
        SimpleAlertDialog(
            title = stringResource(R.string.music_delete_title),
            text = stringResource(R.string.music_delete_text, track.title),
            onConfirm = {
                deleting = null
                MusicPlayer.remove(track.id)
                scope.launch { MusicLibrary.delete(track) }
            },
            onDismiss = { deleting = null }
        )
    }

    BackgroundCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconTextButton(
                onClick = { if (!importing) picker.launch("audio/*") },
                painter = painterResource(R.drawable.ic_add),
                contentDescription = null,
                text = stringResource(R.string.music_import)
            )
            if (library.isNotEmpty()) {
                IconTextButton(
                    onClick = { onPlay(library, 0) },
                    painter = painterResource(R.drawable.ic_play_arrow_filled),
                    contentDescription = null,
                    text = stringResource(R.string.music_play_all)
                )
            }
            if (importing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp
                )
            }
        }
    }

    if (library.isEmpty()) {
        CenteredBox {
            Text(
                modifier = Modifier.padding(horizontal = 24.dp),
                text = stringResource(R.string.music_library_empty),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
        }
    } else {
        TrackList(
            tracks = library,
            player = player,
            onPlay = onPlay,
            action = { track ->
                IconButton(onClick = { deleting = track }) {
                    Icon(
                        modifier = Modifier.size(20.dp),
                        painter = painterResource(R.drawable.ic_delete_outlined),
                        contentDescription = stringResource(R.string.generic_delete)
                    )
                }
            }
        )
    }
}

@Composable
private fun PlayerSettings(openLink: (String) -> Unit) {
    SettingsCardColumn(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
    ) {
        IntSliderSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Top,
            unit = MusicSettings.volume,
            title = stringResource(R.string.music_volume),
            valueRange = MusicSettings.volume.floatRange,
            suffix = "%",
            onValueChange = { MusicPlayer.setVolume(it) }
        )
        val context = LocalContext.current
        SettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            title = stringResource(R.string.music_app_setting),
            summary = musicAppName(),
            onClick = { HiddenYouTube.change(context) }
        )
        SwitchSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            unit = MusicSettings.playInGame,
            title = stringResource(R.string.music_play_in_game),
            summary = stringResource(R.string.music_play_in_game_summary)
        )
        SwitchSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            unit = MusicSettings.playAfterClosing,
            title = stringResource(R.string.music_play_after_closing),
            summary = stringResource(R.string.music_play_after_closing_summary)
        )
        SettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            title = stringResource(R.string.music_source_audius),
            summary = stringResource(R.string.music_audius_summary),
            onClick = { openLink("https://audius.co") }
        )
        var showKeyDialog by remember { mutableStateOf(false) }
        if (showKeyDialog) YouTubeKeyDialog(onDismissRequest = { showKeyDialog = false })
        SettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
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

@Composable
private fun CenteredBox(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun TrackList(
    tracks: List<Track>,
    player: MusicState,
    onPlay: (List<Track>, Int) -> Unit,
    action: (@Composable (Track) -> Unit)?
) {
    //YouTube wants its previews to be at least 120 pixels wide
    val cover = with(LocalDensity.current) { maxOf(42.dp, 120.toDp()) }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .clip(MaterialTheme.shapes.extraLarge),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
            val current = track.id == player.track?.id
            SettingsCard(
                modifier = Modifier.fillMaxWidth(),
                position = when {
                    tracks.size == 1 -> CardPosition.Single
                    index == 0 -> CardPosition.Top
                    index == tracks.lastIndex -> CardPosition.Bottom
                    else -> CardPosition.Middle
                },
                onClick = { onPlay(tracks, index) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = if (action != null) 4.dp else 12.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TrackCover(
                        modifier = Modifier.size(cover),
                        coverUri = track.coverUri,
                        iconSize = 20.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        MarqueeText(
                            text = track.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (current) MaterialTheme.colorScheme.primary else LocalContentColor.current
                        )
                        if (track.artist.isNotEmpty()) {
                            MarqueeText(
                                modifier = Modifier.alpha(0.75f),
                                text = track.artist,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    if (track.durationMs > 0) {
                        Text(
                            modifier = Modifier.alpha(0.75f),
                            text = formatTrackTime(track.durationMs),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    //same width with and without a button, so the times line up
                    if (action != null) Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                        action(track)
                    }
                }
            }
        }
    }
}

@Composable
internal fun TrackCover(
    coverUri: String?,
    iconSize: Dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            modifier = Modifier.size(iconSize),
            painter = painterResource(R.drawable.ic_music_note),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer
        )
        if (coverUri != null) {
            AsyncImage(
                modifier = Modifier.fillMaxSize(),
                model = coverUri,
                contentDescription = null,
                contentScale = ContentScale.Crop
            )
        }
    }
}

@Composable
private fun NowPlaying(
    player: MusicState,
    openLink: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackgroundCard(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge
    ) {
        val track = player.track
        if (track == null) {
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
                    painter = painterResource(R.drawable.ic_music_note),
                    contentDescription = null
                )
                Text(
                    text = stringResource(R.string.music_nothing_playing),
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    modifier = Modifier.alpha(0.75f),
                    text = stringResource(R.string.music_nothing_playing_hint),
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center
                )
            }
        } else if (track.youTubeId != null) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(all = 12.dp)
            ) {
                //the usual controls where they fit, the picture must not get any smaller
                val roomy = maxHeight >= YouTubePlayerMinSize + 156.dp
                val controls = if (roomy) 156.dp else 88.dp
                val pictureHeight = (maxHeight - controls).coerceAtLeast(YouTubePlayerMinSize)
                PauseYouTubeWhenLeaving()
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    YouTubePlayerView(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(pictureHeight)
                    )
                    if (roomy) {
                        TrackTitle(player = player, track = track, openLink = openLink)
                        PlayerControls(player = player, compact = true)
                    } else {
                        SlimPlayerControls(player = player)
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TrackCover(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .aspectRatio(1f, matchHeightConstraintsFirst = true),
                    coverUri = track.coverUri,
                    iconSize = 48.dp
                )
                TrackTitle(player = player, track = track, openLink = openLink)
                PlayerControls(player = player)
            }
        }
    }
}

@Composable
private fun TrackTitle(
    player: MusicState,
    track: Track,
    openLink: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            MarqueeText(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            MarqueeText(
                modifier = Modifier.alpha(0.75f),
                text = if (player.failed) stringResource(R.string.music_playback_failed) else track.artist,
                style = MaterialTheme.typography.labelMedium
            )
        }
        track.pageUrl?.let { page ->
            IconButton(onClick = { openLink(page) }) {
                Icon(
                    modifier = Modifier.size(20.dp),
                    painter = painterResource(R.drawable.ic_link),
                    contentDescription = stringResource(R.string.music_open_page)
                )
            }
        }
    }
}

/** Title and controls in two short rows, for where a picture takes up most of the room */
@Composable
private fun SlimPlayerControls(player: MusicState) {
    val track = player.track ?: return
    val button = Modifier.size(38.dp)
    val active = MaterialTheme.colorScheme.primary
    Column(modifier = Modifier.padding(top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                MarqueeText(text = track.title, style = MaterialTheme.typography.titleSmall)
                MarqueeText(
                    modifier = Modifier.alpha(0.75f),
                    text = if (player.failed) stringResource(R.string.music_playback_failed) else track.artist,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            PreviousButton(button)
            PlayButton(player, button)
            NextButton(button)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            ShuffleButton(player, button, active)
            SeekBar(player = player, modifier = Modifier.weight(1f), timesInline = true)
            RepeatButton(player, button, active)
        }
    }
}

/** Seek bar and buttons, also used by the in-game menu */
@Composable
fun PlayerControls(
    player: MusicState,
    modifier: Modifier = Modifier,
    /** For panels too narrow for buttons of the usual size */
    compact: Boolean = false
) {
    val button = Modifier.size(if (compact) 38.dp else 48.dp)
    Column(modifier = modifier) {
        SeekBar(player = player)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            val active = MaterialTheme.colorScheme.primary
            val app = player.app
            //one of the two alone would push the play button out of the middle
            val modes = app == null || app.canShuffle || app.canRepeat
            if (modes) ShuffleButton(player, button, active, enabled = app?.canShuffle != false)
            PreviousButton(button)
            PlayButton(player, button)
            NextButton(button)
            if (modes) RepeatButton(player, button, active, enabled = app?.canRepeat != false)
        }
    }
}

@Composable
private fun SeekBar(
    player: MusicState,
    modifier: Modifier = Modifier,
    timesInline: Boolean = false
) {
    if (player.track?.isRadio == true) return RadioLine(player, modifier)
    var position by remember(player.track?.id) { mutableLongStateOf(MusicPlayer.positionMs) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(player.playing, player.track?.id) {
        do {
            position = MusicPlayer.positionMs
            delay(500)
        } while (player.playing)
    }

    val fraction = if (player.durationMs > 0) (position.toFloat() / player.durationMs).coerceIn(0f, 1f) else 0f
    val slider = @Composable { sliderModifier: Modifier ->
        WavyMusicSlider(
            modifier = sliderModifier,
            value = dragging ?: fraction,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let {
                    position = (it * player.durationMs).toLong()
                    MusicPlayer.seekTo(position)
                }
                dragging = null
            },
            enabled = player.durationMs > 0 && player.app?.canSeek != false,
            isPlaying = player.playing
        )
    }
    val now = formatTrackTime(dragging?.let { (it * player.durationMs).toLong() } ?: position)
    val end = formatTrackTime(player.durationMs)
    if (timesInline) {
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(text = now, style = MaterialTheme.typography.labelSmall)
            slider(Modifier.weight(1f))
            Text(text = end, style = MaterialTheme.typography.labelSmall)
        }
        return
    }
    Column(modifier = modifier) {
        slider(Modifier.fillMaxWidth())
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                modifier = Modifier.weight(1f),
                text = now,
                style = MaterialTheme.typography.labelSmall
            )
            Text(text = end, style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** A station has no beginning and no end */
@Composable
private fun RadioLine(
    player: MusicState,
    modifier: Modifier = Modifier
) {
    val color = if (player.playing) MaterialTheme.colorScheme.primary else LocalContentColor.current.copy(alpha = 0.6f)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
    ) {
        Icon(
            modifier = Modifier.size(18.dp),
            painter = painterResource(R.drawable.ic_radio),
            contentDescription = null,
            tint = color
        )
        Text(
            text = stringResource(R.string.music_radio_live),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

@Composable
private fun ShuffleButton(player: MusicState, modifier: Modifier, active: Color, enabled: Boolean = true) {
    val context = LocalContext.current
    IconButton(modifier = modifier, enabled = enabled, onClick = { MusicPlayer.setShuffle(context, !player.shuffle) }) {
        Icon(
            painter = painterResource(R.drawable.ic_shuffle),
            contentDescription = stringResource(R.string.music_shuffle),
            tint = if (player.shuffle) active else LocalContentColor.current
        )
    }
}

@Composable
internal fun PreviousButton(modifier: Modifier) {
    val context = LocalContext.current
    IconButton(modifier = modifier, onClick = { MusicPlayer.previous(context) }) {
        Icon(
            painter = painterResource(R.drawable.ic_skip_previous_filled),
            contentDescription = stringResource(R.string.music_previous)
        )
    }
}

@Composable
internal fun PlayButton(player: MusicState, modifier: Modifier) {
    val context = LocalContext.current
    FilledIconButton(modifier = modifier, onClick = { MusicPlayer.toggle(context) }) {
        if (player.loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.dp,
                color = LocalContentColor.current
            )
        } else {
            Icon(
                painter = painterResource(if (player.playing) R.drawable.ic_pause_filled else R.drawable.ic_play_arrow_filled),
                contentDescription = stringResource(if (player.playing) R.string.music_pause else R.string.music_play)
            )
        }
    }
}

@Composable
internal fun NextButton(modifier: Modifier) {
    val context = LocalContext.current
    IconButton(modifier = modifier, onClick = { MusicPlayer.next(context) }) {
        Icon(
            painter = painterResource(R.drawable.ic_skip_next_filled),
            contentDescription = stringResource(R.string.music_next)
        )
    }
}

@Composable
private fun RepeatButton(player: MusicState, modifier: Modifier, active: Color, enabled: Boolean = true) {
    val context = LocalContext.current
    IconButton(modifier = modifier, enabled = enabled, onClick = { MusicPlayer.nextRepeatMode(context) }) {
        Icon(
            painter = painterResource(
                if (player.repeatMode == Player.REPEAT_MODE_ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat
            ),
            contentDescription = stringResource(R.string.music_repeat),
            tint = if (player.repeatMode == Player.REPEAT_MODE_OFF) LocalContentColor.current else active
        )
    }
}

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

package com.movtery.zalithlauncher.ui.screens.game.elements

import android.app.ActivityManager
import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.music.AudiusApi
import com.movtery.zalithlauncher.music.MusicLibrary
import com.movtery.zalithlauncher.music.MusicPlayer
import com.movtery.zalithlauncher.music.MusicSearchViewModel
import com.movtery.zalithlauncher.music.MusicService
import com.movtery.zalithlauncher.music.MusicState
import com.movtery.zalithlauncher.music.PhoneMusic
import com.movtery.zalithlauncher.music.RadioApi
import com.movtery.zalithlauncher.music.SearchState
import com.movtery.zalithlauncher.music.Track
import com.movtery.zalithlauncher.music.formatTrackTime
import com.movtery.zalithlauncher.music.youTubeId
import com.movtery.zalithlauncher.setting.MusicSettings
import com.movtery.zalithlauncher.setting.MusicSource
import com.movtery.zalithlauncher.setting.unit.floatRange
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.ui.components.MenuSliderLayout
import com.movtery.zalithlauncher.ui.components.MenuSwitchButton
import com.movtery.zalithlauncher.ui.components.MusicSearchFailure
import com.movtery.zalithlauncher.ui.components.MusicSearchField
import com.movtery.zalithlauncher.ui.components.VideoTopicChips
import com.movtery.zalithlauncher.ui.components.lazyScrollWithBar
import com.movtery.zalithlauncher.ui.screens.content.settings.PlayerControls
import com.movtery.zalithlauncher.ui.screens.content.settings.TrackCover
import com.movtery.zalithlauncher.ui.screens.content.settings.VideoPreview
import com.movtery.zalithlauncher.ui.theme.cardColor
import com.movtery.zalithlauncher.ui.theme.glass.glassTileRim
import com.movtery.zalithlauncher.ui.theme.onCardColor
import kotlinx.coroutines.launch

/** Whether the player runs in the launcher's process. Connecting to it would start that process again */
internal fun isMusicServiceRunning(context: Context): Boolean {
    val manager = context.getSystemService(ActivityManager::class.java) ?: return false
    //deprecated because it only lists the app's own services, which is all that is needed
    @Suppress("DEPRECATION")
    return manager.getRunningServices(Int.MAX_VALUE).orEmpty()
        .any { it.service.className == MusicService::class.java.name }
}

/** What the lists of songs and of videos call things */
internal enum class MediaTexts(
    @param:StringRes val nothing: Int,
    @param:StringRes val nothingHint: Int,
    @param:StringRes val failed: Int,
    @param:StringRes val saved: Int,
    @param:StringRes val savedEmpty: Int,
    @param:StringRes val volume: Int,
    @param:DrawableRes val icon: Int
) {
    SONGS(
        R.string.music_nothing_playing, R.string.music_nothing_playing_hint, R.string.music_playback_failed,
        R.string.music_tab_library, R.string.music_library_empty_game, R.string.music_volume, R.drawable.ic_music_note
    ),
    VIDEOS(
        R.string.video_nothing, R.string.video_nothing_hint, R.string.video_failed,
        R.string.video_tab_saved, R.string.video_saved_empty, R.string.video_volume, R.drawable.ic_movie_filled
    )
}

/** Music tab of the game menu */
@Composable
fun GameMusicPage(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val source = MusicSettings.sourceInGame.state
    val songs = viewModel(key = "AudiusSearch") { MusicSearchViewModel(AudiusApi::load) }
    val stations = viewModel(key = "RadioSearch") { MusicSearchViewModel(RadioApi::load) }
    val phone = viewModel(key = "PhoneSearch") { MusicSearchViewModel(PhoneMusic::load) }
    val phoneAllowed = remember { PhoneMusic.isAllowed(context) }
    val player by MusicPlayer.state.collectAsStateWithLifecycle()
    val library by MusicLibrary.tracks.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        if (isMusicServiceRunning(context)) MusicPlayer.connect(context)
        MusicLibrary.refresh()
    }
    LaunchedEffect(source) {
        when (source) {
            MusicSource.AUDIUS -> if (songs.state == null) songs.search()
            MusicSource.RADIO -> if (stations.state == null) stations.search()
            MusicSource.PHONE -> if (phoneAllowed && phone.state == null) phone.search()
        }
    }

    GameMusicContent(
        modifier = modifier,
        search = when (source) {
            MusicSource.AUDIUS -> songs
            MusicSource.RADIO -> stations
            MusicSource.PHONE -> phone
        },
        source = source,
        phoneAllowed = phoneAllowed,
        player = player,
        library = library,
        onPlay = { tracks, index -> MusicPlayer.play(context, tracks, index) },
        onSave = { track -> scope.launch { MusicLibrary.save(listOf(track)) } }
    )
}

/** Videos tab of the game menu. They play in a window above the game, see [YouTubePlayerWindow] */
@Composable
fun GameVideoPage(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val search = viewModel(key = "VideoSearch") { MusicSearchViewModel() }
    val player by MusicPlayer.state.collectAsStateWithLifecycle()
    val saved by MusicLibrary.videos.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        MusicLibrary.refresh()
        if (search.state == null) search.search()
    }

    GameVideoContent(
        modifier = modifier,
        search = search,
        player = player,
        saved = saved,
        onPlay = { videos, index -> MusicPlayer.play(context, videos, index) },
        onSave = { video, keep ->
            scope.launch { if (keep) MusicLibrary.save(listOf(video)) else MusicLibrary.delete(video) }
        }
    )
}

@Composable
internal fun GameMusicContent(
    search: MusicSearchViewModel,
    player: MusicState,
    library: List<Track>,
    onPlay: (List<Track>, Int) -> Unit,
    onSave: (Track) -> Unit,
    modifier: Modifier = Modifier,
    source: MusicSource = MusicSource.AUDIUS,
    phoneAllowed: Boolean = true
) {
    val saved = remember(library) { library.map { it.id }.toSet() }
    GameMediaList(
        modifier = modifier,
        texts = MediaTexts.SONGS,
        search = search,
        //videos have a tab of their own
        player = if (player.track?.youTubeId == null) player else MusicState(),
        library = library,
        onPlay = onPlay,
        options = {
            MenuTileRow {
                MusicSource.entries.forEach {
                    LimitChip(
                        modifier = Modifier.weight(1f),
                        text = stringResource(it.nameRes),
                        selected = it == source,
                        onClick = { MusicSettings.sourceInGame.save(it) }
                    )
                }
            }
            if (source == MusicSource.PHONE && !phoneAllowed) Hint(R.string.music_phone_access_game)
            else MusicSearchField(
                modifier = Modifier.fillMaxWidth(),
                search = search,
                hint = source.hintRes
            )
            MenuSwitchButton(
                modifier = Modifier.fillMaxWidth(),
                text = stringResource(R.string.music_bar),
                switch = MusicSettings.barInGame.state,
                onSwitch = { MusicSettings.barInGame.save(it) },
                color = cardColor(false),
                contentColor = onCardColor()
            )
        }
    ) { track ->
        val known = track.id in saved
        if (source != MusicSource.PHONE) IconButton(modifier = Modifier.size(32.dp), enabled = !known, onClick = { onSave(track) }) {
            Icon(
                modifier = Modifier.size(18.dp),
                painter = painterResource(if (known) R.drawable.ic_check else R.drawable.ic_add),
                contentDescription = stringResource(R.string.music_save)
            )
        }
    }
}

@Composable
internal fun GameVideoContent(
    search: MusicSearchViewModel,
    player: MusicState,
    saved: List<Track>,
    onPlay: (List<Track>, Int) -> Unit,
    onSave: (Track, keep: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val savedIds = remember(saved) { saved.map { it.id }.toSet() }
    GameMediaList(
        modifier = modifier,
        texts = MediaTexts.VIDEOS,
        search = search,
        player = if (player.track?.youTubeId != null) player else MusicState(),
        library = saved,
        onPlay = onPlay,
        options = {
            MusicSearchField(
                modifier = Modifier.fillMaxWidth(),
                search = search,
                hint = R.string.video_search_hint
            )
            VideoTopicChips(search = search, modifier = Modifier.fillMaxWidth())
        }
    ) { video ->
        val known = video.id in savedIds
        IconButton(modifier = Modifier.size(32.dp), onClick = { onSave(video, !known) }) {
            Icon(
                modifier = Modifier.size(18.dp),
                painter = painterResource(if (known) R.drawable.ic_favorite_filled else R.drawable.ic_favorite_outlined),
                contentDescription = stringResource(if (known) R.string.video_unsave else R.string.video_save),
                tint = if (known) MaterialTheme.colorScheme.primary else LocalContentColor.current
            )
        }
    }
}

/**
 * What plays, a search and what was saved, one below the other
 * @param options the search field and what belongs to it
 * @param action button at the end of a search result
 */
@Composable
private fun GameMediaList(
    texts: MediaTexts,
    search: MusicSearchViewModel,
    player: MusicState,
    library: List<Track>,
    onPlay: (List<Track>, Int) -> Unit,
    options: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    action: @Composable (Track) -> Unit
) {
    val color = cardColor(false)
    val contentColor = onCardColor()
    val shape = MaterialTheme.shapes.large
    val listState = rememberLazyListState()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .lazyScrollWithBar(listState),
        state = listState,
        contentPadding = PaddingValues(all = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "player") {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .glassTileRim(shape),
                shape = shape,
                color = color,
                contentColor = contentColor
            ) {
                val track = player.track
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(all = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TrackCover(
                            modifier = Modifier.size(46.dp),
                            coverUri = track?.coverUri,
                            iconSize = 22.dp,
                            icon = texts.icon
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            MarqueeText(
                                text = track?.title ?: stringResource(texts.nothing),
                                style = MaterialTheme.typography.titleSmall
                            )
                            MarqueeText(
                                modifier = Modifier.alpha(0.75f),
                                text = when {
                                    track == null -> stringResource(texts.nothingHint)
                                    player.failed -> stringResource(texts.failed)
                                    else -> track.artist
                                },
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    if (track != null) PlayerControls(player = player, compact = true)
                }
            }
        }

        item(key = "volume") {
            MenuSliderLayout(
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(texts.volume),
                value = MusicSettings.volume.state,
                valueRange = MusicSettings.volume.floatRange,
                onValueChange = {
                    MusicSettings.volume.updateState(it)
                    MusicPlayer.setVolume(it)
                },
                onValueChangeFinished = {
                    MusicSettings.volume.save(it)
                    MusicPlayer.setVolume(it)
                },
                suffix = "%",
                color = color,
                contentColor = contentColor
            )
        }

        item(key = "search") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = options)
        }

        val state = search.state
        if (state != null) {
            item(key = "results") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MenuSection(
                        modifier = Modifier.weight(1f),
                        text = stringResource(R.string.music_results)
                    )
                    IconButton(modifier = Modifier.size(32.dp), onClick = search::clear) {
                        Icon(
                            modifier = Modifier.size(18.dp),
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.generic_close)
                        )
                    }
                }
            }
        }
        when (state) {
            SearchState.Loading -> item(key = "loading") {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(all = 8.dp)
                )
            }
            is SearchState.Failed -> item(key = "failure") {
                MusicSearchFailure(
                    modifier = Modifier.fillMaxWidth(),
                    failure = state,
                    onRetry = search::search
                )
            }
            is SearchState.Results -> {
                if (state.tracks.isEmpty()) item(key = "nothing") { Hint(R.string.music_search_empty) }
                tracks("result", state.tracks, player, color, contentColor, onPlay, action)
            }
            null -> Unit
        }

        item(key = "library") { MenuSection(text = stringResource(texts.saved)) }
        if (library.isEmpty()) item(key = "empty") { Hint(texts.savedEmpty) }
        tracks("track", library, player, color, contentColor, onPlay)
    }
}

@Composable
private fun Hint(textRes: Int) {
    Text(
        modifier = Modifier
            .fillMaxWidth()
            .padding(all = 8.dp)
            .alpha(0.75f),
        text = stringResource(textRes),
        style = MaterialTheme.typography.labelMedium,
        textAlign = TextAlign.Center
    )
}

private fun LazyListScope.tracks(
    keyPrefix: String,
    tracks: List<Track>,
    player: MusicState,
    color: Color,
    contentColor: Color,
    onPlay: (List<Track>, Int) -> Unit,
    action: @Composable (Track) -> Unit = {}
) = itemsIndexed(tracks, key = { _, track -> "$keyPrefix:${track.id}" }) { index, track ->
    val shape = MaterialTheme.shapes.large
    val current = track.id == player.track?.id
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .glassTileRim(shape),
        shape = shape,
        color = color,
        contentColor = contentColor,
        onClick = { onPlay(tracks, index) }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (track.youTubeId != null) VideoPreview(track, DpSize(72.dp, 40.dp))
            else Icon(
                modifier = Modifier.size(18.dp),
                painter = painterResource(if (current) R.drawable.ic_music_note else R.drawable.ic_play_arrow_filled),
                contentDescription = null,
                tint = if (current) MaterialTheme.colorScheme.primary else LocalContentColor.current
            )
            Column(modifier = Modifier.weight(1f)) {
                MarqueeText(
                    text = track.title,
                    style = MaterialTheme.typography.labelLarge,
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
            //the picture of a video shows it already
            if (track.durationMs > 0 && track.youTubeId == null) {
                Text(
                    modifier = Modifier.alpha(0.75f),
                    text = formatTrackTime(track.durationMs),
                    style = MaterialTheme.typography.labelSmall
                )
            }
            action(track)
        }
    }
}

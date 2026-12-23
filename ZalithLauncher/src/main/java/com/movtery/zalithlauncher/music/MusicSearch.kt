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

package com.movtery.zalithlauncher.music

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val TAG = "MusicSearch"

sealed interface SearchState {
    data object Loading : SearchState

    /** @param needsKey the search works again once there is a (different) key */
    data class Failed(val messageRes: Int, val needsKey: Boolean = false) : SearchState
    data class Results(val tracks: List<Track>) : SearchState
}

class MusicSearchViewModel(
    private val load: suspend (query: String) -> List<Track> = YouTubeApi::load
) : ViewModel() {
    var query by mutableStateOf("")

    /** Null until the first search */
    var state by mutableStateOf<SearchState?>(null)
        private set
    private var job: Job? = null

    /** Searches for [query]: words, a link, or nothing for the charts */
    fun search() {
        job?.cancel()
        state = SearchState.Loading
        val text = query
        job = viewModelScope.launch {
            state = try {
                SearchState.Results(load(text))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.warning(TAG, "Search failed", e)
                failure(e)
            }
        }
    }

    /** Leaves the results */
    fun clear() {
        job?.cancel()
        query = ""
        state = null
    }
}

internal fun failure(
    e: Exception,
    sharedKey: () -> Boolean = ::usesSharedYouTubeKey
): SearchState.Failed = when ((e as? YouTubeException)?.reason) {
    YouTubeException.Reason.NO_KEY -> SearchState.Failed(R.string.youtube_key_missing, needsKey = true)
    YouTubeException.Reason.KEY_REFUSED -> SearchState.Failed(R.string.youtube_key_refused, needsKey = true)
    YouTubeException.Reason.LIMIT_REACHED ->
        if (sharedKey()) SearchState.Failed(R.string.youtube_limit_shared, needsKey = true)
        else SearchState.Failed(R.string.youtube_limit_reached)
    YouTubeException.Reason.NOT_AVAILABLE -> SearchState.Failed(R.string.youtube_song_unavailable)
    else -> SearchState.Failed(R.string.music_search_failed)
}

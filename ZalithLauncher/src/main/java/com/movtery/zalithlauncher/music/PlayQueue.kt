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

import kotlin.random.Random

/** Order of the songs, for players that know only one song at a time */
internal class PlayQueue(private val random: Random = Random) {
    var tracks = emptyList<Track>()
        private set
    private var order = emptyList<Int>()
    private var at = 0
    private var shuffled = false

    val current: Track? get() = order.getOrNull(at)?.let(tracks::get)
    val index: Int get() = order.getOrElse(at) { 0 }
    val size: Int get() = tracks.size

    fun set(tracks: List<Track>, index: Int, shuffle: Boolean) {
        this.tracks = tracks
        shuffled = shuffle
        arrange(index)
    }

    fun clear() = set(emptyList(), 0, shuffled)

    fun setShuffle(enabled: Boolean) {
        if (enabled == shuffled) return
        shuffled = enabled
        order.getOrNull(at)?.let(::arrange)
    }

    /** The song at [index] goes on, the others follow in their own or in a random order */
    private fun arrange(index: Int) {
        if (shuffled) {
            order = listOf(index).filter { it in tracks.indices } + (tracks.indices - index).shuffled(random)
            at = 0
        } else {
            order = tracks.indices.toList()
            at = index
        }
    }

    /** @return null at the end, unless [wrap] starts over */
    fun next(wrap: Boolean): Track? {
        if (order.isEmpty() || (at == order.lastIndex && !wrap)) return null
        at = (at + 1) % order.size
        return current
    }

    fun previous(): Track? {
        if (order.isEmpty()) return null
        at = (at - 1).coerceAtLeast(0)
        return current
    }

    /** @return whether the current song is gone and another one took its place */
    fun remove(id: String): Boolean {
        val playing = current ?: return false
        val rest = tracks.filter { it.id != id }
        if (rest.size == tracks.size) return false
        val index = if (playing.id == id) order.getOrElse(at) { 0 }.coerceAtMost(rest.lastIndex) else rest.indexOf(playing)
        set(rest, index.coerceAtLeast(0), shuffled)
        return playing.id == id
    }
}

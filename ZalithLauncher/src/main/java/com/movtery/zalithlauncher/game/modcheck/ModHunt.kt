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

package com.movtery.zalithlauncher.game.modcheck

import kotlinx.serialization.Serializable

/**
 * Looks for the mod that breaks the game the way experienced players do it by hand: half of the mods off,
 * start the game, and go on with the half that still breaks it.
 */
@Serializable
data class ModHunt(
    /** Name of the version */
    val version: String,
    /** Everything that was on when this began, and is turned on again afterwards */
    val all: List<String>,
    val suspects: List<String> = all,
    /** On in the current round, null before the first one */
    val testing: List<String>? = null,
    val round: Int = 0,
    /** What other mods a mod cannot do without */
    val needs: Map<String, List<String>> = emptyMap(),
    /** The game was started and nobody knows yet how it went */
    val waiting: Boolean = false,
    /** A round has already gone wrong with nothing but the last suspect being new */
    val confirmed: Boolean = false,
    val outcome: Outcome? = null
) {
    enum class Outcome {
        FOUND,

        /** It breaks without any mod as well */
        NOT_A_MOD,

        /** Every mod works on its own, so two of them do not like each other */
        COMBINATION
    }

    val roundsLeft: Int get() = if (outcome != null) 0 else
        (32 - Integer.numberOfLeadingZeros((suspects.size - 1).coerceAtLeast(0))) + (if (confirmed) 0 else 1)

    private fun withNeeds(mods: Collection<String>): List<String> {
        val result = linkedSetOf<String>()
        val open = ArrayDeque(mods)
        while (open.isNotEmpty()) {
            val mod = open.removeFirst()
            if (result.add(mod)) open += needs[mod].orEmpty().filter { it in all }
        }
        return all.filter { it in result }
    }

    /** Chooses the mods for the next start */
    fun next(): ModHunt {
        if (outcome != null) return this
        if (round == 0) return copy(testing = emptyList(), round = 1, waiting = true)
        if (suspects.size <= 1) return copy(testing = withNeeds(suspects), round = round + 1, waiting = true)
        val halves = listOf(suspects.take(suspects.size / 2), suspects.drop(suspects.size / 2)).map(::withNeeds)
        //a library that everything needs is on in both halves, then only its users can be told apart
        val useful = halves.filter { half -> suspects.any { it !in half } }
        val chosen = useful.minByOrNull { half -> kotlin.math.abs(suspects.count { it in half } * 2 - suspects.size) }
            ?: return copy(outcome = Outcome.FOUND)
        return copy(testing = chosen, round = round + 1, waiting = true)
    }

    /** The round did not count, some mods were missing what they need: do it again with these together */
    fun learned(more: Map<String, List<String>>): ModHunt? {
        val new = more.mapValues { (mod, other) -> (other - needs[mod].orEmpty().toSet() - mod).filter { it in all } }.filter { it.key in all && it.value.isNotEmpty() }
        if (new.isEmpty() || round <= 1) return null
        return copy(needs = needs + new.mapValues { (mod, other) -> needs[mod].orEmpty() + other }, waiting = false, round = round - 1)
    }

    fun result(broken: Boolean): ModHunt {
        val tested = testing ?: return this
        val answered = copy(waiting = false)
        if (round == 1) return if (broken) answered.copy(outcome = Outcome.NOT_A_MOD) else answered
        if (suspects.size <= 1) return answered.copy(outcome = if (broken) Outcome.FOUND else Outcome.COMBINATION)
        val left = if (broken) suspects.filter { it in tested } else suspects.filter { it !in tested }
        return when {
            left.isEmpty() -> answered.copy(outcome = Outcome.COMBINATION)
            //seen breaking the game together with mods that are known to be fine
            left.size == 1 && broken -> answered.copy(suspects = left, confirmed = true, outcome = Outcome.FOUND)
            else -> answered.copy(suspects = left)
        }
    }
}

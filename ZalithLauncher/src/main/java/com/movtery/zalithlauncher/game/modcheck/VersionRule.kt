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

/** Numbers and an optional suffix like rc.1, which comes before the finished version */
internal class ComparableVersion private constructor(
    private val numbers: List<Long>,
    private val suffix: String?
) : Comparable<ComparableVersion> {
    override fun compareTo(other: ComparableVersion): Int {
        for (i in 0 until maxOf(numbers.size, other.numbers.size)) {
            val difference = numbers.getOrElse(i) { 0L }.compareTo(other.numbers.getOrElse(i) { 0L })
            if (difference != 0) return difference
        }
        return when {
            suffix == other.suffix -> 0
            suffix == null -> 1
            other.suffix == null -> -1
            else -> compareSuffixes(suffix, other.suffix)
        }
    }

    private fun compareSuffixes(a: String, b: String): Int {
        val left = a.split('.', '-')
        val right = b.split('.', '-')
        for (i in 0 until minOf(left.size, right.size)) {
            val x = left[i].toLongOrNull()
            val y = right[i].toLongOrNull()
            val difference = if (x != null && y != null) x.compareTo(y) else left[i].compareTo(right[i])
            if (difference != 0) return difference
        }
        return left.size.compareTo(right.size)
    }

    /** The first version after all that begin with the first [count] numbers */
    fun next(count: Int): ComparableVersion {
        val head = numbers.take(count).let { it + List(count - it.size) { 0L } }
        return ComparableVersion(head.dropLast(1) + (head.last() + 1), "")
    }

    val size: Int get() = numbers.size

    companion object {
        /** @return null for whatever cannot be compared, like a snapshot or a version with two parts */
        fun parse(text: String): ComparableVersion? {
            val clean = text.trim().removePrefix("v").substringBefore('+')
            val numbers = clean.substringBefore('-').split('.').map { it.toLongOrNull() ?: return null }
            val suffix = if ('-' in clean) clean.substringAfter('-') else null
            //1.20.1-47.2.0 could be both the version of the game and of the mod
            if (suffix?.firstOrNull()?.isDigit() == true) return null
            return ComparableVersion(numbers, suffix)
        }
    }
}

/** What a mod says about the versions it works with. One of [texts] is enough */
@Serializable
data class VersionRule(val style: Style, val texts: List<String>) {
    enum class Style {
        /** >=1.20 <1.21, ~1.20.1, 1.20.x */
        FABRIC,

        /** [1.20,1.21) */
        MAVEN,

        /** 1.12 means 1.12.2 as well. Written by hand and often wrong */
        FAMILY
    }

    val isAny: Boolean get() = texts.isEmpty() || texts.any { it.isBlank() || it.trim() == "*" }

    /** @return null if that cannot be told */
    fun allows(version: String?): Boolean? {
        if (isAny) return true
        val parsed = ComparableVersion.parse(version ?: return null) ?: return null
        val answers = texts.map {
            when (style) {
                Style.FABRIC -> fabric(it, parsed)
                Style.MAVEN -> maven(it, parsed)
                Style.FAMILY -> family(it, parsed)
            }
        }
        return if (true in answers) true else if (null in answers) null else false
    }

    override fun toString(): String = texts.joinToString(" / ")

    private fun fabric(text: String, version: ComparableVersion): Boolean? {
        val terms = text.trim().replace(Regex("([<>=~^])\\s+"), "$1").split(Regex("\\s+"))
        val answers = terms.map { term ->
            val operator = Operators.firstOrNull(term::startsWith).orEmpty()
            val wanted = term.removePrefix(operator)
            if (wanted == "*") return@map true
            val open = Regex("^(\\d+(?:\\.\\d+)*)\\.[xX*](?:\\..*)?$").find(wanted)
            if (open != null) {
                val base = ComparableVersion.parse(open.groupValues[1] + "-") ?: return@map null
                return@map version >= base && version < base.next(base.size)
            }
            val target = ComparableVersion.parse(wanted) ?: return@map null
            when (operator) {
                ">=" -> version >= target
                "<=" -> version <= target
                ">" -> version > target
                "<" -> version < target
                "~" -> version >= target && version < target.next(minOf(2, target.size))
                "^" -> version >= target && version < target.next(1)
                else -> version.compareTo(target) == 0
            }
        }
        return if (false in answers) false else if (null in answers) null else true
    }

    private fun maven(text: String, version: ComparableVersion): Boolean? {
        val ranges = Regex("([\\[(])([^,\\])]*)(?:(,)([^\\])]*))?([\\])])").findAll(text).toList()
        //without brackets it is only a recommendation
        if (ranges.isEmpty()) return ComparableVersion.parse(text)?.let { version >= it }
        val answers = ranges.map { range ->
            val (open, from, comma, to, close) = range.destructured
            val lowest = from.trim().ifEmpty { null }?.let { ComparableVersion.parse(it) ?: return@map null }
            if (comma.isEmpty()) return@map lowest != null && version.compareTo(lowest) == 0
            val highest = to.trim().ifEmpty { null }?.let { ComparableVersion.parse(it) ?: return@map null }
            (lowest == null || if (open == "[") version >= lowest else version > lowest) &&
                    (highest == null || if (close == "]") version <= highest else version < highest)
        }
        return if (true in answers) true else if (null in answers) null else false
    }

    private fun family(text: String, version: ComparableVersion): Boolean? {
        if (Regex("[\\[(]").containsMatchIn(text)) return maven(text, version)
        val names = Regex("\\d+\\.\\d+").findAll(text).map { it.value }.toSet()
        if (names.isEmpty()) return null
        return names.any { name -> ComparableVersion.parse("$name-")!!.let { version >= it && version < it.next(2) } }
    }

    companion object {
        private val Operators = listOf(">=", "<=", ">", "<", "=", "~", "^")
        val Any = VersionRule(Style.FABRIC, listOf("*"))
    }
}

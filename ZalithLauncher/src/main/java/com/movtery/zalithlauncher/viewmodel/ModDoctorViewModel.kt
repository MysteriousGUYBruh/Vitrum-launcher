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

package com.movtery.zalithlauncher.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movtery.zalithlauncher.game.modcheck.AfterCrash
import com.movtery.zalithlauncher.game.modcheck.GameSetup
import com.movtery.zalithlauncher.game.modcheck.ModChange
import com.movtery.zalithlauncher.game.modcheck.ModCheck
import com.movtery.zalithlauncher.game.modcheck.ModFixer
import com.movtery.zalithlauncher.game.modcheck.ModHunt
import com.movtery.zalithlauncher.game.modcheck.ModHunter
import com.movtery.zalithlauncher.game.modcheck.ModIssue
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.VersionsManager
import com.movtery.zalithlauncher.path.GLOBAL_JSON
import com.movtery.zalithlauncher.setting.GameSettings
import com.movtery.zalithlauncher.ui.screens.content.elements.QuickPlay
import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "ModDoctor"

/** Nobody waits longer than this for a game that may be fine */
private const val LAUNCH_LIMIT_MILLIS = 6_000L

/** New files can need more files */
private const val MAX_FIX_ROUNDS = 5

sealed interface ModDoctorState {
    data object Hidden : ModDoctorState

    /** @param visible false for the short time in which most checks are done */
    data class Checking(val visible: Boolean) : ModDoctorState

    /**
     * @param working fixes are being made
     * @param stuck keys of issues that could not be fixed
     */
    data class Checked(
        val version: Version,
        val setup: GameSetup,
        val quickPlay: QuickPlay?,
        val issues: List<ModIssue>,
        val changes: List<ModChange> = emptyList(),
        val working: Boolean = false,
        val offline: Boolean = false,
        val stuck: Set<String> = emptySet()
    ) : ModDoctorState

    /** No mods, or a version that has none */
    data object NothingToCheck : ModDoctorState

    data class BeforeHunt(val version: Version, val mods: Int, val failed: Boolean = false) : ModDoctorState

    /** The player tells how the round went, or goes on with the next one */
    data class Hunting(val hunt: ModHunt) : ModDoctorState
    data class HuntOver(val hunt: ModHunt, val names: List<String>) : ModDoctorState
}

/** @param checked everything else that comes before a start has already been done */
data class PlayRequest(val version: Version, val quickPlay: QuickPlay?, val checked: Boolean)

/** Checks and repairs mods, and looks for the one that breaks the game */
class ModDoctorViewModel : ViewModel() {
    var state by mutableStateOf<ModDoctorState>(ModDoctorState.Hidden)
        private set

    private val _plays = Channel<PlayRequest>(Channel.BUFFERED)
    val plays = _plays.receiveAsFlow()

    private val _changed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Files in a mods folder are not what they were */
    val changed = _changed.asSharedFlow()

    private var job: Job? = null
    private var resumed = false

    private fun ignoredFile(version: Version) = File(version.getZalithVersionPath(), "ignored_mod_issues.json")

    private suspend fun ignored(version: Version): Set<String> = withContext(Dispatchers.IO) {
        runCatching { GLOBAL_JSON.decodeFromString<Set<String>>(ignoredFile(version).readText()) }.getOrDefault(emptySet())
    }

    /** Plays right away if nothing is wrong */
    fun beforeLaunch(version: Version, quickPlay: QuickPlay?) {
        if (state != ModDoctorState.Hidden) return
        val play = PlayRequest(version, quickPlay, checked = true)
        val setup = ModCheck.setupOf(version)
        if (!GameSettings.modCheckOnLaunch.getValue() || setup == null || setup.accepts.isEmpty()) {
            _plays.trySend(play)
            return
        }
        look {
            val issues = attempt { ModCheck.check(version, limitMillis = LAUNCH_LIMIT_MILLIS) }.orEmpty()
            val known = ignored(version)
            if (issues.none { it.certain && it.key !in known }) {
                state = ModDoctorState.Hidden
                _plays.trySend(play)
            } else {
                state = ModDoctorState.Checked(version, setup, quickPlay, issues)
            }
        }
    }

    fun check(version: Version, lacking: List<Pair<String, String>> = emptyList()) {
        val setup = ModCheck.setupOf(version)?.takeIf { it.accepts.isNotEmpty() }
        look {
            val any = withContext(Dispatchers.IO) { ModCheck.enabledMods(ModCheck.modsDirOf(version)).isNotEmpty() }
            state = if (setup == null || !any) ModDoctorState.NothingToCheck
            else ModDoctorState.Checked(version, setup, null, attempt { ModCheck.check(version, lacking) }.orEmpty())
        }
    }

    private fun look(action: suspend () -> Unit) {
        job?.cancel()
        state = ModDoctorState.Checking(visible = false)
        job = viewModelScope.launch {
            val slow = launch {
                delay(500L)
                state = ModDoctorState.Checking(visible = true)
            }
            try {
                action()
            } finally {
                slow.cancel()
            }
        }
    }

    /** A check that fails must never be what keeps the game from starting */
    private suspend fun <T> attempt(action: suspend () -> T): T? = try {
        action()
    } catch (e: IOException) {
        Logger.error(TAG, "Failed to check the mods", e)
        null
    } catch (e: IllegalArgumentException) {
        Logger.error(TAG, "Failed to check the mods", e)
        null
    }

    fun fixAll() {
        val start = (state as? ModDoctorState.Checked)?.takeIf { !it.working } ?: return
        val fixer = ModFixer(start.setup, ModCheck.modsDirOf(start.version))
        job = viewModelScope.launch {
            var now = start.copy(working = true, offline = false, stuck = emptySet())
            state = now
            for (round in 1..MAX_FIX_ROUNDS) {
                val open = now.issues.filter { it.certain && it.key !in now.stuck && it !is ModIssue.OldLoader }
                if (open.isEmpty()) break
                for (issue in open) {
                    val change = try {
                        withContext(Dispatchers.IO) {
                            fixer.fix(issue)
                            //the game does not run with these in any case
                                ?: (issue as? ModIssue.WrongGame ?: issue as? ModIssue.WrongLoader)
                                    ?.takeIf { fixer.turnOff(it.files) }
                                    ?.let { ModChange(ModChange.Kind.TURNED_OFF, nameOf(it)) }
                        }
                    } catch (e: IOException) {
                        Logger.warning(TAG, "Cannot reach Modrinth", e)
                        now = now.copy(offline = true)
                        null
                    }
                    if (now.offline) break
                    now = if (change == null) now.copy(stuck = now.stuck + issue.key) else now.copy(changes = now.changes + change)
                    state = now
                }
                now = now.copy(issues = attempt { ModCheck.check(now.version) }.orEmpty() + told(now.version, now.issues))
                state = now
                if (now.offline) break
            }
            state = now.copy(working = false)
            _changed.emit(Unit)
        }
    }

    /** What only the game knows is not found by checking again */
    private suspend fun told(version: Version, before: List<ModIssue>): List<ModIssue> {
        val mods = attempt { ModCheck.read(ModCheck.modsDirOf(version)) }.orEmpty()
        return before.filterIsInstance<ModIssue.Missing>().filter { issue ->
            val written = issue.mods.any { user -> user.parts.values.any { part -> part.needs.any { it.id == issue.id } } }
            !written && mods.none { issue.id in it.provides } && issue.mods.any { it in mods }
        }
    }

    private fun nameOf(issue: ModIssue): String = when (issue) {
        is ModIssue.WrongGame -> issue.mod.name
        is ModIssue.WrongLoader -> issue.mod.name
        else -> issue.files.joinToString()
    }

    fun turnOff(issue: ModIssue) {
        val start = (state as? ModDoctorState.Checked)?.takeIf { !it.working } ?: return
        val (files, names) = when (issue) {
            is ModIssue.Conflict -> listOf(issue.other.fileName) to issue.other.name
            is ModIssue.WrongDependency -> listOf(issue.mod.fileName) to issue.mod.name
            is ModIssue.Missing -> issue.files to issue.mods.joinToString { it.name }
            is ModIssue.OldLoader -> issue.files to issue.mods.joinToString { it.name }
            else -> issue.files to nameOf(issue)
        }
        job = viewModelScope.launch {
            state = start.copy(working = true)
            val done = withContext(Dispatchers.IO) { ModFixer(start.setup, ModCheck.modsDirOf(start.version)).turnOff(files) }
            val issues = attempt { ModCheck.check(start.version) }.orEmpty() + told(start.version, start.issues)
            state = start.copy(
                issues = issues,
                changes = if (done) start.changes + ModChange(ModChange.Kind.TURNED_OFF, names) else start.changes
            )
            _changed.emit(Unit)
        }
    }

    /** These issues are not mentioned again before a start */
    fun playAnyway() {
        val now = (state as? ModDoctorState.Checked)?.takeIf { !it.working } ?: return
        job = viewModelScope.launch {
            if (now.issues.isNotEmpty()) {
                val all = ignored(now.version) + now.issues.map { it.key }
                withContext(Dispatchers.IO) {
                    runCatching {
                        ignoredFile(now.version).apply { parentFile?.mkdirs() }.writeText(GLOBAL_JSON.encodeToString(all))
                    }.onFailure { Logger.warning(TAG, "Cannot remember what to ignore", it) }
                }
            }
            state = ModDoctorState.Hidden
            _plays.trySend(PlayRequest(now.version, now.quickPlay, checked = false))
        }
    }

    fun close() {
        job?.cancel()
        if ((state as? ModDoctorState.Checked)?.working == true) _changed.tryEmit(Unit)
        state = ModDoctorState.Hidden
    }

    fun offerHunt(version: Version) {
        job?.cancel()
        job = viewModelScope.launch {
            val mods = withContext(Dispatchers.IO) { ModCheck.enabledMods(ModCheck.modsDirOf(version)).size }
            state = if (mods == 0) ModDoctorState.NothingToCheck else ModDoctorState.BeforeHunt(version, mods)
        }
    }

    fun beginHunt() {
        val before = state as? ModDoctorState.BeforeHunt ?: return
        job = viewModelScope.launch {
            state = ModDoctorState.Checking(visible = true)
            val begun = attempt { ModHunter.begin(before.version) }
            if (begun == null) state = before.copy(failed = true) else playRound()
        }
    }

    /** @param broken whether the problem was there in the round that is over */
    fun answerHunt(broken: Boolean) {
        job = viewModelScope.launch {
            val hunt = ModHunter.answer(broken) ?: return@launch run { state = ModDoctorState.Hidden }
            if (hunt.outcome == null) playRound() else show(hunt)
        }
    }

    fun nextRound() {
        job = viewModelScope.launch { playRound() }
    }

    private suspend fun playRound() {
        val hunt = ModHunter.nextRound() ?: return run { state = ModDoctorState.Hidden }
        _changed.emit(Unit)
        if (hunt.outcome != null) return show(hunt)
        val version = VersionsManager.versions.value.firstOrNull { it.getVersionName() == hunt.version }
        if (version == null) {
            //the version is gone, so this can only end
            ModHunter.finish(turnOff = false)
            state = ModDoctorState.Hidden
            return
        }
        state = ModDoctorState.Hidden
        _plays.send(PlayRequest(version, null, checked = false))
    }

    private suspend fun show(hunt: ModHunt) {
        if (hunt.outcome == null) {
            state = ModDoctorState.Hunting(hunt)
            return
        }
        val version = VersionsManager.versions.value.firstOrNull { it.getVersionName() == hunt.version }
        val facts = version?.let { attempt { ModCheck.read(ModCheck.modsDirOf(it)) } }.orEmpty()
        state = ModDoctorState.HuntOver(hunt, hunt.suspects.map { file -> facts.firstOrNull { it.fileName == file }?.name ?: file })
    }

    /** Gives back all mods and worlds */
    fun endHunt(turnOff: Boolean) {
        job = viewModelScope.launch {
            state = ModDoctorState.Checking(visible = true)
            ModHunter.finish(turnOff)
            state = ModDoctorState.Hidden
            _changed.emit(Unit)
        }
    }

    /** With the launcher just opened: goes on where the last game ended */
    fun resume() {
        //also after Android has ended the launcher behind the game, just not after turning the phone
        if (resumed) return
        resumed = true
        viewModelScope.launch {
            val request = withContext(Dispatchers.IO) { AfterCrash.take() }
            val hunt = ModHunter.current()
            val versions = withTimeoutOrNull(30_000L) {
                combine(VersionsManager.versions, VersionsManager.isRefreshing) { all, busy -> all.takeIf { it.isNotEmpty() && !busy } }.first { it != null }
            }.orEmpty()
            if (hunt != null) {
                if (request?.action == AfterCrash.Action.NEXT_ROUND) playRound() else show(hunt)
                return@launch
            }
            ModHunter.tidy(versions.map { it.getGameDir() })
            val version = versions.firstOrNull { it.getVersionName() == request?.version } ?: return@launch
            when (request?.action) {
                AfterCrash.Action.PLAY -> _plays.send(PlayRequest(version, null, checked = false))
                AfterCrash.Action.CHECK_MODS -> check(version, request.missing)
                AfterCrash.Action.FIND_MOD -> offerHunt(version)
                else -> Unit
            }
        }
    }
}

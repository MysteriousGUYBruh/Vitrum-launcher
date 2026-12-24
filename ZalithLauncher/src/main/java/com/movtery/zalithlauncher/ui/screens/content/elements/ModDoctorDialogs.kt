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

package com.movtery.zalithlauncher.ui.screens.content.elements

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.modcheck.ModChange
import com.movtery.zalithlauncher.game.modcheck.ModFacts
import com.movtery.zalithlauncher.game.modcheck.ModHunt
import com.movtery.zalithlauncher.game.modcheck.ModIssue
import com.movtery.zalithlauncher.game.modcheck.VersionRule
import com.movtery.zalithlauncher.ui.components.AppDialog
import com.movtery.zalithlauncher.ui.components.DialogSurface
import com.movtery.zalithlauncher.ui.components.ProgressDialog
import com.movtery.zalithlauncher.ui.components.fadeEdge
import com.movtery.zalithlauncher.ui.components.verticalScrollWithBar
import com.movtery.zalithlauncher.ui.theme.cardColor
import com.movtery.zalithlauncher.ui.theme.onCardColor
import com.movtery.zalithlauncher.viewmodel.ModDoctorState
import com.movtery.zalithlauncher.viewmodel.ModDoctorViewModel

/** More names than this only get counted */
private const val MAX_NAMES = 3

@Composable
fun ModDoctorDialogs(doctor: ModDoctorViewModel) {
    when (val state = doctor.state) {
        is ModDoctorState.Hidden -> Unit
        is ModDoctorState.Checking -> if (state.visible) ProgressDialog(title = stringResource(R.string.mod_check_running))
        is ModDoctorState.NothingToCheck -> DoctorDialog(
            title = stringResource(R.string.mod_check_title),
            onDismiss = doctor::close,
            buttons = { TextButton(onClick = doctor::close) { Text(stringResource(R.string.generic_confirm)) } }
        ) {
            Text(stringResource(R.string.mod_check_nothing))
        }
        is ModDoctorState.Checked -> ModCheckDialog(
            state = state,
            onFixAll = doctor::fixAll,
            onTurnOff = doctor::turnOff,
            onPlay = doctor::playAnyway,
            onHunt = { doctor.offerHunt(state.version) },
            onClose = doctor::close
        )
        is ModDoctorState.BeforeHunt -> BeforeHuntDialog(state, onStart = doctor::beginHunt, onClose = doctor::close)
        is ModDoctorState.Hunting -> HuntingDialog(
            hunt = state.hunt,
            onAnswer = doctor::answerHunt,
            onNext = doctor::nextRound,
            onStop = { doctor.endHunt(turnOff = false) }
        )
        is ModDoctorState.HuntOver -> HuntOverDialog(state, onEnd = doctor::endHunt)
    }
}

@Composable
private fun DoctorDialog(
    title: String,
    onDismiss: () -> Unit,
    dismissible: Boolean = true,
    buttons: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    AppDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = dismissible,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(modifier = Modifier.padding(12.dp), contentAlignment = Alignment.Center) {
            DialogSurface(
                modifier = Modifier.widthIn(max = 560.dp),
                shape = MaterialTheme.shapes.extraLarge,
                color = cardColor(false),
                contentColor = onCardColor(),
                shadowElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(text = title, style = MaterialTheme.typography.titleLarge)
                    val scroll = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                            .fadeEdge(state = scroll)
                            .verticalScrollWithBar(state = scroll),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        content = content
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                    ) {
                        buttons()
                    }
                }
            }
        }
    }
}

@Composable
internal fun ModCheckDialog(
    state: ModDoctorState.Checked,
    onFixAll: () -> Unit,
    onTurnOff: (ModIssue) -> Unit,
    onPlay: () -> Unit,
    onHunt: () -> Unit,
    onClose: () -> Unit
) {
    val fine = state.issues.none { it.certain }
    val fixable = state.issues.any { it.certain && it !is ModIssue.OldLoader && it.key !in state.stuck } || state.offline
    DoctorDialog(
        title = if (fine) stringResource(if (state.issues.isEmpty()) R.string.mod_check_fine else R.string.mod_check_fine_unsure)
        else state.issues.count { it.certain }.let { pluralStringResource(R.plurals.mod_check_problems, it, it) },
        onDismiss = onClose,
        buttons = {
            TextButton(onClick = onClose) { Text(stringResource(R.string.generic_close)) }
            if (!state.working) {
                if (!fine || state.changes.isEmpty()) TextButton(onClick = onHunt) { Text(stringResource(R.string.mod_hunt_button)) }
                if (fine) {
                    Button(onClick = onPlay) { Text(stringResource(R.string.mod_check_play)) }
                } else {
                    TextButton(onClick = onPlay) { Text(stringResource(R.string.mod_check_play_anyway)) }
                    if (fixable) Button(onClick = onFixAll) { Text(stringResource(R.string.mod_check_fix_all)) }
                }
            }
        }
    ) {
        if (state.working) {
            Text(stringResource(R.string.mod_check_fixing), style = MaterialTheme.typography.bodyMedium)
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        state.changes.forEach { ChangeRow(it) }
        if (state.offline) Text(
            text = stringResource(R.string.mod_check_offline),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error
        )
        if (state.issues.isEmpty() && state.changes.isEmpty()) Text(stringResource(R.string.mod_check_fine_text), style = MaterialTheme.typography.bodyMedium)
        val (certain, unsure) = state.issues.partition { it.certain }
        certain.forEach { IssueRow(it, state, onTurnOff) }
        if (unsure.isNotEmpty()) {
            Text(
                text = stringResource(R.string.mod_check_unsure),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = 4.dp)
            )
            unsure.forEach { IssueRow(it, state, onTurnOff) }
        }
    }
}

@Composable
private fun ChangeRow(change: ModChange) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painter = painterResource(R.drawable.ic_check),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Text(
            text = stringResource(
                when (change.kind) {
                    ModChange.Kind.ADDED -> R.string.mod_check_added
                    ModChange.Kind.REPLACED -> R.string.mod_check_replaced
                    ModChange.Kind.TURNED_OFF -> R.string.mod_check_turned_off
                },
                change.name
            ),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun names(mods: List<ModFacts>): String =
    if (mods.size <= MAX_NAMES) mods.joinToString { it.name }
    else pluralStringResource(R.plurals.mod_check_and_more, mods.size - MAX_NAMES, mods.take(MAX_NAMES).joinToString { it.name }, mods.size - MAX_NAMES)

/** Signs that mean something to the author of a mod, and nothing to the player */
private fun VersionRule.readable(): String = texts.joinToString(" / ") { it.replace(Regex("-(?=\\s|$)"), "").trim() }

@Composable
private fun IssueRow(issue: ModIssue, state: ModDoctorState.Checked, onTurnOff: (ModIssue) -> Unit) {
    val loader = state.setup.loader.displayName
    val (title, detail) = when (issue) {
        is ModIssue.WrongGame -> stringResource(R.string.mod_check_wrong_game, issue.mod.name) to
                stringResource(R.string.mod_check_wrong_game_detail, issue.wants, state.setup.minecraft)
        is ModIssue.WrongLoader -> stringResource(R.string.mod_check_wrong_loader, issue.mod.name) to
                stringResource(R.string.mod_check_wrong_loader_detail, issue.mod.parts.keys.map { it.label }.distinct().joinToString("/"), loader)
        is ModIssue.OldLoader -> stringResource(R.string.mod_check_old_loader, loader) to
                stringResource(R.string.mod_check_old_loader_detail, names(issue.mods), loader, issue.wants, state.setup.loaderVersion.orEmpty())
        is ModIssue.Missing -> stringResource(R.string.mod_check_missing, issue.id) to stringResource(R.string.mod_check_missing_detail, names(issue.mods)) +
                if (issue.wants.isAny) "" else " (${issue.wants.readable()})"
        is ModIssue.WrongDependency -> stringResource(R.string.mod_check_wrong_version, issue.other.name) to
                stringResource(R.string.mod_check_wrong_version_detail, issue.mod.name, issue.wants.readable(), issue.has)
        is ModIssue.Conflict -> stringResource(R.string.mod_check_conflict, issue.mod.name, issue.other.name) to stringResource(R.string.mod_check_conflict_detail)
        is ModIssue.Duplicate -> stringResource(R.string.mod_check_duplicate, issue.keep.name) to stringResource(R.string.mod_check_duplicate_detail, issue.keep.fileName)
    }
    //without these the rest would run
    val off = when (issue) {
        is ModIssue.WrongGame -> listOf(issue.mod)
        is ModIssue.WrongLoader -> listOf(issue.mod)
        is ModIssue.OldLoader -> issue.mods
        is ModIssue.Missing -> issue.mods
        is ModIssue.WrongDependency -> listOf(issue.mod)
        is ModIssue.Conflict -> listOf(issue.other)
        is ModIssue.Duplicate -> issue.extra
    }
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(
            painter = painterResource(if (issue.certain) R.drawable.ic_warning_filled else R.drawable.ic_info_outlined),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = if (issue.certain) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(text = detail, style = MaterialTheme.typography.bodySmall)
            if (issue.key in state.stuck) Text(
                text = stringResource(R.string.mod_check_stuck),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        if (off.isNotEmpty()) TextButton(
            onClick = { onTurnOff(issue) },
            enabled = !state.working,
            modifier = Modifier.widthIn(max = 180.dp)
        ) {
            Text(
                text = if (off.size == 1) stringResource(R.string.mod_check_turn_off, off.single().name)
                else pluralStringResource(R.plurals.mod_check_turn_off_some, off.size, off.size),
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
internal fun BeforeHuntDialog(state: ModDoctorState.BeforeHunt, onStart: () -> Unit, onClose: () -> Unit) {
    val rounds = ModHunt(state.version.getVersionName(), List(state.mods) { it.toString() }).roundsLeft + 1
    DoctorDialog(
        title = stringResource(R.string.mod_hunt_title),
        onDismiss = onClose,
        buttons = {
            TextButton(onClick = onClose) { Text(stringResource(R.string.generic_cancel)) }
            Button(onClick = onStart) { Text(stringResource(R.string.mod_hunt_start)) }
        }
    ) {
        if (state.failed) Text(stringResource(R.string.mod_hunt_failed), color = MaterialTheme.colorScheme.error)
        Text(pluralStringResource(R.plurals.mod_hunt_text, rounds, state.mods, rounds), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.mod_hunt_each_round), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.mod_hunt_worlds), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun huntProgress(hunt: ModHunt): String = pluralStringResource(
    R.plurals.mod_hunt_progress, hunt.roundsLeft, hunt.round, hunt.testing.orEmpty().size, hunt.all.size, hunt.roundsLeft
)

@Composable
internal fun HuntingDialog(hunt: ModHunt, onAnswer: (broken: Boolean) -> Unit, onNext: () -> Unit, onStop: () -> Unit) {
    DoctorDialog(
        title = stringResource(if (hunt.waiting) R.string.mod_hunt_question else R.string.mod_hunt_title),
        onDismiss = {},
        //mods and worlds only come back through one of these buttons
        dismissible = false,
        buttons = {
            TextButton(onClick = onStop) { Text(stringResource(R.string.mod_hunt_stop)) }
            if (hunt.waiting) {
                Button(onClick = { onAnswer(true) }) { Text(stringResource(R.string.mod_hunt_broken)) }
                Button(onClick = { onAnswer(false) }) { Text(stringResource(R.string.mod_hunt_worked)) }
            } else {
                Button(onClick = onNext) { Text(stringResource(R.string.mod_hunt_next)) }
            }
        }
    ) {
        Text(huntProgress(hunt), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.mod_hunt_worlds_away), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun HuntOverDialog(state: ModDoctorState.HuntOver, onEnd: (turnOff: Boolean) -> Unit) {
    val found = state.hunt.outcome == ModHunt.Outcome.FOUND
    DoctorDialog(
        title = when (state.hunt.outcome) {
            ModHunt.Outcome.FOUND -> stringResource(R.string.mod_hunt_found, state.names.joinToString())
            ModHunt.Outcome.NOT_A_MOD -> stringResource(R.string.mod_hunt_not_a_mod)
            else -> stringResource(R.string.mod_hunt_combination)
        },
        onDismiss = {},
        dismissible = false,
        buttons = {
            if (found) {
                TextButton(onClick = { onEnd(false) }) { Text(stringResource(R.string.mod_hunt_keep_on)) }
                Button(onClick = { onEnd(true) }) { Text(stringResource(R.string.mod_hunt_leave_off)) }
            } else {
                Button(onClick = { onEnd(false) }) { Text(stringResource(R.string.generic_confirm)) }
            }
        }
    ) {
        Text(
            text = stringResource(
                when (state.hunt.outcome) {
                    ModHunt.Outcome.FOUND -> R.string.mod_hunt_found_text
                    ModHunt.Outcome.NOT_A_MOD -> R.string.mod_hunt_not_a_mod_text
                    else -> R.string.mod_hunt_combination_text
                }
            ),
            style = MaterialTheme.typography.bodyMedium
        )
        if (found) Text(stringResource(R.string.mod_off_world_note), style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.mod_hunt_all_back), style = MaterialTheme.typography.bodySmall)
    }
}

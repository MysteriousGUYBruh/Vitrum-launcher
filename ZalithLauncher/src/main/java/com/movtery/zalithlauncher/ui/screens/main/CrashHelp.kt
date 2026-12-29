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

package com.movtery.zalithlauncher.ui.screens.main

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.booster.TurboMode
import com.movtery.zalithlauncher.game.modcheck.AfterCrash
import com.movtery.zalithlauncher.game.modcheck.CrashCause
import com.movtery.zalithlauncher.game.modcheck.CrashDoctor
import com.movtery.zalithlauncher.game.modcheck.CrashFinding
import com.movtery.zalithlauncher.game.modcheck.GameSetup
import com.movtery.zalithlauncher.game.modcheck.GeminiCrashAnalysis
import com.movtery.zalithlauncher.game.modcheck.ModCheck
import com.movtery.zalithlauncher.game.modcheck.ModFixer
import com.movtery.zalithlauncher.game.modcheck.ModHunt
import com.movtery.zalithlauncher.game.modcheck.ModHunter
import com.movtery.zalithlauncher.game.multirt.RuntimesManager
import com.movtery.zalithlauncher.game.renderer.Renderers
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.setting.GameSettings
import com.movtery.zalithlauncher.ui.screens.content.elements.huntProgress
import com.movtery.zalithlauncher.utils.platform.bytesToMB
import com.movtery.zalithlauncher.utils.platform.getMaxMemoryForSettings
import com.movtery.zalithlauncher.utils.platform.getTotalMemory
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What can be done with one tap */
sealed interface CrashFix {
    data class TurnOff(val files: List<String>, val name: String) : CrashFix
    data class Memory(val megabytes: Int) : CrashFix
    data class Java(val version: String, val runtime: String) : CrashFix
    data class RemoveArgument(val option: String) : CrashFix
    data class Renderer(val id: String, val name: String) : CrashFix
    data object TurboOff : CrashFix
    data object CheckMods : CrashFix
    data object FindMod : CrashFix
}

/**
 * @param memory what the game was given, in MB
 * @param renderer name of the renderer
 * @param hunt the search for a bad mod that this start belongs to
 */
data class CrashHelp(
    val version: Version,
    val finding: CrashFinding,
    val fixes: List<CrashFix>,
    val memory: Int,
    val renderer: String,
    val hunt: ModHunt?,
    val log: File
)

object CrashHelper {
    suspend fun look(context: Context, version: Version, log: File): CrashHelp = withContext(Dispatchers.IO) {
        val finding = CrashDoctor.diagnose(log, version.getGameDir())
        val hunt = ModHunter.current()?.takeIf { it.version == version.getVersionName() }
            ?.let { ModHunter.crashed(finding, CrashDoctor.readEnd(log)) }
        //the log also knows the ones that come from another app
        val used = log.useLines { lines -> lines.take(300).firstNotNullOfOrNull { Regex("Renderer: (.+)").find(it)?.groupValues?.get(1) } }
        val memory = version.getRamAllocation(context)
        Renderers.init()
        val renderers = Renderers.getRenderers()
        val renderer = renderers.firstOrNull { it.getUniqueIdentifier() == version.getRenderer() } ?: renderers.last()
        val mods = ModCheck.enabledMods(ModCheck.modsDirOf(version)).size
        CrashHelp(version, finding, fixes(context, version, finding, memory, renderer.getUniqueIdentifier(), mods), memory, used ?: renderer.getRendererName(), hunt, log)
    }

    private fun fixes(context: Context, version: Version, finding: CrashFinding, memory: Int, renderer: String, mods: Int): List<CrashFix> = buildList {
        val total = getTotalMemory(context).bytesToMB().toInt()
        when (finding.cause) {
            CrashCause.MISSING_MOD, CrashCause.WRONG_MOD_VERSION, CrashCause.DUPLICATE_MOD, CrashCause.INCOMPATIBLE_MODS -> add(CrashFix.CheckMods)
            CrashCause.OUT_OF_MEMORY -> {
                //Android ends the game once it takes much more than this
                val most = minOf(getMaxMemoryForSettings(context), total * 6 / 10)
                val more = minOf(maxOf(memory + 512, memory * 3 / 2), most) / 64 * 64
                if (more >= memory + 128) add(CrashFix.Memory(more))
            }
            CrashCause.TOO_MUCH_MEMORY -> {
                val less = minOf(memory * 2 / 3, total * 4 / 10).coerceAtLeast(768) / 64 * 64
                if (less < memory) add(CrashFix.Memory(less))
            }
            CrashCause.WRONG_JAVA -> {
                val needs = finding.details[0]
                RuntimesManager.getCompatibleJreName(needs.toInt())?.let { add(CrashFix.Java(needs, it)) }
            }
            CrashCause.BAD_ARGUMENT -> {
                val option = finding.details[0]
                if (option in version.getJvmArgs() || option in GameSettings.jvmArgs.getValue()) add(CrashFix.RemoveArgument(option))
            }
            CrashCause.BROKEN_FILE, CrashCause.MOD -> add(CrashFix.TurnOff(finding.files, finding.details.first()))
            CrashCause.RENDERER -> {
                val all = Renderers.getRenderers()
                val next = all[(all.indexOfFirst { it.getUniqueIdentifier() == renderer } + 1) % all.size]
                if (next.getUniqueIdentifier() != renderer) add(CrashFix.Renderer(next.getUniqueIdentifier(), next.getRendererName()))
            }
            CrashCause.UNKNOWN -> if (mods > 0) add(CrashFix.CheckMods)
            CrashCause.CLOSED, CrashCause.NO_SPACE, CrashCause.WORLD -> Unit
        }
        if (finding.cause in turboSuspects && TurboMode.isOn) add(0, CrashFix.TurboOff)
        val maybeMod = finding.cause in setOf(CrashCause.MOD, CrashCause.UNKNOWN, CrashCause.RENDERER, CrashCause.INCOMPATIBLE_MODS, CrashCause.WORLD)
        if (maybeMod && mods > 1) add(CrashFix.FindMod)
        if (!GameSettings.modCheck.getValue()) removeAll(setOf(CrashFix.CheckMods, CrashFix.FindMod))
    }

    /** What turbo mode can be to blame for, and where trying without it costs the least */
    private val turboSuspects = setOf(CrashCause.UNKNOWN, CrashCause.RENDERER, CrashCause.MOD)

    /** @return what the launcher has to do next, null if it did not work */
    suspend fun apply(help: CrashHelp, fix: CrashFix): AfterCrash? = withContext(Dispatchers.IO) {
        val version = help.version
        val name = version.getVersionName()
        val config = version.getVersionConfig()
        val done = when (fix) {
            is CrashFix.TurnOff -> ModCheck.setupOf(version)?.let { turnOff(it, version, fix.files) } ?: false
            is CrashFix.Memory -> runCatching { config.ramAllocation = fix.megabytes; config.saveWithThrowable() }.isSuccess
            is CrashFix.Java -> runCatching { config.javaRuntime = fix.runtime; config.saveWithThrowable() }.isSuccess
            is CrashFix.Renderer -> runCatching { config.renderer = fix.id; config.saveWithThrowable() }.isSuccess
            is CrashFix.RemoveArgument -> runCatching {
                config.jvmArgs = without(config.jvmArgs, fix.option)
                config.saveWithThrowable()
                GameSettings.jvmArgs.save(without(GameSettings.jvmArgs.getValue(), fix.option))
            }.isSuccess
            CrashFix.TurboOff -> {
                GameSettings.turboMode.save(false)
                true
            }
            CrashFix.CheckMods -> return@withContext AfterCrash(AfterCrash.Action.CHECK_MODS, name, help.finding.missing)
            CrashFix.FindMod -> return@withContext AfterCrash(AfterCrash.Action.FIND_MOD, name)
        }
        if (done) AfterCrash(AfterCrash.Action.PLAY, name) else null
    }

    private fun turnOff(setup: GameSetup, version: Version, files: List<String>) = ModFixer(setup, ModCheck.modsDirOf(version)).turnOff(files)

    internal fun without(arguments: String, option: String): String =
        arguments.split(Regex("\\s+")).filter { it.isNotEmpty() && option !in it }.joinToString(" ")
}

/** Top of the crash page: what happened, in words that need no knowledge of Java */
@Composable
fun CrashHelpContent(
    help: CrashHelp?,
    failed: Boolean = false,
    onFix: (CrashFix) -> Unit,
    onHuntNext: () -> Unit,
    onHuntAnswer: (broken: Boolean) -> Unit,
    onHuntStop: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when {
            help == null -> {
                Text(stringResource(R.string.crash_help_looking), style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            help.hunt != null -> HuntRound(help.hunt, onHuntNext, onHuntAnswer, onHuntStop)
            else -> Reason(help, onFix)
        }
        if (help != null && help.hunt == null) AiAnalysis(help)
        if (failed) Text(
            text = stringResource(R.string.crash_help_failed),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error
        )
        HorizontalDivider()
    }
}

@Composable
private fun HuntRound(hunt: ModHunt, onNext: () -> Unit, onAnswer: (Boolean) -> Unit, onStop: () -> Unit) {
    val over = hunt.outcome != null
    Text(
        text = stringResource(
            when {
                hunt.waiting -> R.string.mod_hunt_question
                over -> R.string.mod_hunt_done
                else -> R.string.mod_hunt_noted
            }
        ),
        style = MaterialTheme.typography.titleLarge
    )
    if (!over) Text(huntProgress(hunt), style = MaterialTheme.typography.bodyMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (hunt.waiting) {
            Button(onClick = { onAnswer(true) }) { Text(stringResource(R.string.mod_hunt_broken)) }
            Button(onClick = { onAnswer(false) }) { Text(stringResource(R.string.mod_hunt_worked)) }
        } else {
            Button(onClick = onNext) { Text(stringResource(if (over) R.string.mod_hunt_show else R.string.mod_hunt_next)) }
        }
        if (!over) TextButton(onClick = onStop) { Text(stringResource(R.string.mod_hunt_stop)) }
    }
}

@Composable
private fun Reason(help: CrashHelp, onFix: (CrashFix) -> Unit) {
    val details = help.finding.details
    fun detail(index: Int) = details.getOrElse(index) { "?" }
    val (title, text) = when (help.finding.cause) {
        CrashCause.CLOSED -> stringResource(R.string.crash_help_closed) to stringResource(R.string.crash_help_closed_text)
        CrashCause.MISSING_MOD -> stringResource(R.string.crash_help_missing) to stringResource(R.string.crash_help_missing_text, detail(0), detail(1))
        CrashCause.WRONG_MOD_VERSION -> stringResource(R.string.crash_help_versions) to stringResource(R.string.crash_help_versions_text, detail(0), detail(1), detail(2), detail(3))
        CrashCause.DUPLICATE_MOD -> stringResource(R.string.crash_help_duplicate) to stringResource(R.string.crash_help_duplicate_text)
        CrashCause.INCOMPATIBLE_MODS -> stringResource(R.string.crash_help_conflict) to stringResource(R.string.crash_help_conflict_text, detail(0), detail(1))
        CrashCause.OUT_OF_MEMORY -> stringResource(R.string.crash_help_memory) to stringResource(R.string.crash_help_memory_text, help.memory) +
                if (help.fixes.any { it is CrashFix.Memory }) "" else " " + stringResource(R.string.crash_help_memory_most)
        CrashCause.TOO_MUCH_MEMORY -> stringResource(R.string.crash_help_less_memory) to stringResource(R.string.crash_help_less_memory_text, help.memory)
        CrashCause.NO_SPACE -> stringResource(R.string.crash_help_space) to stringResource(R.string.crash_help_space_text)
        CrashCause.WRONG_JAVA -> stringResource(R.string.crash_help_java) to stringResource(R.string.crash_help_java_text, detail(0), detail(1)) +
                if (help.fixes.any { it is CrashFix.Java }) "" else " " + stringResource(R.string.crash_help_java_missing, detail(0))
        CrashCause.BAD_ARGUMENT -> stringResource(R.string.crash_help_argument) to stringResource(R.string.crash_help_argument_text, detail(0))
        CrashCause.BROKEN_FILE -> stringResource(R.string.crash_help_broken) to stringResource(R.string.crash_help_broken_text, detail(0))
        CrashCause.MOD -> stringResource(R.string.crash_help_mod, detail(0)) to stringResource(R.string.crash_help_mod_text)
        CrashCause.WORLD -> stringResource(R.string.crash_help_world) to
                (details.firstOrNull()?.let { stringResource(R.string.crash_help_world_what, it) + " " }.orEmpty() + stringResource(R.string.crash_help_world_text))
        CrashCause.RENDERER -> stringResource(R.string.crash_help_renderer) to stringResource(R.string.crash_help_renderer_text, help.renderer)
        CrashCause.UNKNOWN -> stringResource(R.string.crash_help_unknown) to stringResource(
            if (CrashFix.CheckMods !in help.fixes) R.string.crash_help_unknown_text else R.string.crash_help_unknown_mods
        )
    }
    Text(text = title, style = MaterialTheme.typography.titleLarge)
    Text(text = text, style = MaterialTheme.typography.bodyMedium)
    if (help.fixes.any { it is CrashFix.TurnOff } && help.finding.cause == CrashCause.MOD) {
        Text(stringResource(R.string.mod_off_world_note), style = MaterialTheme.typography.bodySmall)
    }
    if (CrashFix.TurboOff in help.fixes) {
        Text(stringResource(R.string.turbo_crash_note), style = MaterialTheme.typography.bodyMedium)
    }
    if (help.fixes.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        help.fixes.forEachIndexed { index, fix ->
            val label = when (fix) {
                is CrashFix.TurnOff -> stringResource(R.string.crash_help_fix_off, fix.name)
                is CrashFix.Memory -> stringResource(R.string.crash_help_fix_memory, fix.megabytes)
                is CrashFix.Java -> stringResource(R.string.crash_help_fix_java, fix.version)
                is CrashFix.RemoveArgument -> stringResource(R.string.crash_help_fix_argument)
                is CrashFix.Renderer -> stringResource(R.string.crash_help_fix_renderer, fix.name)
                CrashFix.TurboOff -> stringResource(R.string.turbo_crash_off)
                CrashFix.CheckMods -> stringResource(if (help.finding.cause == CrashCause.UNKNOWN) R.string.mod_check_button else R.string.crash_help_fix_mods)
                CrashFix.FindMod -> stringResource(R.string.mod_hunt_button)
            }
            if (index == 0) Button(onClick = { onFix(fix) }) { Text(label) } else TextButton(onClick = { onFix(fix) }) { Text(label) }
        }
    }
}

/** Optional AI read of the crash. Only appears when a Gemini key is set up, and only sends on a tap. */
@Composable
private fun AiAnalysis(help: CrashHelp) {
    if (!GeminiCrashAnalysis.isAvailable()) return
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<GeminiCrashAnalysis.Result?>(null) }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when (val shown = result) {
            null -> {
                Text(
                    text = stringResource(R.string.crash_ai_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    enabled = !loading,
                    onClick = {
                        loading = true
                        scope.launch {
                            result = GeminiCrashAnalysis.analyze(help.log, help.finding)
                            loading = false
                        }
                    }
                ) { Text(stringResource(R.string.crash_ai_button)) }
                if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            is GeminiCrashAnalysis.Result.Answer -> {
                Text(stringResource(R.string.crash_ai_title), style = MaterialTheme.typography.titleMedium)
                SelectionContainer {
                    Text(text = shown.text, style = MaterialTheme.typography.bodyMedium)
                }
                TextButton(onClick = { result = null }) { Text(stringResource(R.string.crash_ai_again)) }
            }
            is GeminiCrashAnalysis.Result.Failed -> {
                Text(
                    text = aiError(shown.reason),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
                TextButton(onClick = { result = null }) { Text(stringResource(R.string.crash_ai_again)) }
            }
        }
    }
}

@Composable
private fun aiError(reason: GeminiCrashAnalysis.Reason): String = stringResource(
    when (reason) {
        GeminiCrashAnalysis.Reason.NO_KEY -> R.string.crash_ai_error_no_key
        GeminiCrashAnalysis.Reason.BAD_KEY -> R.string.crash_ai_error_bad_key
        GeminiCrashAnalysis.Reason.RATE_LIMIT -> R.string.crash_ai_error_rate
        GeminiCrashAnalysis.Reason.OFFLINE -> R.string.crash_ai_error_offline
        GeminiCrashAnalysis.Reason.EMPTY -> R.string.crash_ai_error_empty
        GeminiCrashAnalysis.Reason.UNKNOWN -> R.string.crash_ai_error_unknown
    }
)

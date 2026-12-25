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

import com.movtery.zalithlauncher.BuildKeys
import com.movtery.zalithlauncher.path.GLOBAL_JSON
import com.movtery.zalithlauncher.path.createOkHttpClientBuilder
import com.movtery.zalithlauncher.path.createRequestBuilder
import com.movtery.zalithlauncher.setting.LauncherSettings
import com.movtery.zalithlauncher.utils.network.ApiKeyCheck
import com.movtery.zalithlauncher.utils.network.cleanApiKey
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Sends a crash log to Google's Gemini and reads back a plain-language explanation.
 *
 * This never runs on its own: the crash page offers a button, and only a tap sends
 * anything. The log then leaves the phone to Google, so the user is told as much
 * before they choose. The offline [CrashDoctor] still answers for free either way.
 */
object GeminiCrashAnalysis {
    /** Easy to swap if Google retires it; any model that serves generateContent works */
    private const val MODEL = "gemini-3.8-flash"
    private const val ENDPOINT =
        "https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent"

    /** What the crash page shows */
    sealed interface Result {
        data class Answer(val text: String) : Result
        data class Failed(val reason: Reason) : Result
    }

    enum class Reason { NO_KEY, BAD_KEY, RATE_LIMIT, OFFLINE, EMPTY, UNKNOWN }

    /** The user's own key wins over the one of this build. Empty if there is none. */
    fun apiKey(): String =
        cleanApiKey(LauncherSettings.geminiApiKey.getValue())
            .ifEmpty { cleanApiKey(BuildKeys.GEMINI_API) }

    /** Whether the button can be shown at all */
    fun isAvailable(): Boolean = apiKey().isNotEmpty()

    /** Tries a tiny request so the settings dialog can tell the user if their key works */
    suspend fun checkKey(key: String): ApiKeyCheck = withContext(Dispatchers.IO) {
        val clean = cleanApiKey(key)
        if (clean.isEmpty()) return@withContext ApiKeyCheck.UNREACHABLE
        val payload = buildJsonObject {
            putJsonArray("contents") {
                addJsonObject { putJsonArray("parts") { addJsonObject { put("text", "ping") } } }
            }
        }
        runCatching {
            val request = createRequestBuilder(ENDPOINT, payload.toString().toRequestBody("application/json".toMediaType()))
                .header("Accept", "application/json")
                .header("x-goog-api-key", clean)
                .build()
            createOkHttpClientBuilder().build().newCall(request).execute().use { response ->
                when {
                    response.isSuccessful -> ApiKeyCheck.VALID
                    response.code == 400 || response.code == 401 || response.code == 403 -> ApiKeyCheck.REJECTED
                    else -> ApiKeyCheck.UNREACHABLE
                }
            }
        }.getOrDefault(ApiKeyCheck.UNREACHABLE)
    }

    suspend fun analyze(log: File, finding: CrashFinding): Result = withContext(Dispatchers.IO) {
        val key = apiKey()
        if (key.isEmpty()) return@withContext Result.Failed(Reason.NO_KEY)

        val prompt = buildPrompt(finding, CrashDoctor.readEnd(log))
        val payload = buildJsonObject {
            putJsonArray("contents") {
                addJsonObject {
                    putJsonArray("parts") {
                        addJsonObject { put("text", prompt) }
                    }
                }
            }
            putJsonObject("generationConfig") {
                put("temperature", 0.2)
                put("maxOutputTokens", 700)
            }
        }
        val body = payload.toString().toRequestBody("application/json".toMediaType())

        runCatching {
            val request = createRequestBuilder(ENDPOINT, body)
                .header("Accept", "application/json")
                .header("x-goog-api-key", key)
                .build()
            createOkHttpClientBuilder().build().newCall(request).execute().use { response ->
                when {
                    response.isSuccessful -> parse(response.body?.string())
                    response.code == 400 || response.code == 401 || response.code == 403 ->
                        Result.Failed(Reason.BAD_KEY)
                    response.code == 429 -> Result.Failed(Reason.RATE_LIMIT)
                    else -> Result.Failed(Reason.UNKNOWN)
                }
            }
        }.getOrElse { throwable ->
            if (throwable is IOException) Result.Failed(Reason.OFFLINE)
            else Result.Failed(Reason.UNKNOWN)
        }
    }

    private fun parse(json: String?): Result {
        if (json.isNullOrBlank()) return Result.Failed(Reason.EMPTY)
        val text = runCatching {
            GLOBAL_JSON.parseToJsonElement(json).jsonObject["candidates"]
                ?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("content")?.jsonObject
                ?.get("parts")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("text")?.jsonPrimitive?.content
        }.getOrNull()?.trim()
        return if (text.isNullOrEmpty()) Result.Failed(Reason.EMPTY) else Result.Answer(text)
    }

    private fun buildPrompt(finding: CrashFinding, logTail: String): String = buildString {
        appendLine("You are helping a player who runs Minecraft: Java Edition on an Android phone through a launcher.")
        appendLine("Their game crashed. Read the log and explain, in plain language a non-programmer understands:")
        appendLine("1) what went wrong, 2) the most likely cause, 3) clear steps to fix it.")
        appendLine("Be concise (under 180 words). Do not invent mod names or versions that are not in the log.")
        appendLine("A rule-based check already guessed the cause is: ${finding.cause}.")
        if (finding.details.isNotEmpty()) appendLine("Related details: ${finding.details.joinToString(", ")}.")
        appendLine()
        appendLine("--- crash log (tail) ---")
        append(logTail.takeLast(12_000))
    }
}

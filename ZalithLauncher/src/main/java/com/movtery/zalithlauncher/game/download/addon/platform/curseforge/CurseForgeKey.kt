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

package com.movtery.zalithlauncher.game.download.addon.platform.curseforge

import com.movtery.zalithlauncher.BuildKeys
import com.movtery.zalithlauncher.path.HOST_CURSEFORGE_API
import com.movtery.zalithlauncher.path.createOkHttpClientBuilder
import com.movtery.zalithlauncher.path.createRequestBuilder
import com.movtery.zalithlauncher.setting.LauncherSettings
import com.movtery.zalithlauncher.utils.network.ApiKeyCheck
import com.movtery.zalithlauncher.utils.network.cleanApiKey
import io.ktor.client.plugins.ResponseException
import io.ktor.client.statement.request
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val HEADER_CURSEFORGE_KEY = "x-api-key"

/** Where CurseForge explains how to apply for a key */
const val URL_CURSEFORGE_KEY =
    "https://support.curseforge.com/en/support/solutions/articles/9000208346-about-the-curseforge-api-and-how-to-apply-for-a-key"

/** The user's own key, else the one of this build. Empty if there is none */
fun curseForgeApiKey(): String =
    cleanApiKey(LauncherSettings.curseForgeApiKey.getValue())
        .ifEmpty { cleanApiKey(BuildKeys.CURSEFORGE_API) }

/**
 * Runs a tiny search with [key]. Not every address checks the key (categories do not), and the
 * random text keeps caches from answering in place of CurseForge.
 */
suspend fun checkCurseForgeKey(
    key: String,
    api: String = CURSEFORGE_API
): ApiKeyCheck = withContext(Dispatchers.IO) {
    runCatching {
        val request = createRequestBuilder("$api/mods/search?gameId=432&pageSize=1&searchFilter=${System.nanoTime()}")
            .header("Accept", "application/json")
            .header(HEADER_CURSEFORGE_KEY, key)
            .build()
        createOkHttpClientBuilder().build().newCall(request).execute().use { response ->
            when {
                response.isSuccessful -> ApiKeyCheck.VALID
                response.code == 401 || response.code == 403 -> ApiKeyCheck.REJECTED
                else -> ApiKeyCheck.UNREACHABLE
            }
        }
    }.getOrDefault(ApiKeyCheck.UNREACHABLE)
}

/** CurseForge answered, but wants a (different) key */
fun Throwable.isCurseForgeKeyProblem(): Boolean =
    this is ResponseException &&
            response.request.url.host == HOST_CURSEFORGE_API &&
            (response.status == HttpStatusCode.Forbidden || response.status == HttpStatusCode.Unauthorized)

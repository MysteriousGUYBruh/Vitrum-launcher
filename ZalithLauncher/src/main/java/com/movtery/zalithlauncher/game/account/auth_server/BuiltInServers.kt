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

package com.movtery.zalithlauncher.game.account.auth_server

import com.movtery.zalithlauncher.game.account.auth_server.data.AuthServer

private const val ELY_BY_ROOT = "https://account.ely.by/api/authlib-injector"

/**
 * Ely.by, offered next to Microsoft and offline accounts so nobody has to type its address.
 * It is not saved to the database. Name and address equal what adding it by hand would save,
 * so accounts created that way keep working.
 */
val ElyByServer = AuthServer(
    baseUrl = "$ELY_BY_ROOT/",
    serverName = "Ely.by",
    register = "https://account.ely.by/register"
)

fun isElyBy(baseUrl: String?): Boolean = baseUrl?.trimEnd('/') == ELY_BY_ROOT

/**
 * The password as the auth server expects it.
 * Ely.by takes a two-factor code appended to the password: https://docs.ely.by/en/minecraft-auth.html
 */
internal fun loginPassword(password: String, twoFactorCode: String): String =
    if (twoFactorCode.isBlank()) password else "$password:${twoFactorCode.trim()}"

package com.movtery.zalithlauncher.game.account

import com.movtery.zalithlauncher.game.account.auth_server.ElyByServer
import com.movtery.zalithlauncher.game.account.auth_server.isElyBy
import com.movtery.zalithlauncher.game.account.auth_server.loginPassword
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltInServersTest {
    @Test
    fun recognisesElyByHoweverItWasSaved() {
        assertTrue(isElyBy(ElyByServer.baseUrl))
        assertTrue(isElyBy("https://account.ely.by/api/authlib-injector"))
        assertFalse(isElyBy(null))
        assertFalse(isElyBy(""))
        assertFalse(isElyBy("https://account.ely.by.example.org/api/authlib-injector/"))
    }

    @Test
    fun appendsTwoFactorCodeOnlyWhenGiven() {
        assertEquals("secret", loginPassword("secret", ""))
        assertEquals("secret", loginPassword("secret", "  "))
        assertEquals("secret:123456", loginPassword("secret", " 123456"))
    }
}

package com.movtery.zalithlauncher.game.download.addon.platform.curseforge

import com.movtery.zalithlauncher.utils.network.ApiKeyCheck
import com.movtery.zalithlauncher.utils.network.cleanApiKey
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class CurseForgeKeyTest {
    @Test
    fun pastedKeyIsCleaned() {
        assertEquals("\$2a\$10\$abc", cleanApiKey("  \$2a\$10\$ab\u200Bc\r\n"))
        assertEquals("", cleanApiKey(" \n"))
    }

    @Test
    fun keyIsCheckedAgainstTheServer() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        var broken = false
        server.createContext("/v1/mods/search") { exchange ->
            val code = when {
                broken -> 500
                exchange.requestHeaders.getFirst(HEADER_CURSEFORGE_KEY) == "good" -> 200
                else -> 403
            }
            exchange.sendResponseHeaders(code, -1)
            exchange.close()
        }
        server.start()
        val api = "http://127.0.0.1:${server.address.port}/v1"
        try {
            assertEquals(ApiKeyCheck.VALID, checkCurseForgeKey("good", api))
            assertEquals(ApiKeyCheck.REJECTED, checkCurseForgeKey("bad", api))
            broken = true
            assertEquals(ApiKeyCheck.UNREACHABLE, checkCurseForgeKey("good", api))
        } finally {
            server.stop(0)
        }
        assertEquals(ApiKeyCheck.UNREACHABLE, checkCurseForgeKey("good", api))
    }
}

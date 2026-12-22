package com.movtery.zalithlauncher.game.download.modpack.install

import com.movtery.zalithlauncher.coroutine.Task
import com.movtery.zalithlauncher.game.download.addon.platform.curseforge.BlockedDistributionException
import com.movtery.zalithlauncher.game.download.addon.platform.curseforge.BlockedFile
import com.movtery.zalithlauncher.game.download.addon.platform.curseforge.BlockedFilesNotice
import com.movtery.zalithlauncher.game.download.addon.platform.curseforge.curseForgeFilePage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class BlockedModsTest {
    @Test
    fun `blocked mods do not fail the install and are reported to the user`() {
        val file = BlockedFile("Some Mod", curseForgeFilePage("https://www.curseforge.com/minecraft/mc-mods/some-mod", "1", "42"))
        assertEquals("https://www.curseforge.com/minecraft/mc-mods/some-mod/files/42", file.pageUrl)

        val mod = ModFile(getFile = { throw BlockedDistributionException(file) })
        runBlocking { ModDownloader(listOf(mod)).startDownload(Task.runTask(id = "test", task = {})) }

        assertEquals(listOf(file), BlockedFilesNotice.files.value)
        BlockedFilesNotice.clear()
        assertEquals(emptyList<BlockedFile>(), BlockedFilesNotice.files.value)
    }
}

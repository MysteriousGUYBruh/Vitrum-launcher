package com.movtery.zalithlauncher.game.modcheck

import com.movtery.zalithlauncher.game.addons.modloader.ModLoader
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.ui.ShadowMMKV
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, shadows = [ShadowMMKV::class])
class ModHunterTest {
    @get:Rule val temp = TemporaryFolder()
    private lateinit var game: File
    private val mods get() = File(game, "mods").list().orEmpty().sorted()
    private val on get() = mods.filter { it.endsWith(".jar") }
    private val setup = GameSetup("1.12.2", ModLoader.FORGE, "14.23.5.2860")

    @Before
    fun setUp() {
        val app = RuntimeEnvironment.getApplication()
        app.applicationInfo.nativeLibraryDir = temp.newFolder("lib").absolutePath
        PathManager.refreshPaths(app)
        File(PathManager.DIR_FILES_PRIVATE, "mod_hunt.json").delete()
        game = temp.newFolder("game")
        File(game, "mods").mkdirs()
        (1..9).forEach { number ->
            ZipOutputStream(File(game, "mods/m$number.jar").outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("mcmod.info"))
                zip.write("""[{"modid":"m$number","name":"M $number","version":"1"}]""".toByteArray())
                zip.putNextEntry(ZipEntry("lib$number/Core.class"))
            }
        }
        File(game, "mods/was_off.jar.disabled").writeText("x")
        File(game, "saves/Home/data").mkdirs()
        File(game, "saves/Home/level.dat").writeText("precious")
    }

    @Test
    fun findsItAndPutsEverythingBack() = runBlocking {
        val before = mods
        assertNotNull(ModHunter.begin("v", game, setup))
        assertFalse(File(game, "saves").exists())
        var hunt = checkNotNull(ModHunter.nextRound())
        assertEquals("the first round is without any mod", emptyList<String>(), on)
        //a new world to try things in, with the name of an old one
        File(game, "saves/Home").mkdirs()
        while (hunt.outcome == null) {
            //m7 crashes, and it cannot do without m2, which nobody knows
            val log: String?
            val finding: CrashFinding?
            if ("m7.jar" in on && "m2.jar" !in on) {
                log = "java.lang.NoClassDefFoundError: lib2/Core"
                finding = CrashFinding(CrashCause.UNKNOWN)
            } else if ("m7.jar" in on) {
                log = "boom"
                finding = CrashFinding(CrashCause.MOD)
            } else {
                log = null
                finding = null
            }
            hunt = checkNotNull(if (finding == null) ModHunter.answer(false) else ModHunter.crashed(finding, log!!))
            assertEquals("asked twice, like after turning the phone", hunt, ModHunter.crashed(CrashFinding(CrashCause.MOD), ""))
            if (hunt.outcome == null) hunt = checkNotNull(ModHunter.nextRound())
        }
        assertEquals(ModHunt.Outcome.FOUND, hunt.outcome)
        assertEquals(listOf("m7.jar"), hunt.suspects)
        assertEquals("all on again before the player has even answered", before, mods)
        assertEquals("precious", File(game, "saves/Home (2)/level.dat").readText())
        assertTrue(File(game, "saves/Home").isDirectory)
        assertFalse(File(game, ModHunter.WORLDS_AWAY).exists())
        ModHunter.finish(turnOff = true)
        assertEquals((1..9).filter { it != 7 }.map { "m$it.jar" }, on)
        assertNull(ModHunter.current())
    }

    @Test
    fun stoppedHalfway() = runBlocking {
        val before = mods
        ModHunter.begin("v", game, setup)
        ModHunter.nextRound()
        assertTrue(checkNotNull(ModHunter.current()).waiting)
        assertEquals("closing the game says nothing", true, ModHunter.crashed(CrashFinding(CrashCause.CLOSED), "")?.waiting)
        ModHunter.finish(turnOff = false)
        assertEquals(before, mods)
        assertEquals("precious", File(game, "saves/Home/level.dat").readText())
        //the search itself got lost
        ModHunter.begin("v", game, setup)
        File(PathManager.DIR_FILES_PRIVATE, "mod_hunt.json").delete()
        ModHunter.tidy(listOf(game))
        assertEquals("precious", File(game, "saves/Home/level.dat").readText())
    }
}

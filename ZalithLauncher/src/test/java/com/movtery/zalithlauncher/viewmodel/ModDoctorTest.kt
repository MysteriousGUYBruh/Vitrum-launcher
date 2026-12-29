package com.movtery.zalithlauncher.viewmodel

import com.movtery.zalithlauncher.context.GlobalContext
import com.movtery.zalithlauncher.game.addons.modloader.ModLoader
import com.movtery.zalithlauncher.game.modcheck.AfterCrash
import com.movtery.zalithlauncher.game.modcheck.ModIssue
import com.movtery.zalithlauncher.game.version.installed.SettingState
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.VersionConfig
import com.movtery.zalithlauncher.game.version.installed.VersionInfo
import com.movtery.zalithlauncher.game.version.installed.VersionType
import com.movtery.zalithlauncher.game.versioninfo.MinecraftVersion
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.setting.GameSettings
import com.movtery.zalithlauncher.ui.ShadowMMKV
import com.movtery.zalithlauncher.ui.screens.main.CrashHelper
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import org.robolectric.shadows.ShadowLooper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, shadows = [ShadowMMKV::class])
class ModDoctorTest {
    @get:Rule val temp = TemporaryFolder()
    private lateinit var version: Version
    private val plays = mutableListOf<PlayRequest>()
    private lateinit var doctor: ModDoctorViewModel

    private fun mod(name: String, depends: String = "") = ZipOutputStream(File(version.getGameDir(), "mods").apply { mkdirs() }.resolve("$name.jar").outputStream()).use { zip ->
        zip.putNextEntry(ZipEntry("fabric.mod.json"))
        zip.write("""{"id":"$name","version":"1","depends":{$depends}}""".toByteArray())
    }

    private fun wait(until: () -> Boolean) {
        repeat(200) {
            ShadowLooper.idleMainLooper(10, TimeUnit.MILLISECONDS)
            if (until()) return
            Thread.sleep(20)
        }
        error("still ${doctor.state}")
    }

    @Before
    fun setUp() {
        val app = RuntimeEnvironment.getApplication()
        GlobalContext = app
        app.applicationInfo.nativeLibraryDir = temp.newFolder("lib").absolutePath
        PathManager.refreshPaths(app)
        val folder = File(temp.root, "versions/Pack").apply { mkdirs() }
        version = Version(
            "Pack", temp.root.path, VersionConfig(folder, isolationType = SettingState.ENABLE),
            VersionInfo("1.20.1", VersionInfo.QuickPlay(false, false, false), listOf(VersionInfo.LoaderInfo(ModLoader.FABRIC, "0.16.0")), MinecraftVersion.Type.Release),
            true, VersionType.MODLOADERS
        )
        GameSettings.modCheck.save(true)
        doctor = ModDoctorViewModel()
        CoroutineScope(Dispatchers.Main).launch { doctor.plays.collect { plays += it } }
    }

    @Test
    fun playsRightAwayIfNothingIsWrong() {
        mod("a")
        doctor.beforeLaunch(version, null)
        wait { plays.isNotEmpty() }
        assertTrue(plays.single().checked)
        assertEquals(ModDoctorState.Hidden, doctor.state)
    }

    @Test
    fun asksOnceAboutAProblem() {
        mod("a", "\"b\":\"*\"")
        doctor.beforeLaunch(version, null)
        wait { doctor.state is ModDoctorState.Checked }
        assertEquals("b", ((doctor.state as ModDoctorState.Checked).issues.single() as ModIssue.Missing).id)
        doctor.playAnyway()
        wait { plays.size == 1 }
        doctor.beforeLaunch(version, null)
        wait { plays.size == 2 }
        mod("c", "\"d\":\"*\"")
        doctor.beforeLaunch(version, null)
        wait { doctor.state is ModDoctorState.Checked }
        val issue = (doctor.state as ModDoctorState.Checked).issues.first { "c.jar" in it.files }
        doctor.turnOff(issue)
        wait { (doctor.state as? ModDoctorState.Checked)?.let { !it.working && it.changes.isNotEmpty() } == true }
        assertTrue(File(version.getGameDir(), "mods/c.jar.disabled").exists())
        assertEquals("the one from before is still there", 1, (doctor.state as ModDoctorState.Checked).issues.size)
    }

    @Test
    fun leavesTheModsAloneUnlessWanted() {
        assertFalse("off by default", GameSettings.modCheck.defaultValue)
        GameSettings.modCheck.save(false)
        mod("a", "\"b\":\"*\"")
        doctor.beforeLaunch(version, null)
        wait { plays.isNotEmpty() }
        assertEquals(ModDoctorState.Hidden, doctor.state)
    }

    @Test
    fun knowsWhatOnlyTheGameHasTold() {
        mod("a")
        doctor.check(version, listOf("a" to "secret"))
        wait { doctor.state is ModDoctorState.Checked }
        assertEquals("secret", ((doctor.state as ModDoctorState.Checked).issues.single() as ModIssue.Missing).id)
    }

    @Test
    fun requestsAfterACrash() {
        AfterCrash(AfterCrash.Action.CHECK_MODS, "Pack", listOf("a" to "b")).save()
        assertEquals(listOf("a" to "b"), AfterCrash.take()?.missing)
        assertNull("only once", AfterCrash.take())
        AfterCrash(AfterCrash.Action.PLAY, "Pack", time = System.currentTimeMillis() - 3_600_000L).save()
        assertNull("too old", AfterCrash.take())
        assertEquals("-Xss2m", CrashHelper.without("-XX:+UseMagicGC  -Xss2m", "UseMagicGC"))
    }
}

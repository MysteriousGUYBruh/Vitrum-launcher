package com.movtery.zalithlauncher.game.booster

import android.app.Application
import com.movtery.zalithlauncher.context.GlobalContext
import com.movtery.zalithlauncher.game.launch.buildJvmPreset
import com.movtery.zalithlauncher.game.modcheck.wantedPerformanceMods
import com.movtery.zalithlauncher.game.renderer.config.ConfigScalar
import com.movtery.zalithlauncher.game.renderer.renderers.MobileGluesRenderer
import com.movtery.zalithlauncher.game.version.download.DownloadTask
import com.movtery.zalithlauncher.game.version.download.VerifiedFiles
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.setting.GameSettings
import com.movtery.zalithlauncher.setting.LauncherSettings
import com.movtery.zalithlauncher.setting.enums.PerformanceProfile
import com.movtery.zalithlauncher.ui.ShadowMMKV
import com.movtery.zalithlauncher.ui.theme.ColorThemeType
import java.io.File
import java.security.MessageDigest
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, shadows = [ShadowMMKV::class])
class TurboModeTest {
    @Before
    fun setUp() {
        GlobalContext = RuntimeEnvironment.getApplication()
        GlobalContext.applicationInfo.nativeLibraryDir = GlobalContext.filesDir.absolutePath
        PathManager.refreshPaths(GlobalContext)
        GameSettings.turboMode.save(false)
        VerifiedFiles.reload()
    }

    @Test
    fun liesOnTopOfTheOtherSettings() {
        GameSettings.performanceProfile.save(PerformanceProfile.STOCK)
        assertEquals(PerformanceProfile.STOCK, TurboMode.profile())
        assertEquals(16_666_666L, TurboMode.frameTarget(60f))
        GameSettings.turboMode.save(true)
        assertEquals(PerformanceProfile.PERFORMANCE, TurboMode.profile())
        assertEquals(10_000_000L, TurboMode.frameTarget(60f))
        assertEquals("untouched", PerformanceProfile.STOCK, GameSettings.performanceProfile.getValue())
        TurboMode.tellSystem(GlobalContext, loading = true)
        TurboMode.onFirstFrame(GlobalContext)
    }

    @Test
    fun loadsClassesFasterOnlyWhenAsked() {
        fun flags(turbo: Boolean, java: Int = 21) =
            buildJvmPreset(PerformanceProfile.PERFORMANCE, java, true, 3072, 4, emptyList(), turbo)
        for (java in listOf(8, 17, 21, 25)) {
            assertTrue("-Xverify:none" in flags(true, java))
            assertFalse("-Xverify:none" in flags(false, java))
        }
        assertFalse("a Java that does not know it would not start", "-Xverify:none" in flags(true, 26))
    }

    @Test
    fun tidiesUpWhileTheGameGoesOn() {
        fun flags(java: Int, heap: Int = 3072, alongside: Boolean = true, current: List<String> = emptyList()) =
            buildJvmPreset(PerformanceProfile.PERFORMANCE, java, true, heap, 4, current, turbo = true, cleansAlongside = alongside)
        for (java in listOf(17, 21, 25)) {
            assertTrue("-XX:+UseShenandoahGC" in flags(java))
            assertFalse("two of them would not start", flags(java).any { "G1" in it })
            assertTrue("-XX:+UseG1GC" in flags(java, alongside = false))
        }
        assertEquals(listOf(25), listOf(17, 21, 25).filter { java -> flags(java).any { "generational" in it } })
        assertTrue("Java 8 does not have it", "-XX:+UseG1GC" in flags(8))
        assertTrue("not in a small heap", "-XX:+UseG1GC" in flags(17, heap = 1536))
        assertFalse(flags(17, current = listOf("-XX:+UseZGC")).any { "Shenandoah" in it || "GCThreads" in it })
    }

    @Test
    fun givesUpOnWhatThePhoneDoesNotLike() {
        assertFalse("only with turbo", TurboMode.mayCleanAlongside())
        GameSettings.turboMode.save(true)
        TurboMode.onTurnedOn()
        repeat(5) {
            assertTrue(TurboMode.mayCleanAlongside())
            TurboMode.onFirstFrame(GlobalContext)
        }
        assertTrue(TurboMode.mayCleanAlongside())
        assertTrue("one may have been the player", TurboMode.mayCleanAlongside())
        assertFalse(TurboMode.mayCleanAlongside())
        assertFalse("and it stays that way", TurboMode.mayCleanAlongside())
        TurboMode.onTurnedOn()
        assertTrue(TurboMode.mayCleanAlongside())
        TurboMode.onFirstFrame(GlobalContext)
    }

    @Test
    fun knowsWhatHoldsTheGameBack() {
        assertEquals(Bottleneck.PROCESSOR, bottleneck(load = 94, average = 38, target = 60))
        assertEquals(Bottleneck.GRAPHICS, bottleneck(load = 45, average = 38, target = 60))
        assertEquals("busy, but fast enough", Bottleneck.NONE, bottleneck(load = 90, average = 59, target = 60))
        assertEquals(null, bottleneck(load = -1, average = 38, target = 60))
    }

    @Test
    fun takesOneRendererAndLeavesTheOthersAlone() {
        fun wanted(vararg present: String) = wantedPerformanceMods(present.toSet()).map { it.slug }
        assertEquals("sodium", wanted().first())
        for (renderer in listOf("sodium", "embeddium", "vulkanmod", "optifine")) {
            assertTrue(wanted(renderer).none { it in listOf("sodium", "embeddium", "relictium") })
            assertTrue("immediatelyfast" in wanted(renderer))
        }
        assertFalse("ferrite-core" in wanted("ferritecore"))
    }

    private fun sha1(bytes: ByteArray) = MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun readsAFileOnlyOnceUntilItChanges() {
        val file = File(PathManager.DIR_FILES_PRIVATE, "a.jar").apply { writeBytes(ByteArray(64) { 1 }); setLastModified(1_000_000_000_000L) }
        val hash = sha1(file.readBytes())
        fun valid(trust: Boolean) = DownloadTask(listOf("https://example.org"), true, file, hash, trustVerified = trust).existingFileValid()

        assertTrue("checked for real the first time", valid(true))
        VerifiedFiles.save()
        VerifiedFiles.reload()
        //same size and time: a careful check finds it, a quick one trusts the list
        file.writeBytes(ByteArray(64) { 2 }); file.setLastModified(1_000_000_000_000L)
        assertTrue(valid(true))
        file.setLastModified(1_000_000_060_000L)
        assertFalse("changed since", valid(true))
        assertFalse("and removed, so that it is downloaded again", file.exists())
        assertFalse(valid(true))

        file.writeBytes(ByteArray(64) { 1 }); file.setLastModified(1_000_000_000_000L)
        assertTrue(valid(false))
        file.writeBytes(ByteArray(64) { 2 }); file.setLastModified(1_000_000_000_000L)
        assertFalse("without turbo every file is read", valid(false))
    }

    @Test
    fun keepsMoreShaders() {
        val key = "maxGlslCacheSize"
        fun cache(value: Int) = (MobileGluesRenderer.withBigShaderCache(mapOf(key to ConfigScalar.IntValue(value)))[key] as ConfigScalar.IntValue).value
        assertEquals(128, cache(32))
        assertEquals(512, cache(512))
        assertEquals("turned off by the player", -1, cache(-1))
        assertEquals(ConfigScalar.IntValue(128), MobileGluesRenderer.withBigShaderCache(emptyMap())[key])
    }

    @Test
    fun drawsACalmColorBelowAndroid12() {
        val theme = LauncherSettings.launcherColorTheme
        val before = theme.getValue()
        LauncherSettings.drawColorTheme(sdk = 31)
        LauncherSettings.drawColorTheme(sdk = 36)
        assertEquals("dynamic stays", before, theme.getValue())
        LauncherSettings.drawColorTheme(sdk = 30, random = Random(1))
        val drawn = theme.getValue()
        assertTrue(drawn in setOf(ColorThemeType.URBAN_ASH, ColorThemeType.MISTWAVE))
        repeat(20) { LauncherSettings.drawColorTheme(sdk = 30) }
        assertEquals("only once", drawn, theme.getValue())
        theme.save(ColorThemeType.GLACIER)
        LauncherSettings.drawColorTheme(sdk = 26)
        assertEquals("picked by hand", ColorThemeType.GLACIER, theme.getValue())
    }
}

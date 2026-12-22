package com.movtery.zalithlauncher.game.launch

import com.movtery.zalithlauncher.setting.enums.PerformanceProfile
import com.movtery.zalithlauncher.setting.enums.PerformanceProfile.BALANCED
import com.movtery.zalithlauncher.setting.enums.PerformanceProfile.PERFORMANCE
import com.movtery.zalithlauncher.setting.enums.PerformanceProfile.STOCK
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class JvmPresetsTest {
    private fun preset(
        profile: PerformanceProfile,
        java: Int = 21,
        heap: Int = 2048,
        current: List<String> = emptyList(),
        is64: Boolean = true,
    ) = buildJvmPreset(profile, java, is64, heap, bigCores = 4, current = current)

    @Test
    fun `stock and 32 bit stay untouched`() {
        assertTrue(preset(STOCK).isEmpty())
        assertTrue(preset(PERFORMANCE, is64 = false).isEmpty())
    }

    @Test
    fun `a collector chosen elsewhere is never combined with G1`() {
        for (gc in listOf("-XX:+UseZGC", "-XX:+UseShenandoahGC", "-XX:+UseParallelGC", "-XX:+UseConcMarkSweepGC")) {
            val flags = preset(PERFORMANCE, current = listOf(gc))
            assertFalse(flags.any { "G1" in it || "GCThreads" in it || "GC" in it.substringBefore('=') })
        }
    }

    @Test
    fun `user flags win`() {
        val flags = preset(PERFORMANCE, current = listOf("-XX:MaxGCPauseMillis=200", "-XX:-ParallelRefProcEnabled"))
        assertFalse(flags.any { "MaxGCPauseMillis" in it || "ParallelRefProcEnabled" in it })
        assertTrue("-XX:+UseG1GC" in flags)
    }

    @Test
    fun `compact headers only on java 25`() {
        assertTrue(preset(PERFORMANCE, java = 25).any { "CompactObjectHeaders" in it })
        assertFalse(preset(PERFORMANCE, java = 21).any { "CompactObjectHeaders" in it })
        assertFalse(preset(BALANCED, java = 25).any { "CompactObjectHeaders" in it })
    }

    @Test
    fun `heap size is read from the last Xmx`() {
        assertEquals(3072, listOf("-Xms1M", "-Xmx512M", "-Xmx3072M", "-Dx=y").heapSizeMb())
        assertEquals(0, emptyList<String>().heapSizeMb())
    }

    /** Written out so the flags can be tried on real JVMs */
    @Test
    fun `dump presets`() {
        val out = File("build/jvm-presets").apply { mkdirs() }
        for (java in listOf(8, 17, 21, 25)) for (profile in listOf(BALANCED, PERFORMANCE)) for (heap in listOf(1024, 3072)) {
            File(out, "$java-$profile-$heap.txt").writeText(
                (preset(profile, java, heap) + "-Xms${heap}M" + "-Xmx${heap}M").joinToString(" ")
            )
        }
    }
}

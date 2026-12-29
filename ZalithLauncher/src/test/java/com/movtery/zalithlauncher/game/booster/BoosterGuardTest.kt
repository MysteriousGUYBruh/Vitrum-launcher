package com.movtery.zalithlauncher.game.booster

import android.os.PowerManager
import com.movtery.zalithlauncher.setting.enums.FrameGenFactor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoosterGuardTest {
    private val fine = DeviceStatus(80, false, 33f, PowerManager.THERMAL_STATUS_NONE)

    @Test
    fun noticesHeat() {
        assertEquals(0, heatLevel(fine))
        assertEquals(0, heatLevel(fine.copy(thermal = PowerManager.THERMAL_STATUS_LIGHT)))
        assertEquals(1, heatLevel(fine.copy(thermal = PowerManager.THERMAL_STATUS_MODERATE)))
        assertEquals(1, heatLevel(fine.copy(batteryCelsius = 44.5f, thermal = null)))
        assertEquals(2, heatLevel(fine.copy(thermal = PowerManager.THERMAL_STATUS_CRITICAL)))
        assertEquals(0, heatLevel(DeviceStatus(null, false, null, null)))
    }

    @Test
    fun coolsDownOneStepAtATime() {
        val steps = HeatSteps()
        assertEquals(2, steps.next(2, 0))
        assertEquals("a moment is not enough", 2, steps.next(0, 5_000))
        assertEquals(2, steps.next(0, 30_000))
        assertEquals(1, steps.next(0, 35_000))
        assertEquals(1, steps.next(0, 60_000))
        assertEquals("hot again, so the waiting starts anew", 1, steps.next(1, 64_000))
        assertEquals(1, steps.next(0, 66_000))
        assertEquals(0, steps.next(0, 96_000))
        assertEquals(0, steps.next(0, 200_000))
    }

    @Test
    fun savesTheLastOfTheBattery() {
        assertEquals(0, batteryLimit(fine))
        assertEquals(45, batteryLimit(fine.copy(batteryPercent = 20)))
        assertEquals(30, batteryLimit(fine.copy(batteryPercent = 10)))
        assertEquals(0, batteryLimit(fine.copy(batteryPercent = 5, charging = true)))
    }

    @Test
    fun theLowestLimitWins() {
        assertEquals(FrameLimit(), combineLimits(0, 0, 0))
        assertEquals(FrameLimit(60), combineLimits(60, 0, 0))
        assertEquals(FrameLimit(45, FrameHold.HEAT), combineLimits(60, 45, 0))
        assertEquals(FrameLimit(30, FrameHold.BATTERY), combineLimits(0, 45, 30))
        assertEquals("the player's own limit is no holding back", FrameLimit(30), combineLimits(30, 45, 45))
        assertEquals(listOf(30, 40, 30, 20), FrameGenFactor.entries.map { it.drawn(60) })
        assertEquals("the other half is generated", FrameLimit(60, FrameHold.FRAME_GEN), combineLimits(90, 0, 0, frameGen = 60))
    }

    @Test
    fun knowsWhenMemoryIsShort() {
        val gb = 1024L * 1024 * 1024
        assertFalse(isMemoryShort(2 * gb, gb / 4, 8 * gb, false))
        assertTrue(isMemoryShort(gb / 3, gb / 4, 8 * gb, false))
        assertTrue(isMemoryShort(2 * gb, gb / 4, 8 * gb, true))
    }

    @Test
    fun findsStutter() {
        assertNull(frameStats(IntArray(1024) { 16_667 }, 50))
        val smooth = IntArray(1024) { if (it < 1000) 16_667 else 0 }
        assertEquals(FrameStats(60, 60, 17), frameStats(smooth, 1000))
        val stutter = smooth.copyOf().apply { for (i in 0 until 10) this[i * 7] = 100_000 }
        assertEquals(FrameStats(57, 10, 100), frameStats(stutter, 1000))
    }
}

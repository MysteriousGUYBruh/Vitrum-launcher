package com.movtery.zalithlauncher.game.booster

import com.movtery.zalithlauncher.setting.enums.HudItem
import com.movtery.zalithlauncher.ui.screens.game.elements.hudText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HudReadingsTest {
    @Test
    fun understandsEveryMaker() {
        assertEquals(37, parseGpuUsage("/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage", "37 %\n"))
        assertEquals(50, parseGpuUsage("/sys/class/kgsl/kgsl-3d0/gpubusy", "  512345  1024690\n"))
        assertEquals("asleep", 0, parseGpuUsage("/sys/class/kgsl/kgsl-3d0/gpubusy", "      0       0"))
        assertEquals(42, parseGpuUsage("/sys/kernel/ged/hal/gpu_utilization", "42 0 58"))
        assertNull(parseGpuUsage("/sys/kernel/gpu/gpu_busy", ""))
        assertNull("no percentage", parseGpuUsage("/sys/kernel/gpu/gpu_busy", "585000000"))
        assertEquals(61, parseCelsius("61234\n"))
        assertEquals(61, parseCelsius("61"))
        assertNull("a sensor that is off", parseCelsius("-40000"))
        assertNull(parseCelsius("n/a"))
    }

    @Test
    fun readsThePower() {
        assertEquals(4.0f, wattsOf(-1_000_000, 4_000, charging = false)!!, 0.01f)
        assertEquals("milliamperes", 4.0f, wattsOf(1_000, 4_000, charging = false)!!, 0.01f)
        assertNull(wattsOf(-1_000_000, 4_000, charging = true))
        assertNull("not known", wattsOf(Int.MIN_VALUE, 4_000, charging = false))
        assertNull(wattsOf(0, 4_000, charging = false))
    }

    @Test
    fun saysOnlyWhatIsKnown() {
        val none = HudReadings()
        assertNull(hudText(HudItem.GPU_USAGE, none, null, 60))
        assertNull(hudText(HudItem.CPU_HEAT, none, null, 60))
        assertEquals("FPS" to "30", hudText(HudItem.FRAME_RATE, none, null, 30))
        assertEquals("FPS" to "30 → 60", hudText(HudItem.FRAME_RATE, none.copy(shownFps = 60), null, 30))
        val battery = DeviceStatus(batteryPercent = 82, charging = false, batteryCelsius = 37.6f, thermal = null)
        assertEquals("BAT" to "82% 38°C", hudText(HudItem.BATTERY, none.copy(battery = battery), null, 30))
    }

    @Test
    fun remembersTheGame() {
        val status = DeviceStatus(batteryPercent = 80, charging = false, batteryCelsius = 35f, thermal = null)
        val diary = GameDiary("1.20.1")
        assertNull("in the menu", diary.note(100_000, null, status))
        assertNull("too short", diary.note(30_000, FrameStats(60, 40, 30), status))
        val game = diary.note(90_000, FrameStats(40, 20, 60), status.copy(batteryPercent = 77, batteryCelsius = 41f))!!
        assertEquals(LastGame("1.20.1", 120_000, averageFps = 45, lowFps = 40, batteryUsed = 3, hottestCelsius = 41f), game)
        assertNull(diary.note(5_000, null, status.copy(charging = true))!!.batteryUsed)
    }
}

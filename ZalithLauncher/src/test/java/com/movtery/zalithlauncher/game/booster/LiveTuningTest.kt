package com.movtery.zalithlauncher.game.booster

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveTuningTest {
    /** Plays the part of a phone for some seconds */
    private class Phone(val fps: (percent: Int) -> Float) {
        val pilot = ResolutionPilot()
        var now = 0L
        val seen = mutableListOf<Int>()
        fun run(seconds: Int, target: Int = 60, inWorld: Boolean = true) = repeat(seconds) {
            now += 1_000
            seen += pilot.next(now, fps(ResolutionSteps[pilot.step]), target, inWorld)
        }
    }

    @Test
    fun goesDownUntilItIsFastEnough() {
        //the graphics chip is the limit: half the pixels, twice the frames
        val phone = Phone { percent -> minOf(60f, 30f * 100f * 100f / (percent * percent)) }
        phone.run(60)
        assertEquals(72, ResolutionSteps[phone.pilot.step])
        phone.run(600)
        assertTrue("does not go up and down all the time", phone.seen.zipWithNext().count { (a, b) -> a != b } < 16)
    }

    @Test
    fun leavesItAloneIfTheProcessorIsBusy() {
        val phone = Phone { 38f }
        phone.run(3_600)
        val changes = phone.seen.zipWithNext().count { (a, b) -> a != b }
        assertEquals(0, phone.pilot.step)
        assertTrue("$changes changes in an hour", changes <= 20)
    }

    @Test
    fun doesNotEvenTryIfTheProcessorIsKnownToBeBusy() {
        val pilot = ResolutionPilot()
        assertTrue((0L..600L).all { second -> pilot.next(second * 1000, 30f, 60, inWorld = true, pixelsMatter = false) == 0 })
    }

    @Test
    fun comesBackWhenThereIsRoom() {
        var heavy = true
        val phone = Phone { percent -> if (heavy) minOf(60f, 30f * 100f * 100f / (percent * percent)) else 60f }
        phone.run(60)
        assertTrue(phone.pilot.step > 0)
        heavy = false
        phone.run(120)
        assertEquals(0, phone.pilot.step)
    }

    @Test
    fun menusDoNotCount() {
        val phone = Phone { 12f }
        phone.run(300, inWorld = false)
        assertEquals(0, phone.pilot.step)
        assertEquals("a limit of 30 is all that is wanted", 0, Phone { 30f }.apply { run(100, target = 30) }.pilot.step)
    }

    @Test
    fun framesOfTheLastSeconds() {
        val times = IntArray(1024) { if (it < 60) 33_333 else 10_000 }
        assertEquals(30f, recentFps(times, 1024)!!, 0.6f)
        assertNull("too little to say anything", recentFps(times, 5))
        assertEquals(85, steppedResolution(100, 1))
        assertEquals("not below what can be seen", 30, steppedResolution(40, 4))
        assertEquals("the player wanted it that way", 25, steppedResolution(25, 4))
    }

    private fun report(balanced: Pair<Int, Int>, performance: Pair<Int, Int>, saver: Pair<Int, Int>) =
        judge(TestedModes.zip(listOf(balanced, performance, saver)) { mode, (average, low) -> TestResult(mode, average, low) })

    @Test
    fun judges() {
        assertEquals(TestAdvice.SMOOTH, report(60 to 52, 60 to 55, 60 to 55).advice)
        with(report(32 to 20, 48 to 30, 55 to 36)) {
            assertEquals(TestAdvice.GRAPHICS, advice)
            assertEquals(BoosterMode.PERFORMANCE, best)
        }
        with(report(32 to 20, 33 to 21, 33 to 20)) {
            assertEquals(TestAdvice.PROCESSOR, advice)
            assertEquals(BoosterMode.BALANCED, best)
        }
    }

    @Test
    fun battery() {
        val trend = BatteryTrend()
        assertNull(trend.next(0, 80, 4_000_000, false))
        assertNull("too early", trend.next(60_000, 80, 3_990_000, false))
        //1 % of 4 Ah in 3 minutes
        assertEquals(297, trend.next(180_000, 79, 3_960_000, false))
        assertNull(trend.next(200_000, 79, 3_960_000, true))
        val coarse = BatteryTrend()
        coarse.next(0, 50, null, false)
        assertNull("one percent may just have been over", coarse.next(300_000, 49, null, false))
        assertEquals(240, coarse.next(600_000, 48, null, false))
    }

    @Test
    fun heat() {
        val trend = HeatTrend()
        var last: Int? = null
        //half a degree per minute, from 38
        for (second in 0..240 step 5) last = trend.next(second * 1_000L, 38f + second / 120f)
        assertEquals(8, last)
        assertEquals(0, trend.next(245_000, 44.5f))
        val calm = HeatTrend()
        for (second in 0..600 step 5) last = calm.next(second * 1_000L, 36f)
        assertNull(last)
        assertEquals("Android knows better", 0, combineHeat(null, 1.02f))
        assertEquals(5, combineHeat(5, Float.NaN))
        assertNull(combineHeat(null, 0.6f))
    }
}

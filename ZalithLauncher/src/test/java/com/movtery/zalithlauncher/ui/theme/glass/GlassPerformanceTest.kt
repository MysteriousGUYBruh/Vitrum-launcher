package com.movtery.zalithlauncher.ui.theme.glass

import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassPerformanceTest {
    private val interval = 8_333_333L
    private fun FrameBudget.feed(count: Int, gpu: (Int) -> Long) = (0 until count).map { add(gpu(it), interval) }.any { it }

    @Test
    fun steadyOverloadStepsDown() {
        assertTrue(FrameBudget().feed(180) { 8_000_000 })
    }

    @Test
    fun hiccupsAndMissingNumbersDoNot() {
        assertFalse(FrameBudget().feed(2_000) { if (it % 5 == 0) 40_000_000 else 2_000_000 })
        assertFalse(FrameBudget().feed(2_000) { 0 })
        //one bad stretch, such as the first start, is forgiven
        assertFalse(FrameBudget().feed(400) { if (it < 90) 20_000_000 else 2_000_000 })
    }

    @Test
    fun theLensStaysInsideTheEdgeStrips() {
        val band = 52f
        for (radius in listOf(0f, 10f, 52f, 73f, 140f)) {
            val inset = LiquidGlassRenderer.lensInset(band, floatArrayOf(radius, 0f, radius, 0f))
            assertTrue(inset >= band)
            //depth of the corner of the flat part, measured like the shader does
            val r = maxOf(radius, band)
            val depth = if (inset >= r) inset else r - hypot(r - inset, r - inset)
            assertTrue("radius $radius: $depth", depth >= band)
        }
        assertEquals(53f, LiquidGlassRenderer.lensInset(band, FloatArray(4)))
    }
}

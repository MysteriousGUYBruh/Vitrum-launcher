package com.movtery.zalithlauncher.game.booster

import com.movtery.zalithlauncher.setting.enums.PerformanceProfile
import com.movtery.zalithlauncher.setting.enums.ResolutionRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BoosterModeTest {
    @Test
    fun recognisesEveryModeByItsValues() {
        BoosterMode.entries.forEach { mode ->
            mode.preset?.let { assertEquals(mode, boosterModeOf(it, ResolutionRule.PERCENTAGE)) }
        }
    }

    @Test
    fun anyOtherValueIsCustom() {
        val balanced = BoosterMode.BALANCED.preset!!
        assertEquals(BoosterMode.CUSTOM, boosterModeOf(balanced.copy(resolution = 90), ResolutionRule.PERCENTAGE))
        assertEquals(BoosterMode.CUSTOM, boosterModeOf(balanced.copy(frameLimit = 30), ResolutionRule.PERCENTAGE))
        assertEquals(BoosterMode.CUSTOM, boosterModeOf(balanced, ResolutionRule.CUSTOM))
    }

    @Test
    fun customValuesSurviveSaving() {
        val own = BoosterPreset(PerformanceProfile.STOCK, 65, maxRefreshRate = false, sustained = true, frameLimit = 45)
        assertEquals(own, BoosterPreset.decode(own.encode()))
        assertNull(BoosterPreset.decode(""))
        assertNull(BoosterPreset.decode("STOCK|9999|true|true|0"))
    }
}

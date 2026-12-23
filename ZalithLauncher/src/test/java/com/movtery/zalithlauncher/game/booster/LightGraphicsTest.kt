package com.movtery.zalithlauncher.game.booster

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LightGraphicsTest {
    private fun change(vararg options: Pair<String, String>) =
        lightGraphics(options.toMap()::get).mapValues { it.value.after }

    @Test
    fun currentVersions() = assertEquals(
        mapOf(
            "renderDistance" to "6", "simulationDistance" to "5", "entityDistanceScaling" to "0.75", "graphicsMode" to "0",
            "ao" to "false", "particles" to "2", "renderClouds" to "\"false\"", "entityShadows" to "false", "biomeBlendRadius" to "0"
        ),
        change(
            "renderDistance" to "12", "simulationDistance" to "12", "entityDistanceScaling" to "1.0", "graphicsMode" to "1",
            "ao" to "true", "particles" to "0", "renderClouds" to "\"true\"", "entityShadows" to "true", "biomeBlendRadius" to "2",
            "enableVsync" to "false", "lang" to "id_id"
        )
    )

    @Test
    fun version1_12() = assertEquals(
        mapOf("renderDistance" to "6", "fancyGraphics" to "false", "ao" to "0", "particles" to "2", "renderClouds" to "false", "enableVsync" to "false"),
        change("renderDistance" to "8", "fancyGraphics" to "true", "ao" to "2", "particles" to "1", "renderClouds" to "fast", "enableVsync" to "true")
    )

    @Test
    fun version1_0() = assertEquals(
        mapOf("viewDistance" to "2", "fancyGraphics" to "false", "ao" to "false", "clouds" to "false"),
        change("viewDistance" to "0", "fancyGraphics" to "true", "ao" to "true", "clouds" to "true")
    )

    @Test
    fun leavesLighterValuesAlone() = assertTrue(
        change("renderDistance" to "4", "viewDistance" to "3", "particles" to "2", "fancyGraphics" to "false", "entityDistanceScaling" to "0.5").isEmpty()
    )
}

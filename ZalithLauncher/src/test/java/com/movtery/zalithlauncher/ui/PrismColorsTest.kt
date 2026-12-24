package com.movtery.zalithlauncher.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.movtery.colorpicker.ColorPickerController
import com.movtery.zalithlauncher.ui.components.toColorOrNull
import com.movtery.zalithlauncher.ui.components.toHex
import com.movtery.zalithlauncher.ui.theme.prism.PrismColors
import com.movtery.zalithlauncher.ui.theme.prism.PrismDark
import com.movtery.zalithlauncher.ui.theme.prism.PrismLight
import com.movtery.zalithlauncher.ui.theme.prism.PrismPreset
import com.movtery.zalithlauncher.ui.theme.prism.PrismSlot
import com.movtery.zalithlauncher.ui.theme.prism.contrast
import com.movtery.zalithlauncher.ui.theme.prism.prismScheme
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Runs on Robolectric because of Android's color functions */
@RunWith(RobolectricTestRunner::class)
class PrismColorsTest {
    private fun hex(code: String) = checkNotNull(code.toColorOrNull()).toArgb()

    @Test
    fun hexCodes() {
        assertEquals(0xFF4DB6EC.toInt(), hex("#4DB6EC"))
        assertEquals(0xFF4DB6EC.toInt(), hex(" 4db6ec "))
        assertEquals(0xFFFF5522.toInt(), hex("#f52"))
        listOf("", "#", "12345", "#GGGGGG", "4DB6EC0", "-12345").forEach { assertNull(it, it.toColorOrNull()) }
        for (value in 0..255) {
            val code = "#%02X%02X%02X".format(value, 255 - value, value * 7 % 256)
            assertEquals(code, Color(hex(code)).toHex(false))
            assertEquals("FF" + code.drop(1), Color(hex(code)).toHex())
        }
    }

    /** The picker thinks in hue and saturation, a typed code has to survive that */
    @Test
    fun hexCodesSurviveThePicker() {
        val controller = ColorPickerController::class.java.declaredConstructors.first { it.parameterCount == 4 }
            .apply { isAccessible = true }.newInstance(0f, 0f, 0f, 1f) as ColorPickerController
        val random = Random(1)
        repeat(20_000) {
            val color = Color(0xFF000000.toInt() or random.nextInt(0x1000000))
            controller.setColor(color)
            assertEquals(color.toHex(), controller.color.value.toHex())
        }
    }

    @Test
    fun nothingChosenChangesNothing() {
        assertSame(PrismDark, prismScheme(PrismColors(), true).scheme)
        assertSame(PrismLight, prismScheme(PrismColors(), false).scheme)
    }

    @Test
    fun chosenColorsAreShownAsTheyAre() {
        val colors = PrismColors(hex("#FFB300"), hex("#102030"), hex("#081018"), hex("#EEDDCC"))
        val result = prismScheme(colors, darkTheme = false)
        PrismSlot.entries.forEach { assertEquals(it.name, colors[it], result.colorOf(it).toArgb()) }
        assertTrue(result.adjusted.isEmpty())
    }

    @Test
    fun onlyTheAccentKeepsTheRest() {
        val scheme = prismScheme(PrismColors(accent = hex("#FF00AA")), true).scheme
        assertEquals(hex("#FF00AA"), scheme.primary.toArgb())
        assertEquals(PrismDark.surface, scheme.surface)
        assertEquals(PrismDark.onSurface, scheme.onSurface)
        assertEquals(PrismDark.surfaceContainerLowest, scheme.surfaceContainerLowest)
    }

    @Test
    fun hiddenColorsAreMoved() {
        val black = hex("#000000")
        val result = prismScheme(PrismColors(black, black, hex("#FFFFFF"), black), true)
        assertEquals(setOf(PrismSlot.ACCENT, PrismSlot.LIST, PrismSlot.TEXT), result.adjusted)
        assertEquals(black, result.scheme.surface.toArgb())
    }

    /** Whatever is chosen, nobody may be locked out of the settings by a screen that cannot be read */
    @Test
    fun alwaysReadable() {
        val random = Random(7)
        fun any() = if (random.nextInt(4) == 0) 0 else 0xFF000000.toInt() or random.nextInt(0x1000000)
        val gray = (0..255 step 5).map { PrismColors(window = 0xFF000000.toInt() or (it * 0x10101)) }
        val random4 = List(20_000) { PrismColors(any(), any(), any(), any()) }
        (gray + random4 + PrismPreset.entries.map { it.colors }).forEach { colors ->
            listOf(true, false).forEach { dark ->
                val scheme = prismScheme(colors, dark).scheme
                fun check(name: String, text: Color, background: Color, min: Float) =
                    assertTrue("$colors $dark $name ${contrast(text, background)}", contrast(text, background) >= min - 0.05f)
                check("text", scheme.onSurface, scheme.surface, 3f)
                check("text in the list", scheme.onSurface, scheme.surfaceContainerLowest, 3f)
                check("text on cards", scheme.onSurface, scheme.surfaceBright, 2.5f)
                check("text on low", scheme.onSurface, scheme.surfaceContainerLow, 2.5f)
                check("dim text", scheme.onSurfaceVariant, scheme.surface, 2.2f)
                check("on accent", scheme.onPrimary, scheme.primary, 3f)
                check("accent", scheme.primary, scheme.surface, 1.5f)
                check("container", scheme.onPrimaryContainer, scheme.primaryContainer, 4.5f)
                check("second container", scheme.onSecondaryContainer, scheme.secondaryContainer, 4.5f)
                check("tag", scheme.onTertiary, scheme.tertiary, 3f)
                check("error", scheme.error, scheme.surface, 3f)
            }
        }
    }

    @Test
    fun presetsNeedNoHelp() = PrismPreset.entries.forEach { preset ->
        listOf(true, false).forEach { assertTrue(preset.name, prismScheme(preset.colors, it).adjusted.isEmpty()) }
    }
}

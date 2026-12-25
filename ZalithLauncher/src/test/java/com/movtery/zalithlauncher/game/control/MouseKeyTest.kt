package com.movtery.zalithlauncher.game.control

import com.movtery.layer_controller.event.ClickEvent
import com.movtery.layer_controller.layout.ControlLayout
import com.movtery.layer_controller.layout.EmptyControlLayout
import com.movtery.layer_controller.layout.loadLayoutFromString
import com.movtery.zalithlauncher.ui.control.event.LAUNCHER_EVENT_SWITCH_IME
import com.movtery.zalithlauncher.ui.control.event.LAUNCHER_EVENT_SWITCH_MOUSE
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MouseKeyTest {
    private val current = loadLayoutFromString(File("src/main/assets/default_layout.json").readText())
    private fun ControlLayout.mouseKeys() = layers.flatMap { it.normalButtons }.filter { key -> key.clickEvents.any { it.key == LAUNCHER_EVENT_SWITCH_MOUSE } }

    @Test
    fun theDefaultLayoutHasOne() {
        assertTrue(current.hasMouseKey())
        assertEquals("every key keeps an id of its own", current.layers.flatMap { it.normalButtons }.size, current.layers.flatMap { it.normalButtons }.distinctBy { it.uuid }.size)
    }

    @Test
    fun olderLayoutsGetOne() {
        val old = current.copy(layers = current.layers.map { layer -> layer.copy(normalButtons = layer.normalButtons.filter { it !in current.mouseKeys() }) })
        assertFalse(old.hasMouseKey())
        val new = checkNotNull(old.withMouseKey())
        val key = new.mouseKeys().single()
        assertEquals(ClickEvent.Type.LauncherEvent, key.clickEvents.single().type)
        assertEquals("Mouse", key.text.default)
        val keyboardY = old.layers.flatMap { it.normalButtons }.first { button -> button.clickEvents.any { it.key == LAUNCHER_EVENT_SWITCH_IME } }.position.y
        assertEquals("beside the key for the keyboard", keyboardY, key.position.y)
        assertTrue(old.layers.flatMap { it.normalButtons }.none { it.position == key.position })
        assertEquals(old.layers.sumOf { it.normalButtons.size } + 1, new.layers.sumOf { it.normalButtons.size })
        assertNull("nothing that it could look like", EmptyControlLayout.withMouseKey())
    }
}

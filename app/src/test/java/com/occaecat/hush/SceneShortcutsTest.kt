package com.occaecat.hush

import com.occaecat.hush.scenes.Scene
import com.occaecat.hush.scenes.SceneAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneShortcutsTest {
    private fun scene(id: String, name: String = id.replaceFirstChar { it.uppercase() }, icon: String = "star") =
        Scene(id, name, icon, SceneAction())

    @Test
    fun noDeviceNoShortcuts() {
        assertTrue(SceneShortcuts.specs(null, listOf(scene("commute"))).isEmpty())
    }

    @Test
    fun keepsTheOrderAndStopsAtTheLimit() {
        val scenes = listOf("a", "b", "c", "d", "e", "f").map { scene(it) }
        val specs = SceneShortcuts.specs("sony:xm4", scenes)
        assertEquals(SceneShortcuts.MAX, specs.size)
        assertEquals(listOf("a", "b", "c", "d"), specs.map { it.scene })
        assertEquals(listOf("A", "B", "C", "D"), specs.map { it.label })
    }

    @Test
    fun aSceneWithoutANameIsLeftOut() {
        val specs = SceneShortcuts.specs("sony:xm4", listOf(scene("x", name = "  "), scene("walk", name = " Walk ", icon = "walk")))
        assertEquals(listOf("walk"), specs.map { it.scene })
        assertEquals("Walk", specs.single().label)
        assertEquals("walk", specs.single().icon)
    }

    @Test
    fun idsAreUniquePerDeviceAndScene() {
        val a = SceneShortcuts.spec("sony:xm4", scene("commute"))
        val b = SceneShortcuts.spec("jabra:elite10", scene("commute"))
        assertNotEquals(a.id, b.id)
        assertEquals(SceneShortcuts.id("sony:xm4", "commute"), a.id)
        assertEquals("sony:xm4", a.device)
    }

    @Test
    fun aNegativeLimitIsNone() {
        assertTrue(SceneShortcuts.specs("sony:xm4", listOf(scene("a")), max = -1).isEmpty())
    }
}

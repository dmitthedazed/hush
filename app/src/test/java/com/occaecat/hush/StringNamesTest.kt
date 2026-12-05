package com.occaecat.hush

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * Library modules don't namespace their resources, so in the merged app a string of the phone app replaces a brand
 * module's string of the same name. Same name, same text is harmless; same name, different text put "Turn off %1$s"
 * on Sony's power button.
 */
class StringNamesTest {
    private val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }

    /** The phone app, the UI kit and every module under devices/, so a new brand is checked without being listed here. */
    private val modules = listOf("app", "ui") + File(root, "devices").listFiles { f -> f.isDirectory }!!.map { "devices/${it.name}" }.sorted()

    @Test
    fun noTwoModulesGiveOneNameDifferentText() {
        val entry = Regex("""<string name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
        val texts = mutableMapOf<String, MutableMap<String, String>>()
        for (m in modules) {
            val file = File(root, "$m/src/main/res/values/strings.xml")
            if (!file.exists()) continue
            entry.findAll(file.readText()).forEach { texts.getOrPut(it.groupValues[1]) { mutableMapOf() }[m] = it.groupValues[2] }
        }
        val clashes = texts.filterValues { it.values.toSet().size > 1 }.mapValues { it.value.keys.toList() }
        assertEquals(emptyMap<String, List<String>>(), clashes)
    }
}

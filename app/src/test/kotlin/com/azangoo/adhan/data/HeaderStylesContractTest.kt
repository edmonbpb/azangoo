package com.azangoo.adhan.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HeaderStylesContractTest {

    @Test
    fun headerStylesListHasExactlyTheSixExpectedValues() {
        val source = locateSettingsStore()
        val listBlock = Regex("val HEADER_STYLES = listOf\\(([^)]*)\\)")
            .find(source)?.groupValues?.get(1)
            ?: throw AssertionError("HEADER_STYLES declaration not found in SettingsStore.kt")
        val values = Regex("\"([^\"]+)\"").findAll(listBlock).map { it.groupValues[1] }.toList()

        assertEquals(listOf("center", "spread", "chips", "columns", "trio", "glass"), values)
        // Fallback must always be a member of the list.
        assertTrue("fallback HERO_CENTER must be the first head of HEADER_STYLES", values.first() == "center")
    }

    private fun locateSettingsStore(): String {
        val tried = ArrayList<String>()
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val direct = File(dir, "app/src/main/kotlin/com/azangoo/adhan/data/SettingsStore.kt")
            tried.add(direct.path)
            if (direct.isFile) return direct.readText()
            dir = dir.parentFile
        }
        throw AssertionError("Could not locate SettingsStore.kt; tried: $tried")
    }
}

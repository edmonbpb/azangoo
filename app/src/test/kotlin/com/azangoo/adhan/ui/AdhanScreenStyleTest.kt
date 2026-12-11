package com.azangoo.adhan.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class AdhanScreenStyleTest {

    @Test
    fun allSixStylesHaveUniqueKeysAndLayouts() {
        val entries = AdhanScreenStyle.entries
        assertEquals(6, entries.size)
        assertEquals(6, entries.map { it.key }.distinct().size)
        assertEquals(6, entries.map { it.layoutRes }.distinct().size)
    }

    @Test
    fun fromKeyResolvesKnownAndFallsBackToMihrab() {
        for (style in AdhanScreenStyle.entries) {
            assertEquals(style, AdhanScreenStyle.fromKey(style.key))
        }
        assertEquals(AdhanScreenStyle.MIHRAB, AdhanScreenStyle.fromKey(null))
        assertEquals(AdhanScreenStyle.MIHRAB, AdhanScreenStyle.fromKey("unknown_style"))
        assertNotEquals(AdhanScreenStyle.HORIZON.layoutRes, AdhanScreenStyle.AMOLED.layoutRes)
    }
}

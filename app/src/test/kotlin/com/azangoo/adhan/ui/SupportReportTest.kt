package com.azangoo.adhan.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The support report is pasted into a chat by a volunteer, so its shape and order must not drift
 * between phones: the same fixes appear in the same lines, and a failing permission probe reads as
 * "not granted" instead of dropping a line.
 */
class SupportReportTest {

    @Test
    fun format_keepsFixedOrderAndNoTrailingBlankLine() {
        val text = SupportReport.format(
            device = "samsung SM-A155F",
            androidVersion = "16 (SDK 36)",
            appVersion = "2.1.1",
            channel = "direct",
            permissions = listOf("notification" to true, "exact alarm" to false)
        )
        assertEquals(
            "azangoo technical report\n" +
                "device: samsung SM-A155F\n" +
                "android: 16 (SDK 36)\n" +
                "app: 2.1.1\n" +
                "channel: direct\n" +
                "notification: granted\n" +
                "exact alarm: not granted",
            text
        )
        assertFalse("block must not end with a newline", text.endsWith("\n"))
    }

    @Test
    fun format_withNoPermissions_stillHasFiveLines() {
        val text = SupportReport.format("d", "a", "v", "direct", emptyList())
        assertEquals(5, text.lines().size)
        assertTrue(text.startsWith("azangoo technical report"))
    }
}

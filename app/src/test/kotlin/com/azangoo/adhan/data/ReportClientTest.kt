package com.azangoo.adhan.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportClientTest {

    private val client = ReportClient()

    @Test
    fun payloadCarriesExactlyTheFourWireKeys() {
        val payload = client.buildPayload(
            ReportClient.Draft(ReportClient.Type.BUG, "the ticker froze"),
            "2.1.0",
            "Samsung SM-A013G / Android 10"
        )
        val json = JSONObject(payload)

        assertEquals(
            setOf("type", "text", "app_version", "device"),
            json.keys().asSequence().toSet()
        )
        assertEquals("bug", json.getString("type"))
        assertEquals("the ticker froze", json.getString("text"))
        assertEquals("2.1.0", json.getString("app_version"))
        assertEquals("Samsung SM-A013G / Android 10", json.getString("device"))
    }

    @Test
    fun payloadEscapesQuotesNewlinesAndPersianText() {
        val text = "خطِ «اذان»\nhe said \"no\"\\ and \\n stayed literal"
        val json = JSONObject(
            client.buildPayload(
                ReportClient.Draft(ReportClient.Type.SUGGESTION, text),
                "2.1.0",
                "d"
            )
        )

        assertEquals("suggestion", json.getString("type"))
        assertEquals(text, json.getString("text"))
    }

    @Test
    fun trimTextCollapsesBlankRunsToASingleBlankLine() {
        assertEquals("a\n\nb", client.trimText("a\n\n\n\nb"))
        assertEquals("a\n\nb", client.trimText("a\n   \n\t\nb"))
        assertEquals("a\nb", client.trimText("a\nb"))
        assertEquals("a b", client.trimText("  a b  "))
    }

    @Test
    fun trimTextTreatsWindowsNewlinesAsLineBreaks() {
        assertEquals("a\n\nb", client.trimText("a\r\n\r\n\r\nb"))
        assertEquals("a\nb", client.trimText("a\rb"))
    }

    @Test
    fun trimTextCapsAtTheCounterValue() {
        val capped = client.trimText("x".repeat(ReportClient.MAX_TEXT + 500))

        assertEquals(4000, ReportClient.MAX_TEXT)
        assertEquals(4000, capped.length)
    }

    @Test
    fun trimTextLeavesTextExactlyAtTheCapAlone() {
        val exact = "y".repeat(ReportClient.MAX_TEXT)

        assertEquals(exact, client.trimText(exact))
    }

    @Test
    fun deviceLabelCollapsesWhitespaceAndTrims() {
        assertEquals("Google Pixel 4a / Android 13", client.deviceLabel("Google \n  Pixel 4a / Android\t13 "))
        assertEquals("Google Pixel 4a / Android 13", client.deviceLabel("Google Pixel 4a / Android 13"))
    }

    @Test
    fun deviceLabelCapsAtOneHundredAndTwentyCharacters() {
        val label = client.deviceLabel("m".repeat(300))

        assertEquals(120, ReportClient.MAX_DEVICE)
        assertEquals(120, label.length)
    }

    @Test
    fun mapStatusNamesEachOutcomeTheFormReports() {
        assertSame(ReportClient.Result.Ok, client.mapStatus(200))
        assertSame(ReportClient.Result.Ok, client.mapStatus(204))
        assertSame(ReportClient.Result.TooLong, client.mapStatus(413))
        assertSame(ReportClient.Result.RateLimited, client.mapStatus(429))
        assertSame(ReportClient.Result.Rejected, client.mapStatus(400))
    }

    @Test
    fun mapStatusTreatsEverythingElseAsServerError() {
        for (code in listOf(0, 301, 401, 403, 404, 405, 418, 500, 502, 503)) {
            assertSame("code $code", ReportClient.Result.ServerError, client.mapStatus(code))
        }
    }

    @Test
    fun typeWireValuesMatchTheWorkerVocabulary() {
        assertEquals("bug", ReportClient.Type.BUG.wire)
        assertEquals("suggestion", ReportClient.Type.SUGGESTION.wire)
    }

    @Test
    fun payloadOfATrimmedDraftIsStillValidJson() {
        val draft = ReportClient.Draft(ReportClient.Type.BUG, client.trimText("a\n\n\n\nb"))
        val json = JSONObject(client.buildPayload(draft, "2.1.0", client.deviceLabel("x y")))

        assertEquals("a\n\nb", json.getString("text"))
        assertTrue(json.getString("text").length <= ReportClient.MAX_TEXT)
    }

    @Test
    fun blankDiagnosticsAreOmittedRatherThanSentAsAnEmptyKey() {
        val json = JSONObject(
            client.buildPayload(ReportClient.Draft(ReportClient.Type.BUG, "x"), "2.1.0", "d", "   ")
        )

        assertEquals(
            setOf("type", "text", "app_version", "device"),
            json.keys().asSequence().toSet()
        )
    }

    @Test
    fun diagnosticsThatFitsIsSentWhole() {
        val block = DiagnosticsFormat.HEADER + "\n### Diagnostics\nenv: app=2.1.0"

        val json = JSONObject(
            client.buildPayload(ReportClient.Draft(ReportClient.Type.BUG, "x"), "2.1.0", "d", block)
        )

        assertEquals(block, json.getString("diagnostics"))
    }

    @Test
    fun escapingHeavyDiagnosticsStaysUnderTheRelayByteCapAndKeepsTheText() {
        // Every quote and newline grows on the wire, so characters alone would pass while bytes fail.
        val heavy = (1..400).joinToString("\n") { "line \"$it\" \\ evening" }
        val text = "ز".repeat(2000)

        val payload = client.buildPayload(
            ReportClient.Draft(ReportClient.Type.BUG, text),
            "2.1.0",
            "d",
            heavy
        )

        assertTrue(
            "payload is ${payload.toByteArray(Charsets.UTF_8).size} bytes",
            payload.toByteArray(Charsets.UTF_8).size <= ReportClient.MAX_WIRE_BYTES
        )
        assertEquals(text, JSONObject(payload).getString("text"))
    }

    @Test
    fun aShrunkDiagnosticsBlockEndsOnALineBoundary() {
        val heavy = (1..400).joinToString("\n") { "line \"$it\" \\ evening" }

        val json = JSONObject(
            client.buildPayload(
                ReportClient.Draft(ReportClient.Type.BUG, "ز".repeat(3000)),
                "2.1.0",
                "d",
                heavy
            )
        )

        val kept = json.getString("diagnostics")
        assertTrue(kept.isNotEmpty())
        assertTrue("half a line was kept", kept.lines().all { heavy.lines().contains(it) })
    }
}

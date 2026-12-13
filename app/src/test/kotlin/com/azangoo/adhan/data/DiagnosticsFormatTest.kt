package com.azangoo.adhan.data

import com.azangoo.adhan.core.Prayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsFormatTest {
    private val fajrAt = 1_796_349_420_000L
    private val dhuhrAt = 1_796_373_600_000L

    private val ENTRY_LINE = Regex("""\d{4}-\d{2}-\d{2} \d{2}:\d{2} [A-Z]+ [A-Z_]+( .*)?""")
    private val MISSED_LINE = Regex("""\d{4}-\d{2}-\d{2} [A-Z]+ no-record""")

    private fun entry(at: Long, prayer: Prayer, outcome: PrayerOutcome, detail: String = "") =
        PrayerLogEntry(at, "2026-12-04", prayer.name, outcome, detail)

    private fun logLine(entry: PrayerLogEntry) =
        "${DiagnosticsFormat.stamp(entry.at, "Asia/Tehran")} ${entry.prayer} ${entry.outcome.name} ${entry.detail}".trim()

    private fun manyEntries(count: Int) = (0 until count).map { index ->
        entry(
            fajrAt + index * 60_000L,
            Prayer.FAJR,
            PrayerOutcome.NO_AUDIO,
            "player.start=false reason=no-stream-available-here"
        )
    }

    private fun sampleSnapshot(
        entries: List<PrayerLogEntry>? = null,
        missing: List<Pair<String, Prayer>>? = null
    ) = DiagnosticsSnapshot(
        appVersion = "2.1.0",
        device = "samsung SM-A155F / Android 16 (36)",
        method = "TEHRAN",
        origin = "manual",
        zone = "Asia/Tehran",
        sound = DiagnosticsFormat.soundTokens(
            specs = mapOf(
                Prayer.FAJR to "bundled",
                Prayer.DHUHR to "file",
                Prayer.ASR to "silent",
                Prayer.MAGHRIB to "bundled",
                Prayer.ISHA to "bundled"
            ),
            enabled = setOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA)
        ),
        volume = "0.70",
        health = DiagnosticsFormat.healthTokens(
            green = mapOf(
                "notif" to true,
                "exact" to true,
                "battery" to false,
                "location" to true,
                "fullscreen" to false,
                "overlay" to false
            ),
            order = listOf("notif", "exact", "battery", "location", "fullscreen", "overlay")
        ),
        scheduledDay = "2026-12-05",
        entries = entries ?: listOf(
            entry(fajrAt, Prayer.FAJR, PrayerOutcome.PLAYED),
            entry(dhuhrAt, Prayer.DHUHR, PrayerOutcome.SHOWN_ONLY, "mode=NOTIFICATION_ONLY")
        ),
        missing = missing ?: listOf("2026-12-04" to Prayer.ISHA),
        nowMillis = dhuhrAt
    )

    @Test fun blockMatchesTheContractSampleExactly() {
        val expected = """
            <!-- azangoo-diagnostics -->
            ### Diagnostics
            env: app=2.1.0
            env: device=samsung SM-A155F / Android 16 (36)
            env: method=TEHRAN
            env: origin=manual
            env: zone=Asia/Tehran
            env: sound=FAJR=bundled DHUHR=file ASR=silent MAGHRIB=bundled ISHA=bundled
            env: volume=0.70
            env: health=notif=1 exact=1 battery=0 location=1 fullscreen=0 overlay=0
            env: scheduled=2026-12-05
            log:
            2026-12-04 05:27 FAJR PLAYED
            2026-12-04 12:10 DHUHR SHOWN_ONLY mode=NOTIFICATION_ONLY
            missed:
            2026-12-04 ISHA no-record
        """.trimIndent()

        assertEquals(expected, DiagnosticsFormat.block(sampleSnapshot()))
    }

    @Test fun blockCarriesNoCoordinates() {
        val block = DiagnosticsFormat.block(sampleSnapshot())

        assertTrue("coords line must be gone", !block.contains("coords="))
        assertTrue("elevation must be gone", !block.contains("elev="))
        assertTrue(
            "no latitude,longitude pair may appear",
            !Regex("""-?\d{1,3}\.\d+,-?\d{1,3}\.\d+""").containsMatchIn(block)
        )
    }

    @Test fun blockStartsWithTheHeaderLine() {
        val firstLine = DiagnosticsFormat.block(sampleSnapshot()).lineSequence().first()

        assertEquals(DiagnosticsFormat.HEADER, firstLine)
    }

    @Test fun emptyEntriesPrintNoneUnderLog() {
        val block = DiagnosticsFormat.block(sampleSnapshot(entries = emptyList()))

        assertTrue(block.contains("log:\nnone\nmissed:"))
    }

    @Test fun emptyMissingPrintsNoneUnderMissed() {
        val block = DiagnosticsFormat.block(sampleSnapshot(missing = emptyList()))

        assertTrue(block.endsWith("missed:\nnone"))
    }

    @Test fun entriesArePrintedOldestFirst() {
        val block = DiagnosticsFormat.block(
            sampleSnapshot(
                entries = listOf(
                    entry(dhuhrAt, Prayer.DHUHR, PrayerOutcome.PLAYED),
                    entry(fajrAt, Prayer.FAJR, PrayerOutcome.PLAYED)
                )
            )
        )

        assertTrue(block.indexOf("FAJR PLAYED") < block.indexOf("DHUHR PLAYED"))
    }

    @Test fun oversizedBlockStaysWithinMaxBlock() {
        val block = DiagnosticsFormat.block(sampleSnapshot(entries = manyEntries(400)))

        assertTrue(block.length <= DiagnosticsFormat.MAX_BLOCK)
        assertTrue(block.startsWith(DiagnosticsFormat.HEADER))
    }

    @Test fun oversizedBlockKeepsMissedAndNewestLogLinesAndDropsOldest() {
        val entries = manyEntries(400)
        val block = DiagnosticsFormat.block(sampleSnapshot(entries = entries))

        val newest = entries.last()
        val oldest = entries.first()
        assertTrue("newest entry must survive", block.contains(logLine(newest)))
        assertTrue("oldest entry must be dropped", !block.contains(logLine(oldest)))
        assertTrue("missed section must survive", block.contains("missed:"))
        assertTrue("missed line must survive", block.contains("2026-12-04 ISHA no-record"))
        assertTrue(block.indexOf("missed:") > block.indexOf("log:"))
    }

    @Test fun oversizedBlockEmitsOnlyCompleteLines() {
        val block = DiagnosticsFormat.block(sampleSnapshot(entries = manyEntries(400)))
        val lines = block.split("\n")
        val logLines = lines.subList(lines.indexOf("log:") + 1, lines.indexOf("missed:"))

        assertTrue("log must survive at least one line", logLines.isNotEmpty())
        logLines.forEach { line ->
            assertTrue("truncated line: '$line'", ENTRY_LINE.matches(line))
        }
        lines.forEach { line ->
            assertTrue("dangling fragment: '$line'", line.isNotEmpty())
        }
        assertTrue("block must end on a whole line", lines.last() == "2026-12-04 ISHA no-record")
    }

    @Test fun missedSectionIsTrimmedOnlyWhenItAloneOverflows() {
        val many = (0 until 600).map { index ->
            "2026-11-${(index % 28 + 1).toString().padStart(2, '0')}" to Prayer.FAJR
        }
        val block = DiagnosticsFormat.block(sampleSnapshot(entries = emptyList(), missing = many))
        val missedLines = block.split("\n").dropWhile { it != "missed:" }.drop(1)

        assertTrue(block.length <= DiagnosticsFormat.MAX_BLOCK)
        assertTrue(block.startsWith(DiagnosticsFormat.HEADER))
        assertTrue(block.contains("\nmissed:\n"))
        assertTrue("misses must be trimmed", missedLines.size < many.size)
        assertTrue("misses may not vanish", missedLines.isNotEmpty())
        missedLines.forEach { line ->
            assertTrue("truncated missed line: '$line'", MISSED_LINE.matches(line))
        }
    }

    @Test fun normalSizedBlockKeepsItsShape() {
        val block = DiagnosticsFormat.block(sampleSnapshot())
        val lines = block.split("\n")

        assertEquals(DiagnosticsFormat.HEADER, lines.first())
        assertTrue(lines.contains("log:"))
        assertTrue(lines.contains("missed:"))
        assertTrue(block.length < DiagnosticsFormat.MAX_BLOCK)
    }

    @Test fun newlinesInDetailBecomeSpacesAndNeverForgeALine() {
        val block = DiagnosticsFormat.block(
            sampleSnapshot(entries = listOf(entry(fajrAt, Prayer.FAJR, PrayerOutcome.PLAYED, "a\nb\rc")))
        )

        assertTrue(block.contains("2026-12-04 05:27 FAJR PLAYED a b c"))
        // One injected break per detail must not become a second log line.
        assertEquals(1, block.split("\n").count { it.contains("FAJR PLAYED") })
    }

    @Test fun stampUsesTheGivenZone() {
        assertEquals("2026-12-04 05:27", DiagnosticsFormat.stamp(fajrAt, "Asia/Tehran"))
    }

    @Test fun stampFallsBackWhenTheZoneIsUnknown() {
        val stamped = DiagnosticsFormat.stamp(fajrAt, "Not/AZone")

        assertTrue(Regex("""\d{4}-\d{2}-\d{2} \d{2}:\d{2}""").matches(stamped))
    }

    @Test fun soundTokensAreInAlarmOrderAndSkipDisabled() {
        val tokens = DiagnosticsFormat.soundTokens(
            specs = mapOf(
                Prayer.ISHA to "bundled",
                Prayer.FAJR to "bundled",
                Prayer.ASR to "file",
                Prayer.SUNRISE to "bundled"
            ),
            enabled = setOf(Prayer.ISHA, Prayer.FAJR, Prayer.ASR)
        )

        assertEquals("FAJR=bundled ASR=file ISHA=bundled", tokens)
    }

    @Test fun healthTokensFollowTheGivenOrder() {
        val tokens = DiagnosticsFormat.healthTokens(
            green = mapOf("exact" to true, "notif" to false, "overlay" to true),
            order = listOf("notif", "exact", "overlay", "absent")
        )

        assertEquals("notif=0 exact=1 overlay=1 absent=0", tokens)
    }
}

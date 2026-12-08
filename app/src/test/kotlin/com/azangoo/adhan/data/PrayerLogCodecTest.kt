package com.azangoo.adhan.data

import com.azangoo.adhan.core.Prayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrayerLogCodecTest {
    private fun entry(
        at: Long,
        prayer: Prayer,
        outcome: PrayerOutcome = PrayerOutcome.PLAYED,
        detail: String = "",
        day: String = "2026-12-04"
    ) = PrayerLogEntry(at, day, prayer.name, outcome, detail)

    @Test fun encodeDecodeRoundTripsSanitisedDetail() {
        val original = listOf(
            entry(1_000L, Prayer.FAJR, PrayerOutcome.PLAYED),
            entry(2_000L, Prayer.DHUHR, PrayerOutcome.SHOWN_ONLY, "mode\tNOTIFICATION_ONLY"),
            entry(3_000L, Prayer.ASR, PrayerOutcome.DISMISSED, "stop\nnow"),
            entry(4_000L, Prayer.MAGHRIB, PrayerOutcome.NO_AUDIO, "player.start=false"),
            entry(5_000L, Prayer.ISHA, PrayerOutcome.SILENT, "spec=silent")
        )

        val decoded = PrayerLogCodec.decode(PrayerLogCodec.encode(original))

        assertEquals(
            listOf(
                "mode NOTIFICATION_ONLY",
                "stop now",
                "player.start=false",
                "spec=silent"
            ),
            decoded.drop(1).map { it.detail }
        )
        assertEquals(original.size, decoded.size)
        assertEquals(original.map { it.at }, decoded.map { it.at })
        assertEquals(original.map { it.prayer }, decoded.map { it.prayer })
        assertEquals(original.map { it.outcome }, decoded.map { it.outcome })
        assertEquals(original.map { it.day }, decoded.map { it.day })
    }

    @Test fun encodeHasOneLinePerEntryAndNoTrailingNewline() {
        val text = PrayerLogCodec.encode(
            listOf(entry(1_000L, Prayer.FAJR), entry(2_000L, Prayer.ISHA))
        )

        assertEquals(2, text.split("\n").size)
        assertFalse(text.endsWith("\n"))
        assertTrue(text.startsWith("1000\t2026-12-04\tFAJR\tPLAYED\t"))
    }

    @Test fun encodeClampsDetailLength() {
        val long = "x".repeat(200)
        val text = PrayerLogCodec.encode(listOf(entry(1_000L, Prayer.FAJR, detail = long)))

        val detail = text.substringAfterLast('\t')
        assertEquals(PrayerLogCodec.MAX_DETAIL, detail.length)
    }

    @Test fun decodeOfGarbageReturnsOnlyParsableLines() {
        val raw = listOf(
            "",
            "not a line",
            "1000\t2026-12-04\tNO_SUCH_PRAYER\tPLAYED\t",
            "1000\t2026-12-04\tFAJR\tNO_SUCH_OUTCOME\t",
            "notalong\t2026-12-04\tFAJR\tPLAYED\t",
            "2000\t2026-12-04\tISHA\tPLAYED\tok"
        ).joinToString("\n")

        val decoded = PrayerLogCodec.decode(raw)

        assertEquals(1, decoded.size)
        assertEquals(Prayer.ISHA, Prayer.valueOf(decoded[0].prayer))
        assertEquals(2_000L, decoded[0].at)
        assertEquals("ok", decoded[0].detail)
    }

    @Test fun decodeOfNullAndEmptyReturnsEmptyList() {
        assertEquals(emptyList<PrayerLogEntry>(), PrayerLogCodec.decode(null))
        assertEquals(emptyList<PrayerLogEntry>(), PrayerLogCodec.decode(""))
        assertEquals(emptyList<PrayerLogEntry>(), PrayerLogCodec.decode("\n \n\t\n"))
    }

    @Test fun decodeToleratesMissingDetailField() {
        val decoded = PrayerLogCodec.decode("3000\t2026-12-04\tFAJR\tDISABLED")

        assertEquals(1, decoded.size)
        assertEquals("", decoded[0].detail)
        assertEquals(PrayerOutcome.DISABLED, decoded[0].outcome)
    }

    @Test fun decodeSortsByAtAscending() {
        val raw = listOf(
            "3000\t2026-12-04\tASR\tPLAYED\t",
            "1000\t2026-12-04\tFAJR\tPLAYED\t",
            "2000\t2026-12-04\tDHUHR\tPLAYED\t"
        ).joinToString("\n")

        assertEquals(listOf(1_000L, 2_000L, 3_000L), PrayerLogCodec.decode(raw).map { it.at })
    }

    @Test fun trimDropsEntriesOutsideTheWindow() {
        val now = 1_000_000_000L
        val hour = 3_600_000L
        val entries = listOf(
            entry(now - 80 * hour, Prayer.FAJR),
            entry(now - 71 * hour, Prayer.DHUHR),
            entry(now - hour, Prayer.ASR)
        )

        val trimmed = PrayerLogCodec.trim(entries, now)

        assertEquals(listOf(Prayer.DHUHR, Prayer.ASR), trimmed.map { Prayer.valueOf(it.prayer) })
    }

    @Test fun trimKeepsNewestWhenOverTheCap() {
        val entries = (1..10).map { entry(it.toLong(), Prayer.FAJR) }

        val trimmed = PrayerLogCodec.trim(entries, nowMillis = 1_000L, windowHours = 720, maxEntries = 3)

        assertEquals(listOf(8L, 9L, 10L), trimmed.map { it.at })
    }

    @Test fun appendAddsAndTrims() {
        val now = 10_000_000L
        val existing = listOf(entry(now - 1_000L, Prayer.FAJR))

        val next = PrayerLogCodec.append(existing, entry(now, Prayer.DHUHR), now)

        assertEquals(listOf(now - 1_000L, now), next.map { it.at })
    }

    @Test fun latestForDayKeepsNewestPerPrayerAndIgnoresOtherDays() {
        val entries = listOf(
            entry(1_000L, Prayer.FAJR, PrayerOutcome.SHOWN_ONLY),
            entry(5_000L, Prayer.FAJR, PrayerOutcome.PLAYED),
            entry(2_000L, Prayer.DHUHR, PrayerOutcome.PLAYED),
            entry(9_000L, Prayer.ASR, PrayerOutcome.PLAYED, day = "2026-12-03")
        )

        val latest = PrayerLogCodec.latestForDay(entries, "2026-12-04")

        assertEquals(setOf(Prayer.FAJR, Prayer.DHUHR), latest.keys)
        assertEquals(PrayerOutcome.PLAYED, latest.getValue(Prayer.FAJR).outcome)
        assertEquals(5_000L, latest.getValue(Prayer.FAJR).at)
        assertEquals(2_000L, latest.getValue(Prayer.DHUHR).at)
    }

    @Test fun latestForDayBreaksTiesWithTheLaterElement() {
        val entries = listOf(
            entry(7_000L, Prayer.FAJR, PrayerOutcome.SHOWN_ONLY),
            entry(7_000L, Prayer.FAJR, PrayerOutcome.PLAYED)
        )

        val latest = PrayerLogCodec.latestForDay(entries, "2026-12-04")

        assertEquals(PrayerOutcome.PLAYED, latest.getValue(Prayer.FAJR).outcome)
    }

    @Test fun missingListsEnabledPrayersWithNoDelivery() {
        val now = 100_000L
        val scheduled = mapOf(
            Prayer.FAJR to 10_000L,
            Prayer.DHUHR to 20_000L,
            Prayer.ASR to 30_000L,
            Prayer.MAGHRIB to 200_000L
        )
        val entries = listOf(
            entry(20_500L, Prayer.DHUHR, PrayerOutcome.PLAYED)
        )
        val enabled = setOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA)

        val missing = PrayerLogCodec.missing(entries, "2026-12-04", scheduled, enabled, now)

        assertEquals(listOf(Prayer.FAJR, Prayer.ASR), missing)
    }

    @Test fun missingIgnoresAnEntryLoggedBeforeItsScheduledInstant() {
        val scheduled = mapOf(Prayer.FAJR to 10_000L)
        val entries = listOf(entry(9_000L, Prayer.FAJR, PrayerOutcome.SHOWN_ONLY))

        val missing = PrayerLogCodec.missing(
            entries, "2026-12-04", scheduled, setOf(Prayer.FAJR), nowMillis = 20_000L
        )

        assertEquals(listOf(Prayer.FAJR), missing)
    }

    @Test fun missingNeverListsDisabledOrNotYetDuePrayers() {
        val scheduled = mapOf(
            Prayer.FAJR to 10_000L,
            Prayer.DHUHR to 11_000L,
            Prayer.ISHA to 500_000L
        )

        val missing = PrayerLogCodec.missing(
            entries = emptyList(),
            day = "2026-12-04",
            scheduled = scheduled,
            enabled = setOf(Prayer.FAJR, Prayer.ISHA),
            nowMillis = 20_000L
        )

        assertEquals(listOf(Prayer.FAJR), missing)
    }

    @Test fun missingIsOrderedByPrayerOrder() {
        val scheduled = Prayer.alarmOrder.associateWith { 1_000L }
        val enabled = setOf(Prayer.ISHA, Prayer.FAJR, Prayer.ASR)

        val missing = PrayerLogCodec.missing(emptyList(), "2026-12-04", scheduled, enabled, 2_000L)

        assertEquals(listOf(Prayer.FAJR, Prayer.ASR, Prayer.ISHA), missing)
    }

    @Test fun daysAreDistinctNewestFirst() {
        val entries = listOf(
            entry(1_000L, Prayer.FAJR, day = "2026-12-02"),
            entry(2_000L, Prayer.DHUHR, day = "2026-12-04"),
            entry(3_000L, Prayer.ASR, day = "2026-12-03"),
            entry(4_000L, Prayer.MAGHRIB, day = "2026-12-04")
        )

        assertEquals(
            listOf("2026-12-04", "2026-12-03", "2026-12-02"),
            PrayerLogCodec.days(entries)
        )
        assertEquals(listOf("2026-12-04"), PrayerLogCodec.days(entries, limit = 1))
    }

    // ---- duplicate and not-scheduled bookkeeping ---------------------------------------------------

    @Test fun laterDuplicateDoesNotReplaceAnEarlierPlayedOutcome() {
        val entries = listOf(
            entry(5_000L, Prayer.FAJR, PrayerOutcome.PLAYED),
            entry(6_000L, Prayer.FAJR, PrayerOutcome.DUPLICATE_IGNORED, "dup=3")
        )

        val latest = PrayerLogCodec.latestForDay(entries, "2026-12-04")

        assertEquals(PrayerOutcome.PLAYED, latest.getValue(Prayer.FAJR).outcome)
        assertEquals(5_000L, latest.getValue(Prayer.FAJR).at)
    }

    @Test fun laterDuplicateDoesNotReplaceAnySubstantiveOutcome() {
        for (substantive in listOf(
            PrayerOutcome.SILENT,
            PrayerOutcome.NO_AUDIO,
            PrayerOutcome.SHOWN_ONLY,
            PrayerOutcome.DISMISSED,
            PrayerOutcome.DISABLED
        )) {
            val entries = listOf(
                entry(5_000L, Prayer.FAJR, substantive),
                entry(6_000L, Prayer.FAJR, PrayerOutcome.DUPLICATE_IGNORED)
            )
            val latest = PrayerLogCodec.latestForDay(entries, "2026-12-04")
            assertEquals(substantive, latest.getValue(Prayer.FAJR).outcome)
        }
    }

    @Test fun notScheduledNeverMasksASubstantiveOutcome() {
        val entries = listOf(
            entry(5_000L, Prayer.ISHA, PrayerOutcome.PLAYED),
            entry(6_000L, Prayer.ISHA, PrayerOutcome.NOT_SCHEDULED, "security-ex")
        )

        val latest = PrayerLogCodec.latestForDay(entries, "2026-12-04")

        assertEquals(PrayerOutcome.PLAYED, latest.getValue(Prayer.ISHA).outcome)
    }

    @Test fun onlyWeakOrDuplicateEntriesKeepsTheNewest() {
        val entries = listOf(
            entry(5_000L, Prayer.FAJR, PrayerOutcome.DUPLICATE_IGNORED, "dup=1"),
            entry(6_000L, Prayer.FAJR, PrayerOutcome.NOT_SCHEDULED, "security-ex")
        )

        val latest = PrayerLogCodec.latestForDay(entries, "2026-12-04")

        assertEquals(PrayerOutcome.NOT_SCHEDULED, latest.getValue(Prayer.FAJR).outcome)
        assertEquals(6_000L, latest.getValue(Prayer.FAJR).at)
    }

    @Test fun newOutcomesRoundTripThroughEncodeAndDecode() {
        val entries = listOf(
            entry(1_000L, Prayer.FAJR, PrayerOutcome.DUPLICATE_IGNORED, "dup=7"),
            entry(2_000L, Prayer.ISHA, PrayerOutcome.NOT_SCHEDULED, "no-coords")
        )

        val decoded = PrayerLogCodec.decode(PrayerLogCodec.encode(entries))

        assertEquals(
            listOf(PrayerOutcome.DUPLICATE_IGNORED, PrayerOutcome.NOT_SCHEDULED),
            decoded.map { it.outcome }
        )
        assertEquals(listOf("dup=7", "no-coords"), decoded.map { it.detail })
    }

    @Test fun oldRawStringsWithoutTheNewOutcomesStillDecode() {
        // A log written by an older build that predates the two new outcomes.
        val raw = listOf(
            "1000\t2026-12-04\tFAJR\tPLAYED\t",
            "2000\t2026-12-04\tDHUHR\tDISABLED\t"
        ).joinToString("\n")

        val decoded = PrayerLogCodec.decode(raw)

        assertEquals(2, decoded.size)
        assertEquals(PrayerOutcome.PLAYED, decoded[0].outcome)
        assertEquals(PrayerOutcome.DISABLED, decoded[1].outcome)
    }

    // ---- strength wins over timestamps (clock jump / unsorted input) ------------------------------

    @Test fun substantiveWithAnOlderTimestampStillBeatsANewerWeakEntry() {
        // Intentionally unsorted: the substantive entry has the older clock stamp, the weak duplicate
        // the newer one - as after a device clock jump. Strength must win, not timestamp.
        val entries = listOf(
            entry(2_000L, Prayer.FAJR, PrayerOutcome.DUPLICATE_IGNORED, "dup=1"),
            entry(1_000L, Prayer.FAJR, PrayerOutcome.PLAYED)
        )

        val latest = PrayerLogCodec.latestForDay(entries, "2026-12-04")

        assertEquals(PrayerOutcome.PLAYED, latest.getValue(Prayer.FAJR).outcome)
        assertEquals(1_000L, latest.getValue(Prayer.FAJR).at)
    }

    @Test fun weakWithAnOlderTimestampCannotReplaceASubstantiveOutcome() {
        val entries = listOf(
            entry(1_000L, Prayer.FAJR, PrayerOutcome.PLAYED),
            entry(500L, Prayer.FAJR, PrayerOutcome.DUPLICATE_IGNORED, "dup=2")
        )

        val latest = PrayerLogCodec.latestForDay(entries, "2026-12-04")

        assertEquals(PrayerOutcome.PLAYED, latest.getValue(Prayer.FAJR).outcome)
    }

    @Test fun genuinelyLaterSubstantiveOutcomeStillWins() {
        val entries = listOf(
            entry(1_000L, Prayer.FAJR, PrayerOutcome.DUPLICATE_IGNORED, "dup=1"),
            entry(2_000L, Prayer.FAJR, PrayerOutcome.PLAYED)
        )

        val latest = PrayerLogCodec.latestForDay(entries, "2026-12-04")

        assertEquals(PrayerOutcome.PLAYED, latest.getValue(Prayer.FAJR).outcome)
        assertEquals(2_000L, latest.getValue(Prayer.FAJR).at)
    }
}

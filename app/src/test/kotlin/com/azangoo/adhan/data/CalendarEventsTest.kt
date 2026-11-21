package com.azangoo.adhan.data

import com.azangoo.adhan.core.HijriCalendar
import com.azangoo.adhan.core.HijriDate
import com.azangoo.adhan.core.JalaliDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/**
 * Guards the bundled occasion table against the two assets it depends on, read from disk like
 * [CitiesFaDataTest] does: `events.csv` and `hijri_calibration.csv`.
 *
 * The lunar dates cannot be checked against the arithmetic calendar, which runs one day behind
 * the official one, so every Hijri assertion is pinned to what the measured table says. The
 * Ashura 1448 literal below was recomputed from `hijri_calibration.csv`
 * (1448-01-01 = 2026-06-16 + 9 days) rather than copied from memory.
 */
class CalendarEventsTest {

    private val eventsCsv = File("src/main/assets/events.csv")
    private val calibrationCsv = File("src/main/assets/hijri_calibration.csv")

    private val occasions: List<Occasion> by lazy {
        assertTrue("${eventsCsv.path} is missing", eventsCsv.isFile)
        CalendarEvents.parse(eventsCsv.readText())
    }

    private val calendar: HijriCalendar by lazy {
        assertTrue("${calibrationCsv.path} is missing", calibrationCsv.isFile)
        HijriCalendar.fromCsv(calibrationCsv.readText())
    }

    // The table grew past its original 26 rows, so the row count is read from events.csv here
    // instead of being pinned: if CalendarEvents.parse ever skips a well-formed row, the counts
    // disagree and this test goes red rather than the screen silently losing an occasion.
    @Test
    fun parsesEveryCsvRowWithValidFields() {
        // Line 1 is the header; every remaining non-blank line must parse into an occasion.
        val dataRows = eventsCsv.readLines().drop(1).count { it.isNotBlank() }
        assertEquals(
            "rows in events.csv and parsed occasions disagree, so a row was silently dropped: ",
            dataRows,
            occasions.size
        )
        occasions.forEach { occasion ->
            assertTrue("kind ${occasion.kind}", occasion.kind == "jalali" || occasion.kind == "hijri")
            assertTrue("month ${occasion.month} of ${occasion.key}", occasion.month in 1..12)
            assertTrue("day ${occasion.day} of ${occasion.key}", occasion.day >= 1)
        }
    }

    @Test
    fun everyHijriDayFitsItsMeasuredMonthLength() {
        // 1448 is the reference year in the dispatch: the month lengths come from the table,
        // so a day past a 29-day month is caught before the screen ever asks for it.
        occasions.filter { it.kind == "hijri" }.forEach { occasion ->
            val length = calendar.lengthOf(1448, occasion.month)
            assertNotNull("no measured length for 1448/${occasion.month}", length)
            assertTrue(
                "day ${occasion.day} exceeds $length for 1448/${occasion.month} (${occasion.key})",
                occasion.day <= length!!
            )
        }
    }

    @Test
    fun noDuplicateKey() {
        val keys = occasions.map { it.key }
        assertEquals("duplicate keys: $keys", keys.size, keys.toSet().size)
    }

    @Test
    fun nowruz1405FallsOn2026March21() {
        val resolved = CalendarEvents.on(
            LocalDate.parse("2026-03-21"),
            calendar,
            occasions
        )
        assertTrue(
            "1 Farvardin 1405 did not resolve to 2026-03-21, got keys: ${resolved.map { it.key }}",
            resolved.any { it.key == "event_nowruz_1" }
        )
    }

    @Test
    fun ashura1448MatchesTheMeasuredTable() {
        // Recomputed from the calibration CSV inside this test, then pinned as a literal so a
        // regenerating script that moves the month start fails here rather than on a phone.
        val expected = LocalDate.parse(calibrationMonthStart(1448, 1)).plusDays(9)
        assertEquals("Ashura 1448 from the table", LocalDate.parse("2026-06-25"), expected)
        val ashura = occasions.first { it.key == "event_ashura" }
        assertEquals(
            "Ashura 1448 through gregorianOf",
            expected,
            calendar.gregorianOf(HijriDate(1448, ashura.month, ashura.day))
        )
        val onAshura = CalendarEvents.on(expected, calendar, occasions)
        assertTrue(
            "Ashura not found on its measured date, got: ${onAshura.map { it.key }}",
            onAshura.any { it.key == "event_ashura" }
        )
    }

    @Test
    fun nextFrom2026November17ReturnsAConsistentDistance() {
        val today = LocalDate.parse("2026-11-17")
        val next = CalendarEvents.next(today, calendar, occasions)
        assertNotNull("no occasion within 400 days of $today", next)
        val (occasion, distance) = next!!
        assertTrue("distance $distance outside 1..400", distance in 1..400)
        val resolved: LocalDate = when (occasion.kind) {
            "jalali" -> {
                val jalaliToday = JalaliDate.of(today)
                val years = listOf(jalaliToday.year, jalaliToday.year + 1).mapNotNull { year ->
                    if (occasion.day > JalaliDate.lengthOfMonth(year, occasion.month)) {
                        null
                    } else {
                        JalaliDate.toLocalDate(JalaliDate(year, occasion.month, occasion.day))
                    }
                }
                years.first { (it.toEpochDay() - today.toEpochDay()) == distance.toLong() }
            }
            "hijri" -> {
                val candidates =
                    (calendar.firstYear..calendar.lastYear).mapNotNull { year ->
                        calendar.gregorianOf(HijriDate(year, occasion.month, occasion.day))
                    }
                candidates.first { (it.toEpochDay() - today.toEpochDay()) == distance.toLong() }
            }
            else -> error("unexpected kind ${occasion.kind}")
        }
        assertEquals(occasion to distance, CalendarEvents.next(today, calendar, occasions))
        assertEquals(
            "resolved date for ${occasion.key} is not $distance days from $today",
            distance.toLong(),
            resolved.toEpochDay() - today.toEpochDay()
        )
        assertTrue("next returned today or the past", distance >= 1)
    }

    @Test
    fun holidaysInAban1405StaysWithinTheMonth() {
        val days = CalendarEvents.holidaysIn(JalaliDate(1405, 8, 1), calendar, occasions)
        assertTrue(
            "day numbers outside 1..30: $days",
            days.all { it in 1..30 }
        )
    }

    @Test
    fun parseSurvivesBlankAndMalformedText() {
        assertEquals(emptyList<Occasion>(), CalendarEvents.parse(""))
        assertEquals(emptyList<Occasion>(), CalendarEvents.parse("junk\nx,y"))
    }

    private fun calibrationMonthStart(year: Int, month: Int): String {
        calibrationCsv.readLines().drop(1).forEach { line ->
            val parts = line.split(',')
            if (parts.size == 3 && parts[0] == year.toString() && parts[1] == month.toString()) {
                return parts[2]
            }
        }
        error("no calibration row for $year/$month")
    }
}

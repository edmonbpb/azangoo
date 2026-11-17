package com.azangoo.adhan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

class HijriCalendarTest {
    private val csvFile = File("src/main/assets/hijri_calibration.csv")
    private val csv by lazy {
        assertTrue("${csvFile.path} is missing", csvFile.isFile)
        csvFile.readText()
    }
    private val calendar by lazy { HijriCalendar.fromCsv(csv) }

    private data class Start(val year: Int, val month: Int, val date: LocalDate)

    private fun starts(): List<Start> = csv.lineSequence().drop(1)
        .filter { it.isNotBlank() }
        .map { line ->
            val parts = line.split(',')
            Start(parts[0].toInt(), parts[1].toInt(), LocalDate.parse(parts[2]))
        }
        .toList()

    @Test
    fun tableHasFiveCompleteYearsAndContinuousMeasuredStarts() {
        val rows = starts()
        assertEquals(60, rows.size)
        assertEquals(1447..1451, rows.map { it.year }.distinct().let { it.first()..it.last() })
        for (year in 1447..1451) assertEquals(12, rows.count { it.year == year })

        val lengths = rows.zipWithNext().map { (current, next) ->
            val length = java.time.temporal.ChronoUnit.DAYS.between(current.date, next.date).toInt()
            assertTrue("${current.year}/${current.month} has $length days", length == 29 || length == 30)
            length
        }
        for (year in 1447..1450) {
            assertTrue("year $year length", lengths.drop((year - 1447) * 12).take(12).sum() in 354..355)
        }
    }

    @Test
    fun officialAnchorConvertsInBothDirections() {
        val date = LocalDate.of(2026, 11, 17)
        assertEquals(date, calendar.gregorianOf(HijriDate(1448, 6, 7)))
        assertEquals(HijriDate(1448, 6, 7), calendar.hijriOf(date))
    }

    @Test
    fun everyDayOfHijriYear1448RoundTrips() {
        val yearStarts = starts().filter { it.year == 1448 }
        for (monthIndex in yearStarts.indices) {
            val start = yearStarts[monthIndex]
            val end = yearStarts.getOrNull(monthIndex + 1)?.date ?: starts().first { it.year == 1449 && it.month == 1 }.date
            val length = java.time.temporal.ChronoUnit.DAYS.between(start.date, end).toInt()
            for (day in 1..length) {
                val hijri = HijriDate(start.year, start.month, day)
                val gregorian = start.date.plusDays((day - 1).toLong())
                assertEquals(gregorian, calendar.gregorianOf(hijri))
                assertEquals(hijri, calendar.hijriOf(gregorian))
            }
        }
    }

    @Test
    fun outsideYearsAndInvalidCsvReturnNull() {
        assertNull(calendar.gregorianOf(HijriDate(1446, 1, 1)))
        assertNull(calendar.hijriOf(starts().first().date.minusDays(1)))
        for (text in listOf("", "nonsense\n1,2,x")) {
            val empty = HijriCalendar.fromCsv(text)
            assertTrue(empty.firstYear > empty.lastYear)
            assertNull(empty.gregorianOf(HijriDate(1448, 6, 7)))
            assertNull(empty.hijriOf(LocalDate.of(2026, 11, 17)))
            assertNull(empty.lengthOf(1448, 6))
        }
    }
}

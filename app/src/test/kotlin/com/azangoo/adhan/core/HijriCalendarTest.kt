package com.azangoo.adhan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class HijriCalendarTest {
    private val csvFile = File("src/main/assets/hijri_calibration.csv")
    private val csv by lazy {
        assertTrue("${csvFile.path} is missing", csvFile.isFile)
        csvFile.readText()
    }
    private val calendar by lazy { HijriCalendar.fromCsv(csv) }

    private data class Start(val year: Int, val month: Int, val date: LocalDate, val days: Int)

    private fun starts(): List<Start> = csv.lineSequence().drop(1)
        .filter { it.isNotBlank() }
        .map { line ->
            val parts = line.split(',').map { it.trim() }
            Start(parts[0].toInt(), parts[1].toInt(), LocalDate.parse(parts[2]), parts[3].toInt())
        }
        .toList()

    @Test
    fun tableCoversHijri1447ThroughTheEndOf1457() {
        val rows = starts()
        assertEquals(121, rows.size)
        assertEquals(1447, rows.first().year)
        assertEquals(1457, rows.last().year)
        assertEquals(1, rows.last().month)
        for (year in 1447..1456) assertEquals(12, rows.count { it.year == year })

        for (row in rows) {
            val length = calendar.lengthOf(row.year, row.month)
            assertTrue("${row.year}/${row.month} has no length", length != null)
            assertTrue("${row.year}/${row.month} is $length days", length!! in 29..30)
        }
        assertNull("a month after the table has no length", calendar.lengthOf(1457, 2))
        // The final month is the only one whose length has to come from the declared column.
        assertEquals(30, calendar.lengthOf(1457, 1))
        assertEquals(LocalDate.of(2035, 4, 9), calendar.gregorianOf(HijriDate(1457, 1, 30)))
    }

    @Test
    fun declaredLengthsAgreeWithConsecutiveStarts() {
        val rows = starts()
        for ((index, row) in rows.withIndex()) {
            val next = rows.getOrNull(index + 1) ?: break
            assertEquals(
                "${row.year}/${row.month} declares ${row.days} days",
                ChronoUnit.DAYS.between(row.date, next.date).toInt(),
                row.days
            )
        }
    }

    @Test
    fun officialUmmAlQuraDatesArePinned() {
        // Cross-checked against the published KACST month table (ummalquracalendar.org, CC BY 4.0),
        // which agrees with the rest of the file; 1451/4, 1451/7 and 1451/11 used to be one day
        // early, and the table used to stop at 1451/12 (2030-04-04).
        assertEquals(LocalDate.of(2029, 8, 12), calendar.gregorianOf(HijriDate(1451, 4, 1)))
        assertEquals(LocalDate.of(2029, 11, 8), calendar.gregorianOf(HijriDate(1451, 7, 1)))
        assertEquals(LocalDate.of(2030, 3, 6), calendar.gregorianOf(HijriDate(1451, 11, 1)))
        assertEquals(LocalDate.of(2035, 2, 10), calendar.gregorianOf(HijriDate(1456, 12, 1)))
        assertEquals(LocalDate.of(2035, 3, 11), calendar.gregorianOf(HijriDate(1457, 1, 1)))
    }

    @Test
    fun officialAnchorConvertsInBothDirections() {
        val date = LocalDate.of(2026, 11, 17)
        assertEquals(date, calendar.gregorianOf(HijriDate(1448, 6, 7)))
        assertEquals(HijriDate(1448, 6, 7), calendar.hijriOf(date))
    }

    @Test
    fun everyDayOfTheTableRoundTrips() {
        for (row in starts()) {
            val length = calendar.lengthOf(row.year, row.month)!!
            for (day in 1..length) {
                val hijri = HijriDate(row.year, row.month, day)
                val gregorian = row.date.plusDays((day - 1).toLong())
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

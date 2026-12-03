package com.azangoo.adhan.journey

import com.azangoo.adhan.core.HijriCalendar
import com.azangoo.adhan.core.HijriDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Journey: the user looks at the header to read today's Hijri date and scrolls to the next months.
 *
 * The measured table is the only source of Hijri months. A date the table does not reach loses its
 * Hijri reading and the header silently falls back to Gregorian, which the user reads as "the calendar
 * is broken" rather than "the table ends here" - so the coverage itself is what is tested.
 */
class HijriCalendarJourneyTest {

    @Test
    fun todayMatchesTheMeasuredTable() {
        val calendar = calendar()
        // Measured on the device: the header for 2026-12-03 showed 23 Jumada al-Akhirah 1448.
        assertEquals(HijriDate(1448, 6, 23), calendar.hijriOf(LocalDate.of(2026, 12, 3)))
    }

    @Test
    fun everyMonthStartSurvivesARoundTrip() {
        val calendar = calendar()
        val problems = ArrayList<String>(0)
        for (row in rows()) {
            val start = calendar.gregorianOf(HijriDate(row.year, row.month, 1))
            if (start == null) {
                problems += "${row.year}-${row.month} has no start at all"
                continue
            }
            val back = calendar.hijriOf(start)
            if (back != HijriDate(row.year, row.month, 1)) {
                problems += "${row.year}-${row.month} starts $start but reads back as $back"
            }
        }
        assertTrue("month starts do not round-trip:\n" + problems.take(10).joinToString("\n"), problems.isEmpty())

        // The final row used to be unreadable: its length needs the start of the month after it, which
        // the file deliberately does not carry, so the row states its own length instead.
        val last = rows().last()
        assertEquals("the final row states its length", last.days, calendar.lengthOf(last.year, last.month))
        assertEquals(last.date.plusDays((last.days - 1).toLong()),
            calendar.gregorianOf(HijriDate(last.year, last.month, last.days)))
    }

    @Test
    fun everyMonthIsTwentyNineOrThirtyDays() {
        val calendar = calendar()
        val problems = ArrayList<String>(0)
        val rows = rows()
        for ((index, row) in rows.withIndex()) {
            val length = calendar.lengthOf(row.year, row.month)
            if (length == null) {
                problems += "${row.year}/${row.month} has no length"
                continue
            }
            if (length !in 29..30) problems += "${row.year}/${row.month} is $length days"
            val next = rows.getOrNull(index + 1) ?: continue
            val measured = ChronoUnit.DAYS.between(row.date, next.date).toInt()
            if (measured != length) problems += "${row.year}/${row.month} declares $length but spans $measured"
        }
        assertTrue("month lengths are inconsistent:\n" + problems.take(10).joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun theTableCoversEveryDayUpToItsLastMonth() {
        val calendar = calendar()
        // Regression: the table used to stop at 1451/12 = 2030-04-04, so every later date lost its
        // Hijri reading and the header fell back to Gregorian.
        var date = LocalDate.of(2026, 12, 3)
        val last = rows().last()
        val end = last.date.plusDays((last.days - 1).toLong())
        while (!date.isAfter(end)) {
            val hijri = calendar.hijriOf(date)
            if (hijri == null) throw AssertionError("no Hijri date for $date")
            assertEquals("$date reads $hijri", date, calendar.gregorianOf(hijri))
            date = date.plusDays(1)
        }
        // The day after the table is outside it, and that is the one honest limit left.
        assertNull("the day after the table has no date", calendar.hijriOf(end.plusDays(1)))
    }

    private data class Row(val year: Int, val month: Int, val date: LocalDate, val days: Int)

    private fun rows(): List<Row> = asset("hijri_calibration.csv").readText()
        .lineSequence()
        .drop(1)
        .filter { it.isNotBlank() }
        .map { line ->
            val parts = line.split(',').map { it.trim() }
            Row(parts[0].toInt(), parts[1].toInt(), LocalDate.parse(parts[2]), parts[3].toInt())
        }
        .toList()

    private fun calendar(): HijriCalendar = HijriCalendar.fromCsv(asset("hijri_calibration.csv").readText())

    private fun asset(name: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            for (candidate in listOf(File(dir, "src/main/assets/$name"), File(dir, "app/src/main/assets/$name"))) {
                if (candidate.isFile) return candidate
            }
            dir = dir.parentFile
        }
        throw AssertionError("could not locate src/main/assets/$name from ${File("").absolutePath}")
    }
}

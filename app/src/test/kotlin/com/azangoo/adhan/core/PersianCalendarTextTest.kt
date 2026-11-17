package com.azangoo.adhan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Checks on the header line builder for the Solar Hijri date.
 *
 * The header is assembled by handing this object three already-resolved pieces - the day as
 * digits, the month as a name, the year as digits - plus a pattern that says where each one goes.
 * Nothing here touches Android resources: the month list and the pattern are written out as
 * literals below, on purpose, so the test runs as plain JUnit and so the expectations do not
 * silently follow a resource edit. Persian digits are spelled as `\uXXXX` escapes so no editor or
 * file-encoding step can turn the expectation into something else from what was intended.
 */
class PersianCalendarTextTest {

    /**
     * The whole line, in the order the pattern asks for: day, month name, year.
     *
     * This is the exact string a reader sees above the prayer times, so it is asserted literally
     * rather than by substring: a pattern whose placeholders were transposed would still contain
     * "Aban" and the two digit runs, and only a whole-string comparison catches that.
     */
    @Test
    fun theLineShowsTheDayTheMonthAndTheYearInOrder() {
        val date = JalaliDate.of(LocalDate.of(2026, 11, 17))
        // The date under test is 26 Aban 1405 - Aban is the eighth Jalali month.
        assertEquals(JalaliDate(1405, 8, 26), date)

        val rendered = PersianCalendarText.line(
            date,
            LATIN_MONTHS,
            WITH_YEAR,
            DAY_TEXT,
            YEAR_TEXT
        )

        assertEquals("26 Aban 1405, with the Persian digit runs intact",
            "\u06F2\u06F6 Aban \u06F1\u06F4\u06F0\u06F5", rendered)
        // The two digit runs also checked on their own: U+06F2 U+06F6 for the day and
        // U+06F1 U+06F4 U+06F0 U+06F5 for the year, so an order slip fails the test as well.
        assertTrue("the day must be the two Persian digits for 26",
            rendered.contains("\u06F2\u06F6"))
        assertTrue("the year must be the four Persian digits for 1405",
            rendered.contains("\u06F1\u06F4\u06F0\u06F5"))
        assertTrue("the month name must be the eighth one",
            rendered.contains("Aban"))
    }

    /**
     * Digits handed in are shown as they arrived - never re-formatted.
     *
     * The reader-facing bug this guards is a mixture: the Persian digits for the day and year
     * sitting next to an ASCII digit somewhere in the same line, which looks broken on a phone.
     * Since the builder is handed text, it has no business converting any of it, so any ASCII
     * digit in the output must have come in with one of the arguments.
     */
    @Test
    fun theSuppliedDigitsAreNeverReFormatted() {
        val rendered = PersianCalendarText.line(
            JalaliDate.of(LocalDate.of(2026, 11, 17)),
            LATIN_MONTHS,
            WITH_YEAR,
            DAY_TEXT,
            YEAR_TEXT
        )

        assertFalse(
            "no ASCII digit may survive in a rendering built from Persian digits",
            rendered.any { it in '0'..'9' }
        )
    }

    /**
     * A two-argument pattern drops the year, even though the year is still passed.
     *
     * The short header form still supplies the year text; what removes it is the pattern alone.
     * If the builder ever interpolated the year regardless of the pattern, the year would appear
     * in the short line - so this asserts both that the year is gone and that nothing else was
     * left behind in its place.
     */
    @Test
    fun aTwoArgumentPatternDropsTheYearWhileTheYearIsStillPassed() {
        val rendered = PersianCalendarText.line(
            JalaliDate.of(LocalDate.of(2026, 11, 17)),
            LATIN_MONTHS,
            WITHOUT_YEAR,
            DAY_TEXT,
            YEAR_TEXT
        )

        assertEquals("26 Aban, without the year", "\u06F2\u06F6 Aban", rendered)
        assertFalse("the year must not appear in the short form",
            rendered.contains("\u06F1\u06F4\u06F0\u06F5"))
        assertTrue("the day must still be there",
            rendered.contains("\u06F2\u06F6"))
    }

    /**
     * A month outside the list renders blank instead of throwing.
     *
     * Month 0 and a month past the end of the list can reach this call - a short or
     * mis-translated month list, a sentinel date - and an index crash on the main thread would
     * take the whole screen down, so an empty string is the safe answer.
     */
    @Test
    fun aMonthOutsideTheListRendersBlankRatherThanThrowing() {
        assertEquals("", PersianCalendarText.monthName(LATIN_MONTHS, 0))
        assertEquals("", PersianCalendarText.monthName(LATIN_MONTHS, LATIN_MONTHS.size + 1))
        assertEquals("", PersianCalendarText.monthName(LATIN_MONTHS, -1))
        assertEquals("", PersianCalendarText.monthName(emptyList(), 1))
        // Inside the range the name comes back, which is the case that has to keep working.
        assertEquals("Aban", PersianCalendarText.monthName(LATIN_MONTHS, 8))
    }

    /**
     * The weekday numbering the header uses: Saturday first, Friday last.
     *
     * Iranian weeks begin on Saturday, so the index is not the JDK's `DayOfWeek.value` - it is one
     * higher, wrapping around. Getting this wrong shifts every weekday column by one, so all
     * seven values are asserted here, taken straight from the JDK constants.
     */
    @Test
    fun theWeekdayIndexStartsOnSaturday() {
        assertEquals(0, PersianCalendarText.weekdayIndex(DayOfWeek.SATURDAY))
        assertEquals(1, PersianCalendarText.weekdayIndex(DayOfWeek.SUNDAY))
        assertEquals(2, PersianCalendarText.weekdayIndex(DayOfWeek.MONDAY))
        assertEquals(3, PersianCalendarText.weekdayIndex(DayOfWeek.TUESDAY))
        assertEquals(4, PersianCalendarText.weekdayIndex(DayOfWeek.WEDNESDAY))
        assertEquals(5, PersianCalendarText.weekdayIndex(DayOfWeek.THURSDAY))
        assertEquals(6, PersianCalendarText.weekdayIndex(DayOfWeek.FRIDAY))
    }

    /**
     * An empty month list still produces a line.
     *
     * If the month names fail to load - a missing translation, a resource read that came back
     * empty - the header must still render the day rather than crash. The day text is what must
     * survive, because it carries the actual date.
     */
    @Test
    fun anEmptyMonthListStillProducesALineContainingTheDay() {
        val rendered = PersianCalendarText.line(
            JalaliDate.of(LocalDate.of(2026, 11, 17)),
            emptyList(),
            WITH_YEAR,
            DAY_TEXT,
            YEAR_TEXT
        )

        assertTrue("a line must still come back", rendered.isNotEmpty())
        assertTrue("the day text must survive an empty month list",
            rendered.contains(DAY_TEXT))
        assertTrue("the day must be readable as the Persian digits for 26",
            rendered.contains("\u06F2\u06F6"))
    }

    /**
     * The column of day 1 that the month grid opens on, pinned to real calendar facts.
     *
     * The numbers were measured by running the repo's own Jalali arithmetic (a Python port of
     * [JalaliDate], build/tmp/jalali_cols.py) and printing the column for every month of 1405;
     * they are copied here literally so a formula slip fails the build instead of shipping a
     * calendar shifted by one day. Aban 1405 starting in column 6 (Friday) is the visible fact a
     * one-off would break first: its day 1 sits under the last weekday label.
     */
    @Test
    fun theFirstColumnPlacesDay1UnderTheRightWeekdayLabel() {
        // Aban 1405 (month 8): 1 Aban 1405 = Friday 2026-10-23 -> Saturday-first column 6.
        assertEquals(6, PersianCalendarText.firstColumn(1405, 8))
        // Farvardin 1405: 1 Farvardin 1405 = Saturday 2026-03-21 -> column 0, the first cell.
        assertEquals(0, PersianCalendarText.firstColumn(1405, 1))
        // Ordibehesht 1405: 1 Ordibehesht 1405 = Tuesday 2026-04-21 -> column 3, measured
        // by the same script. Kept literal so any change here is a deliberate calendar change.
        assertEquals(3, PersianCalendarText.firstColumn(1405, 2))
        // 1 Esfand 1405 = Saturday 2027-02-20 -> column 0.
        assertEquals(0, PersianCalendarText.firstColumn(1405, 12))
    }

    /**
     * The row count the grid needs, for measured months and for the arithmetic's edges.
     *
     * The count includes the weekday-header row, which is why a 31-day month starting in column 6
     * needs 7 rows (6 + 31 = 37 days spread over the grid + header). Aban 1405 is the concrete
     * case: starts in column 6 with 30 days, so 36 filled cells + header = 7 rows.
     */
    @Test
    fun theRowCountFitsEveryDayOfTheMeasuredMonths() {
        // Measured above: Aban 1405 = column 6, 30 days -> 7 rows including the header.
        assertEquals(7, PersianCalendarText.rowsNeeded(6, 30))
        // A 31-day month starting in the first cell fits in 5 rows of days + header.
        assertEquals(6, PersianCalendarText.rowsNeeded(0, 31))
        // A non-positive length answers 1, so a bad call cannot produce a zero-height grid.
        assertEquals(1, PersianCalendarText.rowsNeeded(0, 0))
        assertEquals(1, PersianCalendarText.rowsNeeded(3, -5))
    }

    /**
     * Every month of 1405 opens in a real column and fits in the rows the formula asks for.
     *
     * The columns and lengths below were printed by the same measurement script as in
     * [theFirstColumnPlacesDay1UnderTheRightWeekdayLabel]; the assertion on each row is the
     * property that matters for the drawing code: the last day of the month must land inside
     * the rows the View allocates, or the grid would draw fewer days than the month has.
     */
    @Test
    fun everyMonthOf1405FitsInItsMeasuredRows() {
        val lengths1405 = listOf(31, 31, 31, 31, 31, 31, 30, 30, 30, 30, 30, 29)
        val columns1405 = listOf(0, 3, 6, 2, 5, 1, 4, 6, 1, 3, 5, 0)
        // The measured row counts for 1405, header row included: three months (Khordad, Mordad,
        // Aban) open late enough in the week to need a seventh row, and the other nine fit in six.
        val rows1405 = listOf(6, 6, 7, 6, 7, 6, 6, 7, 6, 6, 6, 6)
        for (month in 1..12) {
            val column = PersianCalendarText.firstColumn(1405, month)
            assertTrue("month $month must open in a real column",
                column in 0..6)
            assertEquals("column for month $month", columns1405[month - 1], column)
            val rows = PersianCalendarText.rowsNeeded(column, lengths1405[month - 1])
            assertEquals("rows for month $month", rows1405[month - 1], rows)
            assertTrue("the last day of month $month must fit inside its rows",
                rows * 7 >= column + lengths1405[month - 1])
        }
    }

    companion object {
        /**
         * The two patterns from values/strings.xml, written out as literals.
         *
         * Duplicated on purpose for the same reason as in [HijriDateTest]: a test that read the
         * patterns back out of the resource tree would need an Android runtime, and a test that
         * cannot run proves nothing.
         */
        private const val WITH_YEAR = "%1\$s %2\$s %3\$s"
        private const val WITHOUT_YEAR = "%1\$s %2\$s"

        /** 26 and 1405 in the U+06F0 block, spelled as escapes so the file cannot be mangled. */
        private const val DAY_TEXT = "\u06F2\u06F6"
        private const val YEAR_TEXT = "\u06F1\u06F4\u06F0\u06F5"

        /** Stands in for `R.string.jalali_month_1..12` in values/, the Latin transliterations. */
        private val LATIN_MONTHS = listOf(
            "Farvardin", "Ordibehesht", "Khordad", "Tir", "Mordad", "Shahrivar",
            "Mehr", "Aban", "Azar", "Dey", "Bahman", "Esfand"
        )
    }
}

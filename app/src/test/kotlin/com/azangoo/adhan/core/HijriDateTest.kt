package com.azangoo.adhan.core

import com.azangoo.adhan.util.TimeFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Structural checks on the tabular Islamic calendar.
 *
 * The calendar is arithmetic, so the strongest available test is a round trip: convert a long run of
 * Gregorian days to [HijriDate], push each result through an independent absolute-day index built
 * from [HijriDate.totalDaysInYear]/[HijriDate.dayOfYear], and require the index to advance exactly
 * with the elapsed Gregorian days. That catches epoch, 30-year-cycle and month-walk mistakes without
 * trusting any single recorded date.
 */
class HijriDateTest {

    // ------------------------------------------------------------------ anchor dates

    @Test
    fun knownAnchorDateMatchesTheReference() {
        val hijri = HijriDate.of(LocalDate.of(2026, 1, 1))
        assertEquals("AH year", 1447, hijri.year)
        assertEquals("month of the year (Rajab is the 7th)", 7, hijri.month)
        assertEquals("day of the month", 12, hijri.day)
        // The same string this class has always asserted. What changed is where the pieces come
        // from: the month name and the digits are now arguments rather than reads off HijriDate,
        // because both are resources. The arithmetic is what this test exists to pin, and that is
        // still all it pins - the month list and the pattern are written out below for exactly that
        // reason, so nothing here needs an Android resource loader or Robolectric to run.
        assertEquals(
            "12 Rajab 1447",
            HijriText.format(hijri, LATIN_MONTHS, WITH_YEAR, "12", "1447")
        )
        assertEquals("Rajab", HijriText.monthName(LATIN_MONTHS, hijri.month))
    }

    /**
     * The short form: same date, same injected month list, a two-argument pattern.
     *
     * Worth a test of its own because the year is not merely omitted by the pattern - it is still
     * *passed*, so a pattern that interpolates it by accident would show up here and nowhere else.
     */
    @Test
    fun theNoYearPatternDropsTheYearWithoutLosingTheDay() {
        val hijri = HijriDate.of(LocalDate.of(2026, 1, 1))
        assertEquals("12 Rajab", HijriText.format(hijri, LATIN_MONTHS, WITHOUT_YEAR, "12", "1447"))
    }

    /**
     * An Arabic-script locale gets its own month names and its own digits, from the same arithmetic.
     *
     * This is the pair of bugs that were live in the header: the month list followed the *system*
     * locale behind a hardcoded `== "ar"` comparison, and the day and year were interpolated as raw
     * `Int`s, which are always ASCII. Driving both through [TimeFormat.number] is what puts U+06F0
     * on screen for a Persian reader, and [PERSIAN_MONTHS] stands in for the values-fa resources.
     */
    @Test
    fun anArabicScriptLocaleGetsArabicScriptDigitsAndItsOwnMonthNames() {
        val hijri = HijriDate.of(LocalDate.of(2026, 1, 1))
        val locale = Locale.forLanguageTag("fa")
        assertTrue("fa must count as an Arabic-script locale", TimeFormat.usesArabicIndicDigits(locale))

        val rendered = HijriText.format(
            hijri,
            PERSIAN_MONTHS,
            WITH_YEAR,
            TimeFormat.number(hijri.day, locale),
            TimeFormat.number(hijri.year, locale)
        )
        // 12 and 1447 in the U+06F0 block TimeFormat emits for `fa`, spelled as escapes so this
        // expectation cannot itself be mangled: U+06F1 U+06F2 / U+06F1 U+06F4 U+06F4 U+06F7.
        assertEquals("\u06F1\u06F2 رجب \u06F1\u06F4\u06F4\u06F7", rendered)
        assertFalse(
            "no ASCII digit may survive into an Arabic-script rendering",
            rendered.any { it in '0'..'9' }
        )
    }

    /**
     * An out-of-range month renders blank instead of throwing.
     *
     * The header must degrade to an empty string rather than take the screen down: `HijriDate.of`
     * returns a 0/0/0 sentinel for a date far enough before the epoch, and a short or mis-ordered
     * month list would otherwise be an index crash on the main thread.
     */
    @Test
    fun anUnknownMonthRendersBlankRatherThanThrowing() {
        assertEquals("", HijriText.monthName(LATIN_MONTHS, 0))
        assertEquals("", HijriText.monthName(LATIN_MONTHS, 13))
        assertEquals("", HijriText.monthName(LATIN_MONTHS, -1))
        assertEquals("", HijriText.monthName(emptyList(), 1))
    }

    @Test
    fun newYearOf2030FallsInsideAh1451() {
        val hijri = HijriDate.of(LocalDate.of(2030, 1, 1))
        assertEquals(1451, hijri.year)
        assertTrue(
            "day-of-year ${hijri.day} of month ${hijri.month} is outside its month",
            hijri.day in 1..HijriDate.monthLength(hijri.year, hijri.month)
        )
    }

    // ------------------------------------------------------------------ round trip

    @Test
    fun hijriDayIndexAdvancesExactlyWithTheGregorianDay() {
        val start = LocalDate.of(2020, 1, 1)
        val end = LocalDate.of(2035, 12, 31)
        val problems = mutableListOf<String>()
        var day = start
        var previous: LocalDate? = null
        var previousIndex = -1L
        var samples = 0
        while (!day.isAfter(end)) {
            val hijri = HijriDate.of(day)
            assertValidComponents(hijri, day, problems)
            val index = toAbsoluteDay(hijri)
            previous?.let { before ->
                val elapsed = ChronoUnit.DAYS.between(before, day)
                if (index - previousIndex != elapsed) {
                    problems += "$before($previousIndex) -> $day($index) advanced " +
                        "${index - previousIndex} hijri days but $elapsed gregorian days"
                }
            }
            previous = day
            previousIndex = index
            samples++
            day = day.plusDays(SAMPLE_STEP_DAYS)
        }
        assertTrue("no samples were taken", samples > 800)
        if (problems.isNotEmpty()) {
            fail(
                "Hijri <-> absolute day index disagrees with the Gregorian day (first 20 of " +
                    "${problems.size}):\n" + problems.take(20).joinToString("\n")
            )
        }
    }

    /** The independent index must agree with the engine's own date for the documented anchor. */
    @Test
    fun hijriIndexAgreesWithTheAnchorDate() {
        val fromEngine = toAbsoluteDay(HijriDate.of(LocalDate.of(2026, 1, 1)))
        val fromComponents = toAbsoluteDay(HijriDate(1447, 7, 12))
        assertEquals("12 Rajab 1447 must be the same absolute day", fromComponents, fromEngine)
    }

    // ------------------------------------------------------------------ calendar shape

    @Test
    fun monthLengthsSumToALunarYear() {
        for (year in 1400..1500) {
            val total = HijriDate.totalDaysInYear(year)
            val leap = HijriDate.isLeapYear(yearInCycle(year))
            assertTrue(
                "year $year has $total days, expected 354 or 355",
                total == 354 || total == 355
            )
            assertEquals("leap year $year must be 355 long", if (leap) 355 else 354, total)
            // The alternating 30/29 pattern is only broken by the leap-year intercalation.
            for (month in 1..11) {
                assertEquals("month $month of $year", if (month % 2 == 1) 30 else 29, HijriDate.monthLength(year, month))
            }
            assertEquals(
                "Dhul Hijjah of ${if (leap) "leap" else "common"} year $year",
                if (leap) 30 else 29,
                HijriDate.monthLength(year, 12)
            )
        }
    }

    @Test
    fun anchorYearIsLeapInTheThirtyYearCycle() {
        assertEquals(7, yearInCycle(1447))
        assertTrue("1447 AH sits at cycle position ${yearInCycle(1447)}, expected a leap year",
            HijriDate.isLeapYear(yearInCycle(1447)))
        assertEquals(355, HijriDate.totalDaysInYear(1447))
        // A cycle of 30 years must contain exactly 11 leap years and 10 631 days.
        val leapInCycle = (1..30).count { HijriDate.isLeapYear(it) }
        assertEquals(11, leapInCycle)
        assertEquals(10631, (1..30).sumOf { HijriDate.totalDaysInYear(cycleYear(1447, it)) })
    }

    // ------------------------------------------------------------------ helpers

    /** Cycle position (1..30) of an AH year, the only thing [HijriDate.isLeapYear] accepts. */
    private fun yearInCycle(year: Int): Int = ((year - 1) % 30) + 1

    /** A year of the same 30-year cycle, used to reuse [HijriDate.totalDaysInYear] per cycle slot. */
    private fun cycleYear(reference: Int, position: Int): Int =
        reference - yearInCycle(reference) + position

    /**
     * Days from 1 Muharram 1 AH to [hijri], accumulated one whole year at a time. Independent of the
     * cycle arithmetic inside [HijriDate.of], which is what makes the round trip worth running.
     */
    private fun toAbsoluteDay(hijri: HijriDate): Long {
        // yearStartTable[y] already holds the days in AH years 1..y-1.
        val startOfYear = yearStartTable[hijri.year]
        return startOfYear + HijriDate.dayOfYear(hijri) - 1
    }

    private fun assertValidComponents(hijri: HijriDate, day: LocalDate, problems: MutableList<String>) {
        if (hijri.year <= 0) problems += "$day: non-positive AH year ${hijri.year}"
        if (hijri.month !in 1..12) problems += "$day: month ${hijri.month} out of 1..12"
        if (hijri.day !in 1..HijriDate.monthLength(hijri.year, hijri.month)) {
            problems += "$day: day ${hijri.day} outside month ${hijri.month} of ${hijri.year} " +
                "(${HijriDate.monthLength(hijri.year, hijri.month)} days)"
        }
    }

    private val yearStartTable: LongArray by lazy {
        val table = LongArray(MAX_AH_YEAR)
        var running = 0L
        for (year in 1 until MAX_AH_YEAR) {
            table[year] = running
            running += HijriDate.totalDaysInYear(year)
        }
        table
    }

    companion object {
        private const val SAMPLE_STEP_DAYS = 7L
        private const val MAX_AH_YEAR = 1470

        /**
         * The two patterns from values/strings.xml, written out as literals.
         *
         * They are resources in the app, and duplicated here on purpose: a test that read them back
         * out of the resource tree would need an Android runtime, and a test that cannot run proves
         * nothing. The copy here is what proves [HijriText] interpolates positionally and in order.
         */
        private const val WITH_YEAR = "%1\$s %2\$s %3\$s"
        private const val WITHOUT_YEAR = "%1\$s %2\$s"

        /** Stands in for `R.string.hijri_month_1..12` in values/, the Latin transliterations. */
        private val LATIN_MONTHS = listOf(
            "Muharram", "Safar", "Rabi al-Awwal", "Rabi al-Thani", "Jumada al-Ula",
            "Jumada al-Akhirah", "Rajab", "Sha'ban", "Ramadan", "Shawwal", "Dhul Qa'dah",
            "Dhul Hijjah"
        )

        /** Stands in for `R.string.hijri_month_1..12` in values-fa, the Persian month names. */
        private val PERSIAN_MONTHS = listOf("محرم", "صفر", "ربیع‌الاول", "ربیع‌الثانی", "جمادی‌الاول", "جمادی‌الثانی", "رجب", "شعبان", "رمضان", "شوال", "ذی‌القعده", "ذی‌الحجة")
    }
}

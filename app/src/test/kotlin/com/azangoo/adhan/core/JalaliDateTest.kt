package com.azangoo.adhan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Anchors for the Jalali conversion.
 *
 * Every date here can be checked against a printed Iranian calendar, and each one covers a branch
 * the algorithm can get wrong: the first day of a year, the day before it (which belongs to the
 * previous year's Esfand), the leap-year Esfand 30, and a date deep inside the year. A conversion
 * that is off by one shows up in exactly these places, which is why they are the cases chosen.
 */
class JalaliDateTest {

    private fun g(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d)

    @Test
    fun firstDayOf1405Is21March2026() {
        assertEquals(JalaliDate(1405, 1, 1), JalaliDate.of(g(2026, 3, 21)))
    }

    @Test
    fun todayInThisRepoIs26Aban1405() {
        // 2026-11-17, the day this plan was written; the calendar must open on Aban 1405.
        assertEquals(JalaliDate(1405, 8, 26), JalaliDate.of(g(2026, 11, 17)))
    }

    @Test
    fun theDayBeforeNewYearIsTheLastDayOfTheOldYear() {
        assertEquals(JalaliDate(1404, 12, 29), JalaliDate.of(g(2026, 3, 20)))
    }

    @Test
    fun firstDayOf1406Is21March2027() {
        assertEquals(JalaliDate(1406, 1, 1), JalaliDate.of(g(2027, 3, 21)))
    }

    @Test
    fun esfand30ExistsInALeapYear() {
        // 1403 is a leap year in the Jalali calendar: its Esfand has 30 days.
        assertTrue(JalaliDate.isLeapYear(1403))
        assertEquals(JalaliDate(1403, 12, 30), JalaliDate.of(g(2025, 3, 20)))
    }

    @Test
    fun esfandHas29DaysInACommonYear() {
        assertFalse(JalaliDate.isLeapYear(1405))
        assertEquals(29, JalaliDate.lengthOfMonth(1405, 12))
        assertEquals(30, JalaliDate.lengthOfMonth(1403, 12))
    }

    @Test
    fun monthLengthsAreTheIranianOnes() {
        for (month in 1..6) assertEquals("month $month", 31, JalaliDate.lengthOfMonth(1405, month))
        for (month in 7..11) assertEquals("month $month", 30, JalaliDate.lengthOfMonth(1405, month))
    }

    @Test
    fun everyDayOf1405RoundTripsThroughGregorian() {
        var date = JalaliDate(1405, 1, 1)
        var checked = 0
        while (date.year == 1405) {
            val gregorian = JalaliDate.toLocalDate(date)
            assertEquals("round trip for $date", date, JalaliDate.of(gregorian))
            checked++
            date = nextDay(date)
        }
        assertEquals(365, checked)
    }

    @Test
    fun aLeapYearHas366Days() {
        var date = JalaliDate(1403, 1, 1)
        var checked = 0
        while (date.year == 1403) {
            checked++
            date = nextDay(date)
        }
        assertEquals(366, checked)
    }

    @Test
    fun everyDayAcrossFourYearsRoundTrips() {
        // Four consecutive years include two leap years and every month length, so an off-by-one in
        // any branch shows up here rather than on a user's phone in Mehr.
        for (year in 1403..1406) {
            var date = JalaliDate(year, 1, 1)
            while (date.year == year) {
                assertEquals("round trip for $date", date, JalaliDate.of(JalaliDate.toLocalDate(date)))
                date = nextDay(date)
            }
        }
    }

    @Test
    fun dayOfYearCountsFromFarvardinOne() {
        assertEquals(1, JalaliDate.dayOfYear(JalaliDate(1405, 1, 1)))
        assertEquals(32, JalaliDate.dayOfYear(JalaliDate(1405, 2, 1)))
        assertEquals(242, JalaliDate.dayOfYear(JalaliDate(1405, 8, 26)))
    }

    @Test
    fun daysUntilIsSignedAndCountsTodayAsZero() {
        val today = g(2026, 11, 17)
        assertEquals(0, JalaliDate.daysUntil(today, JalaliDate(1405, 8, 26)))
        assertEquals(1, JalaliDate.daysUntil(today, JalaliDate(1405, 8, 27)))
        // Aban 1 to Aban 26 is 25 days, not 26: the count excludes today and excludes the target.
        assertEquals(-25, JalaliDate.daysUntil(today, JalaliDate(1405, 8, 1)))
    }

    private fun nextDay(date: JalaliDate): JalaliDate =
        if (date.day < JalaliDate.lengthOfMonth(date.year, date.month)) {
            date.copy(day = date.day + 1)
        } else if (date.month < 12) {
            JalaliDate(date.year, date.month + 1, 1)
        } else {
            JalaliDate(date.year + 1, 1, 1)
        }
}

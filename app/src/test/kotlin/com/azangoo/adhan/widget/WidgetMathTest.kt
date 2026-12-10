package com.azangoo.adhan.widget

import com.azangoo.adhan.core.CalculationParameters
import com.azangoo.adhan.core.Prayer
import com.azangoo.adhan.core.PrayerTimes
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetMathTest {

    private val day = LocalDate.of(2026, 12, 9)
    private val zone = ZoneId.of("Asia/Tehran")

    private fun at(hour: Int, minute: Int = 0): LocalDateTime = day.atTime(hour, minute)

    /** A full day of times, with Isha null when the caller wants a missing prayer. */
    private fun times(isha: LocalDateTime? = at(18, 50)): PrayerTimes {
        val params = CalculationParameters(id = "test", fajrAngle = 18.0, ishaAngle = 17.0)
        return PrayerTimes(
            date = day,
            zone = zone,
            fajr = at(5, 0),
            sunrise = at(6, 30),
            dhuhr = at(12, 10),
            asr = at(15, 0),
            sunset = at(17, 20),
            maghrib = at(17, 20),
            isha = isha,
            midnight = at(23, 10),
            shariMidnight = at(23, 40),
            lastThird = at(1, 30),
            imsak = null,
            params = params
        )
    }

    private val enabled = setOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA)

    // --- percent ---

    @Test
    fun halfwayThroughTheWindowReadsFifty() {
        assertEquals(50, WidgetMath.percent(at(6), at(12), at(9)))
    }

    @Test
    fun atTheStartOfTheWindowReadsZero() {
        assertEquals(0, WidgetMath.percent(at(6), at(12), at(6)))
    }

    @Test
    fun atTheEndOfTheWindowReadsHundred() {
        assertEquals(100, WidgetMath.percent(at(6), at(12), at(12)))
    }

    @Test
    fun pastTheEndOfTheWindowStaysAtHundred() {
        assertEquals(100, WidgetMath.percent(at(6), at(12), at(18)))
    }

    @Test
    fun aMissingPreviousTimeReadsZero() {
        assertEquals(0, WidgetMath.percent(null, at(12), at(9)))
    }

    @Test
    fun aMissingNextTimeReadsZero() {
        assertEquals(0, WidgetMath.percent(at(6), null, at(9)))
    }

    @Test
    fun aWindowThatEndsBeforeItStartsReadsZero() {
        assertEquals(0, WidgetMath.percent(at(12), at(6), at(9)))
        assertEquals(0, WidgetMath.percent(at(6), at(6), at(9)))
    }

    @Test
    fun aTimeBeforeTheWindowStillNeverGoesNegative() {
        assertEquals(0, WidgetMath.percent(at(6), at(12), at(3)))
    }

    @Test
    fun aQuarterOfTheWayThroughIsTwentyFive() {
        assertEquals(25, WidgetMath.percent(at(6), at(12), at(7, 30)))
    }

    // --- isTomorrow ---

    @Test
    fun theNextDayAfterMidnightIsTomorrow() {
        assertTrue(WidgetMath.isTomorrow(day.plusDays(1).atTime(4, 30), day))
    }

    @Test
    fun aLaterTimeOnTheSameDayIsNotTomorrow() {
        assertFalse(WidgetMath.isTomorrow(at(23, 0), day))
    }

    @Test
    fun aMissingNextTimeIsNeverTomorrow() {
        assertFalse(WidgetMath.isTomorrow(null, day))
    }

    // --- strip ---

    @Test
    fun theStripIsFiveDailyPrayersInCalendarOrderIncludingAsr() {
        val cells = WidgetMath.strip(times(), enabled, Prayer.ASR, at(13))
        assertEquals(
            listOf(
                Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA
            ),
            cells.map { it.prayer }
        )
        assertEquals(SlotState.PAST, cells.first { it.prayer == Prayer.FAJR }.state)
        assertEquals(SlotState.PAST, cells.first { it.prayer == Prayer.DHUHR }.state)
        assertEquals(SlotState.NEXT, cells.first { it.prayer == Prayer.ASR }.state)
        assertEquals(SlotState.UPCOMING, cells.first { it.prayer == Prayer.MAGHRIB }.state)
        assertEquals(SlotState.UPCOMING, cells.first { it.prayer == Prayer.ISHA }.state)
    }

    @Test
    fun theFullStripIncludesSunriseAsSixCells() {
        val cells = WidgetMath.fullStrip(times(), enabled, Prayer.DHUHR, at(7))
        assertEquals(
            listOf(
                Prayer.FAJR, Prayer.SUNRISE, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA
            ),
            cells.map { it.prayer }
        )
        assertEquals(SlotState.PAST, cells.first { it.prayer == Prayer.FAJR }.state)
        assertEquals(SlotState.PAST, cells.first { it.prayer == Prayer.SUNRISE }.state)
        assertEquals(SlotState.NEXT, cells.first { it.prayer == Prayer.DHUHR }.state)
    }

    @Test
    fun aCellIsPastWhenItsMomentHasArrivedAndNextWhenItIsTheNextPrayer() {
        val cells = WidgetMath.strip(times(), enabled, Prayer.DHUHR, at(7))
        assertEquals(SlotState.PAST, cells.first { it.prayer == Prayer.FAJR }.state)
        assertEquals(SlotState.NEXT, cells.first { it.prayer == Prayer.DHUHR }.state)
        assertEquals(SlotState.UPCOMING, cells.first { it.prayer == Prayer.ASR }.state)
        assertEquals(SlotState.UPCOMING, cells.first { it.prayer == Prayer.MAGHRIB }.state)
        assertEquals(SlotState.UPCOMING, cells.first { it.prayer == Prayer.ISHA }.state)
    }

    @Test
    fun theBoundaryMomentCountsAsPast() {
        val cells = WidgetMath.strip(times(), enabled, Prayer.MAGHRIB, at(17, 20))
        assertEquals(SlotState.PAST, cells.first { it.prayer == Prayer.MAGHRIB }.state)
    }

    @Test
    fun aDisabledPrayerIsNeverMarkedNext() {
        val cells = WidgetMath.strip(times(), setOf(Prayer.FAJR), Prayer.DHUHR, at(7))
        assertEquals(SlotState.UPCOMING, cells.first { it.prayer == Prayer.DHUHR }.state)
    }

    @Test
    fun aPrayerWithoutATimeIsSkippedRatherThanShownEmpty() {
        val cells = WidgetMath.strip(times(isha = null), enabled, Prayer.DHUHR, at(7))
        assertEquals(4, cells.size)
        assertTrue(cells.none { it.prayer == Prayer.ISHA })
    }
}

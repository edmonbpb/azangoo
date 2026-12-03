package com.azangoo.adhan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/**
 * The clock warning must fire on a phone that is demonstrably wrong, and stay silent on one that agrees.
 *
 * Both halves matter. A warning that never fires leaves a prayer time silently an hour out; a warning that
 * fires on a correct phone is one the user learns to ignore, which is the same failure a few days later.
 */
class ClockNoticeTest {

    private val summer = Instant.parse("2026-07-01T12:00:00Z")
    private val winter = Instant.parse("2026-01-15T12:00:00Z")

    @Test
    fun aPhoneInTheSameZoneWithBothSwitchesOnIsSilent() {
        val notice = ClockCheck.at(
            summer, ZoneId.of("Asia/Tehran"), ZoneId.of("Asia/Tehran"), autoTime = true, autoTimeZone = true
        )
        assertEquals(ClockNotice.Kind.NONE, notice.kind)
        assertFalse(notice.isWarning)
        assertEquals("an agreeing clock has no drift", 0L, notice.driftMinutes)

        val winterLondon = ClockCheck.at(
            winter, ZoneId.of("Europe/London"), ZoneId.of("Europe/London"), autoTime = true, autoTimeZone = true
        )
        assertEquals(ClockNotice.Kind.NONE, winterLondon.kind)
    }

    @Test
    fun aDifferentCountryZoneIsReportedInMinutes() {
        // Tehran is UTC+03:30 all year; Riyadh is UTC+03:00, so the phone clock runs 30 minutes ahead.
        val notice = ClockCheck.at(
            summer, ZoneId.of("Asia/Tehran"), ZoneId.of("Asia/Riyadh"), autoTime = true, autoTimeZone = true
        )
        assertEquals(ClockNotice.Kind.ZONE_MISMATCH, notice.kind)
        assertEquals("official minus phone", -30L, notice.driftMinutes)
        assertEquals(30L, notice.minutesAway)
        assertTrue(notice.isWarning)
    }

    @Test
    fun aQuarterHourOffsetKeepsItsFraction() {
        // Kathmandu is UTC+05:45 and Tehran UTC+03:30: a truncated offset shows 2 h, the real gap is 135 min.
        val notice = ClockCheck.at(
            summer, ZoneId.of("Asia/Kathmandu"), ZoneId.of("Asia/Tehran"), autoTime = true, autoTimeZone = true
        )
        assertEquals(ClockNotice.Kind.ZONE_MISMATCH, notice.kind)
        assertEquals(-135L, notice.driftMinutes)
    }

    @Test
    fun aDstStepIsReportedForTheSameCity() {
        // A phone left on UTC with London picked as the city: the two agree all winter and are an
        // hour apart the moment the UK steps onto BST. Same city, so this is purely the DST step.
        val january = ClockCheck.at(
            winter, ZoneId.of("UTC"), ZoneId.of("Europe/London"), autoTime = true, autoTimeZone = true
        )
        assertEquals("London is UTC in January, so the clocks agree", ClockNotice.Kind.NONE, january.kind)

        val july = ClockCheck.at(
            summer, ZoneId.of("UTC"), ZoneId.of("Europe/London"), autoTime = true, autoTimeZone = true
        )
        assertEquals(ClockNotice.Kind.ZONE_MISMATCH, july.kind)
        assertEquals("London is an hour ahead of UTC in July", 60L, july.driftMinutes)
        assertEquals(60L, july.minutesAway)
    }

    @Test
    fun aHandSetTimeIsReportedEvenInTheRightZone() {
        val notice = ClockCheck.at(
            summer, ZoneId.of("Asia/Tehran"), ZoneId.of("Asia/Tehran"), autoTime = false, autoTimeZone = true
        )
        assertEquals(ClockNotice.Kind.MANUAL_CLOCK, notice.kind)
        assertTrue(notice.isWarning)
        assertEquals("a hand-set clock has no measurable drift", 0L, notice.driftMinutes)
    }

    @Test
    fun aHandSetZoneAloneIsEnough() {
        val notice = ClockCheck.at(
            summer, ZoneId.of("Asia/Tehran"), ZoneId.of("Asia/Tehran"), autoTime = true, autoTimeZone = false
        )
        assertEquals(ClockNotice.Kind.MANUAL_CLOCK, notice.kind)
    }

    @Test
    fun aMeasurableZoneMismatchWinsOverTheSwitches() {
        val notice = ClockCheck.at(
            summer, ZoneId.of("Asia/Tehran"), ZoneId.of("Asia/Riyadh"), autoTime = false, autoTimeZone = false
        )
        assertEquals(
            "the minutes are what the user can act on, so they outrank the switch hint",
            ClockNotice.Kind.ZONE_MISMATCH, notice.kind
        )
        assertEquals(-30L, notice.driftMinutes)
    }

    @Test
    fun labelsAreThePhonesMenuNamesNotTheAppsLanguage() {
        assertEquals("تاریخ و ساعت", ClockLabels.dateAndTime("fa"))
        assertEquals("تاریخ و ساعت خودکار", ClockLabels.automaticDateAndTime("fa"))
        assertEquals("منطقه زمانی خودکار", ClockLabels.automaticTimeZone("fa"))

        assertEquals("Date & time", ClockLabels.dateAndTime("en"))
        assertEquals("Automatic date and time", ClockLabels.automaticDateAndTime("en"))
        assertEquals("Automatic time zone", ClockLabels.automaticTimeZone("en"))

        // A ROM in a third language, or an empty tag, draws the English label rather than a blank quote.
        assertEquals("Date & time", ClockLabels.dateAndTime("de"))
        assertEquals("Date & time", ClockLabels.dateAndTime(""))
        assertNotEquals(ClockLabels.dateAndTime("fa"), ClockLabels.dateAndTime("en"))
    }
}

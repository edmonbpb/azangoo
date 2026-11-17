package com.azangoo.adhan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.abs

/**
 * Civil-time correctness: the engine must never let its UTC-based model leak through to the clock
 * the user reads.
 *
 * Covered: the DST step (Dhuhr must jump *with* the wall clock), the extreme offsets UTC+14 and
 * UTC-11 (one civil day still has to be a strictly increasing sequence of prayer times), and the
 * fractional offsets UTC+05:45 / UTC+03:30 (the minutes of an offset must not be truncated).
 */
class TimezoneAndDstTest {

    // ------------------------------------------------------------------ daylight saving

    @Test
    fun dhuhrTracksTheLondonWallClockAcrossTheDstStep() {
        val london = ZoneId.of("Europe/London")
        val greenwich = Coordinates(51.5074, -0.1278, 0.0)

        // Note on the two dates the corpus names: in 2026 the UK steps onto BST on Sun 29 March, so
        // both 03-07 and 03-28 are still GMT. The jump is therefore measured across the real
        // transition (03-28 GMT -> 03-30 BST) instead of between two same-offset days.
        assertEquals("2026-03-07 must be GMT", 0, offsetMinutes(london, LocalDate.of(2026, 3, 7)))
        assertEquals("2026-03-28 must be GMT", 0, offsetMinutes(london, LocalDate.of(2026, 3, 28)))
        assertEquals("2026-03-30 must be BST", 60, offsetMinutes(london, LocalDate.of(2026, 3, 30)))

        val earlyMarch = dhuhrOn(greenwich, london, LocalDate.of(2026, 3, 7))
        val gmt = dhuhrOn(greenwich, london, LocalDate.of(2026, 3, 28))
        val bst = dhuhrOn(greenwich, london, LocalDate.of(2026, 3, 30))

        assertTrue("Dhuhr on 2026-03-07 is ${fmt(earlyMarch)}, outside 12:00-13:30", inNoonWindow(earlyMarch))
        assertTrue("Dhuhr on 2026-03-28 is ${fmt(gmt)}, outside 12:00-13:30", inNoonWindow(gmt))
        assertTrue("Dhuhr on 2026-03-30 is ${fmt(bst)}, outside 12:00-13:30", inNoonWindow(bst))
        assertTrue("solar noon on GMT day was ${fmt(gmt)} but became ${fmt(bst)}", gmt.isBefore(bst))

        // Solar noon itself barely moves in two days, so all of the shift is the DST step.
        val jumped = secondsOfDay(bst) - secondsOfDay(gmt)
        assertTrue(
            "the DST step moved London Dhuhr by ${jumped / 60.0} min, expected ~60 min " +
                "(GMT ${fmt(gmt)} -> BST ${fmt(bst)})",
            abs(jumped) in 58 * 60..62 * 60
        )
    }

    @Test
    fun dhuhrSurvivesAnInstantRoundTripOnTheTransitionDays() {
        val london = ZoneId.of("Europe/London")
        val greenwich = Coordinates(51.5074, -0.1278, 0.0)
        for (day in listOf(
            LocalDate.of(2026, 3, 28), LocalDate.of(2026, 3, 29), LocalDate.of(2026, 3, 30)
        )
        ) {
            val times = PrayerTimeCalculator.calculate(day, greenwich, london, params())
            val back = LocalDateTime.ofInstant(times.dhuhr.atZone(london).toInstant(), london)
            assertEquals("Dhuhr must survive an instant round trip on $day", times.dhuhr, back)
        }
    }

    // ------------------------------------------------------------------ extreme offsets

    @Test
    fun aFullDayStaysOrderedAtUtcPlusFourteen() {
        assertDayIsOrdered(Coordinates(1.5207, -157.4037, 0.0), ZoneId.of("Pacific/Kiritimati"), LocalDate.of(2026, 6, 21))
    }

    @Test
    fun aFullDayStaysOrderedAtUtcMinusEleven() {
        assertDayIsOrdered(Coordinates(-19.0554, -169.9182, 0.0), ZoneId.of("Pacific/Niue"), LocalDate.of(2026, 6, 21))
    }

    @Test
    fun extremeOffsetsStayOrderedThroughTheYear() {
        val problems = mutableListOf<String>()
        var samples = 0
        val kiritimati = Coordinates(1.5207, -157.4037, 0.0) to ZoneId.of("Pacific/Kiritimati")
        val niue = Coordinates(-19.0554, -169.9182, 0.0) to ZoneId.of("Pacific/Niue")
        for ((coordinates, zoneId) in listOf(kiritimati, niue)) {
            var day = LocalDate.of(2026, 1, 5)
            while (day.year == 2026) {
                checkDayIsOrdered(coordinates, zoneId, day, problems)
                samples++
                day = day.plusDays(SAMPLE_STEP_DAYS)
            }
        }
        assertTrue("the sweep sampled only $samples days", samples >= 60)
        if (problems.isNotEmpty()) {
            fail("prayer sequence broken at an extreme offset:\n" + problems.joinToString("\n"))
        }
    }

    // ------------------------------------------------------------------ fractional offsets

    @Test
    fun quarterHourAndHalfHourOffsetsKeepTheirFraction() {
        assertOffsetHonoured(Coordinates(27.7172, 85.3240, 0.0), ZoneId.of("Asia/Kathmandu"), LocalDate.of(2026, 12, 22))
        assertOffsetHonoured(Coordinates(35.6892, 51.3890, 0.0), ZoneId.of("Asia/Tehran"), LocalDate.of(2026, 3, 20))
    }

    /**
     * Dhuhr is solar noon shifted by the zone's *exact* offset. If the fractional part of an offset
     * were dropped the error would be 45 min (Kathmandu, UTC+05:45) or 30 min (Tehran, UTC+03:30),
     * so this pins the minute - and the whole-minute epoch - rather than a remembered clock time.
     */
    private fun assertOffsetHonoured(coordinates: Coordinates, zoneId: ZoneId, day: LocalDate) {
        val times = PrayerTimeCalculator.calculate(day, coordinates, zoneId, params())
        val offset = zoneId.rules.getOffset(day.atTime(12, 0).atZone(zoneId).toInstant())
        assertTrue(
            "expected a fractional offset for $zoneId, got ${offset.totalSeconds / 60} min",
            offset.totalSeconds % 3600 != 0
        )

        val expectedLocalSeconds = expectedSolarNoonLocalSeconds(coordinates, day, offset.totalSeconds)
        val actual = secondsOfDay(times.dhuhr)
        val drift = wrappedDifference(actual, expectedLocalSeconds)
        assertTrue(
            "$zoneId Dhuhr is ${fmt(times.dhuhr)} (${actual / 60} min of the day); solar noon at " +
                "longitude ${coordinates.longitude} with the exact ${offset.id} offset is at " +
                "${expectedLocalSeconds / 60} min - off by ${drift / 60.0} min",
            abs(drift) <= OFFSET_TOLERANCE_SECONDS
        )

        // Whole-minute instant, no silently discarded seconds and no truncated offset.
        assertEquals("$zoneId Dhuhr must land on a whole minute", 0L, times.dhuhr.second.toLong())
        assertEquals(
            "$zoneId Dhuhr must be a whole-minute epoch", 0L,
            times.dhuhr.atZone(zoneId).toEpochSecond() % 60
        )
    }

    /**
     * Independent of the solver: apparent solar time is `t/3600 + lng/15 + equationOfTime`, so the
     * UTC second of the day of solar noon is `43200 - lng*240 - eot*3600`.
     */
    private fun expectedSolarNoonLocalSeconds(
        coordinates: Coordinates,
        day: LocalDate,
        offsetSeconds: Int
    ): Double {
        val eotHours = Astronomy.solarCoordinates(
            Astronomy.julianDate(day.atTime(12, 0).toEpochSecond(ZoneOffset.UTC))
        ).equationOfTime
        val utcSeconds = NOON_SECONDS - coordinates.longitude * SECONDS_PER_DEGREE_OF_LONGITUDE - eotHours * 3600
        return utcSeconds + offsetSeconds
    }

    // ------------------------------------------------------------------ helpers

    private fun params(): CalculationParameters = CalculationParameters(
        id = "civil-time", fajrAngle = 18.0, ishaAngle = 17.0,
        roundingRule = RoundingRule.MINUTE
    )

    private fun dhuhrOn(coordinates: Coordinates, zoneId: ZoneId, day: LocalDate): LocalDateTime =
        PrayerTimeCalculator.calculate(day, coordinates, zoneId, params()).dhuhr

    private fun offsetMinutes(zoneId: ZoneId, day: LocalDate): Int =
        zoneId.rules.getOffset(day.atTime(12, 0).atZone(zoneId).toInstant()).totalSeconds / 60

    private fun assertDayIsOrdered(coordinates: Coordinates, zoneId: ZoneId, day: LocalDate) {
        val problems = mutableListOf<String>()
        checkDayIsOrdered(coordinates, zoneId, day, problems)
        if (problems.isNotEmpty()) fail(problems.joinToString("\n"))
    }

    /** Fajr < Sunrise < Dhuhr < Asr < Maghrib < Isha, strictly, inside the civil day asked for. */
    private fun checkDayIsOrdered(
        coordinates: Coordinates,
        zoneId: ZoneId,
        day: LocalDate,
        problems: MutableList<String>
    ) {
        val times = PrayerTimeCalculator.calculate(day, coordinates, zoneId, params())
        val sequence = listOf(
            "fajr" to times.fajr,
            "sunrise" to times.sunrise,
            "dhuhr" to times.dhuhr,
            "asr" to times.asr,
            "maghrib" to times.maghrib,
            "isha" to times.isha
        )
        val rendered = sequence.joinToString(" ") { (label, value) -> "$label=${fmt(value)}" }
        if (sequence.any { it.second == null }) {
            problems += "$zoneId $day: incomplete day -> $rendered"
            return
        }
        for (i in 1 until sequence.size) {
            val previous = sequence[i - 1].second!!
            val current = sequence[i].second!!
            if (!current.isAfter(previous)) {
                problems += "$zoneId $day: ${sequence[i].first} ${fmt(current)} does not follow " +
                    "${sequence[i - 1].first} ${fmt(previous)} -> $rendered"
            } else if (Duration.between(previous, current).seconds > MAX_GAP_SECONDS &&
                current.toLocalDate() != day
            ) {
                // A tiny nudge would pass isAfter but is obviously an event rolled onto tomorrow.
                problems += "$zoneId $day: ${sequence[i].first} ${fmt(current)} left the civil day -> $rendered"
            }
        }
    }

    private fun inNoonWindow(value: LocalDateTime): Boolean {
        val minuteOfDay = secondsOfDay(value) / 60
        return minuteOfDay in DHUHR_WINDOW_FIRST..DHUHR_WINDOW_LAST
    }

    private fun secondsOfDay(value: LocalDateTime): Int = value.toLocalTime().toSecondOfDay()

    /** Distance on the 24 h clock face, so a value just past midnight compares as ~12 h, not 24 h. */
    private fun wrappedDifference(actual: Int, expected: Double): Double {
        var delta = actual - expected
        while (delta > DAY_SECONDS / 2) delta -= DAY_SECONDS
        while (delta < -DAY_SECONDS / 2) delta += DAY_SECONDS
        return delta
    }

    private fun fmt(value: LocalDateTime?): String =
        if (value == null) "null" else String.format(Locale.ROOT, "%02d:%02d", value.hour, value.minute)

    companion object {
        private const val NOON_SECONDS = 43200.0
        private const val DAY_SECONDS = 86400.0
        private const val SECONDS_PER_DEGREE_OF_LONGITUDE = 240.0
        private const val MAX_GAP_SECONDS = 20L * 60L
        private const val OFFSET_TOLERANCE_SECONDS = 120.0
        private const val SAMPLE_STEP_DAYS = 7L
        private const val DHUHR_WINDOW_FIRST = 12 * 60
        private const val DHUHR_WINDOW_LAST = 13 * 60 + 30
    }
}

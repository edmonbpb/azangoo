package com.azangoo.adhan.core

import org.junit.Assert.assertNull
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
 * Physical invariants of the solar model and of the event solver.
 *
 * Deliberately no golden numbers: every assertion here is a property that any correct low-accuracy
 * solar model must have (obliquity band, equinox crossing, Eot envelope, morning/evening symmetry,
 * unreachable-twilight nulls, shadow-factor monotonicity). Golden-number regression lives in
 * [PrayerTimesFixtureTest].
 */
class AstronomyTest {

    // ------------------------------------------------------------- solar coordinates

    @Test
    fun solarDeclinationStaysInsideTheObliquityBandAcrossTheYear() {
        var min = Double.MAX_VALUE
        var max = -Double.MAX_VALUE
        for (day in sampledYear()) {
            val dec = coordinatesAtNoonUtc(day).declination
            assertTrue(
                "declination ${dec} deg on $day exceeds the 23.44 deg obliquity band",
                abs(dec) <= OBLIQUITY_LIMIT
            )
            min = minOf(min, dec)
            max = maxOf(max, dec)
        }
        // The band is only a real check if the sample actually reaches both solstices.
        assertTrue("sample never approached the southern solstice: $min", min < -23.0)
        assertTrue("sample never approached the northern solstice: $max", max > 23.0)
    }

    @Test
    fun declinationVanishesAtBothEquinoxes() {
        for (equinox in EQUINOXES) {
            val dec = coordinatesAtNoonUtc(equinox).declination
            assertTrue(
                "declination at the $equinox equinox is $dec deg, expected within " +
                    "$EQUINOX_TOLERANCE deg of zero",
                abs(dec) <= EQUINOX_TOLERANCE
            )
        }
    }

    @Test
    fun equationOfTimeStaysInsideItsAnnualEnvelope() {
        for (day in sampledYear()) {
            val minutes = coordinatesAtNoonUtc(day).equationOfTime * 60.0
            assertTrue(
                "equation of time $minutes min on $day leaves the ±$EOT_LIMIT_MINUTES min envelope",
                abs(minutes) <= EOT_LIMIT_MINUTES
            )
        }
    }

    @Test
    fun equationOfTimePatternRepeatsFromYearToYear() {
        for (day in listOf(LocalDate.of(2026, 3, 20), LocalDate.of(2026, 7, 26), LocalDate.of(2026, 11, 3))) {
            val thisYear = coordinatesAtNoonUtc(day).equationOfTime * 60.0
            val nextYear = coordinatesAtNoonUtc(day.plusYears(1)).equationOfTime * 60.0
            assertTrue(
                "equation of time drifts ${abs(thisYear - nextYear)} min between $day and " +
                    "${day.plusYears(1)}",
                abs(thisYear - nextYear) <= EOT_YEAR_TOLERANCE_MINUTES
            )
        }
    }

    // ------------------------------------------------------------- event geometry

    @Test
    fun solarEventsAreOrderedAndSymmetricAroundTransit() {
        val problems = mutableListOf<String>()
        for ((name, lat, lng, zoneId) in CITIES) {
            val coordinates = Coordinates(lat, lng, 0.0)
            val zone = ZoneId.of(zoneId)
            for (day in SEASONS) {
                val times = PrayerTimeCalculator.calculate(day, coordinates, zone, referenceParams())
                val sunrise = times.sunrise
                val sunset = times.sunset
                val asr = times.asr
                if (sunrise == null || asr == null) {
                    problems += "$name $day: sunrise/asr unavailable (${fmt(sunrise)} / ${fmt(asr)})"
                    continue
                }
                if (!(sunrise.isBefore(times.dhuhr) && times.dhuhr.isBefore(asr) && asr.isBefore(sunset))) {
                    problems += "$name $day: ordering broken -> sunrise ${fmt(sunrise)} dhuhr " +
                        "${fmt(times.dhuhr)} asr ${fmt(asr)} sunset ${fmt(sunset)}"
                    continue
                }
                val daylight = Duration.between(sunrise, sunset).toMinutes()
                // The arc for the dip altitude is an independent answer: the solver must reproduce
                // it. A fixed minute band cannot, because day length near a polar circle is wildly
                // sensitive to the altitude - Reykjavik's solstice day is 21 h, its winter day 4 h.
                val arc = Astronomy.hourAngleForAltitude(
                    lat,
                    Astronomy.solarCoordinates(
                        Astronomy.julianDate(SolarDay.of(day, coordinates, zone).transitEpoch)
                    ).declination,
                    Astronomy.STANDARD_ALTITUDE
                )
                if (arc == null) {
                    if (daylight !in 300..1200) {
                        problems += "$name $day: implausible day length ${daylight} min"
                    }
                    continue
                }
                if (abs(daylight - 2.0 * arc * MINUTES_PER_DEGREE) > DAYLIGHT_TOLERANCE_MINUTES) {
                    problems += "$name $day: day length ${daylight} min, the sun's own arc says " +
                        "${"%.1f".format(2.0 * arc * MINUTES_PER_DEGREE)} min"
                    continue
                }
                val morning = Duration.between(sunrise, times.dhuhr).toMinutes()
                val afternoon = Duration.between(times.dhuhr, sunset).toMinutes()
                if (abs(morning - afternoon) > MIRROR_TOLERANCE_MINUTES) {
                    problems += "$name $day: dhuhr is not mid-morning-to-evening " +
                        "(morning ${morning} min, afternoon ${afternoon} min)"
                }
            }
        }
        if (problems.isNotEmpty()) {
            fail("solar event geometry violated:\n" + problems.joinToString("\n"))
        }
    }

    @Test
    fun hourAngleIsNullForUnreachableAltitudesAndBoundedOtherwise() {
        // Latitude 70 with the sun at +23 deg never descends to -18: no twilight, no Fajr.
        assertNull(Astronomy.hourAngleForAltitude(70.0, 23.0, -18.0))
        // ... and at that latitude even the horizon never dips in summer (white nights).
        assertNull(Astronomy.hourAngleForAltitude(70.0, 23.0, Astronomy.STANDARD_ALTITUDE))

        var reachable = 0
        for (latDeg in -80..80 step 10) {
            val lat = latDeg.toDouble()
            for (decDeg in -23..23 step 5) {
                val dec = decDeg.toDouble()
                for (altitude in doubleArrayOf(-0.833, -12.0, -18.0)) {
                    val hour = Astronomy.hourAngleForAltitude(lat, dec, altitude)
                    if (hour == null) continue
                    reachable++
                    assertTrue(
                        "hour angle $hour for lat=$lat dec=$dec alt=$altitude leaves 0..180",
                        hour in 0.0..180.0
                    )
                }
            }
        }
        assertTrue("the grid produced no reachable events at all ($reachable)", reachable > 100)
    }

    @Test
    fun asrAltitudeFallsMonotonicallyAsTheShadowFactorGrows() {
        for (lat in listOf(-45.0, -10.0, 0.0, 21.4, 35.7, 48.0, 60.0)) {
            for (dec in listOf(-23.0, -10.0, 0.0, 12.0, 23.0)) {
                var previous = Double.MAX_VALUE
                var factor = 1.0
                while (factor <= 2.0 + 1e-9) {
                    val altitude = Astronomy.asrAltitude(lat, dec, factor)
                    assertTrue(
                        "asr altitude not falling for lat=$lat dec=$dec factor=$factor: " +
                            "$altitude after $previous",
                        altitude < previous
                    )
                    previous = altitude
                    factor += 0.1
                }
            }
        }
    }

    @Test
    fun hanafiAsrIsAlwaysAfterStandardAsr() {
        val problems = mutableListOf<String>()
        for ((name, lat, lng, zoneId) in CITIES) {
            val coordinates = Coordinates(lat, lng, 0.0)
            val zone = ZoneId.of(zoneId)
            for (day in SEASONS) {
                val standard = PrayerTimeCalculator.calculate(
                    day, coordinates, zone, referenceParams(), shadowOverride = ShadowFactor.STANDARD
                ).asr
                val hanafi = PrayerTimeCalculator.calculate(
                    day, coordinates, zone, referenceParams(), shadowOverride = ShadowFactor.HANAFI
                ).asr
                if (standard == null || hanafi == null) {
                    problems += "$name $day: asr unavailable (standard=${fmt(standard)} hanafi=${fmt(hanafi)})"
                    continue
                }
                if (!hanafi.isAfter(standard)) {
                    problems += "$name $day: hanafi asr ${fmt(hanafi)} is not after standard ${fmt(standard)}"
                }
            }
        }
        if (problems.isNotEmpty()) {
            fail("Asr shadow behaviour wrong:\n" + problems.joinToString("\n"))
        }
    }

    @Test
    fun solarDayAtTheEquatorLastsAboutTwelveHoursAllYear() {
        val coordinates = Coordinates(0.0, 0.0, 0.0)
        for (day in sampledYear()) {
            val times = PrayerTimeCalculator.calculate(day, coordinates, ZoneOffset.UTC, referenceParams())
            // `sunset` is non-nullable on PrayerTimes; `sunrise` is the nullable one.
            val sunrise = requirePresent(times.sunrise, "sunrise", day)
            val length = Duration.between(sunrise, times.sunset).toMinutes()
            assertTrue(
                "equatorial day on $day is $length min, expected within $EQUATOR_DAY_TOLERANCE_MINUTES " +
                    "min of 720",
                abs(length - 720) <= EQUATOR_DAY_TOLERANCE_MINUTES
            )
        }
    }

    // ------------------------------------------------------------- plumbing

    private data class City(val name: String, val lat: Double, val lng: Double, val zone: String)

    private fun sampledYear(): List<LocalDate> {
        val days = mutableListOf<LocalDate>()
        var day = LocalDate.of(2026, 1, 1)
        val end = LocalDate.of(2026, 12, 31)
        while (!day.isAfter(end)) {
            days += day
            day = day.plusDays(SAMPLE_STEP_DAYS)
        }
        return days
    }

    private fun coordinatesAtNoonUtc(day: LocalDate): SolarCoordinates =
        Astronomy.solarCoordinates(
            Astronomy.julianDate(day.atTime(12, 0).toEpochSecond(ZoneOffset.UTC))
        )

    private fun referenceParams(): CalculationParameters = CalculationParameters(
        id = "invariants",
        fajrAngle = 18.0,
        ishaAngle = 17.0,
        highLatitudeRule = HighLatitudeRule.SEVENTH_OF_THE_NIGHT,
        roundingRule = RoundingRule.MINUTE
    )

    private fun fmt(value: LocalDateTime?): String =
        if (value == null) "null" else String.format(Locale.ROOT, "%02d:%02d", value.hour, value.minute)

    private fun requirePresent(value: LocalDateTime?, what: String, day: LocalDate): LocalDateTime =
        value ?: throw AssertionError("equator has no $what on $day")

    companion object {
        private const val OBLIQUITY_LIMIT = 23.44
        private const val EQUINOX_TOLERANCE = 0.6
        private const val EOT_LIMIT_MINUTES = 21.0
        private const val EOT_YEAR_TOLERANCE_MINUTES = 1.0
        private const val MIRROR_TOLERANCE_MINUTES = 15
        private const val EQUATOR_DAY_TOLERANCE_MINUTES = 8
        /** The sun moves 15 degrees an hour, so one degree of hour angle is four minutes. */
        private const val MINUTES_PER_DEGREE = 4.0
        /** Day length from a single mid-day declination, so the two endpoints can disagree a little. */
        private const val DAYLIGHT_TOLERANCE_MINUTES = 8.0
        private const val SAMPLE_STEP_DAYS = 5L
        private val EQUINOXES = listOf(LocalDate.of(2026, 3, 20), LocalDate.of(2026, 9, 23))
        private val SEASONS = listOf(
            LocalDate.of(2026, 3, 20),
            LocalDate.of(2026, 6, 21),
            LocalDate.of(2026, 9, 23),
            LocalDate.of(2026, 12, 21)
        )
        private val CITIES = listOf(
            City("Mecca", 21.4225, 39.8262, "Asia/Riyadh"),
            City("Cairo", 30.0444, 31.2357, "Africa/Cairo"),
            City("London", 51.5074, -0.1278, "Europe/London"),
            City("NewYork", 40.7128, -74.0060, "America/New_York"),
            City("Tokyo", 35.6762, 139.6503, "Asia/Tokyo"),
            City("Sydney", -33.8688, 151.2093, "Australia/Sydney"),
            City("Nairobi", -1.2921, 36.8219, "Africa/Nairobi"),
            City("Reykjavik", 64.1466, -21.9426, "Atlantic/Reykjavik")
        )
    }
}

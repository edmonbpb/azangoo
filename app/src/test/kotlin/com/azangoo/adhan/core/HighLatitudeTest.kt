package com.azangoo.adhan.core

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs

/**
 * Polar twilight behaviour at Reykjavik (64.15 N) on the summer solstice, where neither Fajr nor
 * Isha twilight ever happens.
 *
 * The night length is taken from the engine's own sunrise/sunset for the neighbouring days, so the
 * assertions below are about *proportionality* (1/7, 1/2, angle/60 of the night) and never about a
 * remembered clock time.
 */
class HighLatitudeTest {

    private val reykjavik = Coordinates(64.1466, -21.9426, 0.0)
    private val zone = ZoneId.of("Atlantic/Reykjavik")
    private val solstice = LocalDate.of(2026, 6, 21)

    private fun timesFor(date: LocalDate, rule: HighLatitudeRule): PrayerTimes =
        PrayerTimeCalculator.calculate(
            date, reykjavik, zone,
            CalculationParameters(
                id = "high-lat",
                fajrAngle = FAJR_ANGLE,
                ishaAngle = ISHA_ANGLE,
                highLatitudeRule = rule,
                roundingRule = RoundingRule.MINUTE
            )
        )

    // ------------------------------------------------------------------ the "no fallback" case

    @Test
    fun withoutAFallbackRuleBothTwilightsStayNull() {
        val times = timesFor(solstice, HighLatitudeRule.NONE)
        // The sun itself still rises and sets, so a null here really is about twilight only.
        assertNotNull("sunrise should still exist at Reykjavik on the solstice", times.sunrise)
        assertNotNull("sunset should still exist at Reykjavik on the solstice", times.sunset)
        assertNull("Fajr twilight must be null under rule NONE, was ${fmt(times.fajr)}", times.fajr)
        assertNull("Isha twilight must be null under rule NONE, was ${fmt(times.isha)}", times.isha)
        // Sanity: the raw 18 deg / 17 deg events genuinely never happen that far north in June.
        val solarDay = SolarDay.of(solstice, reykjavik, zone)
        assertNull(solarDay.morningEvent(-FAJR_ANGLE))
        assertNull(solarDay.eveningEvent(-ISHA_ANGLE))
    }

    // ------------------------------------------------------------------ proportional fallbacks

    @Test
    fun seventhOfTheNightPlacesFajrOneSeventhOfTheWayThroughTheNight() {
        assertFajrPortion(HighLatitudeRule.SEVENTH_OF_THE_NIGHT, 1.0 / 7.0, "1/7")
    }

    @Test
    fun middleOfTheNightPlacesFajrHalfwayThroughTheNight() {
        assertFajrPortion(HighLatitudeRule.MIDDLE_OF_THE_NIGHT, 0.5, "1/2")
    }

    @Test
    fun twilightAngleRulePlacesFajrAngleSixtythsOfTheWayThroughTheNight() {
        assertFajrPortion(HighLatitudeRule.TWILIGHT_ANGLE, FAJR_ANGLE / 60.0, "18/60")
    }

    @Test
    fun ishaFallbackMirrorsTheFajrRuleOnTheFollowingNight() {
        val problems = mutableListOf<String>()
        val expected = listOf(
            HighLatitudeRule.SEVENTH_OF_THE_NIGHT to 1.0 / 7.0,
            HighLatitudeRule.MIDDLE_OF_THE_NIGHT to 0.5,
            HighLatitudeRule.TWILIGHT_ANGLE to ISHA_ANGLE / 60.0
        )
        for ((rule, portion) in expected) {
            val today = timesFor(solstice, rule)
            val tomorrow = timesFor(solstice.plusDays(1), rule)
            val sunset = today.sunset
            // Reykjavik sets past midnight in June: the night runs to the next civil day's sunrise.
            val nextSunrise = tomorrow.sunrise
            val isha = today.isha
            if (nextSunrise == null || isha == null) {
                problems += "$rule: missing input (next sunrise=${fmt(nextSunrise)} isha=${fmt(isha)})"
                continue
            }
            val night = Duration.between(sunset, nextSunrise).seconds.toDouble()
            val afterDusk = Duration.between(sunset, isha).seconds.toDouble()
            if (night <= 0) {
                problems += "$rule: night after dusk computed as ${night / 60.0} min"
                continue
            }
            if (!isha.isAfter(sunset)) problems += "$rule: isha ${fmt(isha)} is not after sunset ${fmt(sunset)}"
            val error = abs(afterDusk - portion * night)
            if (error > ROUNDING_TOLERANCE_SECONDS) {
                problems += "$rule: isha is ${afterDusk / 60.0} min after sunset, expected " +
                    "${portion * night / 60.0} min (night ${night / 60.0} min x $portion), off by " +
                    "${error / 60.0} min"
            }
        }
        if (problems.isNotEmpty()) {
            fail("Isha high-latitude fallback is not proportional to the night:\n" + problems.joinToString("\n"))
        }
    }

    @Test
    fun allFallbackRulesProduceATotallyOrderedDay() {
        val problems = mutableListOf<String>()
        val rules = listOf(
            HighLatitudeRule.SEVENTH_OF_THE_NIGHT,
            HighLatitudeRule.MIDDLE_OF_THE_NIGHT,
            HighLatitudeRule.AHLUL_BAYT,
            HighLatitudeRule.TWILIGHT_ANGLE
        )
        for (rule in rules) {
            val t = timesFor(solstice, rule)
            val ordered = listOf(t.fajr, t.sunrise, t.dhuhr, t.asr, t.sunset, t.maghrib, t.isha)
            for (i in 1 until ordered.size) {
                val previous = ordered[i - 1]
                val current = ordered[i]
                if (previous == null || current == null) {
                    problems += "$rule: ${ordered.map { fmt(it) }} has a hole at index $i"
                    break
                }
                // Maghrib *is* sunset; with no authority buffer on this prayer the two coincide
                // exactly, and a scheduler that only ever fires the later of them is fine with it.
                val strict = i != MAGHRIB_INDEX
                if (if (strict) !current.isAfter(previous) else current.isBefore(previous)) {
                    problems += "$rule: ${ordered.map { fmt(it) }} not increasing at index $i"
                    break
                }
            }
        }
        if (problems.isNotEmpty()) {
            fail("fallback times must still form a usable day:\n" + problems.joinToString("\n"))
        }
    }

    // ------------------------------------------------------------------ helpers

    private fun assertFajrPortion(rule: HighLatitudeRule, portion: Double, label: String) {
        val today = timesFor(solstice, rule)
        val previousSunset = timesFor(solstice.minusDays(1), rule).sunset
        val sunrise = requireNonNull(today.sunrise, "$label: sunrise")
        val fajr = requireNonNull(today.fajr, "$label: fajr")

        val night = Duration.between(previousSunset, sunrise).seconds.toDouble()
        assertTrue("$label: night before dawn computed as ${night / 60.0} min", night > 0)
        // Fajr has to sit inside the night it is a fraction of, not outside the day.
        assertTrue(
            "$label: fajr ${fmt(fajr)} is not between yesterday sunset ${fmt(previousSunset)} " +
                "and sunrise ${fmt(sunrise)}",
            fajr.isAfter(previousSunset) && fajr.isBefore(sunrise)
        )

        val beforeDawn = Duration.between(fajr, sunrise).seconds.toDouble()
        val expectedSeconds = portion * night
        val error = abs(beforeDawn - expectedSeconds)
        assertTrue(
            "$label: sunrise-fajr is ${beforeDawn / 60.0} min, expected ${expectedSeconds / 60.0} min " +
                "of a ${night / 60.0} min night (off by ${error / 60.0} min)",
            error <= ROUNDING_TOLERANCE_SECONDS
        )
        val ratio = beforeDawn / night
        assertTrue(
            "$label: measured night portion is $ratio, expected $portion",
            abs(ratio - portion) <= RATIO_TOLERANCE
        )
    }

    private fun requireNonNull(value: LocalDateTime?, what: String): LocalDateTime =
        value ?: throw AssertionError("$what is null on ${solstice}")

    private fun fmt(value: LocalDateTime?): String =
        if (value == null) "null" else String.format(Locale.ROOT, "%02d:%02d", value.hour, value.minute)

    companion object {
        private const val FAJR_ANGLE = 18.0
        private const val ISHA_ANGLE = 17.0

        /** Clock times are rounded to whole minutes, so two endpoints can drift up to ~90 s apart. */
        private const val ROUNDING_TOLERANCE_SECONDS = 120.0
        private const val RATIO_TOLERANCE = 0.02
        /** Position of Maghrib in the ordered list built by [allFallbackRulesProduceATotallyOrderedDay]. */
        private const val MAGHRIB_INDEX = 5
    }
}

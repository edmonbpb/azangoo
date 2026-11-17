package com.azangoo.adhan.core

import org.junit.Assert.assertEquals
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
 * The last mile between a continuous astronomical instant and a printed timetable: rounding rules
 * and the user's manual minute offsets.
 *
 * [RoundingRule] is applied to epoch seconds before the zone conversion, so a rule must be a
 * monotonic, origin-preserving map onto its own grid - and a manual correction must be exactly the
 * number of minutes the user typed, on one prayer only.
 */
class RoundingAndAdjustmentTest {

    // ------------------------------------------------------------------ rounding rules

    @Test
    fun minuteRoundingNeverShiftsByMoreThanAMinuteAndAlwaysLandsOnAMinuteBoundary() {
        val problems = mutableListOf<String>()
        val epochs = samples()
        assertTrue("the sample set is empty", epochs.isNotEmpty())
        for (epoch in epochs) {
            val rounded = RoundingRule.MINUTE.apply(epoch)
            val shift = rounded - epoch
            if (rounded % 60.0 != 0.0) {
                problems += "$epoch rounded to $rounded, which is not a whole minute"
            }
            if (shift < -1e-9 || shift >= 60.0) {
                problems += "$epoch rounded up by $shift s, expected 0 <= shift < 60"
            }
        }
        if (problems.isNotEmpty()) {
            fail("RoundingRule.MINUTE misbehaved:\n" + problems.take(10).joinToString("\n"))
        }
    }

    @Test
    fun minuteRoundingKeepsExactMinuteBoundariesPut() {
        for (epoch in samples()) {
            val alreadyWhole = (epoch / 60.0).toLong() * 60.0
            assertEquals("an exact minute must not move", alreadyWhole, RoundingRule.MINUTE.apply(alreadyWhole), 1e-9)
        }
    }

    @Test
    fun coarserRoundsAreMonotonicAndLandOnTheirOwnGrid() {
        val grid = mapOf(RoundingRule.QUARTER_HOUR to 900.0, RoundingRule.FIVE_MINUTES to 300.0)
        val problems = mutableListOf<String>()
        val epochs = samples()
        for ((rule, unit) in grid) {
            // Monotonic: feeding the samples in increasing order may never lower the result.
            val byInputOrder = epochs.sorted().map { rule.apply(it) }
            for (i in 1 until byInputOrder.size) {
                if (byInputOrder[i] < byInputOrder[i - 1]) {
                    problems += "$rule is not monotonic at index $i: ${byInputOrder[i - 1]} -> ${byInputOrder[i]}"
                }
            }
            for (value in byInputOrder) {
                if (value % unit != 0.0) problems += "$rule produced $value, not a multiple of $unit"
            }
            val spread = byInputOrder.last() - byInputOrder.first()
            assertTrue("$rule collapsed every sample onto one value", spread > unit)
        }
        if (problems.isNotEmpty()) {
            fail("coarse rounding misbehaved:\n" + problems.take(10).joinToString("\n"))
        }
    }

    @Test
    fun roundingNeverReordersADayOfPrayerTimes() {
        val problems = mutableListOf<String>()
        for (rule in listOf(
            RoundingRule.NONE, RoundingRule.MINUTE, RoundingRule.FIVE_MINUTES, RoundingRule.QUARTER_HOUR
        )
        ) {
            val times = PrayerTimeCalculator.calculate(DAY, CAIRO, CAIRO_ZONE, params(rule = rule))
            val ordered = listOfNotNull(times.fajr, times.sunrise, times.dhuhr, times.asr, times.maghrib, times.isha)
            if (ordered.size != 6) {
                problems += "$rule produced ${ordered.size} of 6 events: ${ordered.joinToString(" ") { fmt(it) }}"
                continue
            }
            for (i in 1 until ordered.size) {
                if (ordered[i].isBefore(ordered[i - 1])) {
                    problems += "$rule reordered the day: ${fmt(ordered[i - 1])} then ${fmt(ordered[i])}"
                }
            }
        }
        if (problems.isNotEmpty()) {
            fail("rounding must be order preserving:\n" + problems.joinToString("\n"))
        }
    }

    // ------------------------------------------------------------------ manual adjustments

    @Test
    fun aTwoMinuteDhuhrCorrectionMovesOnlyDhuhrAndExactlyTwoMinutes() {
        val plain = PrayerTimeCalculator.calculate(DAY, CAIRO, CAIRO_ZONE, params())
        val nudged = PrayerTimeCalculator.calculate(
            DAY, CAIRO, CAIRO_ZONE,
            params(adjustments = PrayerAdjustments(dhuhr = 2.0))
        )

        assertEquals(
            "dhuhr must shift by exactly 2 min", 120L,
            Duration.between(plain.dhuhr, nudged.dhuhr).seconds
        )
        val untouched = listOf(
            "fajr" to (plain.fajr to nudged.fajr),
            "sunrise" to (plain.sunrise to nudged.sunrise),
            "asr" to (plain.asr to nudged.asr),
            "sunset" to (plain.sunset to nudged.sunset),
            "maghrib" to (plain.maghrib to nudged.maghrib),
            "isha" to (plain.isha to nudged.isha)
        )
        for ((name, pair) in untouched) {
            assertEquals("$name must not move", pair.first, pair.second)
        }
    }

    @Test
    fun adjustmentsArePerPrayerAndApplyThroughForPrayer() {
        val adjustments = PrayerAdjustments(fajr = 1.5, asr = -2.0, isha = 7.0)
        assertEquals(1.5, adjustments.forPrayer(Prayer.FAJR), 1e-9)
        assertEquals(0.0, adjustments.forPrayer(Prayer.SUNRISE), 1e-9)
        assertEquals(0.0, adjustments.forPrayer(Prayer.DHUHR), 1e-9)
        assertEquals(-2.0, adjustments.forPrayer(Prayer.ASR), 1e-9)
        assertEquals(0.0, adjustments.forPrayer(Prayer.MAGHRIB), 1e-9)
        assertEquals(7.0, adjustments.forPrayer(Prayer.ISHA), 1e-9)
        assertEquals("NONE must be all zeroes", PrayerAdjustments.NONE, PrayerAdjustments())
    }

    @Test
    fun plusAddsEveryFieldAndTheEngineSeesTheSum() {
        val first = PrayerAdjustments(fajr = 1.0, sunrise = 0.5, dhuhr = 2.0, asr = -1.0, maghrib = 3.0, isha = 4.0)
        val second = PrayerAdjustments(fajr = 2.5, dhuhr = 1.0, asr = 0.25, isha = -1.5)
        val total = first + second

        assertEquals(3.5, total.fajr, 1e-9)
        assertEquals(0.5, total.sunrise, 1e-9)
        assertEquals(3.0, total.dhuhr, 1e-9)
        assertEquals(-0.75, total.asr, 1e-9)
        assertEquals(3.0, total.maghrib, 1e-9)
        assertEquals(2.5, total.isha, 1e-9)

        // Operator form, identity with NONE, and the of(minutes) shortcut must agree with `plus`.
        assertEquals(total, first.plus(second))
        assertEquals(first, first + PrayerAdjustments.NONE)
        assertEquals(PrayerAdjustments.of(3.0), PrayerAdjustments.of(1.0) + PrayerAdjustments.of(2.0))
        PrayerAdjustments.of(1.25).let { uniform ->
            for (prayer in Prayer.values()) assertEquals(1.25, uniform.forPrayer(prayer), 1e-9)
        }

        // End to end: two +1 min corrections must shift Dhuhr the same way as one +2 min correction.
        val once = PrayerTimeCalculator.calculate(DAY, CAIRO, CAIRO_ZONE, params(adjustments = PrayerAdjustments(dhuhr = 1.0)))
        val twice = PrayerTimeCalculator.calculate(
            DAY, CAIRO, CAIRO_ZONE,
            params(adjustments = PrayerAdjustments(dhuhr = 1.0) + PrayerAdjustments(dhuhr = 1.0))
        )
        assertEquals(
            "additive adjustments must be additive on the clock",
            Duration.between(once.dhuhr, twice.dhuhr).seconds, 60L
        )
    }

    @Test
    fun aNegativeAdjustmentNeverInvertsTheDay() {
        val adjusted = PrayerTimeCalculator.calculate(
            DAY, CAIRO, CAIRO_ZONE,
            params(adjustments = PrayerAdjustments(fajr = -1.0, isha = 1.0))
        )
        assertTrue(
            "fajr ${fmt(adjusted.fajr)} must still precede sunrise ${fmt(adjusted.sunrise)}",
            adjusted.fajr!!.isBefore(adjusted.sunrise)
        )
        assertTrue(
            "isha ${fmt(adjusted.isha)} must still follow maghrib ${fmt(adjusted.maghrib)}",
            adjusted.isha!!.isAfter(adjusted.maghrib)
        )
    }

    // ------------------------------------------------------------------ helpers

    private fun params(
        rule: RoundingRule = RoundingRule.MINUTE,
        adjustments: PrayerAdjustments = PrayerAdjustments.NONE
    ): CalculationParameters = CalculationParameters(
        id = "rounding", fajrAngle = 18.0, ishaAngle = 17.0,
        adjustments = adjustments, roundingRule = rule
    )

    /** Whole and fractional epoch seconds around a real instant, plus a few boundary cases. */
    private fun samples(): List<Double> {
        val base = 1_767_225_600.0 // 2026-01-01T00:00:00Z
        val values = ArrayList<Double>(720)
        var i = 0
        while (i < 360) {
            values += base + i * 13.7
            values += base + i * 60.0
            i++
        }
        values += base - 1.0
        values += base + 59.999
        values += base + 60.0
        return values.sorted()
    }

    private fun fmt(value: LocalDateTime?): String =
        if (value == null) "null" else String.format(Locale.ROOT, "%02d:%02d", value.hour, value.minute)

    private companion object {
        val CAIRO = Coordinates(30.0444, 31.2357, 0.0)
        val CAIRO_ZONE: ZoneId = ZoneId.of("Africa/Cairo")
        val DAY: LocalDate = LocalDate.of(2026, 6, 15)
    }
}

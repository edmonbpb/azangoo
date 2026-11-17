package com.azangoo.adhan.core

import java.time.LocalDate
import java.time.temporal.WeekFields
import kotlin.math.floor

/**
 * Tabular (arithmetic) Islamic calendar with the Kuwaiti epoch, plus a user offset so the date can
 * be aligned with a local moon-sighting committee.
 *
 * Pure arithmetic and nothing else: the month names, the digits and the word order all belong to a
 * locale, so they live in `R.string.hijri_month_*` and are assembled by [HijriText] from whatever
 * the caller resolves. Nothing here knows a `Context` exists, which is what keeps the 44-odd tests
 * that pin this calendar runnable as plain JUnit.
 *
 * Validated against the Aladhan reference: 2026-01-01 CE == 12 Rajab 1447 AH with [adjustDays] 0.
 */
data class HijriDate(val year: Int, val month: Int, val day: Int) {

    companion object {
        /** JDN of 1 Muharram 1 AH in the civil (arithmetic) calendar. */
        private const val EPOCH_JDN = 1948440L
        private const val CYCLE_DAYS = 10631L
        private val LEAP_YEARS = setOf(2, 5, 7, 10, 13, 16, 18, 21, 24, 26, 29)

        fun isLeapYear(yearInCycle: Int): Boolean = LEAP_YEARS.contains(yearInCycle)

        fun monthLength(year: Int, month: Int): Int {
            val base = if (month % 2 == 1) 30 else 29
            return if (month == 12 && isLeapYear(((year - 1) % 30) + 1)) 30 else base
        }

        fun of(date: LocalDate, adjustDays: Int = 0): HijriDate {
            val jdn = date.toEpochDay() + 2440588L + adjustDays
            var remaining = jdn - EPOCH_JDN
            if (remaining < 0) return HijriDate(0, 0, 0)

            val cycles = floor(remaining.toDouble() / CYCLE_DAYS).toLong()
            remaining -= cycles * CYCLE_DAYS

            var yearInCycle = 1
            var cumulative = 0L
            while (true) {
                val len = if (isLeapYear(yearInCycle)) 355 else 354
                if (remaining < cumulative + len) break
                cumulative += len
                yearInCycle++
                if (yearInCycle > 30) break
            }
            val year = (cycles * 30 + yearInCycle).toInt()
            var dayOfYear = (remaining - cumulative).toInt()

            var month = 1
            while (month <= 12) {
                val len = monthLength(year, month)
                if (dayOfYear < len) break
                dayOfYear -= len
                month++
            }
            return HijriDate(year, month, dayOfYear + 1)
        }

        /** Days elapsed in the Hijri year, used for the Ramadan/Roziya progress ring. */
        fun dayOfYear(hijri: HijriDate): Int {
            var d = 0
            for (m in 1 until hijri.month) d += monthLength(hijri.year, m)
            return d + hijri.day
        }

        fun totalDaysInYear(year: Int): Int =
            (1..12).sumOf { monthLength(year, it) }

        fun gregorianWeekday(date: LocalDate): Int =
            date.get(WeekFields.ISO.dayOfWeek())
    }
}

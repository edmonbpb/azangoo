package com.azangoo.adhan.data

import com.azangoo.adhan.core.HijriCalendar
import com.azangoo.adhan.core.HijriDate
import com.azangoo.adhan.core.JalaliDate
import java.time.LocalDate

/**
 * One row of `assets/events.csv`: an occasion in either calendar. [holiday] is the official
 * day-off flag that the calendar grid renders in red.
 */
data class Occasion(
    val kind: String, // "jalali" | "hijri"
    val month: Int,
    val day: Int,
    val key: String, // R.string key name, e.g. "event_ashura"
    val holiday: Boolean // official day off
)

/**
 * Query helpers over a parsed occasion table. `occasions` is the bundled table plus whatever the
 * user has added on-device, merged once at load time.
 *
 * Hijri rows are resolved through the measured [HijriCalendar]: a Hijri occasion is "on" a Gregorian
 * date when the calendar assigns that exact Hijri month/day to it. This is why the occasion card and
 * the grid stay in step with the prayer header instead of each one doing its own arithmetic.
 */
object CalendarEvents {

    private const val KIND_JALALI = "jalali"
    private const val KIND_HIJRI = "hijri"
    private const val MAX_LOOKAHEAD_DAYS = 400L

    /** Skips the header, malformed rows and unknown kinds; never throws. */
    fun parse(csv: String): List<Occasion> {
        val result = ArrayList<Occasion>()
        csv.lineSequence().drop(1).forEach { line ->
            if (line.isBlank()) return@forEach
            val parts = line.split(',')
            if (parts.size != 5) return@forEach
            val kind = parts[0].trim()
            if (kind != KIND_JALALI && kind != KIND_HIJRI) return@forEach
            val month = parts[1].trim().toIntOrNull() ?: return@forEach
            val day = parts[2].trim().toIntOrNull() ?: return@forEach
            val key = parts[3].trim()
            val holiday = when (parts[4].trim()) {
                "true" -> true
                "false" -> false
                else -> return@forEach
            }
            if (month !in 1..12 || day < 1) return@forEach
            result.add(Occasion(kind, month, day, key, holiday))
        }
        return result
    }

    /** Occasions falling on that exact Gregorian date. */
    fun on(
        date: LocalDate,
        calendar: HijriCalendar,
        occasions: List<Occasion>
    ): List<Occasion> {
        val jalali = JalaliDate.of(date)
        val hijri = calendar.hijriOf(date)
        return occasions.filter { occasion ->
            when (occasion.kind) {
                KIND_JALALI ->
                    occasion.month == jalali.month &&
                        occasion.day == jalali.day &&
                        occasion.day <= JalaliDate.lengthOfMonth(jalali.year, occasion.month)
                KIND_HIJRI ->
                    hijri != null &&
                        occasion.month == hijri.month &&
                        occasion.day == hijri.day
                else -> false
            }
        }
    }

    /**
     * Day-of-month numbers 1..31 inside the given Jalali month that are official holidays:
     * Jalali rows by their own day, Hijri rows by converting through the measured table and
     * keeping the ones that land inside this month.
     */
    fun holidaysIn(
        jalali: JalaliDate,
        calendar: HijriCalendar?,
        occasions: List<Occasion>
    ): Set<Int> = daysIn(jalali, calendar, occasions, holidaysOnly = true)

    /** Day-of-month numbers 1..31 inside the given Jalali month that have any occasion. */
    fun daysWithEventsIn(
        jalali: JalaliDate,
        calendar: HijriCalendar?,
        occasions: List<Occasion>
    ): Set<Int> = daysIn(jalali, calendar, occasions, holidaysOnly = false)

    private fun daysIn(
        jalali: JalaliDate,
        calendar: HijriCalendar?,
        occasions: List<Occasion>,
        holidaysOnly: Boolean
    ): Set<Int> {
        val days = HashSet<Int>()
        val monthLength = JalaliDate.lengthOfMonth(jalali.year, jalali.month)
        occasions.forEach { occasion ->
            if (holidaysOnly && !occasion.holiday) return@forEach
            when (occasion.kind) {
                KIND_JALALI -> {
                    if (occasion.month == jalali.month && occasion.day <= monthLength) {
                        days.add(occasion.day)
                    }
                }
                KIND_HIJRI -> {
                    val cal = calendar ?: return@forEach
                    for (year in cal.firstYear..cal.lastYear) {
                        val gregorian = cal.gregorianOf(HijriDate(year, occasion.month, occasion.day)) ?: continue
                        val converted = JalaliDate.of(gregorian)
                        if (converted.year == jalali.year && converted.month == jalali.month) {
                            days.add(converted.day)
                        }
                    }
                }
            }
        }
        return days
    }

    /** The nearest occasion strictly after today, within 400 days, with its distance in days. */
    fun next(
        today: LocalDate,
        calendar: HijriCalendar,
        occasions: List<Occasion>
    ): Pair<Occasion, Int>? {
        var best: Pair<Occasion, Int>? = null
        val jalaliYear = JalaliDate.of(today).year
        occasions.forEach { occasion ->
            val candidates: List<LocalDate> = when (occasion.kind) {
                KIND_JALALI -> {
                    listOf(jalaliYear, jalaliYear + 1).mapNotNull { year ->
                        if (occasion.day > JalaliDate.lengthOfMonth(year, occasion.month)) {
                            null
                        } else {
                            JalaliDate.toLocalDate(JalaliDate(year, occasion.month, occasion.day))
                        }
                    }
                }
                KIND_HIJRI -> {
                    (calendar.firstYear..calendar.lastYear).mapNotNull { year ->
                        calendar.gregorianOf(HijriDate(year, occasion.month, occasion.day))
                    }
                }
                else -> emptyList()
            }
            candidates.forEach { candidate ->
                val days = java.time.temporal.ChronoUnit.DAYS.between(today, candidate)
                if (days in 1..MAX_LOOKAHEAD_DAYS) {
                    if (best == null || days < best!!.second) best = occasion to days.toInt()
                }
            }
        }
        return best
    }

    /**
     * The Hijri day-of-month when today lies in the first ten days of the given Hijri month
     * (the Muharram decade on the header card), otherwise null.
     */
    fun decadeDay(
        date: LocalDate,
        calendar: HijriCalendar,
        month: Int
    ): Int? {
        val hijri = calendar.hijriOf(date) ?: return null
        return if (hijri.month == month && hijri.day in 1..10) hijri.day else null
    }
}

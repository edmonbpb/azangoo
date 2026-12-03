package com.azangoo.adhan.core

import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * Uses measured month starts because the arithmetic Hijri calendar is one day behind the official
 * calendar at the verified 2026-11-17 anchor; replacing this table with arithmetic reintroduces that offset.
 *
 * The rows in `hijri_calibration.csv` come from the published Umm al-Qura month table
 * (ummalquracalendar.org, scraped from the official KACST service, CC BY 4.0) and cover 1447-01 to
 * 1457-01, each row carrying the day 1 and the length of that month. The length of a month is
 * normally measured from the next row's start; the fourth column only decides the final row, which
 * has no following start, so the table can end on any month instead of losing its last one.
 */
class HijriCalendar private constructor(
    private val starts: Map<Long, LocalDate>,
    private val lengths: Map<Long, Int>
) {

    val firstYear: Int = starts.keys.minOrNull()?.let { (it / MONTHS_PER_YEAR).toInt() } ?: 1
    val lastYear: Int = starts.keys.maxOrNull()?.let { (it / MONTHS_PER_YEAR).toInt() } ?: 0

    fun gregorianOf(hijri: HijriDate): LocalDate? {
        if (hijri.month !in 1..12 || hijri.day < 1) return null
        val key = keyOf(hijri.year, hijri.month)
        val length = lengths[key] ?: return null
        if (hijri.day > length) return null
        return starts[key]?.plusDays((hijri.day - 1).toLong())
    }

    fun hijriOf(gregorian: LocalDate): HijriDate? {
        val index = monthEntries.binarySearchBy(gregorian) { it.value }
        val insertionPoint = if (index >= 0) index else -index - 2
        if (insertionPoint < 0) return null
        val (key, start) = monthEntries[insertionPoint]
        val length = lengths[key] ?: return null
        val day = (gregorian.toEpochDay() - start.toEpochDay()).toInt() + 1
        if (day !in 1..length) return null
        return HijriDate((key / MONTHS_PER_YEAR).toInt(), (key % MONTHS_PER_YEAR).toInt() + 1, day)
    }

    fun lengthOf(year: Int, month: Int): Int? =
        if (month in 1..12) lengths[keyOf(year, month)] else null

    private val monthEntries: List<Map.Entry<Long, LocalDate>> = starts.entries.sortedBy { it.value }

    companion object {
        private const val MONTHS_PER_YEAR = 12L

        private fun keyOf(year: Int, month: Int): Long = year.toLong() * MONTHS_PER_YEAR + month - 1

        fun fromCsv(text: String): HijriCalendar {
            val parsed = HashMap<Long, LocalDate>()
            val declared = HashMap<Long, Int>()
            text.lineSequence().drop(1).forEach { line ->
                val parts = line.split(',')
                if (parts.size < 3) return@forEach
                val year = parts[0].trim().toIntOrNull() ?: return@forEach
                val month = parts[1].trim().toIntOrNull() ?: return@forEach
                if (month !in 1..12) return@forEach
                val start = try {
                    LocalDate.parse(parts[2].trim())
                } catch (_: DateTimeParseException) {
                    return@forEach
                } catch (_: RuntimeException) {
                    return@forEach
                }
                val key = keyOf(year, month)
                parsed[key] = start
                val days = parts.getOrNull(3)?.trim()?.toIntOrNull()
                if (days != null && days in 29..30) declared[key] = days
            }

            val ordered = parsed.entries.sortedBy { it.key }
            val lengths = HashMap<Long, Int>()
            ordered.zipWithNext().forEach { (current, next) ->
                if (next.key == current.key + 1) {
                    val days = next.value.toEpochDay() - current.value.toEpochDay()
                    if (days == 29L || days == 30L) lengths[current.key] = days.toInt()
                }
            }
            // Two consecutive starts are the authority on a month's length; the declared column only
            // fills the final row, which has no next start to measure against.
            declared.forEach { (key, days) ->
                if (lengths[key] == null) lengths[key] = days
            }
            return HijriCalendar(parsed, lengths)
        }
    }
}

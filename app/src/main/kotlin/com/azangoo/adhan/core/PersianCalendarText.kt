package com.azangoo.adhan.core

import java.time.DayOfWeek
import java.util.Locale

/** Assembles the Jalali header line from caller-resolved text. */
object PersianCalendarText {

    /** The Jalali date rendered as (day, month, year), without reformatting the supplied digits. */
    fun line(
        date: JalaliDate,
        monthNames: List<String>,
        pattern: String,
        dayText: String,
        yearText: String
    ): String = String.format(
        Locale.ROOT,
        pattern,
        dayText,
        monthName(monthNames, date.month),
        yearText
    )

    /** Index 0..6, Saturday first. */
    fun weekdayIndex(dayOfWeek: DayOfWeek): Int = (dayOfWeek.value + 1) % 7

    /**
     * Saturday-first column (0..6) of day 1 of the Jalali month [year]/[month].
     *
     * This lives here rather than in the month-grid View so the geometry the calendar decides can
     * be pinned by a plain JVM test, with no Android View or device in the loop.
     */
    fun firstColumn(year: Int, month: Int): Int =
        weekdayIndex(JalaliDate.toLocalDate(JalaliDate(year, month, 1)).dayOfWeek)

    /**
     * Rows the month grid needs - header row included - for a month that starts in column
     * [firstColumn] and has [monthLength] days.
     *
     * Lives here for the same reason as [firstColumn]: the formula is pure arithmetic over the
     * calendar, so a JVM test can pin it. A non-positive [monthLength] answers 1, so a bad call
     * cannot collapse the grid to zero height.
     */
    fun rowsNeeded(firstColumn: Int, monthLength: Int): Int =
        if (monthLength <= 0) 1 else 1 + ((firstColumn + monthLength + 6) / 7)

    /** Month [month] (1-based), or an empty string when it is out of range. */
    fun monthName(monthNames: List<String>, month: Int): String =
        if (month in 1..monthNames.size) monthNames[month - 1] else ""
}

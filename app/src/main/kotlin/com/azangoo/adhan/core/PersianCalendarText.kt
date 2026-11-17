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

    /** Month [month] (1-based), or an empty string when it is out of range. */
    fun monthName(monthNames: List<String>, month: Int): String =
        if (month in 1..monthNames.size) monthNames[month - 1] else ""
}

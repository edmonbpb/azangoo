package com.azangoo.adhan.core

import java.util.Locale

/**
 * Assembles the Hijri date line out of parts the caller supplies.
 *
 * Three things about that line are locale decisions - the month names, the digits and the word order
 * - and all three used to be decided in Kotlin: two hardcoded month arrays next to the arithmetic,
 * and a `HijriDate.format(arabic: Boolean)` that hardcoded English word order and interpolated raw
 * `Int`s, so it always emitted ASCII digits, while the caller passed `Locale.getDefault().language
 * == "ar"`. That made the line follow the *system* locale and left Persian users on Latin month
 * names with ASCII digits.
 *
 * So every one of those decisions moves out to the caller and lands here as a parameter. Nothing in
 * this file touches `Context`, `R` or any Android type, which is what lets `HijriDateTest` pin the
 * rendering with no resource loader and no Robolectric. The Android side resolves the month list
 * from `R.string.hijri_month_*`, the digits through `TimeFormat.number(...)`, and the pattern from
 * `getString(R.string.hijri_with_year)`.
 */
object HijriText {

    /**
     * [date] rendered through [pattern], a positional format string over `(day, month, year)`.
     *
     * [yearText] is passed for both patterns and simply ignored by a two-argument one, so a locale
     * that puts the year first, or drops it, is a resource edit rather than a code change - which is
     * the whole point of carrying the order as text.
     *
     * `Locale.ROOT` because all three arguments are already final text: this must never re-format a
     * number, or a Persian digit would be replaced by an ASCII one on the way out.
     */
    fun format(
        date: HijriDate,
        monthNames: List<String>,
        pattern: String,
        dayText: String,
        yearText: String
    ): String =
        String.format(Locale.ROOT, pattern, dayText, monthName(monthNames, date.month), yearText)

    /**
     * Month [month] (1-based) out of [monthNames], or "" when the list is short.
     *
     * Out of range rather than throwing, because [HijriDate.of] can return the 0/0/0 "before the
     * epoch" sentinel for a date far enough in the past, and a blank header beats a crash.
     */
    fun monthName(monthNames: List<String>, month: Int): String =
        if (month in 1..monthNames.size) monthNames[month - 1] else ""
}
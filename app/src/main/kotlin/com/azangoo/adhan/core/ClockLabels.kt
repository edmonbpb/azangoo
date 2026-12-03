package com.azangoo.adhan.core

import java.util.Locale

/**
 * The exact names the phone's own Settings app uses for the clock screen and its switches.
 *
 * Keyed by the *phone's* language, not the app's chosen language: the user is about to leave this app
 * and look at the Settings app, which is drawn in the system language. An English app on a Persian phone
 * must therefore say «تاریخ و ساعت», because that is the row the user will see; saying "Date & time" there
 * would send them looking for a string that is not on their screen.
 *
 * Only the two languages this app ships are known (`values`, `values-fa`). Anything else, including a
 * blank tag, falls back to the English label, which is also what an unlocalised ROM draws.
 */
object ClockLabels {

    fun dateAndTime(language: String): String =
        if (isPersian(language)) "تاریخ و ساعت" else "Date & time"

    fun automaticDateAndTime(language: String): String =
        if (isPersian(language)) "تاریخ و ساعت خودکار" else "Automatic date and time"

    fun automaticTimeZone(language: String): String =
        if (isPersian(language)) "منطقه زمانی خودکار" else "Automatic time zone"

    fun timeZone(language: String): String =
        if (isPersian(language)) "منطقه زمانی" else "Time zone"

    /** The phone's own menu language, which is what the next screen will be drawn in. */
    fun forSystem(): Labels = of(Locale.getDefault().language)

    fun of(language: String): Labels = Labels(
        dateAndTime = dateAndTime(language),
        automaticDateAndTime = automaticDateAndTime(language),
        automaticTimeZone = automaticTimeZone(language),
        timeZone = timeZone(language)
    )

    private fun isPersian(language: String): Boolean =
        language.lowercase(Locale.ROOT) == "fa"

    data class Labels(
        val dateAndTime: String,
        val automaticDateAndTime: String,
        val automaticTimeZone: String,
        val timeZone: String
    )
}

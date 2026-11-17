package com.azangoo.adhan.util

import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The few string shapes the UI keeps repeating.
 *
 * Kept free of `Context` - and free of any global read - so the unit tests can assert on
 * formatting without Robolectric, which would cost a large dependency on a Go-targeted build.
 *
 * Every rendering entry point takes the [Locale] to render in and is responsible for putting the
 * digits in that locale's numbering system. Callers pass their own locale; nothing here reaches
 * for `App`.
 */
object TimeFormat {

    /**
     * U+06F0 EXTENDED ARABIC-INDIC DIGIT ZERO - the base of the only digit block this app emits.
     *
     * Measured, not chosen: `Intl.NumberFormat("fa").format(1234567890)` and CLDR on the JDK both
     * give the extended block, and `fa` is mapped to the `arabext` numbering system. The plain
     * U+0660 block is what CLDR gives `ar`, not `fa`. Emitting U+0660 here would make this app
     * disagree with the platform on every number it renders.
     */
    private const val ARABIC_INDIC_ZERO: Char = '\u06F0'

    /**
     * Languages whose digits are Arabic-Indic but whose [Locale] carries no script subtag.
     *
     * `Locale.forLanguageTag("fa")` leaves `script` blank - only an explicit "fa-Arab" fills it -
     * so for the common case the language subtag is the only signal left to go on.
     */
    private val ARABIC_SCRIPT_LANGUAGES = setOf("ar", "fa", "ars")

    /**
     * True when [locale] writes in an Arabic script, i.e. when its numbers should not be ASCII.
     *
     * Decided from the locale's script rather than from a hardcoded language list, so an
     * Arabic-script language the app does not know about still works; the language list is only a
     * fallback for the script subtag being absent.
     *
     * Note that U+0660 and U+06F0 are *both* script ARABIC, so this predicate says nothing about
     * which of the two digit blocks is used. Only [toArabicIndicDigits] decides that.
     */
    fun usesArabicIndicDigits(locale: Locale): Boolean {
        val script = locale.script
        if (script.isNotEmpty()) {
            return runCatching { Character.UnicodeScript.forName(script.uppercase(Locale.ROOT)) }
                .getOrNull() == Character.UnicodeScript.ARABIC
        }
        return locale.language.lowercase(Locale.ROOT) in ARABIC_SCRIPT_LANGUAGES
    }

    /** Maps one ASCII digit onto U+06F0; every other character, already-mapped digits included, is returned unchanged. */
    fun toArabicIndicDigit(latin: Char): Char =
        if (latin in '0'..'9') ARABIC_INDIC_ZERO + (latin - '0') else latin

    /** [toArabicIndicDigits] driven by [locale] instead of an explicit flag. */
    fun toArabicIndicDigits(text: String, locale: Locale): String =
        toArabicIndicDigits(text, usesArabicIndicDigits(locale))

    /**
     * Rewrites ASCII digits as U+06F0, leaving separators, AM/PM markers and every other character
     * untouched. The plain U+0660 block is never produced, because CLDR does not use it for any
     * language this app ships.
     */
    fun toArabicIndicDigits(text: String, arabicIndic: Boolean): String {
        if (!arabicIndic) return text
        return buildString(text.length) {
            for (ch in text) append(toArabicIndicDigit(ch))
        }
    }

    /** A bare [value] in [locale]'s digits - the hook the Hijri header needs. */
    fun number(value: Int, locale: Locale): String =
        toArabicIndicDigits(value.toString(), locale)

    /** "01:07:45", zero-padded, in [locale]'s digits. Never shows a negative. */
    fun countdown(duration: Duration, locale: Locale): String {
        val total = if (duration.isNegative || duration.isZero) 0L else duration.seconds
        val hours = total / 3600
        val minutes = (total % 3600) / 60
        val seconds = total % 60
        // Locale.ROOT so %d is guaranteed ASCII here and toArabicIndicDigits does the one rewrite.
        return toArabicIndicDigits(
            String.format(Locale.ROOT, "%02d:%02d:%02d", hours, minutes, seconds),
            locale
        )
    }

    /** [countdown] in Latin digits, for callers that have no localised context to hand. */
    fun countdown(duration: Duration): String = countdown(duration, Locale.ROOT)

    /** Minutes of the day -> "HH:mm", or "h:mm a" when the user asked for a 12-hour clock, in [locale]'s digits. */
    fun civil(localTime: LocalTime, hour12: Boolean, locale: Locale): String {
        val formatter = if (hour12) {
            DateTimeFormatter.ofPattern("h:mm a", locale)
        } else {
            DateTimeFormatter.ofPattern("HH:mm", locale)
        }
        // Mapped after format() so the result is right whichever digits the formatter emitted.
        return toArabicIndicDigits(localTime.format(formatter), locale)
    }

    fun civil(dateTime: LocalDateTime, hour12: Boolean, locale: Locale): String =
        civil(dateTime.toLocalTime(), hour12, locale)
}

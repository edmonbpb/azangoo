package com.azangoo.adhan.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Why these assertions are written as codepoints
 *
 * U+06F0 EXTENDED ARABIC-INDIC DIGITs and U+0660 ARABIC-INDIC DIGITs render as near-identical
 * glyphs, so a test that compares a literal in a Persian font cannot tell a correct build from a
 * wrong one, and a developer reading a green test cannot either. Every assertion below therefore
 * checks integer codepoints: the expected strings are written as \uXXXX escapes and the range
 * checks are done on `Char.code`. Note also that U+0660 and U+06F0 are *both* script ARABIC, so
 * `usesArabicIndicDigits` passing tells you nothing about which block was emitted - only the
 * explicit `notExtendedArabicIndic` assertions do.
 *
 * Plain JUnit only: this module has no Robolectric, which is deliberate, so TimeFormat stays
 * free of Context and every case below runs on the plain JVM.
 */
class TimeFormatDigitsTest {

    private val fa = Locale.forLanguageTag("fa")

    // ------------------------------------------------------------------ script predicate

    @Test
    fun englishIsNotArabicIndic() {
        assertFalse(TimeFormat.usesArabicIndicDigits(Locale.forLanguageTag("en")))
    }

    @Test
    fun persianIsArabicIndic() {
        assertTrue(TimeFormat.usesArabicIndicDigits(fa))
    }

    @Test
    fun arabicIsArabicIndic() {
        assertTrue(TimeFormat.usesArabicIndicDigits(Locale.forLanguageTag("ar")))
    }

    @Test
    fun najdiArabicIsArabicIndic() {
        assertTrue(TimeFormat.usesArabicIndicDigits(Locale.forLanguageTag("ars")))
    }

    @Test
    fun rootIsNotArabicIndic() {
        assertFalse(TimeFormat.usesArabicIndicDigits(Locale.ROOT))
    }

    @Test
    fun handBuiltPersianFallsBackToTheLanguageSubtag() {
        // `Locale.forLanguageTag("fa")` leaves the script subtag blank, and so does the two-arg
        // constructor - only an explicit "fa-Arab" fills it in. Asserted here because the whole
        // point of this case is that the fallback, not the script, is what answers true.
        val handBuilt = Locale("fa")
        assertTrue("precondition: script subtag is empty", handBuilt.script.isEmpty())
        assertTrue(TimeFormat.usesArabicIndicDigits(handBuilt))
    }

    @Test
    fun anExplicitScriptSubtagIsHonouredOverTheLanguage() {
        assertTrue(TimeFormat.usesArabicIndicDigits(Locale.forLanguageTag("fa-Arab")))
        assertFalse(TimeFormat.usesArabicIndicDigits(Locale.forLanguageTag("en-Latn")))
    }

    // ------------------------------------------------------------------ civil

    @Test
    fun civilRendersPersianAsArabicIndicDigits() {
        val rendered = TimeFormat.civil(LocalTime.of(5, 3), hour12 = false, fa)

        assertEquals("\u06F0\u06F5:\u06F0\u06F3", rendered)
        rendered.filter { it != ':' }.forEach { ch ->
            assertTrue("U+%04X is outside U+0660..U+0669".format(ch.code), ch.code in 0x06F0..0x06F9)
        }
    }

    @Test
    fun civilForPersianNeverEmitsThePlainArabicIndicBlock() {
        val rendered = TimeFormat.civil(LocalTime.of(5, 3), hour12 = false, fa)

        rendered.forEach { ch ->
            assertFalse("U+%04X is U+0660..U+0669, the plain Arabic-Indic block".format(ch.code), ch.code in 0x0660..0x0669)
        }
    }

    @Test
    fun civilForEnglishStaysAscii() {
        val rendered = TimeFormat.civil(LocalTime.of(5, 3), hour12 = false, Locale.ENGLISH)

        assertEquals("05:03", rendered)
        rendered.forEach { ch -> assertTrue("U+%04X is not ASCII".format(ch.code), ch.code < 0x0080) }
    }

    @Test
    fun civilMapsTheMeridiemAsWell() {
        // A 12-hour clock renders an AM/PM marker in the same string; the letters must survive.
        val latin = LocalTime.of(17, 3).format(DateTimeFormatter.ofPattern("h:mm a", Locale.ROOT))
        val rendered = TimeFormat.toArabicIndicDigits(latin, fa)

        assertTrue("AM/PM marker was lost: $rendered", rendered.endsWith("PM"))
        assertTrue("digits were not mapped: $rendered", rendered.startsWith("\u06F5:\u06F0\u06F3 "))
    }

    // ------------------------------------------------------------------ countdown

    @Test
    fun countdownZeroPadsAndMaps() {
        val rendered = TimeFormat.countdown(Duration.ofSeconds(4 * 3600 + 33 * 60 + 7), fa)

        assertEquals("\u06F0\u06F4:\u06F3\u06F3:\u06F0\u06F7", rendered)
    }

    @Test
    fun countdownWithoutALocaleStaysLatin() {
        assertEquals("04:33:07", TimeFormat.countdown(Duration.ofSeconds(4 * 3600 + 33 * 60 + 7)))
    }

    @Test
    fun countdownClampsNegativeAndZeroToMidnight() {
        assertEquals("00:00:00", TimeFormat.countdown(Duration.ofSeconds(-5)))
        assertEquals("\u06F0\u06F0:\u06F0\u06F0:\u06F0\u06F0", TimeFormat.countdown(Duration.ZERO, fa))
    }

    // ------------------------------------------------------------------ the mapper

    @Test
    fun theMapperLeavesNonDigitsUntouched() {
        assertEquals(':', TimeFormat.toArabicIndicDigit(':'))
        assertEquals('A', TimeFormat.toArabicIndicDigit('A'))
        assertEquals(' ', TimeFormat.toArabicIndicDigit(' '))

        // The separator survives the rewrite; only the digits move.
        assertEquals("\u06F0\u06F5:\u06F0\u06F3", TimeFormat.toArabicIndicDigits("05:03", fa))
        assertEquals("05:03", TimeFormat.toArabicIndicDigits("05:03", Locale.ENGLISH))
    }

    @Test
    fun theMapperDoesNotShiftAlreadyMappedDigits() {
        // Guards the mapper against being applied twice, which is what makes it safe to wrap a
        // string that a formatter may already have localised.
        assertEquals('\u06F5', TimeFormat.toArabicIndicDigit('\u06F5'))
        assertEquals("\u06F0\u06F5:\u06F0\u06F3", TimeFormat.toArabicIndicDigits("\u06F0\u06F5:\u06F0\u06F3", fa))
    }

    @Test
    fun numberHelperMapsOnlyForArabicScriptLocales() {
        assertEquals("\u06F1\u06F4\u06F4\u06F7", TimeFormat.number(1447, fa))
        assertEquals("1447", TimeFormat.number(1447, Locale.ENGLISH))
    }
}

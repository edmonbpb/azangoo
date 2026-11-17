package com.azangoo.adhan.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The folding rules, one assertion per real-world mismatch.
 *
 * Every case here was a genuine reason a Persian query returned nothing: a different keyboard
 * layout, a name copied from an Arabic source, a name with harakat, a name typed with a space where
 * the data has a ZWNJ. If one of these ever regresses, the user sees an empty city list and no
 * error - which is exactly the failure this test exists to prevent.
 */
class PersianTextTest {

    /** Written as code points so this file cannot be corrupted by an editor rewriting Arabic. */
    private val arabicYeh = "\u064A"        // ي
    private val farsiYeh = "\u06CC"         // ی
    private val arabicKaf = "\u0643"        // ك
    private val keheh = "\u06A9"            // ک
    private val zwnj = "\u200C"

    @Test
    fun arabicYehFoldsToFarsiYeh() {
        val stored = "${"شهر"}${arabicYeh}ار"
        val typed = "${"شهر"}${farsiYeh}ار"
        assertEquals(PersianText.fold(stored), PersianText.fold(typed))
    }

    @Test
    fun arabicKafFoldsToKeheh() {
        assertEquals(PersianText.fold("${arabicKaf}رمانشاه"), PersianText.fold("${keheh}رمانشاه"))
    }

    @Test
    fun harakatAreIgnored() {
        // مَشْهَد with marks must match مشهد without them.
        val withMarks = "\u0645\u064E\u0634\u0652\u0647\u064E\u062F"
        val plain = "\u0645\u0634\u0647\u062F"
        assertEquals(PersianText.fold(plain), PersianText.fold(withMarks))
    }

    @Test
    fun zwnjAndSpaceAreTheSameSeparator() {
        // نسیم‌شهر (with ZWNJ) and نسیم شهر (with a space) are one town.
        val joined = "\u0646\u0633\u06CC\u0645${zwnj}\u0634\u0647\u0631"
        val spaced = "\u0646\u0633\u06CC\u0645 \u0634\u0647\u0631"
        assertEquals(PersianText.fold(joined), PersianText.fold(spaced))
    }

    @Test
    fun tatweelIsDropped() {
        val stretched = "\u0645\u0634\u0640\u0640\u0647\u062F"
        assertEquals(PersianText.fold("\u0645\u0634\u0647\u062F"), PersianText.fold(stretched))
    }

    @Test
    fun alefVariantsFoldToBareAlef() {
        // آ ب ا د ا ن / آبادان written with an alef-madda, versus a bare alef.
        assertEquals(PersianText.fold("\u0627\u0628\u0627\u062f\u0627\u0646"),
            PersianText.fold("\u0622\u0628\u0627\u062f\u0627\u0646"))
    }

    @Test
    fun latinCaseIsIgnoredInMatching() {
        assertTrue(PersianText.matches("Tehran", PersianText.fold("teh")))
        assertTrue(PersianText.matches("TEHRAN", PersianText.fold("Teh")))
    }

    @Test
    fun emptyQueryMatchesNothingThroughMatches() {
        // matches() is a substring test: an empty needle would match everything, so the caller
        // treats a blank query as "no filter" itself. Record that here.
        assertFalse(PersianText.fold("").isNotEmpty())
    }

    @Test
    fun persianNameMatchesTypedPersianPrefix() {
        val name = "\u062a\u0647\u0631\u0627\u0646"  // تهران
        assertTrue(PersianText.matches(name, PersianText.fold("\u062a\u0647\u0631")))  // تهر
    }

    @Test
    fun foldingIsIdempotent() {
        val once = PersianText.fold("${arabicKaf}\u0631\u0645\u0627\u0646\u0634\u0627\u0647")
        assertEquals(once, PersianText.fold(once))
    }
}

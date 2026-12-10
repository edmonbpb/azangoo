package com.azangoo.adhan.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Settings search is typed on real keyboards: Persian and Arabic letter shapes, two digit sets, and
 * copied text carrying harakat or a zero-width non-joiner. These guards pin the fold that makes those
 * spellings equal, so a user who types one form finds a row written in the other.
 */
class SettingsSearchTest {

    @Test
    fun arabicAndPersianKafMatchEachOther() {
        assertEquals(
            "Arabic kaf and Persian kaf do not fold to the same letter",
            SettingsSearch.normalize("كتاب"),
            SettingsSearch.normalize("کتاب")
        )
        assertTrue(
            "query typed with Arabic kaf does not find a haystack written with Persian kaf",
            SettingsSearch.matches("كتاب", "کتاب")
        )
        assertTrue(
            "query typed with Persian kaf does not find a haystack written with Arabic kaf",
            SettingsSearch.matches("کتاب", "كتاب")
        )
    }

    @Test
    fun arabicAndPersianYehMatchEachOther() {
        assertEquals(
            "Arabic yeh and Persian yeh do not fold to the same letter",
            SettingsSearch.normalize("ي"),
            SettingsSearch.normalize("ی")
        )
        assertTrue(
            "query with Arabic yeh does not find a haystack written with Persian yeh",
            SettingsSearch.matches("ياد", "یاد")
        )
    }

    @Test
    fun hamzaAlefAndBareAlefMatchEachOther() {
        assertTrue(
            "«أذان» does not find «اذان»",
            SettingsSearch.matches("أذان", "اذان")
        )
        assertTrue(
            "«آذان» does not find «اذان» written with a bare alef",
            SettingsSearch.matches("آذان", "اذان")
        )
    }

    @Test
    fun tehMarbutaAndHehMatchEachOther() {
        assertEquals(
            "teh-marbuta does not fold to heh",
            SettingsSearch.normalize("ة"),
            SettingsSearch.normalize("ه")
        )
        assertTrue(
            "a query ending in teh-marbuta does not find the same word written with heh",
            SettingsSearch.matches("رحمتة", "رحمته")
        )
    }

    @Test
    fun persianDigitsNormaliseToAscii() {
        assertEquals(
            "Persian digits do not normalise to ASCII digits",
            "24",
            SettingsSearch.normalize("۲۴")
        )
        assertTrue(
            "query «۲۴» does not find a haystack that prints 24",
            SettingsSearch.matches("۲۴", "ساعت 24 ساعته")
        )
        assertTrue(
            "query «24» does not find a haystack that prints ۲۴",
            SettingsSearch.matches("24", "۲۴ ساعت")
        )
    }

    @Test
    fun arabicIndicDigitsNormaliseToAscii() {
        assertEquals(
            "Arabic-Indic digits do not normalise to ASCII digits",
            "24",
            SettingsSearch.normalize("٢٤")
        )
    }

    @Test
    fun zeroWidthNonJoinerIsIgnored() {
        // U+200C is the non-joiner «نوار باریک» carries; it has no width and cannot be typed.
        val joined = "نوار\u200Cباریک"
        assertTrue(
            "the joined form of «نوار باریک» does not find the spaced form",
            SettingsSearch.matches(joined, "نوار باریک")
        )
        assertTrue(
            "the spaced form of «نوار باریک» does not find the joined form",
            SettingsSearch.matches("نوار باریک", joined)
        )
    }

    @Test
    fun harakatAreIgnored() {
        // Copied text arrives vowelled: alef + fatha, dhal + fatha, alef, noon.
        val vowelled = "\u0627\u064E\u0630\u064E\u0627\u0646"
        assertTrue(
            "a voweled query does not find plain «اذان»",
            SettingsSearch.matches(vowelled, "اذان")
        )
        assertTrue(
            "plain «اذان» does not find a haystack stored with harakat",
            SettingsSearch.matches("اذان", vowelled)
        )
    }

    @Test
    fun tatweelIsIgnored() {
        // U+0640 is the decorative elongation a few keyboards still insert inside a word.
        val stretched = "اذ\u0640ان"
        assertTrue(
            "a query with tatweel does not find the same word without it",
            SettingsSearch.matches(stretched, "اذان")
        )
        assertTrue(
            "a query without tatweel does not find a haystack stored with it",
            SettingsSearch.matches("اذان", stretched)
        )
    }

    @Test
    fun tokenOrderDoesNotMatter() {
        assertTrue(
            "«اذان صبح» does not find «صبح اذان»; tokens are required in typed order",
            SettingsSearch.matches("اذان صبح", "صبح اذان")
        )
    }

    @Test
    fun everyQueryTokenIsRequired() {
        assertFalse(
            "a query whose second token is absent still matched",
            SettingsSearch.matches("اذان مغرب", "اذان صبح")
        )
    }

    @Test
    fun blankQueryMatchesEverything() {
        assertTrue(
            "an empty query hid a row",
            SettingsSearch.matches("", "اذان صبح")
        )
        assertTrue(
            "an empty query hid every row in a list",
            SettingsSearch.matchesAny("", listOf("اذان صبح", "قبله"))
        )
    }

    @Test
    fun whitespaceOnlyQueryMatchesEverything() {
        assertTrue(
            "a whitespace-only query hid a row",
            SettingsSearch.matches("   \t ", "اذان صبح")
        )
        assertTrue(
            "a whitespace-only query hid every row in a list",
            SettingsSearch.matchesAny("   ", listOf("اذان صبح", "قبله"))
        )
    }

    @Test
    fun unrelatedQueryDoesNotMatch() {
        assertFalse(
            "a query with no shared letters matched a haystack",
            SettingsSearch.matches("قبله", "اذان صبح")
        )
        assertFalse(
            "a query with no shared letters matched an unrelated list",
            SettingsSearch.matchesAny("قبله", listOf("اذان صبح", "قرآن"))
        )
    }

    @Test
    fun oneMatchingHaystackIsEnough() {
        assertTrue(
            "matchesAny missed the one haystack that does contain the query",
            SettingsSearch.matchesAny("gps", listOf("اذان صبح", "GPS و موقعیت", "قبله"))
        )
    }

    @Test
    fun latinLettersIgnoreCase() {
        assertTrue(
            "«GPS» does not find «gps»; the query is not lowercased",
            SettingsSearch.matches("GPS", "gps")
        )
        assertTrue(
            "«gps» does not find «GPS» inside a longer haystack",
            SettingsSearch.matches("gps", "استفاده از GPS برای موقعیت")
        )
    }
}

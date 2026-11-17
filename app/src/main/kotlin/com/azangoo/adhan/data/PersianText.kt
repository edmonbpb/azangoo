package com.azangoo.adhan.data

import java.text.Normalizer

/**
 * Turns what a Persian speaker types into what the Arabic-script text in the gazetteer looks like.
 *
 * Four separate mismatches make a Persian query fail against Persian data, and each one is a real
 * keyboard, not a typo:
 *
 *  - the Arabic yeh `ي` and the Farsi yeh `ی` are different code points for the same letter, and a
 *    keyboard, an old file, or a copied name may produce either (`شهريار` vs `شهریار`);
 *  - the Arabic kaf `ك` and the keheh `ک` are the same story;
 *  - harakat (the vowel marks above and below letters) are written by some sources and typed by
 *    nobody: `مَشْهَد` must match `مشهد`;
 *  - the tatweel `ـ` is decoration inside a word and means nothing for a search.
 *
 * The ZWNJ is removed *together with every space*, because `نسیم‌شهر`, `نسیم شهر` and `نسیمشهر`
 * are the same town to the reader, and a phone keyboard often cannot produce the joiner at all.
 * Dropping whitespace on both sides of a comparison is what makes those three one key; the folded
 * form is only ever compared, never displayed, so removing spaces costs nothing.
 *
 * Deliberately a pure function of a String: no Context, no Locale, so the rules are unit-testable
 * on a plain JVM and cannot drift with the device language.
 */
object PersianText {

    /** One folded form used for every comparison: search query and stored name alike. */
    fun fold(raw: String): String {
        if (raw.isEmpty()) return ""
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
        val out = StringBuilder(decomposed.length)
        for (ch in decomposed) {
            when (ch) {
                '\u064A' -> out.append('\u06CC')   // ARABIC YEH -> FARSI YEH
                '\u0649' -> out.append('\u06CC')   // ALEF MAKSURA -> FARSI YEH
                '\u0643' -> out.append('\u06A9')   // ARABIC KAF -> KEHEH
                '\u0629' -> out.append('\u0647')   // TEH MARBUTA -> HEH
                '\u0623', '\u0625', '\u0622' -> out.append('\u0627')  // alef variants -> bare alef
                '\u0624' -> out.append('\u0648')   // WAW WITH HAMZA -> WAW
                '\u06C0' -> out.append('\u0647')   // HEH WITH YEH ABOVE -> HEH
                '\u0640' -> Unit                    // tatweel
                '\u200C', '\u200D', '\u200E', '\u200F' -> Unit  // joiners and marks
                in '\u064B'..'\u065F' -> Unit       // harakat
                in '\u0610'..'\u061A' -> Unit       // more marks
                '\u0670' -> Unit                    // superscript alef
                // All whitespace, including the non-breaking space a Persian keyboard emits. See
                // the note above on why spaces go with the ZWNJ.
                '\u0020', '\u0009', '\u000A', '\u00A0' -> Unit
                else -> out.append(ch)
            }
        }
        return out.toString()
    }

    fun matches(candidate: String, foldedQuery: String): Boolean =
        fold(candidate).contains(foldedQuery, ignoreCase = true)
}

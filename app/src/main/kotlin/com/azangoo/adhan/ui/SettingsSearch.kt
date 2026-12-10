package com.azangoo.adhan.ui

import java.util.Locale

/**
 * Text matching for the settings search field.
 *
 * Settings are typed on phones, in both languages, with several keyboards in reach, so a plain
 * `contains` fails on text the user clearly meant: a Persian keyboard writes the Persian kaf and yeh
 * while copied text keeps the Arabic ones; Arabic keyboards emit Arabic-Indic digits while the app
 * prints ASCII ones; «نوار باریک» carries a zero-width non-joiner that no one can type; and copied
 * adhan names arrive with harakat. Every step below exists to erase one of those differences, so a
 * query matches on letters and digits the user can see, nothing else.
 *
 * Pure JVM on purpose: the search has to be testable without an emulator, and it holds no Android state.
 */
object SettingsSearch {

    /**
     * Folds [text] into the one form both sides of a search are compared in.
     *
     * Steps, in order:
     * 1. lowercase with [Locale.ROOT], so "GPS" and "gps" are the same query and a Turkish locale
     *    cannot turn "I" into a dotless letter.
     * 2. Unify the Arabic and Persian spellings of the same letter: yeh, kaf, teh-marbuta, heh with
     *    yeh above, the alef forms, waw with hamza, yeh with hamza. One letter, one code point, so a
     *    Persian keyboard and Arabic copy match each other.
     * 3. Drop what carries no sound and cannot be typed reliably: harakat (fatha..sukun and the
     *    superscript alef), tatweel (a decorative elongation), and the zero-width non-joiner and
     *    joiner. The non-joiner inside a title is invisible, so a typed copy of that title never has
     *    it; [matches] then bridges the missing space it left behind.
     * 4. Map Persian and Arabic-Indic digits onto ASCII digits, because a numeric keyboard and the
     *    app's own labels disagree about which digit shapes they emit.
     * 5. Collapse whitespace runs to one space and trim, so a stray leading or double space cannot
     *    produce an empty token that matches nothing.
     */
    fun normalize(text: String): String {
        if (text.isEmpty()) return ""
        val lowered = text.lowercase(Locale.ROOT)
        val out = StringBuilder(lowered.length)
        for (ch in lowered) {
            val mapped: Char? = when (ch) {
                // Arabic yeh and yeh-with-hamza → Persian yeh (U+06CC).
                '\u064A', '\u0626' -> '\u06CC'
                // Arabic kaf → Persian kaf (U+06A9).
                '\u0643' -> '\u06A9'
                // Teh-marbuta and heh-with-yeh-above → heh, the form the keyboard offers.
                '\u0629', '\u06C0' -> '\u0647'
                // Alef with hamza above/below, alef with madda, alef wasla → bare alef.
                '\u0623', '\u0625', '\u0622', '\u0671' -> '\u0627'
                // Waw with hamza → waw.
                '\u0624' -> '\u0648'
                // Harakat U+064B..U+0652, superscript alef, tatweel, ZWNJ, ZWJ: no sound, or no glyph.
                in '\u064B'..'\u0652', '\u0670', '\u0640', '\u200C', '\u200D' -> null
                // Persian digits ۰..۹ → ASCII 0..9.
                in '\u06F0'..'\u06F9' -> (ch - '\u06F0' + '0'.code).toChar()
                // Arabic-Indic digits ٠..٩ → ASCII 0..9.
                in '\u0660'..'\u0669' -> (ch - '\u0660' + '0'.code).toChar()
                else -> if (ch.isWhitespace()) ' ' else ch
            }
            if (mapped == null) continue
            // A run of whitespace becomes one space; a leading space is dropped outright.
            if (mapped == ' ' && (out.isEmpty() || out.last() == ' ')) continue
            out.append(mapped)
        }
        while (out.isNotEmpty() && out.last() == ' ') out.setLength(out.length - 1)
        return out.toString()
    }

    /**
     * True when every word of [query] appears somewhere in [haystack], in any order.
     *
     * Order is not required because the user is recalling a setting, not quoting it: "اذان صبح" and
     * "صبح اذان" name the same row. A blank or whitespace-only query matches everything, which is how
     * the settings screen shows its normal accordion before anything is typed.
     *
     * The second pass ignores spaces on both sides. Dropping the ZWNJ turns «نوارباریک» into one
     * token while the row title keeps its space, so a strict substring test would miss the exact
     * query this field is typed for. The pass only widens matching, so it cannot hide a row.
     */
    fun matches(query: String, haystack: String): Boolean {
        val tokens = normalize(query).split(' ').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return true
        val hay = normalize(haystack)
        if (tokens.all { hay.contains(it) }) return true
        val squeezedHay = hay.filterNot { it == ' ' }
        return tokens.all { squeezedHay.contains(it) }
    }

    /** True for a blank query, otherwise true when at least one of [haystacks] matches [query]. */
    fun matchesAny(query: String, haystacks: List<String>): Boolean {
        if (normalize(query).isEmpty()) return true
        return haystacks.any { matches(query, it) }
    }
}

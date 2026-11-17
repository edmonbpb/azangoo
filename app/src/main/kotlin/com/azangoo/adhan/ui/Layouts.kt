package com.azangoo.adhan.ui

/**
 * The stored names of the three screen compositions.
 *
 * Layout is orthogonal to skin: the skin decides the palette (which colours everything is painted
 * in) and the layout decides the composition (how the countdown card, the hero band and the prayer
 * rows are arranged). A user can pick any skin with any layout, so the two must never be folded
 * into a single list - otherwise choosing a layout would silently reset the palette.
 *
 * The names are checked rather than interpreted: an unrecognised value is simply not any of the
 * three, and the caller falls back to the default rather than guessing. That is why there is no
 * "unknown" case here and no exception.
 */
object Layouts {

    /** The countdown card carries a semicircular gauge and the big countdown sits under it. */
    const val ARC = "arc"

    /** No card fill or shadow; the next-prayer block is plain text over a hairline rule. */
    const val MINIMAL = "minimal"

    /** The hero band gets a star field behind a glass card. */
    const val CELESTIAL = "celestial"

    fun isArc(value: String): Boolean = value == ARC

    fun isMinimal(value: String): Boolean = value == MINIMAL

    fun isCelestial(value: String): Boolean = value == CELESTIAL
}

package com.azangoo.adhan.ui

import com.azangoo.adhan.R

/**
 * The one palette the app still ships: glass.
 *
 * The other three palettes (kashi, celestial, ink) were removed from the app on 2026-11-17, so
 * there is no stored name to resolve any more and these functions take no argument. The styles are
 * declared by name in `res/values/themes.xml` (and `res/values-night/themes.xml` for the ordinary
 * one): `Theme.Azangoo.Skin.Glass` and the parallel `Theme.Azangoo.Adhan.Skin.Glass`. They are
 * referenced here as literal `R.style` constants on purpose - a typo in a style name is a compile
 * error rather than an activity that silently inflates with the wrong palette.
 *
 * The three layout compositions (arc, minimal, celestial) are unrelated to colour: they live in
 * [Layouts] and are unaffected by this file.
 */
object Skins {

    /** The theme for a normal screen. */
    fun theme(): Int = R.style.Theme_Azangoo_Skin_Glass

    /** The theme for the Adhan page, which uses its own palette. */
    fun adhanTheme(): Int = R.style.Theme_Azangoo_Adhan_Skin_Glass
}

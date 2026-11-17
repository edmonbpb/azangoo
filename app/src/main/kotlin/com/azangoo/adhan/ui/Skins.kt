package com.azangoo.adhan.ui

import com.azangoo.adhan.R

/**
 * Maps the stored skin name onto the theme style that carries its colours.
 *
 * The styles are declared by name in `res/values/themes.xml` (and `res/values-night/themes.xml` for
 * the ordinary ones): `Theme.Azangoo.Skin.Glass`, `.Kashi`, `.Celestial`, `.Ink` and the parallel
 * `Theme.Azangoo.Adhan.Skin.*` set. They are referenced here as literal `R.style` constants on
 * purpose - a typo in a style name is a compile error rather than an activity that silently inflates
 * with the wrong palette, which is the whole point of naming them.
 */
object Skins {

    /** The theme for a normal screen. Anything unrecognised falls back to glass. */
    fun themeRes(skin: String): Int = when (skin) {
        "kashi" -> R.style.Theme_Azangoo_Skin_Kashi
        "celestial" -> R.style.Theme_Azangoo_Skin_Celestial
        "ink" -> R.style.Theme_Azangoo_Skin_Ink
        else -> R.style.Theme_Azangoo_Skin_Glass
    }

    /** The theme for the Adhan page, which uses its own palette. */
    fun adhanThemeRes(skin: String): Int = when (skin) {
        "kashi" -> R.style.Theme_Azangoo_Adhan_Skin_Kashi
        "celestial" -> R.style.Theme_Azangoo_Adhan_Skin_Celestial
        "ink" -> R.style.Theme_Azangoo_Adhan_Skin_Ink
        else -> R.style.Theme_Azangoo_Adhan_Skin_Glass
    }
}

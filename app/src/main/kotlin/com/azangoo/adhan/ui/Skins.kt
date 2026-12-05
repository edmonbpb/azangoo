package com.azangoo.adhan.ui

import com.azangoo.adhan.R

/**
 * The app's four palettes. Their styles are declared by name in `res/values/themes.xml` (and
 * `res/values-night/themes.xml` for ordinary screens), with parallel Adhan styles in the light file.
 * They are referenced here as literal `R.style` constants on purpose - a typo in a style name is a
 * compile error rather than an activity that silently inflates with the wrong palette.
 *
 * The three layout compositions (arc, minimal, celestial) are unrelated to colour: they live in
 * [Layouts] and are unaffected by this file.
 */
object Skins {

    /** The theme for a normal screen. */
    fun theme(skin: String): Int = when (skin) {
        "emerald" -> R.style.Theme_Azangoo_Skin_Emerald
        "turquoise" -> R.style.Theme_Azangoo_Skin_Turquoise
        "oled" -> R.style.Theme_Azangoo_Skin_Oled
        "celestial" -> R.style.Theme_Azangoo_Skin_Celestial
        "kashi" -> R.style.Theme_Azangoo_Skin_Kashi
        "ink" -> R.style.Theme_Azangoo_Skin_Ink
        else -> R.style.Theme_Azangoo_Skin_Glass
    }

    /** The theme for the Adhan page, which uses its own palette. */
    fun adhanTheme(skin: String): Int = when (skin) {
        "emerald" -> R.style.Theme_Azangoo_Adhan_Skin_Emerald
        "turquoise" -> R.style.Theme_Azangoo_Adhan_Skin_Turquoise
        "oled" -> R.style.Theme_Azangoo_Adhan_Skin_Oled
        "celestial" -> R.style.Theme_Azangoo_Adhan_Skin_Celestial
        "kashi" -> R.style.Theme_Azangoo_Adhan_Skin_Kashi
        "ink" -> R.style.Theme_Azangoo_Adhan_Skin_Ink
        else -> R.style.Theme_Azangoo_Adhan_Skin_Glass
    }
}

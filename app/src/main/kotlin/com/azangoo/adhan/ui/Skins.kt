package com.azangoo.adhan.ui

import com.azangoo.adhan.R

/**
 * The app's eight palettes. Their styles are declared by name in `res/values/themes.xml` (and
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
        "skeuo" -> R.style.Theme_Azangoo_Skin_Skeuo
        "neumo" -> R.style.Theme_Azangoo_Skin_Neumo
        "clay" -> R.style.Theme_Azangoo_Skin_Clay
        "minimal" -> R.style.Theme_Azangoo_Skin_Minimal
        "maximal" -> R.style.Theme_Azangoo_Skin_Maximal
        "brutal" -> R.style.Theme_Azangoo_Skin_Brutal
        "liquid" -> R.style.Theme_Azangoo_Skin_Liquid
        else -> R.style.Theme_Azangoo_Skin_Glass
    }

    /** The theme for the Adhan page, which uses its own palette. */
    fun adhanTheme(skin: String): Int = when (skin) {
        "skeuo" -> R.style.Theme_Azangoo_Adhan_Skin_Skeuo
        "neumo" -> R.style.Theme_Azangoo_Adhan_Skin_Neumo
        "clay" -> R.style.Theme_Azangoo_Adhan_Skin_Clay
        "minimal" -> R.style.Theme_Azangoo_Adhan_Skin_Minimal
        "maximal" -> R.style.Theme_Azangoo_Adhan_Skin_Maximal
        "brutal" -> R.style.Theme_Azangoo_Adhan_Skin_Brutal
        "liquid" -> R.style.Theme_Azangoo_Adhan_Skin_Liquid
        else -> R.style.Theme_Azangoo_Adhan_Skin_Glass
    }
}

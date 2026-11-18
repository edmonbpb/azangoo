package com.azangoo.adhan.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Typeface
import com.azangoo.adhan.R

/**
 * The user's text-size step and typeface choice, resolved to the shapes the rest of the app applies.
 *
 * Two mechanisms on purpose: the scale must reach canvas-drawn text (which never consults a theme
 * style), so it travels through the configuration's fontScale; the family rides a style applied with
 * [android.view.Theme.applyStyle] on top of the skin theme, so it costs nothing when "default" is
 * picked.
 */
object Fonts {

    /** Multiplier for each stored step; anything unknown lands on the system default. */
    fun scale(fontSize: Int): Float = when (fontSize.coerceIn(0, 3)) {
        1 -> 1.15f
        2 -> 1.30f
        3 -> 1.45f
        else -> 1.00f
    }

    /** The style to apply over the skin theme, or null when the device default stays. */
    fun overrideStyle(fontFamily: String): Int? = when (fontFamily) {
        "vazir" -> R.style.Theme_Azangoo_Font_Vazir
        "sahel" -> R.style.Theme_Azangoo_Font_Sahel
        "shabnam" -> R.style.Theme_Azangoo_Font_Shabnam
        "samim" -> R.style.Theme_Azangoo_Font_Samim
        "gandom" -> R.style.Theme_Azangoo_Font_Gandom
        else -> null
    }

    /** The typeface for canvas-drawn text, or null when the device default stays. */
    fun typeface(context: Context, fontFamily: String): Typeface? = when (fontFamily) {
        "vazir" -> typeface(context, R.font.vazir)
        "sahel" -> typeface(context, R.font.sahel)
        "shabnam" -> typeface(context, R.font.shabnam)
        "samim" -> typeface(context, R.font.samim)
        "gandom" -> typeface(context, R.font.gandom)
        else -> null
    }

    private fun typeface(context: Context, res: Int): Typeface? =
        androidx.core.content.res.ResourcesCompat.getFont(context, res)


    /**
     * [context] with the chosen text-size step folded into fontScale.
     *
     * The default step returns [context] untouched: that path must not wrap at all, or it would reset
     * a user who enlarged the system-wide text to a multiplier the app never chose.
     */
    fun withTypefaceScale(context: Context, fontSize: Int): Context {
        val scale = scale(fontSize)
        if (scale == 1.00f) return context
        val config = Configuration(context.resources.configuration)
        config.fontScale = context.resources.configuration.fontScale * scale
        return context.createConfigurationContext(config)
    }
}

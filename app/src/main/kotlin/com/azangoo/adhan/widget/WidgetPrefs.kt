package com.azangoo.adhan.widget

import android.content.Context

/**
 * The chosen style per widget size, not per placed widget id: applying a style repaints every
 * placed widget of that size. An unknown stored key falls back to the size's default.
 */
object WidgetPrefs {

    private const val FILE = "widget_prefs"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun styleFor(context: Context, provider: WidgetProvider): WidgetStyle {
        val stored = prefs(context).getString(provider.prefKey, null)
        return WidgetStyle.fromKey(stored) ?: WidgetStyle.defaultFor(provider)
    }

    fun setStyle(context: Context, provider: WidgetProvider, style: WidgetStyle) {
        prefs(context).edit().putString(provider.prefKey, style.key).apply()
    }
}

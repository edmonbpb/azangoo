package com.azangoo.adhan.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.util.Log
import android.widget.RemoteViews

/**
 * Pushes the chosen style to every placed widget.
 *
 * Deliberately holds no rendering of its own: the drawing lives in [WidgetRenderer], and this file
 * only works out which provider a size belongs to and which ids are placed. Nothing repaints on a
 * timer - the alarm layer calls [updateAll] whenever it re-arms, which is every moment the answer
 * could have changed.
 *
 * The four provider classes are named as strings rather than referenced as types, so this file
 * compiles in the same wave the providers are written in. A typo in a name costs one widget size a
 * repaint, logged; it cannot fail the build.
 */
object WidgetUpdater {

    private const val TAG = "WidgetUpdater"

    /**
     * Repaints every placed widget, one style per provider type. A provider with nothing placed on
     * the home screen returns an empty id array, so it is skipped before any layout is built.
     */
    fun updateAll(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        for (provider in WidgetProvider.entries) {
            runCatching {
                val component = ComponentName(appContext.packageName, classNameFor(provider))
                val ids = manager.getAppWidgetIds(component)
                if (ids.isEmpty()) return@runCatching
                val style = WidgetPrefs.styleFor(appContext, provider)
                manager.updateAppWidget(ids, WidgetRenderer.render(appContext, style))
            }.onFailure { Log.w(TAG, "could not repaint the ${provider.prefKey} widgets", it) }
        }
    }

    /**
     * The standard size, for the provider that predates the gallery. Never throws: a failure shows
     * the plain card rather than taking the launcher down with it.
     */
    fun buildViews(context: Context): RemoteViews {
        val appContext = context.applicationContext
        return buildViews(appContext, WidgetPrefs.styleFor(appContext, WidgetProvider.STANDARD))
    }

    /** One placed widget of [style]'s size, drawn by the renderer. */
    fun buildViews(context: Context, style: WidgetStyle): RemoteViews =
        WidgetRenderer.render(context.applicationContext, style)

    /** The plain card, kept for callers that want a card without asking for a style. */
    fun buildFallback(context: Context): RemoteViews =
        WidgetRenderer.fallback(context.applicationContext)

    /**
     * Fully-qualified names, not `::class.java`: the provider classes are another owner's files, and
     * referencing them by type here would make the two files compile in one order or not at all.
     */
    private fun classNameFor(provider: WidgetProvider): String = when (provider) {
        WidgetProvider.STANDARD -> "com.azangoo.adhan.widget.NextPrayerWidgetProvider"
        WidgetProvider.SLIM -> "com.azangoo.adhan.widget.SlimPrayerWidgetProvider"
        WidgetProvider.SQUARE -> "com.azangoo.adhan.widget.SquarePrayerWidgetProvider"
        WidgetProvider.FULL -> "com.azangoo.adhan.widget.FullPrayerWidgetProvider"
    }
}

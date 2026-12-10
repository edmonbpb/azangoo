package com.azangoo.adhan.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.util.Log
import android.widget.RemoteViews

/**
 * Pushes the chosen style to every placed widget.
 *
 * There are exactly two sizes now - the 4x1 bar and the 2x2 square - so the loop below visits two
 * providers, each with its own persisted style per size.
 *
 * Deliberately holds no rendering of its own: the drawing lives in [WidgetRenderer], and this file
 * only works out which provider a size belongs to and which ids are placed. Nothing repaints on a
 * timer - the alarm layer calls [updateAll] whenever it re-arms, which is every moment the answer
 * could have changed.
 *
 * The provider classes are named as strings rather than referenced as types, so this file compiles
 * in the same wave the providers are written in. A typo in a name costs one widget size a repaint,
 * logged; it cannot fail the build.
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
                manager.updateAppWidget(ids, buildViews(appContext, provider))
            }.onFailure { Log.w(TAG, "could not repaint the ${provider.prefKey} widgets", it) }
        }
    }

    /** One placed widget of [provider]'s size, drawn by the renderer with that size's style. */
    fun buildViews(context: Context, provider: WidgetProvider): RemoteViews {
        val appContext = context.applicationContext
        return WidgetRenderer.render(appContext, WidgetPrefs.styleFor(appContext, provider), provider)
    }

    /** The slim shell with only the app name, for callers that want a card without asking for a style. */
    fun buildFallback(context: Context): RemoteViews =
        WidgetRenderer.fallback(context.applicationContext)

    /**
     * Fully-qualified names, not `::class.java`: the provider classes are another owner's files, and
     * referencing them by type here would make the two files compile in one order or not at all.
     */
    private fun classNameFor(provider: WidgetProvider): String = when (provider) {
        WidgetProvider.SLIM -> "com.azangoo.adhan.widget.SlimPrayerWidgetProvider"
        WidgetProvider.SQUARE -> "com.azangoo.adhan.widget.SquarePrayerWidgetProvider"
    }
}

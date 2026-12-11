package com.azangoo.adhan.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle

/**
 * The 2x2 square's system entry point (SQUARE size).
 *
 * No rendering here: every repaint goes through [WidgetUpdater.updateWidget] per widget id, so the
 * style comes from [WidgetPrefs] by provider type and the layout matches each widget's current size.
 * The options callback takes the same path with the new size bundle, so a widget resized on the home
 * screen re-renders at its new dimensions instead of keeping the one it was first inflated with.
 */
class SquarePrayerWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val appContext = context.applicationContext
        appWidgetIds.forEach { id ->
            val options = runCatching { appWidgetManager.getAppWidgetOptions(id) }.getOrNull()
            WidgetUpdater.updateWidget(appContext, WidgetProvider.SQUARE, id, options)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        WidgetUpdater.updateWidget(
            context.applicationContext,
            WidgetProvider.SQUARE,
            appWidgetId,
            newOptions
        )
    }
}

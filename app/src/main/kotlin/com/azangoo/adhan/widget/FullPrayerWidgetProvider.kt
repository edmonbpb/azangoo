package com.azangoo.adhan.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle

/**
 * The 4x3 full card's system entry point (FULL size, restored from 290156f).
 *
 * Same rule as the standard size: no rendering here. Every repaint goes through
 * [WidgetUpdater.updateWidget] per widget id, so the style comes from [WidgetPrefs] by provider type
 * and the layout matches each widget's current size. A resize goes through the same path, so a
 * stretched card re-reads its style instead of keeping the one it was first inflated with.
 */
class FullPrayerWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val appContext = context.applicationContext
        appWidgetIds.forEach { id ->
            val options = runCatching { appWidgetManager.getAppWidgetOptions(id) }.getOrNull()
            WidgetUpdater.updateWidget(appContext, WidgetProvider.FULL, id, options)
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
            WidgetProvider.FULL,
            appWidgetId,
            newOptions
        )
    }
}

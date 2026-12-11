package com.azangoo.adhan.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle

/**
 * The home-screen widget's system entry point (STANDARD 4x2 size, restored from 290156f).
 *
 * No rendering here: every repaint goes through [WidgetUpdater.updateWidget] per widget id, so the
 * size-aware renderer can pick the layout that matches each widget's current width/height. A resize
 * goes through the same path via [onAppWidgetOptionsChanged], which is what keeps a stretched widget
 * from keeping the layout it was first inflated with.
 */
class NextPrayerWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val appContext = context.applicationContext
        appWidgetIds.forEach { id ->
            val options = runCatching { appWidgetManager.getAppWidgetOptions(id) }.getOrNull()
            WidgetUpdater.updateWidget(appContext, WidgetProvider.STANDARD, id, options)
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
            WidgetProvider.STANDARD,
            appWidgetId,
            newOptions
        )
    }
}

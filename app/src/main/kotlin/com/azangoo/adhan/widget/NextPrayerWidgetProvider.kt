package com.azangoo.adhan.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle

/**
 * The home-screen widget's system entry point.
 *
 * Deliberately holds no rendering of its own: all of it lives in [WidgetUpdater] so the alarm layer
 * can repaint every placed widget from a single call. A resize goes through the same path, which is
 * what keeps a stretched widget from keeping the layout it was first inflated with.
 */
class NextPrayerWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetManager.updateAppWidget(appWidgetIds, WidgetUpdater.buildViews(context))
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        appWidgetManager.updateAppWidget(appWidgetId, WidgetUpdater.buildViews(context))
    }
}

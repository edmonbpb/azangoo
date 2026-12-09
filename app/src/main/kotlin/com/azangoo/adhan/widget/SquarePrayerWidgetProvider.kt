package com.azangoo.adhan.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle

/**
 * The 2x2 square's system entry point, the square sibling of [NextPrayerWidgetProvider].
 *
 * Same rule as the standard size: no rendering here. The style comes from [WidgetPrefs] by provider
 * type, so applying a style in the in-app gallery repaints every placed square of this size. A
 * resize goes through the same path, so a stretched square re-reads its style instead of keeping
 * the one it was first inflated with.
 */
class SquarePrayerWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val appContext = context.applicationContext
        val views = WidgetUpdater.buildViews(
            appContext,
            WidgetPrefs.styleFor(appContext, WidgetProvider.SQUARE)
        )
        val manager = AppWidgetManager.getInstance(appContext)
        appWidgetIds.forEach { manager.updateAppWidget(it, views) }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        val appContext = context.applicationContext
        AppWidgetManager.getInstance(appContext).updateAppWidget(
            appWidgetId,
            WidgetUpdater.buildViews(
                appContext,
                WidgetPrefs.styleFor(appContext, WidgetProvider.SQUARE)
            )
        )
    }
}

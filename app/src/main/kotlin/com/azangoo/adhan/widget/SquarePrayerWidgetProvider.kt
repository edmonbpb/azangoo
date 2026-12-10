package com.azangoo.adhan.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle

/**
 * The 2x2 square's system entry point - one of exactly two widget sizes.
 *
 * No rendering here: the style comes from [WidgetPrefs] by provider type, so applying a style in
 * the in-app gallery repaints every placed square of this size. The options callback takes the same
 * path, so a widget the launcher re-measures still reads the current style instead of keeping the
 * one it was first inflated with.
 */
class SquarePrayerWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val appContext = context.applicationContext
        val views = WidgetUpdater.buildViews(appContext, WidgetProvider.SQUARE)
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
            WidgetUpdater.buildViews(appContext, WidgetProvider.SQUARE)
        )
    }
}

package com.azangoo.adhan.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.util.SizeF
import android.widget.RemoteViews

/**
 * Pushes the chosen style to every placed widget, size-aware.
 *
 * On API 31+ each placed id gets a RemoteViews size-map with four representative sizes, so the
 * launcher can swap layouts live while the user drags the resize handles. On older versions, and
 * from the providers' options-changed callback, [updateWidget] renders for the widget's real
 * current dimensions. The skin always comes from the user's chosen style (see WidgetRenderer).
 */
object WidgetUpdater {

    private const val TAG = "WidgetUpdater"

    // Representative sizes for the API 31+ size map: slim, square, standard, expanded.
    private val SIZE_SLIM = SizeF(250f, 52f)
    private val SIZE_SQUARE = SizeF(140f, 140f)
    private val SIZE_STANDARD = SizeF(260f, 120f)
    private val SIZE_EXPANDED = SizeF(320f, 260f)

    private fun defaultDims(provider: WidgetProvider): Pair<Int, Int> = when (provider) {
        WidgetProvider.STANDARD -> 260 to 120
        WidgetProvider.SLIM -> 250 to 52
        WidgetProvider.SQUARE -> 140 to 140
        WidgetProvider.FULL -> 320 to 260
    }

    /** Repaints every placed widget, one chosen style per provider type. */
    fun updateAll(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        for (provider in WidgetProvider.entries) {
            runCatching {
                val component = ComponentName(appContext.packageName, classNameFor(provider))
                val ids = manager.getAppWidgetIds(component)
                if (ids.isEmpty()) return@runCatching
                val style = WidgetPrefs.styleFor(appContext, provider)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val sizeMap = mapOf<SizeF, RemoteViews>(
                        SIZE_SLIM to WidgetRenderer.renderForDimensions(appContext, style, SIZE_SLIM.width.toInt(), SIZE_SLIM.height.toInt()),
                        SIZE_SQUARE to WidgetRenderer.renderForDimensions(appContext, style, SIZE_SQUARE.width.toInt(), SIZE_SQUARE.height.toInt()),
                        SIZE_STANDARD to WidgetRenderer.renderForDimensions(appContext, style, SIZE_STANDARD.width.toInt(), SIZE_STANDARD.height.toInt()),
                        SIZE_EXPANDED to WidgetRenderer.renderForDimensions(appContext, style, SIZE_EXPANDED.width.toInt(), SIZE_EXPANDED.height.toInt())
                    )
                    val views = RemoteViews(sizeMap)
                    ids.forEach { id -> manager.updateAppWidget(id, views) }
                } else {
                    manager.updateAppWidget(ids, buildViews(appContext, provider))
                }
            }.onFailure { Log.w(TAG, "could not repaint the ${provider.prefKey} widgets", it) }
        }
    }

    /**
     * Renders one placed widget for its real current size, read from the options bundle
     * (average of min/max width and height, falling back to the provider's default size).
     * Fully guarded: any failure leaves the previous frame on screen rather than crashing.
     */
    fun updateWidget(context: Context, provider: WidgetProvider, appWidgetId: Int, options: Bundle?) {
        val appContext = context.applicationContext
        runCatching {
            val manager = AppWidgetManager.getInstance(appContext)
            val (defaultW, defaultH) = defaultDims(provider)
            fun averaged(minKey: String, maxKey: String, fallback: Int): Int {
                val min = options?.getInt(minKey, 0) ?: 0
                val max = options?.getInt(maxKey, 0) ?: 0
                val values = listOf(min, max).filter { it > 0 }
                return if (values.isEmpty()) fallback else values.average().toInt()
            }
            val widthDp = averaged(
                AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,
                AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH,
                defaultW
            )
            val heightDp = averaged(
                AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,
                AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT,
                defaultH
            )
            val style = WidgetPrefs.styleFor(appContext, provider)
            manager.updateAppWidget(
                appWidgetId,
                WidgetRenderer.renderForDimensions(appContext, style, widthDp, heightDp)
            )
        }.onFailure { Log.w(TAG, "could not repaint widget $appWidgetId (${provider.prefKey})", it) }
    }

    /** One widget of [provider]'s size, drawn by the renderer with that size's chosen style. */
    fun buildViews(context: Context, provider: WidgetProvider): RemoteViews {
        val appContext = context.applicationContext
        val style = WidgetPrefs.styleFor(appContext, provider)
        val (w, h) = defaultDims(provider)
        return WidgetRenderer.renderForDimensions(appContext, style, w, h)
    }

    /** A single-size render of [style] in its own layout. */
    fun buildViews(context: Context, style: WidgetStyle): RemoteViews =
        WidgetRenderer.render(context.applicationContext, style)

    /** The slim fallback card, for callers that want a card without asking for a style. */
    fun buildFallback(context: Context): RemoteViews =
        WidgetRenderer.fallback(context.applicationContext)

    /**
     * Fully-qualified names, not `::class.java`: the provider classes are another owner's files, and
     * referencing them by type here would make the two files compile in one order or not at all.
     */
    fun classNameFor(provider: WidgetProvider): String = when (provider) {
        WidgetProvider.STANDARD -> "com.azangoo.adhan.widget.NextPrayerWidgetProvider"
        WidgetProvider.SLIM -> "com.azangoo.adhan.widget.SlimPrayerWidgetProvider"
        WidgetProvider.SQUARE -> "com.azangoo.adhan.widget.SquarePrayerWidgetProvider"
        WidgetProvider.FULL -> "com.azangoo.adhan.widget.FullPrayerWidgetProvider"
    }
}

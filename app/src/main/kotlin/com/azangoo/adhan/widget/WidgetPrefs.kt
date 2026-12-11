package com.azangoo.adhan.widget

import android.content.Context
import com.azangoo.adhan.core.Prayer
import java.time.LocalDate

/**
 * Stores chosen widget style per size plus live customization settings (font scale, text/accent colors,
 * section visibility, Zikr counter style, and interactive Zikr/Taqib tap counters).
 */
object WidgetPrefs {

    private const val FILE = "widget_prefs"
    private const val KEY_FONT_SCALE = "font_scale"
    private const val KEY_TEXT_COLOR = "text_color"
    private const val KEY_ACCENT_COLOR = "accent_color"
    private const val KEY_COUNTER_STYLE = "counter_style"
    private const val KEY_SHOW_CLOCK = "show_clock"
    private const val KEY_SHOW_SUBDATES = "show_subdates"
    private const val KEY_SHOW_OCCASIONS = "show_occasions"
    private const val KEY_SHOW_NEAREST = "show_nearest"
    private const val KEY_SHOW_ZIKR = "show_zikr"
    private const val KEY_SHOW_AYAH = "show_ayah"
    private const val KEY_SHOW_NEXT_PRAYER = "show_next_prayer"
    private const val KEY_ZIKR_COUNT = "zikr_count"
    private const val KEY_ZIKR_DAY = "zikr_day"
    private const val KEY_TAQIB_COUNT = "taqib_count"
    private const val KEY_TAQIB_PRAYER = "taqib_prayer"
    private const val KEY_D12_TAB = "d12_tab"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /**
     * The style chosen for [provider]. Anything we cannot resolve - no stored value, or a key kept
     * from an older build that had more sizes - falls back to this provider's default instead of
     * throwing, so an update never leaves a widget blank. Keys for sizes that no longer exist
     * ("standard", "full") simply stop being read.
     */
    fun styleFor(context: Context, provider: WidgetProvider): WidgetStyle {
        val stored = prefs(context).getString(provider.prefKey, null)
        return WidgetStyle.fromKey(stored) ?: WidgetStyle.defaultFor(provider)
    }

    fun setStyle(context: Context, provider: WidgetProvider, style: WidgetStyle) {
        prefs(context).edit().putString(provider.prefKey, style.key).apply()
    }

    fun fontScale(context: Context): Float =
        prefs(context).getFloat(KEY_FONT_SCALE, 1.0f).coerceIn(0.85f, 1.65f)

    fun setFontScale(context: Context, scale: Float) {
        prefs(context).edit().putFloat(KEY_FONT_SCALE, scale.coerceIn(0.85f, 1.65f)).apply()
    }

    /** 0 means use the widget skin's default text color. */
    fun textColor(context: Context): Int = prefs(context).getInt(KEY_TEXT_COLOR, 0)

    fun setTextColor(context: Context, color: Int) {
        prefs(context).edit().putInt(KEY_TEXT_COLOR, color).apply()
    }

    /** 0 means use the widget skin's default accent color. */
    fun accentColor(context: Context): Int = prefs(context).getInt(KEY_ACCENT_COLOR, 0)

    fun setAccentColor(context: Context, color: Int) {
        prefs(context).edit().putInt(KEY_ACCENT_COLOR, color).apply()
    }

    fun counterStyle(context: Context): ZikrCounterStyle =
        ZikrCounterStyle.fromKey(prefs(context).getString(KEY_COUNTER_STYLE, null))

    fun setCounterStyle(context: Context, style: ZikrCounterStyle) {
        prefs(context).edit().putString(KEY_COUNTER_STYLE, style.prefKey).apply()
    }

    fun showClock(context: Context): Boolean = prefs(context).getBoolean(KEY_SHOW_CLOCK, true)
    fun setShowClock(context: Context, value: Boolean) = prefs(context).edit().putBoolean(KEY_SHOW_CLOCK, value).apply()

    fun showSubDates(context: Context): Boolean = prefs(context).getBoolean(KEY_SHOW_SUBDATES, true)
    fun setShowSubDates(context: Context, value: Boolean) = prefs(context).edit().putBoolean(KEY_SHOW_SUBDATES, value).apply()

    fun showOccasions(context: Context): Boolean = prefs(context).getBoolean(KEY_SHOW_OCCASIONS, true)
    fun setShowOccasions(context: Context, value: Boolean) = prefs(context).edit().putBoolean(KEY_SHOW_OCCASIONS, value).apply()

    fun showNearest(context: Context): Boolean = prefs(context).getBoolean(KEY_SHOW_NEAREST, true)
    fun setShowNearest(context: Context, value: Boolean) = prefs(context).edit().putBoolean(KEY_SHOW_NEAREST, value).apply()

    fun showZikr(context: Context): Boolean = prefs(context).getBoolean(KEY_SHOW_ZIKR, true)
    fun setShowZikr(context: Context, value: Boolean) = prefs(context).edit().putBoolean(KEY_SHOW_ZIKR, value).apply()

    fun showAyah(context: Context): Boolean = prefs(context).getBoolean(KEY_SHOW_AYAH, true)
    fun setShowAyah(context: Context, value: Boolean) = prefs(context).edit().putBoolean(KEY_SHOW_AYAH, value).apply()

    fun showNextPrayer(context: Context): Boolean = prefs(context).getBoolean(KEY_SHOW_NEXT_PRAYER, true)
    fun setShowNextPrayer(context: Context, value: Boolean) = prefs(context).edit().putBoolean(KEY_SHOW_NEXT_PRAYER, value).apply()

    fun resetCustomizations(context: Context) {
        prefs(context).edit()
            .putFloat(KEY_FONT_SCALE, 1.0f)
            .putInt(KEY_TEXT_COLOR, 0)
            .putInt(KEY_ACCENT_COLOR, 0)
            .putString(KEY_COUNTER_STYLE, ZikrCounterStyle.SMART_PILL.prefKey)
            .putBoolean(KEY_SHOW_CLOCK, true)
            .putBoolean(KEY_SHOW_SUBDATES, true)
            .putBoolean(KEY_SHOW_OCCASIONS, true)
            .putBoolean(KEY_SHOW_NEAREST, true)
            .putBoolean(KEY_SHOW_ZIKR, true)
            .putBoolean(KEY_SHOW_AYAH, true)
            .putBoolean(KEY_SHOW_NEXT_PRAYER, true)
            .apply()
    }

    fun zikrCount(context: Context, todayEpochDay: Long = LocalDate.now().toEpochDay()): Int {
        val p = prefs(context)
        val storedDay = p.getLong(KEY_ZIKR_DAY, -1L)
        return if (storedDay == todayEpochDay) p.getInt(KEY_ZIKR_COUNT, 0) else 0
    }

    fun incrementZikrCount(context: Context, todayEpochDay: Long = LocalDate.now().toEpochDay()): Int {
        val next = (zikrCount(context, todayEpochDay) + 1) % 101
        prefs(context).edit()
            .putLong(KEY_ZIKR_DAY, todayEpochDay)
            .putInt(KEY_ZIKR_COUNT, next)
            .apply()
        return next
    }

    fun resetZikrCount(context: Context, todayEpochDay: Long = LocalDate.now().toEpochDay()) {
        prefs(context).edit()
            .putLong(KEY_ZIKR_DAY, todayEpochDay)
            .putInt(KEY_ZIKR_COUNT, 0)
            .apply()
    }

    fun selectedTaqibPrayer(context: Context, fallback: Prayer): Prayer {
        val stored = prefs(context).getString(KEY_TAQIB_PRAYER, null)
        return WidgetMath.DAILY_FIVE.firstOrNull { it.name == stored } ?: fallback
    }

    /** Selects [prayer] as the shown taqib and restarts its counter from zero. */
    fun selectTaqibPrayer(context: Context, prayer: Prayer) {
        prefs(context).edit()
            .putString(KEY_TAQIB_PRAYER, prayer.name)
            .putInt(KEY_TAQIB_COUNT, 0)
            .apply()
    }

    fun cycleTaqibPrayer(context: Context, current: Prayer) {
        val list = WidgetMath.DAILY_FIVE
        val idx = list.indexOf(current).let { if (it < 0) 0 else (it + 1) % list.size }
        prefs(context).edit()
            .putString(KEY_TAQIB_PRAYER, list[idx].name)
            .putInt(KEY_TAQIB_COUNT, 0)
            .apply()
    }

    fun taqibCount(context: Context): Int = prefs(context).getInt(KEY_TAQIB_COUNT, 0)

    fun incrementTaqibCount(context: Context, target: Int): Int {
        val curr = taqibCount(context)
        val next = if (curr < target) curr + 1 else 0
        prefs(context).edit().putInt(KEY_TAQIB_COUNT, next).apply()
        return next
    }

    fun resetTaqibCount(context: Context) {
        prefs(context).edit().putInt(KEY_TAQIB_COUNT, 0).apply()
    }

    /** Selected Bento page tab (0 = prayers grid, 1 = week + zikr, 2 = ayah + occasions) for d12. */
    fun d12Tab(context: Context): Int = prefs(context).getInt(KEY_D12_TAB, 0).coerceIn(0, 2)

    fun setD12Tab(context: Context, tab: Int) {
        prefs(context).edit().putInt(KEY_D12_TAB, tab.coerceIn(0, 2)).apply()
    }
}

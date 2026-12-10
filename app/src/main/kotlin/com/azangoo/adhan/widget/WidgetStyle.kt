package com.azangoo.adhan.widget

/** The four widget sizes. [prefKey] is the SharedPreferences key, so it must never change. */
enum class WidgetProvider(val prefKey: String) {
    STANDARD("standard"),
    SLIM("slim"),
    SQUARE("square"),
    FULL("full")
}

/** Four selectable visual UX models for the Zikr tap counter. */
enum class ZikrCounterStyle(val prefKey: String) {
    SMART_PILL("smart_pill"),
    CIRCLE("circle"),
    THUMB_PAD("thumb_pad"),
    EXPLICIT_BAR("explicit_bar");

    companion object {
        fun fromKey(key: String?): ZikrCounterStyle =
            entries.firstOrNull { it.prefKey == key } ?: SMART_PILL
    }
}

/**
 * One visual style per layout. Deliberately free of `R` and of every provider class so this file
 * compiles before any layout or receiver exists.
 */
enum class WidgetStyle(val key: String, val provider: WidgetProvider) {
    DEMO_1("d01", WidgetProvider.STANDARD),
    DEMO_2("d02", WidgetProvider.STANDARD),
    DEMO_3("d03", WidgetProvider.SLIM),
    DEMO_4("d04", WidgetProvider.SQUARE),
    DEMO_5("d05", WidgetProvider.STANDARD),
    DEMO_6("d06", WidgetProvider.STANDARD),
    DEMO_7("d07", WidgetProvider.STANDARD),
    DEMO_8("d08", WidgetProvider.STANDARD),
    DEMO_9("d09", WidgetProvider.STANDARD),
    DEMO_10("d10", WidgetProvider.STANDARD),
    DEMO_11("d11", WidgetProvider.STANDARD),
    DEMO_12("d12", WidgetProvider.FULL);

    companion object {
        val STANDARD_CHOICES = listOf(DEMO_1, DEMO_2, DEMO_5, DEMO_6, DEMO_7, DEMO_8, DEMO_9, DEMO_10, DEMO_11)

        fun forProvider(p: WidgetProvider): List<WidgetStyle> =
            WidgetStyle.entries.filter { it.provider == p }

        fun defaultFor(p: WidgetProvider): WidgetStyle = when (p) {
            WidgetProvider.STANDARD -> DEMO_1
            WidgetProvider.SLIM -> DEMO_3
            WidgetProvider.SQUARE -> DEMO_4
            WidgetProvider.FULL -> DEMO_12
        }

        /** Null for null or unknown keys, so stored text from an older build cannot crash a repaint. */
        fun fromKey(key: String?): WidgetStyle? = key?.let { k -> entries.firstOrNull { it.key == k } }
    }
}

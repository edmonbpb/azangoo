package com.azangoo.adhan.widget

/**
 * The two widget sizes we ship: a 4x1 bar and a 2x2 square.
 *
 * [prefKey] is the key this provider's style is persisted under in SharedPreferences, so it must
 * never change: renaming it would silently reset every placed widget to its default style.
 */
enum class WidgetProvider(val prefKey: String) {
    SLIM("slim"),
    SQUARE("square")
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
 * One visual style per skin, drawn into whichever size the user placed. [key] is the persisted
 * value, so it stays stable even though the layouts behind it can be replaced.
 *
 * Deliberately free of `R` and of every provider class so this file compiles before any layout or
 * receiver exists.
 */
enum class WidgetStyle(val key: String) {
    DEMO_1("d01"),
    DEMO_2("d02"),
    DEMO_3("d03"),
    DEMO_4("d04"),
    DEMO_5("d05"),
    DEMO_6("d06"),
    DEMO_7("d07"),
    DEMO_8("d08"),
    DEMO_9("d09"),
    DEMO_10("d10"),
    DEMO_11("d11"),
    DEMO_12("d12");

    companion object {
        /** Every style, in picker order. Both sizes offer the same twelve. */
        val ALL: List<WidgetStyle> = WidgetStyle.entries

        fun defaultFor(p: WidgetProvider): WidgetStyle = when (p) {
            WidgetProvider.SLIM -> DEMO_3
            WidgetProvider.SQUARE -> DEMO_4
        }

        /** Null for null or unknown keys, so stored text from an older build cannot crash a repaint. */
        fun fromKey(key: String?): WidgetStyle? = key?.let { k -> entries.firstOrNull { it.key == k } }
    }
}

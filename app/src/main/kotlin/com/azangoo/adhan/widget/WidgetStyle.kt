package com.azangoo.adhan.widget

import com.azangoo.adhan.R

/**
 * The four widget sizes. [prefKey] is the key this provider's style is persisted under in
 * SharedPreferences, so it must never change: renaming it would silently reset every placed
 * widget to its default style.
 */
enum class WidgetProvider(val prefKey: String) {
    STANDARD("standard"),
    SLIM("slim"),
    SQUARE("square"),
    FULL("full")
}

/** Picker grouping: the three display-only styles first, then the nine interactive ones. */
enum class WidgetCategory {
    SIMPLE,
    ADVANCED
}

/**
 * The size a placed widget currently occupies, after the user resizes it. Distinct from
 * [WidgetProvider], which is the size the widget was placed at.
 */
enum class WidgetSizeBucket {
    SLIM,
    SQUARE,
    STANDARD,
    EXPANDED;

    companion object {
        fun bucketFor(widthDp: Int, heightDp: Int): WidgetSizeBucket = when {
            heightDp < 95 -> SLIM
            widthDp < 205 -> SQUARE
            heightDp < 165 -> STANDARD
            else -> EXPANDED
        }
    }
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
 * One visual style per skin. [key] is the persisted value, so it stays stable even though the
 * layouts behind it can be replaced. [provider] is the size this style belongs to, [category]
 * its picker group, and [titleRes]/[descRes] its name and short description.
 */
enum class WidgetStyle(
    val key: String,
    val provider: WidgetProvider,
    val category: WidgetCategory,
    val titleRes: Int,
    val descRes: Int
) {
    DEMO_1("d01", WidgetProvider.STANDARD, WidgetCategory.ADVANCED, R.string.widget_style_d01, R.string.widget_style_d01_desc),
    DEMO_2("d02", WidgetProvider.STANDARD, WidgetCategory.SIMPLE, R.string.widget_style_d02, R.string.widget_style_d02_desc),
    DEMO_3("d03", WidgetProvider.SLIM, WidgetCategory.SIMPLE, R.string.widget_style_d03, R.string.widget_style_d03_desc),
    DEMO_4("d04", WidgetProvider.SQUARE, WidgetCategory.SIMPLE, R.string.widget_style_d04, R.string.widget_style_d04_desc),
    DEMO_5("d05", WidgetProvider.STANDARD, WidgetCategory.ADVANCED, R.string.widget_style_d05, R.string.widget_style_d05_desc),
    DEMO_6("d06", WidgetProvider.STANDARD, WidgetCategory.ADVANCED, R.string.widget_style_d06, R.string.widget_style_d06_desc),
    DEMO_7("d07", WidgetProvider.STANDARD, WidgetCategory.ADVANCED, R.string.widget_style_d07, R.string.widget_style_d07_desc),
    DEMO_8("d08", WidgetProvider.STANDARD, WidgetCategory.ADVANCED, R.string.widget_style_d08, R.string.widget_style_d08_desc),
    DEMO_9("d09", WidgetProvider.STANDARD, WidgetCategory.ADVANCED, R.string.widget_style_d09, R.string.widget_style_d09_desc),
    DEMO_10("d10", WidgetProvider.STANDARD, WidgetCategory.ADVANCED, R.string.widget_style_d10, R.string.widget_style_d10_desc),
    DEMO_11("d11", WidgetProvider.STANDARD, WidgetCategory.ADVANCED, R.string.widget_style_d11, R.string.widget_style_d11_desc),
    DEMO_12("d12", WidgetProvider.FULL, WidgetCategory.ADVANCED, R.string.widget_style_d12, R.string.widget_style_d12_desc);

    companion object {
        /** Every style, in picker order. */
        val ALL: List<WidgetStyle> = WidgetStyle.entries

        /** Every STANDARD style, in picker order. */
        val STANDARD_CHOICES: List<WidgetStyle> =
            listOf(DEMO_1, DEMO_2, DEMO_5, DEMO_6, DEMO_7, DEMO_8, DEMO_9, DEMO_10, DEMO_11)

        /** Styles in [category], in the order the picker shows them. */
        fun forCategory(category: WidgetCategory): List<WidgetStyle> = when (category) {
            WidgetCategory.SIMPLE -> listOf(DEMO_3, DEMO_4, DEMO_2)
            WidgetCategory.ADVANCED ->
                listOf(DEMO_12, DEMO_9, DEMO_8, DEMO_1, DEMO_7, DEMO_6, DEMO_5, DEMO_10, DEMO_11)
        }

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

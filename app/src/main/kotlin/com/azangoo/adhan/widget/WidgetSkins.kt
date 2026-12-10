package com.azangoo.adhan.widget

import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import com.azangoo.adhan.R

/** What the small second line under the date shows; the renderer decides the text. */
enum class CaptionMode { SUB_DATES, OCCASIONS, CITY, TIMES, NONE }

/**
 * Everything a style needs from resources: surfaces, inks and the caption it prefers.
 *
 * Kept apart from [WidgetStyle] so the persisted enum stays free of `R` and the renderer can read a
 * skin without knowing which provider or layout is in play.
 */
data class WidgetSkin(
    @DrawableRes val background: Int,
    @ColorRes val ink: Int,
    @ColorRes val softInk: Int,
    @ColorRes val accent: Int,
    val captionMode: CaptionMode,
    val zikrAlwaysVisible: Boolean = false
)

object WidgetSkins {

    /**
     * The one place a style becomes colours. Exhaustive by construction: a new [WidgetStyle] does
     * not compile until it has a skin, so no style can fall back to the wrong surface at runtime.
     */
    fun forStyle(style: WidgetStyle): WidgetSkin = when (style) {
        WidgetStyle.DEMO_1 -> WidgetSkin(
            background = R.drawable.widget_bg_teal,
            ink = R.color.widget_ink,
            softInk = R.color.widget_ink_soft,
            accent = R.color.widget_accent,
            captionMode = CaptionMode.SUB_DATES
        )
        WidgetStyle.DEMO_2 -> WidgetSkin(
            background = R.drawable.widget_bg_kashi,
            ink = R.color.widget_ink,
            softInk = R.color.widget_ink_soft,
            accent = R.color.widget_kashi_accent,
            captionMode = CaptionMode.OCCASIONS
        )
        WidgetStyle.DEMO_3 -> WidgetSkin(
            background = R.drawable.widget_bg_amoled,
            ink = R.color.widget_hc_ink,
            softInk = R.color.widget_ink_soft,
            accent = R.color.widget_amoled_accent,
            captionMode = CaptionMode.SUB_DATES
        )
        WidgetStyle.DEMO_4 -> WidgetSkin(
            background = R.drawable.widget_bg_teal,
            ink = R.color.widget_ink,
            softInk = R.color.widget_ink_soft,
            accent = R.color.widget_accent,
            captionMode = CaptionMode.SUB_DATES
        )
        WidgetStyle.DEMO_5 -> WidgetSkin(
            background = R.drawable.widget_bg_amoled,
            ink = R.color.widget_hc_ink,
            softInk = R.color.widget_hc_ink,
            accent = R.color.widget_hc_accent,
            captionMode = CaptionMode.NONE
        )
        WidgetStyle.DEMO_6 -> WidgetSkin(
            background = R.drawable.widget_bg_glass,
            ink = R.color.widget_ink,
            softInk = R.color.widget_ink_soft,
            accent = R.color.widget_accent,
            captionMode = CaptionMode.SUB_DATES
        )
        WidgetStyle.DEMO_7 -> WidgetSkin(
            background = R.drawable.widget_bg_kashi,
            ink = R.color.widget_ink,
            softInk = R.color.widget_ink_soft,
            accent = R.color.widget_kashi_accent,
            captionMode = CaptionMode.CITY
        )
        WidgetStyle.DEMO_8 -> WidgetSkin(
            background = R.drawable.widget_bg_teal,
            ink = R.color.widget_ink,
            softInk = R.color.widget_ink_soft,
            accent = R.color.widget_accent,
            captionMode = CaptionMode.TIMES
        )
        WidgetStyle.DEMO_9 -> WidgetSkin(
            background = R.drawable.widget_bg_kashi,
            ink = R.color.widget_ink,
            softInk = R.color.widget_ink_soft,
            accent = R.color.widget_kashi_accent,
            captionMode = CaptionMode.NONE,
            zikrAlwaysVisible = true
        )
        WidgetStyle.DEMO_10 -> WidgetSkin(
            background = R.drawable.widget_bg_paper,
            ink = R.color.widget_paper_ink,
            softInk = R.color.widget_paper_soft,
            accent = R.color.widget_paper_accent,
            captionMode = CaptionMode.SUB_DATES
        )
        WidgetStyle.DEMO_11 -> WidgetSkin(
            background = R.drawable.widget_bg_celestial,
            ink = R.color.widget_ink,
            softInk = R.color.widget_ink_soft,
            accent = R.color.widget_celestial_accent,
            captionMode = CaptionMode.OCCASIONS
        )
        WidgetStyle.DEMO_12 -> WidgetSkin(
            background = R.drawable.widget_bg_teal,
            ink = R.color.widget_ink,
            softInk = R.color.widget_ink_soft,
            accent = R.color.widget_accent,
            captionMode = CaptionMode.TIMES
        )
    }
}

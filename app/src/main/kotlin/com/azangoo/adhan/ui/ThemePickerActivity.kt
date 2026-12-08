package com.azangoo.adhan.ui

import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.azangoo.adhan.App
import com.azangoo.adhan.R
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.databinding.ActivityThemePickerBinding

/**
 * The appearance screen: pick a style and a composition.
 *
 * The rows are built by hand rather than by a RecyclerView: there are a handful of them, and a
 * 1 GB device pays for every adapter, view holder and recycler pool that a list brings along.
 */
class ThemePickerActivity : LocalizedActivity() {

    private lateinit var binding: ActivityThemePickerBinding
    private lateinit var settings: SettingsStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = SettingsStore.get(this)
        binding = ActivityThemePickerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.buttonBack.setOnClickListener { finish() }
        binding.toolbarTitle.setText(R.string.section_style)
        build()
    }

    private fun build() {
        val container: LinearLayout = binding.pickerContainer
        container.removeAllViews()

        // One-tap presets come first: a user who just wants a different whole look can take it
        // without touching any of the individual rows below. Each applies all four dimensions at
        // once, then rebuilds so the lone selected state reflects the whole combo.
        section(R.string.appearance_presets_section)
        for (preset in APPEARANCE_PRESETS) {
            val row = cardRow(container)
            row.findViewById<View>(R.id.theme_swatch_a).visibility = View.GONE
            row.findViewById<View>(R.id.theme_swatch_b).visibility = View.GONE
            row.findViewById<View>(R.id.theme_swatch_c).visibility = View.GONE
            // The card has one name line; the description rides on a second line under the label.
            val name = getString(preset.labelRes)
            val desc = presetDescRes(preset.id)?.let { getString(it) }
            row.findViewById<TextView>(R.id.theme_name).text =
                if (desc.isNullOrBlank()) name else name + "\n" + desc
            row.setOnClickListener { choosePreset(preset) }
            container.addView(row)
        }

        section(R.string.section_style)
        for (skin in SettingsStore.SKINS) {
            val row = cardRow(container)
            row.findViewById<TextView>(R.id.theme_name).setText(styleLabelRes(skin))
            row.findViewById<ImageView>(R.id.theme_check).visibility =
                if (skin == settings.skin) View.VISIBLE else View.INVISIBLE
            paintSwatches(row, skin)
            row.setOnClickListener { chooseStyle(skin) }
            container.addView(row)
        }

        section(R.string.section_layout)
        val layoutHint = LayoutInflater.from(this)
            .inflate(R.layout.item_setting_text, container, false)
        layoutHint.findViewById<TextView>(R.id.setting_text).setText(R.string.layout_section_hint)
        container.addView(layoutHint)
        for (layout in SettingsStore.LAYOUTS) {
            val row = cardRow(container)
            // A layout has no colours of its own, so the swatches are dropped rather than filled
            // with a colour that would pretend the layout brings one.
            row.findViewById<View>(R.id.theme_swatch_a).visibility = View.GONE
            row.findViewById<View>(R.id.theme_swatch_b).visibility = View.GONE
            row.findViewById<View>(R.id.theme_swatch_c).visibility = View.GONE
            row.findViewById<TextView>(R.id.theme_name).setText(layoutDescRes(layout))
            row.findViewById<ImageView>(R.id.theme_check).visibility =
                if (layout == settings.layoutStyle) View.VISIBLE else View.INVISIBLE
            row.setOnClickListener { chooseLayout(layout) }
            container.addView(row)
        }

        // The header box is a second, independent composition inside the same layout section:
        // it arranges the date and time at the top of the times tab, and is orthogonal to the
        // three card compositions above. A description row explains what the choice does.
        val headerHint = LayoutInflater.from(this)
            .inflate(R.layout.item_setting_text, container, false)
        headerHint.findViewById<TextView>(R.id.setting_text).setText(R.string.header_section_hint)
        container.addView(headerHint)
        for (header in SettingsStore.HEADER_STYLES) {
            val row = cardRow(container)
            row.findViewById<View>(R.id.theme_swatch_a).visibility = View.GONE
            row.findViewById<View>(R.id.theme_swatch_b).visibility = View.GONE
            row.findViewById<View>(R.id.theme_swatch_c).visibility = View.GONE
            row.findViewById<TextView>(R.id.theme_name).setText(headerDescRes(header))
            row.findViewById<ImageView>(R.id.theme_check).visibility =
                if (header == settings.headerStyle) View.VISIBLE else View.INVISIBLE
            row.setOnClickListener { chooseHeaderStyle(header) }
            container.addView(row)
        }

        val hint = LayoutInflater.from(this)
            .inflate(R.layout.item_setting_text, container, false)
        hint.findViewById<TextView>(R.id.setting_text).setText(R.string.style_picker_hint)
        container.addView(hint)
    }

    private fun paintSwatches(row: View, skin: String) {
        val styleTheme = resources.newTheme()
        styleTheme.applyStyle(Skins.theme(skin), true)
        val primary = resolveColor(styleTheme, androidx.appcompat.R.attr.colorPrimary)
        val heroTop = resolveColor(styleTheme, R.attr.azHeroTop)
        val heroBottom = resolveColor(styleTheme, R.attr.azHeroBottom)
        val strokeWidth = (1f * resources.displayMetrics.density).toInt().coerceAtLeast(1)
        val strokeColor = resolveColor(theme, R.attr.azStrokeEdge, 0x33888888)
        listOf(
            R.id.theme_swatch_a to primary,
            R.id.theme_swatch_b to heroTop,
            R.id.theme_swatch_c to heroBottom
        ).forEach { (id, color) ->
            row.findViewById<View>(id).background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color)
                setStroke(strokeWidth, strokeColor)
            }
        }
    }

    private fun resolveColor(
        theme: android.content.res.Resources.Theme,
        attr: Int,
        fallback: Int = 0
    ): Int {
        val value = TypedValue()
        return if (theme.resolveAttribute(attr, value, true)) value.data else fallback
    }

    private fun section(titleRes: Int) {
        val view = LayoutInflater.from(this).inflate(R.layout.item_section, binding.pickerContainer, false)
        view.findViewById<TextView>(R.id.section_title).setText(titleRes)
        binding.pickerContainer.addView(view)
    }

    private fun cardRow(container: LinearLayout): View =
        LayoutInflater.from(this).inflate(R.layout.item_theme_card, container, false)

    private fun chooseStyle(skin: String) {
        if (skin == settings.skin) return
        settings.skin = skin
        (application as App).onSkinChanged()
        rebuild()
    }

    private fun chooseLayout(layout: String) {
        if (layout == settings.layoutStyle) return
        settings.layoutStyle = layout
        // The layout is read by the main screen while it is alive, so the live screens have to be
        // rebuilt for the new composition to show.
        (application as App).onSkinChanged()
        rebuild()
    }

    private fun chooseHeaderStyle(style: String) {
        if (style == settings.headerStyle) return
        settings.headerStyle = style
        // The header box is read by the main screen while it is alive, so the live screens have to
        // be rebuilt for the new arrangement to show.
        (application as App).onSkinChanged()
        rebuild()
    }

    /**
     * Applies a preset: skin, layout, header and text size all at once.
     *
     * The keys here are [SettingsStore]'s own preference names, written through the store's atomic
     * `edit` so the four land in one commit. `onSkinChanged` repaints the live screens and `rebuild`
     * moves the check marks, exactly like the individual pickers below.
     */
    private fun choosePreset(preset: AppearancePreset) {
        settings.edit {
            putString("skin", preset.skin)
            putString("layout_style", preset.layoutStyle)
            putString("header_style", preset.headerStyle)
            putInt("font_size", preset.fontSize)
        }
        (application as App).onSkinChanged()
        rebuild()
    }

    /** The description resource for a preset id, or null when the preset is unrecognised. */
    private fun presetDescRes(id: String): Int? = when (id) {
        "balanced" -> R.string.appearance_preset_balanced_desc
        "night" -> R.string.appearance_preset_night_desc
        "vivid" -> R.string.appearance_preset_vivid_desc
        else -> null
    }

    /**
     * Repaints the rows so the check mark follows the choice.
     *
     * The rebuild is posted rather than run inline because onSkinChanged() recreates this screen
     * too, and the copy that is still alive must not be rebuilt into a container that is on its
     * way out.
     */
    private fun rebuild() {
        if (isFinishing || isDestroyed) return
        binding.pickerContainer.post {
            if (!isFinishing && !isDestroyed) build()
        }
    }

    private fun styleLabelRes(skin: String): Int = when (skin) {
        "emerald" -> R.string.style_emerald
        "turquoise" -> R.string.style_turquoise
        "oled" -> R.string.style_oled
        "celestial" -> R.string.style_nightsky
        "kashi" -> R.string.style_kashi
        "ink" -> R.string.style_ink
        else -> R.string.style_glass
    }

    private fun layoutDescRes(layout: String): Int = when (layout) {
        SettingsStore.LAYOUT_MINIMAL -> R.string.layout_desc_minimal
        SettingsStore.LAYOUT_CELESTIAL -> R.string.layout_desc_celestial
        else -> R.string.layout_desc_arc
    }

    private fun headerDescRes(header: String): Int = when (header) {
        SettingsStore.HERO_SPREAD -> R.string.header_spread
        SettingsStore.HERO_CHIPS -> R.string.header_chips
        SettingsStore.HERO_COLUMNS -> R.string.header_columns
        SettingsStore.HERO_TRIO -> R.string.header_trio
        SettingsStore.HERO_GLASS -> R.string.header_glass
        else -> R.string.header_center
    }
}

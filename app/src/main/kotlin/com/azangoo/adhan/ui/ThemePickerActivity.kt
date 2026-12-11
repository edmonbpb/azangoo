package com.azangoo.adhan.ui

import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.azangoo.adhan.App
import com.azangoo.adhan.R
import com.azangoo.adhan.core.CalculationMethod
import com.azangoo.adhan.core.JalaliDate
import com.azangoo.adhan.core.PersianCalendarText
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.databinding.ActivityThemePickerBinding
import com.azangoo.adhan.databinding.IncludeHeaderBandBinding
import com.azangoo.adhan.util.TimeFormat
import java.time.LocalDate
import java.time.LocalTime

/**
 * The appearance screen: pick a style and a composition.
 *
 * The rows are built by hand rather than by a RecyclerView: there are a handful of them, and a
 * 1 GB device pays for every adapter, view holder and recycler pool that a list brings along.
 */
class ThemePickerActivity : LocalizedActivity() {

    private lateinit var binding: ActivityThemePickerBinding
    private lateinit var settings: SettingsStore

    /** A choice shown in the open preview but not yet written; exactly one of the two is set. */
    private var pendingLayout: String? = null
    private var pendingHeader: String? = null
    private var previewPanel: View? = null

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
        // removeAllViews also drops the preview panel, so the stale reference goes with it. Nothing
        // is pending any more either: the buttons that could have applied it are gone.
        previewPanel = null
        pendingLayout = null
        pendingHeader = null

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
            row.setOnClickListener { previewLayout(layout) }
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
            row.setOnClickListener { previewHeader(header) }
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

    /**
     * Shows the layout that was tapped, without writing it.
     *
     * The composition is a whole-screen decision, so the first tap opens the preview and only the
     * Apply button inside it stores the value. A second tap on another layout row just moves the
     * pending choice and redraws the same panel.
     */
    private fun previewLayout(layout: String) {
        if (layout == settings.layoutStyle) return
        pendingLayout = layout
        pendingHeader = null
        showPreview()
    }

    /**
     * Same contract for the header box: preview first, write only on Apply.
     *
     * A tap on the row that is already stored still opens the panel: it is the only way to see the
     * composition large and in its own colours before deciding to keep it, and the checked row
     * used to behave as if the tap had been dropped.
     */
    private fun previewHeader(style: String) {
        pendingHeader = style
        pendingLayout = null
        showPreview()
    }

    /**
     * Appends the confirm panel under the list and fills its live card.
     *
     * A bottom panel is a deliberate simplification: anchoring it right after the tapped row means
     * tracking sibling indices that `build()` rewrites on every rebuild, for no gain the user can
     * see. It is still the same screen, and the card shows the real strings, so the choice is made
     * against real data either way.
     */
    private fun showPreview() {
        val container: LinearLayout = binding.pickerContainer
        val panel = previewPanel ?: LayoutInflater.from(this)
            .inflate(R.layout.item_preview_panel, container, false)
            .also { inflated ->
                container.addView(inflated)
                previewPanel = inflated
                inflated.findViewById<View>(R.id.button_cancel)
                    .setOnClickListener { hidePreview() }
                inflated.findViewById<View>(R.id.button_apply)
                    .setOnClickListener { applyPending() }
            }
        val host = panel.findViewById<ViewGroup>(R.id.preview_host)
        host.removeAllViews()
        val header = pendingHeader
        if (header != null) {
            // The real composition, not a stand-in: the six boxes come from the same include the
            // times screen uses, so what is previewed is literally what Apply will show.
            val band = IncludeHeaderBandBinding.inflate(layoutInflater, host, false)
            // The band carries no padding of its own; on the times screen the list around it
            // supplies screen_margin, so this copy brings its own.
            val margin = resources.getDimensionPixelSize(R.dimen.screen_margin)
            band.root.setPadding(margin, margin, margin, margin)
            val lines = HeaderTextBuilder.lines(this)
            // On the times screen a one-second tick fills the clock; this copy has no tick.
            HeaderTextBuilder.fill(
                band,
                lines.copy(
                    clock = TimeFormat.civil(
                        LocalTime.now(), !settings.display24Hour, App.locale()
                    )
                )
            )
            HeaderTextBuilder.show(band, header)
            host.addView(band.root)
        } else {
            val card = LayoutInflater.from(this)
                .inflate(R.layout.preview_header_card, host, false)
            fillPreviewCard(card)
            host.addView(card)
        }
        // The title names what is being tried, since the panel is shared by both pickers.
        val pending = pendingLayout?.let { layoutDescRes(it) } ?: headerDescRes(pendingHeader ?: "")
        panel.findViewById<TextView>(R.id.preview_title).text =
            getString(R.string.widget_preview_title) + " · " + getString(pending)
        // The panel is the last child of a long list, so bring it into view once it is laid out.
        panel.post {
            (container.parent as? ScrollView)?.smoothScrollTo(0, panel.top)
        }
    }

    /** The four lines the real header shows, read from the store rather than from the row. */
    private fun fillPreviewCard(card: View) {
        val ui = App.effectiveContext(this)
        val locale = App.locale()
        card.findViewById<TextView>(R.id.preview_clock).text =
            TimeFormat.civil(LocalTime.now(), !settings.display24Hour, locale)
        val jalali = JalaliDate.of(LocalDate.now())
        card.findViewById<TextView>(R.id.preview_jalali).text = PersianCalendarText.line(
            date = jalali,
            monthNames = JALALI_MONTH_RES.map { ui.getString(it) },
            pattern = ui.getString(R.string.jalali_with_year),
            dayText = TimeFormat.number(jalali.day, locale),
            yearText = TimeFormat.number(jalali.year, locale)
        )
        card.findViewById<TextView>(R.id.preview_location).text =
            settings.cityName.ifBlank { ui.getString(R.string.not_set) }
        card.findViewById<TextView>(R.id.preview_method).text = ui.getString(
            R.string.calculation_method_label,
            ui.getString(CalculationMethod.labelRes(settings.methodId))
        )
    }

    private fun applyPending() {
        val layout = pendingLayout
        val header = pendingHeader
        when {
            layout != null -> settings.layoutStyle = layout
            header != null -> settings.headerStyle = header
            else -> return
        }
        hidePreview()
        (application as App).onSkinChanged()
        rebuild()
    }

    private fun hidePreview() {
        previewPanel?.let { binding.pickerContainer.removeView(it) }
        previewPanel = null
        pendingLayout = null
        pendingHeader = null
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

    /**
     * Resource ids rather than a Kotlin array, the same list `WidgetUpdater` builds the widget date
     * from: a locale has to be able to spell its own month names.
     */
    private val JALALI_MONTH_RES = intArrayOf(
        R.string.jalali_month_1, R.string.jalali_month_2, R.string.jalali_month_3,
        R.string.jalali_month_4, R.string.jalali_month_5, R.string.jalali_month_6,
        R.string.jalali_month_7, R.string.jalali_month_8, R.string.jalali_month_9,
        R.string.jalali_month_10, R.string.jalali_month_11, R.string.jalali_month_12
    )
}

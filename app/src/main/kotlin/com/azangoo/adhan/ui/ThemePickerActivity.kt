package com.azangoo.adhan.ui

import android.os.Bundle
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
 * The appearance screen: pick a composition.
 *
 * The app has a single colour palette now, so a layout is the only choice left here.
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
        binding.toolbarTitle.setText(R.string.section_layout)
        build()
    }

    private fun build() {
        val container: LinearLayout = binding.pickerContainer
        container.removeAllViews()

        section(R.string.section_layout)
        for (layout in SettingsStore.LAYOUTS) {
            val row = cardRow(container)
            // A layout has no colours of its own, so the swatches are dropped rather than filled
            // with a colour that would pretend the layout brings one.
            row.findViewById<View>(R.id.theme_swatch_a).visibility = View.GONE
            row.findViewById<View>(R.id.theme_swatch_b).visibility = View.GONE
            row.findViewById<View>(R.id.theme_swatch_c).visibility = View.GONE
            row.findViewById<TextView>(R.id.theme_name).setText(layoutLabelRes(layout))
            row.findViewById<ImageView>(R.id.theme_check).visibility =
                if (layout == settings.layoutStyle) View.VISIBLE else View.INVISIBLE
            row.setOnClickListener { chooseLayout(layout) }
            container.addView(row)
        }

        val hint = LayoutInflater.from(this)
            .inflate(R.layout.item_setting_text, container, false)
        hint.findViewById<TextView>(R.id.setting_text).setText(R.string.theme_picker_hint)
        container.addView(hint)
    }

    private fun section(titleRes: Int) {
        val view = LayoutInflater.from(this).inflate(R.layout.item_section, binding.pickerContainer, false)
        view.findViewById<TextView>(R.id.section_title).setText(titleRes)
        binding.pickerContainer.addView(view)
    }

    private fun cardRow(container: LinearLayout): View =
        LayoutInflater.from(this).inflate(R.layout.item_theme_card, container, false)

    private fun chooseLayout(layout: String) {
        if (layout == settings.layoutStyle) return
        settings.layoutStyle = layout
        // The layout is read by the main screen while it is alive, so the live screens have to be
        // rebuilt for the new composition to show.
        (application as App).onSkinChanged()
        rebuild()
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

    private fun layoutLabelRes(layout: String): Int = when (layout) {
        SettingsStore.LAYOUT_MINIMAL -> R.string.layout_minimal
        SettingsStore.LAYOUT_CELESTIAL -> R.string.layout_celestial
        else -> R.string.layout_arc
    }
}

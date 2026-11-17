package com.azangoo.adhan.ui

import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.azangoo.adhan.App
import com.azangoo.adhan.R
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.databinding.ActivityThemePickerBinding

/**
 * The appearance screen: pick a palette, pick a composition.
 *
 * Both lists live on one screen because they are two halves of the same question - what the app
 * looks like - and separating them would send the user through two screens to change two
 * settings that do not affect each other.
 *
 * The rows are built by hand rather than by a RecyclerView: there are seven of them, and a
 * 1 GB device pays for every adapter, view holder and recycler pool that a list brings along.
 */
class ThemePickerActivity : LocalizedActivity() {

    private lateinit var binding: ActivityThemePickerBinding
    private lateinit var settings: SettingsStore

    /** The outline around each swatch circle: one density-independent pixel. */
    private val strokePx: Int
        get() = resources.displayMetrics.density.toInt().coerceAtLeast(1)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = SettingsStore.get(this)
        binding = ActivityThemePickerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.buttonBack.setOnClickListener { finish() }
        binding.toolbarTitle.setText(R.string.nav_theme)
        build()
    }

    private fun build() {
        val container: LinearLayout = binding.pickerContainer
        container.removeAllViews()

        section(R.string.section_skin)
        for (skin in SettingsStore.SKINS) {
            val row = cardRow(container)
            applySwatches(row, skin)
            row.findViewById<TextView>(R.id.theme_name).setText(skinLabelRes(skin))
            row.findViewById<ImageView>(R.id.theme_check).visibility =
                if (skin == settings.skin) View.VISIBLE else View.INVISIBLE
            row.setOnClickListener { chooseSkin(skin) }
            container.addView(row)
        }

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

    /**
     * Paints the three preview circles in the skin's own colours.
     *
     * The swatch drawable in the layout is a themed ring, and a themed ring can only show the
     * palette the screen is currently in - useless on a row that previews a different palette. So
     * the circle is drawn here: the skin's own colour as the fill and the themed edge colour as
     * the outline, which is what the ring drawable was standing in for.
     */
    private fun applySwatches(row: View, skin: String) {
        val colours = skinColours(skin)
        row.findViewById<View>(R.id.theme_swatch_a).background = swatch(colours[0])
        row.findViewById<View>(R.id.theme_swatch_b).background = swatch(colours[1])
        row.findViewById<View>(R.id.theme_swatch_c).background = swatch(colours[2])
    }

    private fun swatch(colour: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(colour)
            setStroke(strokePx, edgeColour())
        }

    /** The themed outline colour, resolved once per row build. */
    private fun edgeColour(): Int {
        val value = TypedValue()
        theme.resolveAttribute(R.attr.azStrokeEdge, value, true)
        return if (value.resourceId != 0) ContextCompat.getColor(this, value.resourceId) else value.data
    }

    /**
     * The colours each palette is built from. The glass palette lives in the general colour file
     * rather than the skin file, because it is the app's original set of names.
     */
    private fun skinColours(skin: String): IntArray = when (skin) {
        "kashi" -> intArrayOf(
            ContextCompat.getColor(this, R.color.kashi_primary),
            ContextCompat.getColor(this, R.color.kashi_hero_top),
            ContextCompat.getColor(this, R.color.kashi_hero_bottom)
        )
        "celestial" -> intArrayOf(
            ContextCompat.getColor(this, R.color.celestial_primary),
            ContextCompat.getColor(this, R.color.celestial_hero_top),
            ContextCompat.getColor(this, R.color.celestial_hero_bottom)
        )
        "ink" -> intArrayOf(
            ContextCompat.getColor(this, R.color.ink_primary),
            ContextCompat.getColor(this, R.color.ink_hero_top),
            ContextCompat.getColor(this, R.color.ink_hero_bottom)
        )
        else -> intArrayOf(
            ContextCompat.getColor(this, R.color.primary),
            ContextCompat.getColor(this, R.color.bg_glass_top),
            ContextCompat.getColor(this, R.color.bg_glass_bottom)
        )
    }

    private fun chooseSkin(skin: String) {
        // Tapping the row that is already chosen would still recreate every live screen, which the
        // user sees as a flash of the whole app for no reason. Nothing changed; nothing to apply.
        if (skin == settings.skin) return
        settings.skin = skin
        // Not recreate() alone: every live screen resolves its theme once, at onCreate, so the
        // screens behind this one have to be rebuilt too or they keep the old palette.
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

    private fun skinLabelRes(skin: String): Int = when (skin) {
        "kashi" -> R.string.skin_kashi
        "celestial" -> R.string.skin_celestial
        "ink" -> R.string.skin_ink
        else -> R.string.skin_glass
    }

    private fun layoutLabelRes(layout: String): Int = when (layout) {
        SettingsStore.LAYOUT_MINIMAL -> R.string.layout_minimal
        SettingsStore.LAYOUT_CELESTIAL -> R.string.layout_celestial
        else -> R.string.layout_arc
    }
}

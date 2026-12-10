package com.azangoo.adhan.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.azangoo.adhan.R
import com.azangoo.adhan.databinding.ActivityWidgetPickerBinding
import com.azangoo.adhan.widget.FullPrayerWidgetProvider
import com.azangoo.adhan.widget.NextPrayerWidgetProvider
import com.azangoo.adhan.widget.SlimPrayerWidgetProvider
import com.azangoo.adhan.widget.SquarePrayerWidgetProvider
import com.azangoo.adhan.widget.WidgetPrefs
import com.azangoo.adhan.widget.WidgetProvider
import com.azangoo.adhan.widget.WidgetRenderer
import com.azangoo.adhan.widget.WidgetStyle
import com.azangoo.adhan.widget.WidgetUpdater

/**
 * The in-app gallery for the home-screen widget.
 *
 * A row tap only opens the live preview inside `item_preview_panel`, and Apply persists the style
 * for that widget size and repaints every placed widget of that size.
 */
class WidgetPickerActivity : LocalizedActivity() {

    private lateinit var binding: ActivityWidgetPickerBinding

    private var pending: WidgetStyle? = null
    private var previewPanel: View? = null
    private var lastAppliedProvider: WidgetProvider = WidgetProvider.STANDARD

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityWidgetPickerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.buttonBack.setOnClickListener { finish() }
        binding.toolbarTitle.setText(R.string.widget_picker_title)
        binding.pinBlock.visibility = View.GONE
        build()
    }

    override fun onResume() {
        super.onResume()
        updatePinBlock()
    }

    private fun build() {
        val container: LinearLayout = binding.pickerContainer
        container.removeAllViews()
        previewPanel = null
        pending = null

        val hint = LayoutInflater.from(this)
            .inflate(R.layout.item_setting_text, container, false)
        hint.findViewById<TextView>(R.id.setting_text).setText(R.string.widget_picker_hint)
        container.addView(hint)

        addSection(container, WidgetProvider.STANDARD, WidgetStyle.STANDARD_CHOICES)
        for (provider in listOf(WidgetProvider.SLIM, WidgetProvider.SQUARE, WidgetProvider.FULL)) {
            addSection(container, provider, WidgetStyle.forProvider(provider))
        }
    }

    private fun addSection(container: LinearLayout, provider: WidgetProvider, styles: List<WidgetStyle>) {
        val header = LayoutInflater.from(this).inflate(R.layout.item_section, container, false)
        header.findViewById<TextView>(R.id.section_title).setText(sectionLabelRes(provider))
        container.addView(header)

        val active = WidgetPrefs.styleFor(this, provider)
        for (style in styles) {
            val row = LayoutInflater.from(this)
                .inflate(R.layout.item_widget_style, container, false)
            bindMiniThumbnail(row, style)
            row.findViewById<TextView>(R.id.widget_style_name).setText(labelRes(style))
            row.findViewById<ImageView>(R.id.widget_style_check).visibility =
                if (style == active) View.VISIBLE else View.INVISIBLE
            row.setOnClickListener { showPreview(style) }
            container.addView(row)
        }
    }

    private fun bindMiniThumbnail(row: View, style: WidgetStyle) {
        val box = row.findViewById<View>(R.id.widget_mini_preview)
        val topLine = row.findViewById<View>(R.id.widget_mini_line_top)
        val accentLine = row.findViewById<View>(R.id.widget_mini_line_accent)
        val bottomLine = row.findViewById<View>(R.id.widget_mini_line_bottom)

        val bgRes = when (style) {
            WidgetStyle.DEMO_5 -> R.drawable.widget_bg_contrast
            WidgetStyle.DEMO_6 -> R.drawable.widget_bg_glass
            WidgetStyle.DEMO_10 -> R.drawable.widget_bg_paper
            else -> R.drawable.widget_bg_teal
        }
        box.setBackgroundResource(bgRes)

        val softColor = when (style) {
            WidgetStyle.DEMO_5 -> getColor(R.color.widget_hc_ink)
            WidgetStyle.DEMO_10 -> getColor(R.color.widget_paper_soft)
            else -> getColor(R.color.widget_ink_soft)
        }
        val accentColor = when (style) {
            WidgetStyle.DEMO_5 -> getColor(R.color.widget_hc_accent)
            WidgetStyle.DEMO_10 -> getColor(R.color.widget_paper_accent)
            else -> getColor(R.color.widget_accent)
        }
        topLine.setBackgroundColor(softColor)
        bottomLine.setBackgroundColor(softColor)
        accentLine.setBackgroundColor(accentColor)

        val lp = box.layoutParams
        lp.width = dp(when (style.provider) {
            WidgetProvider.SQUARE -> 36
            else -> 52
        })
        box.minimumHeight = dp(when (style.provider) {
            WidgetProvider.SLIM -> 20
            WidgetProvider.SQUARE -> 36
            WidgetProvider.FULL -> 44
            WidgetProvider.STANDARD -> 34
        })
        box.layoutParams = lp
        bottomLine.visibility = if (style.provider == WidgetProvider.SLIM) View.GONE else View.VISIBLE
    }

    private fun showPreview(style: WidgetStyle) {
        pending = style
        val container: LinearLayout = binding.pickerContainer
        val panel = previewPanel ?: LayoutInflater.from(this)
            .inflate(R.layout.item_preview_panel, container, false)
            .also { inflated ->
                container.addView(inflated)
                previewPanel = inflated
                inflated.findViewById<View>(R.id.button_cancel)
                    .setOnClickListener { closePreview() }
                inflated.findViewById<View>(R.id.button_apply)
                    .setOnClickListener { applyPending() }
            }

        val host = panel.findViewById<ViewGroup>(R.id.preview_host)
        val rendered = runCatching { WidgetRenderer.render(this, style) }.getOrElse { failure ->
            Log.w(TAG, "could not render the preview for ${style.key}", failure)
            null
        }
        host.removeAllViews()
        if (rendered != null) {
            val applied = runCatching { rendered.apply(this, host) }.getOrElse { failure ->
                Log.w(TAG, "could not apply the preview for ${style.key}", failure)
                null
            }
            if (applied != null) {
                // Keep square (2x2) truly 1:1 instead of stretching it to full width.
                val widthPx = if (style.provider == WidgetProvider.SQUARE) {
                    previewHeightPx(WidgetProvider.SQUARE)
                } else {
                    ViewGroup.LayoutParams.MATCH_PARENT
                }
                val params = FrameLayout.LayoutParams(
                    widthPx,
                    previewHeightPx(style.provider),
                    Gravity.CENTER_HORIZONTAL
                )
                host.addView(applied, params)
            }
        }

        val title = getString(R.string.widget_preview_title) + " · " + getString(labelRes(style))
        panel.findViewById<TextView>(R.id.preview_title).text = title
        panel.post {
            (container.parent as? ScrollView)?.smoothScrollTo(0, panel.top)
        }
    }

    private fun applyPending() {
        val style = pending ?: return
        lastAppliedProvider = style.provider
        WidgetPrefs.setStyle(this, style.provider, style)
        WidgetUpdater.updateAll(this)
        closePreview()
        build()
        updatePinBlock()
    }

    private fun closePreview() {
        previewPanel?.let { binding.pickerContainer.removeView(it) }
        previewPanel = null
        pending = null
    }

    private fun updatePinBlock() {
        val placed = runCatching { placedWidgetCount() }.getOrElse { failure ->
            Log.w(TAG, "could not read the placed widgets", failure)
            0
        }
        if (placed > 0) {
            binding.pinBlock.visibility = View.GONE
            return
        }
        binding.pinBlock.visibility = View.VISIBLE
        val manager = AppWidgetManager.getInstance(this)
        val supported = runCatching { manager.isRequestPinAppWidgetSupported }.getOrDefault(false)
        binding.buttonPin.visibility = if (supported) View.VISIBLE else View.GONE
        binding.buttonPin.setOnClickListener { requestPin() }
    }

    private fun requestPin() {
        val manager = AppWidgetManager.getInstance(this)
        val providerClass = when (lastAppliedProvider) {
            WidgetProvider.STANDARD -> NextPrayerWidgetProvider::class.java
            WidgetProvider.SLIM -> SlimPrayerWidgetProvider::class.java
            WidgetProvider.SQUARE -> SquarePrayerWidgetProvider::class.java
            WidgetProvider.FULL -> FullPrayerWidgetProvider::class.java
        }
        val target = ComponentName(this, providerClass)
        runCatching { manager.requestPinAppWidget(target, null, null) }
            .onFailure { Log.w(TAG, "the launcher refused the pin request", it) }
    }

    private fun placedWidgetCount(): Int {
        val manager = AppWidgetManager.getInstance(this)
        return PROVIDERS.sumOf { manager.getAppWidgetIds(ComponentName(this, it)).size }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun previewHeightPx(provider: WidgetProvider): Int {
        val dpVal = when (provider) {
            WidgetProvider.STANDARD -> 144
            WidgetProvider.SLIM -> 60
            WidgetProvider.SQUARE -> 148
            WidgetProvider.FULL -> 216
        }
        return dp(dpVal)
    }

    private fun sectionLabelRes(provider: WidgetProvider): Int = when (provider) {
        WidgetProvider.STANDARD -> R.string.widget_size_standard
        WidgetProvider.SLIM -> R.string.widget_size_slim
        WidgetProvider.SQUARE -> R.string.widget_size_square
        WidgetProvider.FULL -> R.string.widget_size_full
    }

    private fun labelRes(style: WidgetStyle): Int = when (style) {
        WidgetStyle.DEMO_1 -> R.string.widget_style_d01
        WidgetStyle.DEMO_2 -> R.string.widget_style_d02
        WidgetStyle.DEMO_3 -> R.string.widget_style_d03
        WidgetStyle.DEMO_4 -> R.string.widget_style_d04
        WidgetStyle.DEMO_5 -> R.string.widget_style_d05
        WidgetStyle.DEMO_6 -> R.string.widget_style_d06
        WidgetStyle.DEMO_7 -> R.string.widget_style_d07
        WidgetStyle.DEMO_8 -> R.string.widget_style_d08
        WidgetStyle.DEMO_9 -> R.string.widget_style_d09
        WidgetStyle.DEMO_10 -> R.string.widget_style_d10
        WidgetStyle.DEMO_11 -> R.string.widget_style_d11
        WidgetStyle.DEMO_12 -> R.string.widget_style_d12
    }

    private companion object {
        private const val TAG = "WidgetPickerActivity"

        private val PROVIDERS = listOf(
            NextPrayerWidgetProvider::class.java,
            SlimPrayerWidgetProvider::class.java,
            SquarePrayerWidgetProvider::class.java,
            FullPrayerWidgetProvider::class.java
        )
    }
}

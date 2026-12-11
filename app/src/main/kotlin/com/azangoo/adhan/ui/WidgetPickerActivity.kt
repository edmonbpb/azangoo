package com.azangoo.adhan.ui

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.azangoo.adhan.Intents
import com.azangoo.adhan.R
import com.azangoo.adhan.databinding.ActivityWidgetPickerBinding
import com.azangoo.adhan.widget.FullPrayerWidgetProvider
import com.azangoo.adhan.widget.NextPrayerWidgetProvider
import com.azangoo.adhan.widget.SlimPrayerWidgetProvider
import com.azangoo.adhan.widget.SquarePrayerWidgetProvider
import com.azangoo.adhan.widget.WidgetCategory
import com.azangoo.adhan.widget.WidgetPrefs
import com.azangoo.adhan.widget.WidgetProvider
import com.azangoo.adhan.widget.WidgetRenderer
import com.azangoo.adhan.widget.WidgetStyle
import com.azangoo.adhan.widget.WidgetUpdater
import com.azangoo.adhan.widget.ZikrCounterStyle
import kotlin.math.roundToInt

/**
 * The in-app gallery and live customizer for the home-screen widgets.
 */
class WidgetPickerActivity : LocalizedActivity() {

    private lateinit var binding: ActivityWidgetPickerBinding

    private var pending: WidgetStyle? = null
    private var previewPanel: View? = null
    private var pendingHomeAfterPin: Boolean = false
    private val styleRows = LinkedHashMap<WidgetStyle, View>()

    private val pinCompleteReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intents.ACTION_WIDGET_PIN_COMPLETED) return
            if (pendingHomeAfterPin) {
                pendingHomeAfterPin = false
                navigateHomeWithoutClosing()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityWidgetPickerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.buttonBack.setOnClickListener { finish() }
        binding.toolbarTitle.setText(R.string.widget_picker_title)
        build()
    }

    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(
            this,
            pinCompleteReceiver,
            IntentFilter(Intents.ACTION_WIDGET_PIN_COMPLETED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onStop() {
        runCatching { unregisterReceiver(pinCompleteReceiver) }
        super.onStop()
    }

    private fun build() {
        val container: LinearLayout = binding.pickerContainer
        container.removeAllViews()
        styleRows.clear()
        previewPanel = null
        pending = null

        val hint = LayoutInflater.from(this)
            .inflate(R.layout.item_setting_text, container, false)
        hint.findViewById<TextView>(R.id.setting_text).setText(R.string.widget_picker_hint)
        container.addView(hint)

        addCustomizerPanel(container)

        addSection(container, R.string.widget_category_simple, WidgetStyle.forCategory(WidgetCategory.SIMPLE))
        addSection(container, R.string.widget_category_advanced, WidgetStyle.forCategory(WidgetCategory.ADVANCED))
    }

    private fun addCustomizerPanel(container: LinearLayout) {
        val panel = LayoutInflater.from(this)
            .inflate(R.layout.item_widget_customizer, container, false)

        val counterSpinner = panel.findViewById<Spinner>(R.id.spinner_counter_style)
        val counterItems = ZikrCounterStyle.entries
        val counterLabels = counterItems.map {
            getString(
                when (it) {
                    ZikrCounterStyle.SMART_PILL -> R.string.widget_counter_smart
                    ZikrCounterStyle.CIRCLE -> R.string.widget_counter_circle
                    ZikrCounterStyle.THUMB_PAD -> R.string.widget_counter_thumb
                    ZikrCounterStyle.EXPLICIT_BAR -> R.string.widget_counter_explicit
                }
            )
        }
        counterSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, counterLabels)
        val initialCounterPos = counterItems.indexOf(WidgetPrefs.counterStyle(this)).coerceAtLeast(0)
        counterSpinner.setSelection(initialCounterPos, false)
        counterSpinner.onItemSelectedListener = simpleSelectListener(initialCounterPos) { pos ->
            WidgetPrefs.setCounterStyle(this, counterItems[pos])
            onCustomizationChanged()
        }

        val sizeLabel = panel.findViewById<TextView>(R.id.label_font_size)
        val sizeSeek = panel.findViewById<SeekBar>(R.id.seek_font_size)
        val currentScale = WidgetPrefs.fontScale(this)
        sizeSeek.progress = ((currentScale - 0.85f) / 0.05f).roundToInt().coerceIn(0, 16)
        sizeLabel.text = getString(R.string.widget_cust_font_size, (currentScale * 100).roundToInt())
        sizeSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val scale = 0.85f + progress * 0.05f
                WidgetPrefs.setFontScale(this@WidgetPickerActivity, scale)
                sizeLabel.text = getString(R.string.widget_cust_font_size, (scale * 100).roundToInt())
                onCustomizationChanged()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        val textChoices = listOf(
            0 to getString(R.string.widget_cust_color_default),
            Color.WHITE to getString(R.string.widget_cust_color_white),
            Color.parseColor("#F2EFE6") to getString(R.string.widget_cust_color_cream),
            Color.parseColor("#15242A") to getString(R.string.widget_cust_color_dark),
            Color.parseColor("#D9B45C") to getString(R.string.widget_cust_color_gold)
        )
        val textSpinner = panel.findViewById<Spinner>(R.id.spinner_text_color)
        textSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, textChoices.map { it.second })
        val initialTextPos = textChoices.indexOfFirst { it.first == WidgetPrefs.textColor(this) }.coerceAtLeast(0)
        textSpinner.setSelection(initialTextPos, false)
        textSpinner.onItemSelectedListener = simpleSelectListener(initialTextPos) { pos ->
            WidgetPrefs.setTextColor(this, textChoices[pos].first)
            onCustomizationChanged()
        }

        val accentChoices = listOf(
            0 to getString(R.string.widget_cust_color_default),
            Color.parseColor("#D9B45C") to getString(R.string.widget_cust_color_gold),
            Color.parseColor("#5EEAD4") to getString(R.string.widget_cust_color_teal),
            Color.parseColor("#A79BFF") to getString(R.string.widget_cust_color_indigo)
        )
        val accentSpinner = panel.findViewById<Spinner>(R.id.spinner_accent_color)
        accentSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, accentChoices.map { it.second })
        val initialAccentPos = accentChoices.indexOfFirst { it.first == WidgetPrefs.accentColor(this) }.coerceAtLeast(0)
        accentSpinner.setSelection(initialAccentPos, false)
        accentSpinner.onItemSelectedListener = simpleSelectListener(initialAccentPos) { pos ->
            WidgetPrefs.setAccentColor(this, accentChoices[pos].first)
            onCustomizationChanged()
        }

        bindCheck(panel, R.id.check_show_clock, WidgetPrefs.showClock(this)) { WidgetPrefs.setShowClock(this, it) }
        bindCheck(panel, R.id.check_show_subdates, WidgetPrefs.showSubDates(this)) { WidgetPrefs.setShowSubDates(this, it) }
        bindCheck(panel, R.id.check_show_occasions, WidgetPrefs.showOccasions(this)) { WidgetPrefs.setShowOccasions(this, it) }
        bindCheck(panel, R.id.check_show_nearest, WidgetPrefs.showNearest(this)) { WidgetPrefs.setShowNearest(this, it) }
        bindCheck(panel, R.id.check_show_zikr, WidgetPrefs.showZikr(this)) { WidgetPrefs.setShowZikr(this, it) }
        bindCheck(panel, R.id.check_show_prayer, WidgetPrefs.showNextPrayer(this)) { WidgetPrefs.setShowNextPrayer(this, it) }

        panel.findViewById<Button>(R.id.button_reset_cust).setOnClickListener {
            WidgetPrefs.resetCustomizations(this)
            WidgetUpdater.updateAll(this)
            build()
        }

        container.addView(panel)
    }

    private fun bindCheck(root: View, id: Int, initial: Boolean, setter: (Boolean) -> Unit) {
        val cb = root.findViewById<CheckBox>(id)
        cb.isChecked = initial
        cb.setOnCheckedChangeListener { _, isChecked ->
            setter(isChecked)
            onCustomizationChanged()
        }
    }

    private fun simpleSelectListener(initialPos: Int, onSelect: (Int) -> Unit) = object : AdapterView.OnItemSelectedListener {
        private var lastPos = initialPos
        override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
            if (position == lastPos) return
            lastPos = position
            onSelect(position)
        }
        override fun onNothingSelected(parent: AdapterView<*>?) = Unit
    }

    private fun onCustomizationChanged() {
        WidgetUpdater.updateAll(this)
        pending?.let { renderPreviewIntoPanel(it) }
    }

    private fun addSection(container: LinearLayout, headerRes: Int, styles: List<WidgetStyle>) {
        val header = LayoutInflater.from(this).inflate(R.layout.item_section, container, false)
        header.findViewById<TextView>(R.id.section_title).setText(headerRes)
        container.addView(header)

        for (style in styles) {
            val row = LayoutInflater.from(this)
                .inflate(R.layout.item_widget_style, container, false)
            bindMiniThumbnail(row, style)
            row.findViewById<TextView>(R.id.widget_style_name).setText(style.titleRes)
            row.findViewById<TextView>(R.id.widget_style_size).setText(badgeRes(style.provider))
            row.findViewById<TextView>(R.id.widget_style_desc).setText(style.descRes)
            styleRows[style] = row
            row.setOnClickListener { showPreview(style) }
            container.addView(row)
        }
        refreshSelectionUi()
    }

    /**
     * Highlights the currently tapped row immediately in the gallery so clicking another theme
     * visibly moves selection off the default (e.g. Teal Classic) before Apply is tapped.
     */
    private fun refreshSelectionUi() {
        val activePending = pending
        for ((style, row) in styleRows) {
            val savedForProvider = WidgetPrefs.styleFor(this, style.provider)
            val isPending = activePending == style
            val showCheck = if (activePending != null && style.provider == activePending.provider) {
                isPending
            } else {
                savedForProvider == style
            }
            row.isSelected = isPending
            row.findViewById<ImageView>(R.id.widget_style_check).visibility =
                if (showCheck) View.VISIBLE else View.INVISIBLE
        }
    }

    private fun badgeRes(provider: WidgetProvider): Int = when (provider) {
        WidgetProvider.SLIM -> R.string.widget_badge_slim
        WidgetProvider.SQUARE -> R.string.widget_badge_square
        WidgetProvider.STANDARD -> R.string.widget_badge_standard
        WidgetProvider.FULL -> R.string.widget_badge_full
    }

    private fun bindMiniThumbnail(row: View, style: WidgetStyle) {
        val box = row.findViewById<View>(R.id.widget_mini_preview)
        val topLine = row.findViewById<View>(R.id.widget_mini_line_top)
        val accentLine = row.findViewById<View>(R.id.widget_mini_line_accent)
        val bottomLine = row.findViewById<View>(R.id.widget_mini_line_bottom)

        val bgRes = when (style) {
            WidgetStyle.DEMO_3, WidgetStyle.DEMO_5 -> R.drawable.widget_bg_amoled
            WidgetStyle.DEMO_6 -> R.drawable.widget_bg_glass
            WidgetStyle.DEMO_7, WidgetStyle.DEMO_9 -> R.drawable.widget_bg_kashi
            WidgetStyle.DEMO_10 -> R.drawable.widget_bg_paper
            WidgetStyle.DEMO_11 -> R.drawable.widget_bg_celestial
            else -> R.drawable.widget_bg_teal
        }
        box.setBackgroundResource(bgRes)

        val softColor = when (style) {
            WidgetStyle.DEMO_3, WidgetStyle.DEMO_5 -> getColor(R.color.widget_hc_ink)
            WidgetStyle.DEMO_10 -> getColor(R.color.widget_paper_soft)
            else -> getColor(R.color.widget_ink_soft)
        }
        val accentColor = when (style) {
            WidgetStyle.DEMO_3, WidgetStyle.DEMO_5 -> getColor(R.color.widget_amoled_accent)
            WidgetStyle.DEMO_7, WidgetStyle.DEMO_9 -> getColor(R.color.widget_kashi_accent)
            WidgetStyle.DEMO_10 -> getColor(R.color.widget_paper_accent)
            WidgetStyle.DEMO_11 -> getColor(R.color.widget_celestial_accent)
            else -> getColor(R.color.widget_accent)
        }
        topLine.setBackgroundColor(softColor)
        bottomLine.setBackgroundColor(softColor)
        accentLine.setBackgroundColor(accentColor)

        val lp = box.layoutParams
        lp.width = dp(if (style.provider == WidgetProvider.SQUARE) 36 else 52)
        box.minimumHeight = dp(if (style.provider == WidgetProvider.SQUARE) 36 else 20)
        box.layoutParams = lp
        bottomLine.visibility = if (style.provider == WidgetProvider.SLIM) View.GONE else View.VISIBLE
    }

    private fun showPreview(style: WidgetStyle) {
        pending = style
        refreshSelectionUi()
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

        renderPreviewIntoPanel(style)

        val title = getString(R.string.widget_preview_title) + " · " + getString(style.titleRes)
        panel.findViewById<TextView>(R.id.preview_title).text = title
        panel.findViewById<TextView>(R.id.preview_hint).text =
            getString(style.descRes) + " " + getString(R.string.header_preview_hint)
        panel.post {
            (container.parent as? ScrollView)?.smoothScrollTo(0, panel.top)
        }
    }

    private fun renderPreviewIntoPanel(style: WidgetStyle) {
        val panel = previewPanel ?: return
        val host = panel.findViewById<ViewGroup>(R.id.preview_host)
        val rendered = runCatching { WidgetRenderer.renderPreview(this, style) }.getOrElse { failure ->
            Log.w(TAG, "could not render the preview for ${style.key}", failure)
            null
        }
        host.removeAllViews()
        if (rendered != null) {
            val applied = runCatching { rendered.apply(applicationContext, host) }.getOrElse { failure ->
                Log.w(TAG, "could not apply the preview for ${style.key}", failure)
                null
            }
            if (applied != null) {
                val widthPx = if (style.provider == WidgetProvider.SQUARE) {
                    previewHeightPx(style.provider)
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
        host.layoutParams = host.layoutParams.apply {
            height = previewHeightPx(style.provider)
        }
    }

    private fun applyPending() {
        val style = pending ?: return
        val provider = style.provider
        WidgetPrefs.setStyle(this, provider, style)
        WidgetUpdater.updateAll(this)
        closePreview()
        build()

        val manager = AppWidgetManager.getInstance(this)
        val component = ComponentName(this, providerClassFor(provider))
        val placedIds = runCatching { manager.getAppWidgetIds(component) }.getOrDefault(IntArray(0))

        if (placedIds.isNotEmpty()) {
            navigateHomeWithoutClosing()
            return
        }

        if (runCatching { manager.isRequestPinAppWidgetSupported }.getOrDefault(false)) {
            pendingHomeAfterPin = true
            val callback = PendingIntent.getBroadcast(
                this,
                RC_PIN_COMPLETE,
                Intent(Intents.ACTION_WIDGET_PIN_COMPLETED).setPackage(packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val pinned = runCatching { manager.requestPinAppWidget(component, null, callback) }.getOrDefault(false)
            if (!pinned) {
                pendingHomeAfterPin = false
                Toast.makeText(this, R.string.widget_pin_unsupported_hint, Toast.LENGTH_LONG).show()
            }
        } else {
            Toast.makeText(this, R.string.widget_pin_unsupported_hint, Toast.LENGTH_LONG).show()
        }
    }

    private fun navigateHomeWithoutClosing() {
        startActivity(Intents.homeScreen())
    }

    private fun providerClassFor(provider: WidgetProvider): Class<*> = when (provider) {
        WidgetProvider.STANDARD -> NextPrayerWidgetProvider::class.java
        WidgetProvider.SLIM -> SlimPrayerWidgetProvider::class.java
        WidgetProvider.SQUARE -> SquarePrayerWidgetProvider::class.java
        WidgetProvider.FULL -> FullPrayerWidgetProvider::class.java
    }

    private fun closePreview() {
        previewPanel?.let { binding.pickerContainer.removeView(it) }
        previewPanel = null
        pending = null
        refreshSelectionUi()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun previewHeightPx(provider: WidgetProvider): Int {
        val dpVal = when (provider) {
            WidgetProvider.SLIM -> 68
            WidgetProvider.SQUARE -> 164
            WidgetProvider.STANDARD -> 222
            WidgetProvider.FULL -> 310
        }
        return dp(dpVal)
    }

    private companion object {
        private const val TAG = "WidgetPickerActivity"
        private const val RC_PIN_COMPLETE = 4211
    }
}

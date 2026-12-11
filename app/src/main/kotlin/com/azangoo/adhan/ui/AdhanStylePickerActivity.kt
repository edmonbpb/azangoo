package com.azangoo.adhan.ui

import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.azangoo.adhan.Intents
import com.azangoo.adhan.R
import com.azangoo.adhan.core.Prayer
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.databinding.ActivityThemePickerBinding

/**
 * In-app gallery for the 6 graphical full-screen Adhan playback themes.
 * Reuses [ActivityThemePickerBinding] and `item_widget_style` rows cleanly.
 */
class AdhanStylePickerActivity : LocalizedActivity() {

    private lateinit var binding: ActivityThemePickerBinding
    private lateinit var settings: SettingsStore

    private var selectedStyle: AdhanScreenStyle = AdhanScreenStyle.MIHRAB
    private var previewPrayer: Prayer = Prayer.MAGHRIB
    private val styleRows = LinkedHashMap<AdhanScreenStyle, View>()
    private val prayerChips = LinkedHashMap<Prayer, TextView>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = SettingsStore.get(this)
        selectedStyle = AdhanScreenStyle.fromKey(settings.adhanScreenStyle)
        binding = ActivityThemePickerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.buttonBack.setOnClickListener { finish() }
        binding.toolbarTitle.setText(R.string.pref_adhan_style)
        build()
    }

    private fun build() {
        val container = binding.pickerContainer
        container.removeAllViews()
        styleRows.clear()
        prayerChips.clear()

        val hint = LayoutInflater.from(this).inflate(R.layout.item_setting_text, container, false)
        hint.findViewById<TextView>(R.id.setting_text).setText(R.string.adhan_style_picker_hint)
        container.addView(hint)

        // Compact prayer selector bar so users can test Horizon / Daylight themes across prayers.
        val chipRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(12), dp(6), dp(12), dp(8))
        }
        val prayers = listOf(
            Prayer.FAJR to R.string.fajr,
            Prayer.DHUHR to R.string.dhuhr,
            Prayer.ASR to R.string.asr,
            Prayer.MAGHRIB to R.string.maghrib,
            Prayer.ISHA to R.string.isha
        )
        for ((p, labelRes) in prayers) {
            val chip = TextView(this).apply {
                setText(labelRes)
                textSize = 12.5f
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(7), dp(10), dp(7))
                setOnClickListener {
                    previewPrayer = p
                    refreshPrayerChips()
                }
            }
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(3)
                marginEnd = dp(3)
            }
            prayerChips[p] = chip
            chipRow.addView(chip, lp)
        }
        container.addView(chipRow)
        refreshPrayerChips()

        for (style in AdhanScreenStyle.entries) {
            val row = LayoutInflater.from(this).inflate(R.layout.item_widget_style, container, false)
            bindMiniSwatch(row, style)
            row.findViewById<TextView>(R.id.widget_style_name).setText(style.titleRes)
            row.findViewById<TextView>(R.id.widget_style_size).visibility = View.GONE
            row.findViewById<TextView>(R.id.widget_style_desc).setText(style.descRes)
            styleRows[style] = row
            row.setOnClickListener {
                selectedStyle = style
                refreshStyleSelection()
            }
            container.addView(row)
        }
        refreshStyleSelection()

        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), dp(12), dp(16), dp(24))
        }
        val previewBtn = Button(this).apply {
            setText(R.string.adhan_style_fullscreen_preview)
            setTextColor(0xFFFFFFFF.toInt())
            background = GradientDrawable().apply {
                setColor(0x28FFFFFF)
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), 0x4DFFFFFF)
            }
            setOnClickListener {
                startActivity(
                    Intents.adhanScreen(
                        this@AdhanStylePickerActivity,
                        previewPrayer,
                        AdhanActivity.PREVIEW_EVENT,
                        selectedStyle.key
                    )
                )
            }
        }
        val applyBtn = Button(this).apply {
            setText(R.string.widget_apply)
            setTextColor(0xFF16140C.toInt())
            background = GradientDrawable().apply {
                setColor(0xFFD9B45C.toInt())
                cornerRadius = dp(12).toFloat()
            }
            setOnClickListener {
                settings.adhanScreenStyle = selectedStyle.key
                finish()
            }
        }
        footer.addView(previewBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(8)
        })
        footer.addView(applyBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(8)
        })
        container.addView(footer)
    }

    private fun bindMiniSwatch(row: View, style: AdhanScreenStyle) {
        val box = row.findViewById<View>(R.id.widget_mini_preview)
        val topLine = row.findViewById<View>(R.id.widget_mini_line_top)
        val accentLine = row.findViewById<View>(R.id.widget_mini_line_accent)
        val bottomLine = row.findViewById<View>(R.id.widget_mini_line_bottom)

        box.background = GradientDrawable().apply {
            setColor(style.previewBg)
            cornerRadius = dp(8).toFloat()
            setStroke(dp(1), style.previewAccent)
        }
        topLine.setBackgroundColor(style.previewSecondary)
        bottomLine.setBackgroundColor(style.previewSecondary)
        accentLine.setBackgroundColor(style.previewAccent)
    }

    private fun refreshPrayerChips() {
        for ((p, chip) in prayerChips) {
            val active = p == previewPrayer
            chip.background = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(if (active) 0x33D9B45C else 0x18FFFFFF)
                setStroke(dp(1), if (active) 0xFFD9B45C.toInt() else 0x33FFFFFF)
            }
            chip.setTextColor(if (active) 0xFFF6DF9D.toInt() else 0xFFD2DDD9.toInt())
        }
    }

    private fun refreshStyleSelection() {
        for ((style, row) in styleRows) {
            val active = style == selectedStyle
            row.isSelected = active
            row.findViewById<ImageView>(R.id.widget_style_check).visibility =
                if (active) View.VISIBLE else View.INVISIBLE
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}

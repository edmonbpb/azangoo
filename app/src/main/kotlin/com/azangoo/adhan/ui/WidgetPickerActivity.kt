package com.azangoo.adhan.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import android.util.Log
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
 * Same contract as the appearance picker, for the same reason: a row that writes on the first tap
 * makes every one of twelve looks a guess. A tap only opens the preview, and only Apply inside it
 * stores the choice. The style is stored per size, not per placed widget id, so Apply repaints
 * every placed widget of that size at once.
 *
 * Rows are built by hand rather than by a RecyclerView: nine rows plus three single choices do not
 * repay an adapter, and the list is rebuilt as a whole after every Apply so the check mark moves.
 */
class WidgetPickerActivity : LocalizedActivity() {

    private lateinit var binding: ActivityWidgetPickerBinding

    /** The style shown in the open panel but not yet written; null while the panel is closed. */
    private var pending: WidgetStyle? = null
    private var previewPanel: View? = null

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
        // The hint belongs to the state of the home screen, which can change while this screen is
        // open; it is re-derived on every return rather than cached at create time.
        updatePinBlock()
    }

    private fun build() {
        val container: LinearLayout = binding.pickerContainer
        container.removeAllViews()
        // removeAllViews drops the panel too, so the stale reference and the pending choice go with
        // it: the buttons that could have applied it no longer exist.
        previewPanel = null
        pending = null

        val hint = LayoutInflater.from(this)
            .inflate(R.layout.item_setting_text, container, false)
        hint.findViewById<TextView>(R.id.setting_text).setText(R.string.widget_picker_hint)
        container.addView(hint)

        // Every size gets its own section: the choice is stored per size, so a single flat list of
        // twelve would suggest one setting where there are four.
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
            row.findViewById<TextView>(R.id.widget_style_name).setText(labelRes(style))
            row.findViewById<ImageView>(R.id.widget_style_check).visibility =
                if (style == active) View.VISIBLE else View.INVISIBLE
            row.setOnClickListener { showPreview(style) }
            container.addView(row)
        }
    }

    /**
     * Renders the real widget into the shared panel, without writing anything.
     *
     * The panel is the same `item_preview_panel` the appearance picker uses, so the cost of a second
     * preview surface is not paid twice. `WidgetRenderer` answers a RemoteViews, and `RemoteViews`
     * applies it into any live ViewGroup, which is enough to see the actual layout with today's
     * real strings rather than a drawing of it.
     */
    private fun showPreview(style: WidgetStyle) {
        // Even the style already in force opens the preview: three of the four sections hold a
        // single row, so refusing the active one would leave those previews unreachable. Applying
        // it again is a no-op write of the value it already has.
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
                // The widget roots are match_parent/height, so applied against a wrap_content host
                // they would measure to nothing. The box is sized to the real widget's aspect instead,
                // which also keeps a 4x1 bar from being drawn as tall as the full card.
                host.addView(
                    applied,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        previewHeightPx(style.provider)
                    )
                )
            }
        }

        val title = getString(R.string.widget_preview_title) + " · " + getString(labelRes(style))
        panel.findViewById<TextView>(R.id.preview_title).text = title
        // The panel is appended under a long list, so bring it into view once it has been laid out.
        panel.post {
            (container.parent as? ScrollView)?.smoothScrollTo(0, panel.top)
        }
    }

    private fun applyPending() {
        val style = pending ?: return
        WidgetPrefs.setStyle(this, style.provider, style)
        WidgetUpdater.updateAll(this)
        closePreview()
        // The check mark follows the stored value, so the list is rebuilt from the store rather than
        // patched in place: one source of truth for what is active.
        build()
        updatePinBlock()
    }

    private fun closePreview() {
        previewPanel?.let { binding.pickerContainer.removeView(it) }
        previewPanel = null
        pending = null
    }

    /**
     * Shows the pin hint while none of the four sizes is on the home screen.
     *
     * The launcher may refuse to place a widget on request (many third-party launchers do), so the
     * button is offered only when the system says it is supported, and the hint text stands alone
     * otherwise. Nothing here may crash the gallery: a launcher that answers oddly only costs the
     * button.
     */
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

    /** Pins the standard size, the one that carries the date and the next prayer. */
    private fun requestPin() {
        val manager = AppWidgetManager.getInstance(this)
        val target = ComponentName(this, NextPrayerWidgetProvider::class.java)
        runCatching { manager.requestPinAppWidget(target, null, null) }
            .onFailure { Log.w(TAG, "the launcher refused the pin request", it) }
    }

    private fun placedWidgetCount(): Int {
        val manager = AppWidgetManager.getInstance(this)
        return PROVIDERS.sumOf { manager.getAppWidgetIds(ComponentName(this, it)).size }
    }

    /**
     * An approximate box, in dp, matching the size the widget is meant for. The preview is a still
     * picture, so a slightly wrong aspect costs nothing; a collapsed one would show nothing at all.
     */
    private fun previewHeightPx(provider: WidgetProvider): Int {
        val dp = when (provider) {
            WidgetProvider.STANDARD -> 130
            WidgetProvider.SLIM -> 64
            WidgetProvider.SQUARE -> 130
            WidgetProvider.FULL -> 200
        }
        return (dp * resources.displayMetrics.density).toInt()
    }

    /**
     * The four section headings.
     *
     * There is no size-specific wording in the string table and this screen may not add keys, so the
     * standard group borrows the section name the settings row already uses and the three
     * single-choice sizes borrow the name of the one style they contain - which is exactly the word
     * printed on the row inside them.
     */
    private fun sectionLabelRes(provider: WidgetProvider): Int = when (provider) {
        WidgetProvider.STANDARD -> R.string.widget_section
        WidgetProvider.SLIM -> R.string.widget_style_d03
        WidgetProvider.SQUARE -> R.string.widget_style_d04
        WidgetProvider.FULL -> R.string.widget_style_d12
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

        /** Every size this app places, so the hint knows when one of them is already on the screen. */
        private val PROVIDERS = listOf(
            NextPrayerWidgetProvider::class.java,
            SlimPrayerWidgetProvider::class.java,
            SquarePrayerWidgetProvider::class.java,
            FullPrayerWidgetProvider::class.java
        )
    }
}
